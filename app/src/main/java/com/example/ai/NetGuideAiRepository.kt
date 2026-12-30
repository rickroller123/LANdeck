package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GroundingMetadata
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

data class GroundedSource(
    val title: String,
    val url: String,
)

data class GroundedAnswerStreamEvent(
    val accumulatedText: String,
    val sources: List<GroundedSource>,
    val searchQueries: List<String>,
)

/**
 * Search-grounded AI assistant (Firebase AI Logic + Google Search Grounding)
 * for up-to-date PC networking, Wake-on-LAN, firewall, TLS pinning, and OS remote control guidance.
 */
class NetGuideAiRepository {
    companion object {
        private const val TAG = "NetGuideAi"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests",
            "deadline exceeded",
        )

        private val SYSTEM_INSTRUCTION = content {
            text(
                "You are LanDeck NetGuide, a concise, security-first local-network PC remote control assistant. " +
                    "Use Google Search grounding whenever providing OS settings, BIOS Wake-on-LAN steps, " +
                    "firewall commands (Windows Defender Firewall, ufw, macOS pf), Python/OpenSSL TLS setup, " +
                    "or router static DHCP lease tips. Prefer TLS encryption, certificate pinning, and least-privilege " +
                    "LAN rules—never recommend exposing raw unencrypted control ports to the public internet. " +
                    "Format answers clearly in short scannable sections and crisp commands."
            )
        }
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = SYSTEM_INSTRUCTION,
            tools = listOf(Tool.googleSearch()),
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private fun extractGrounding(metadata: GroundingMetadata?): Pair<List<GroundedSource>, List<String>> {
        if (metadata == null) return emptyList<GroundedSource>() to emptyList()
        val sources = metadata.groundingChunks.mapNotNull { chunk ->
            val web = chunk.web ?: return@mapNotNull null
            val uri = web.uri?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                ?: return@mapNotNull null
            GroundedSource(
                title = web.title?.takeIf { it.isNotBlank() } ?: uri,
                url = uri,
            )
        }.distinctBy { it.url }

        val queries = metadata.webSearchQueries.filter { it.isNotBlank() }.distinct()
        return sources to queries
    }

    suspend fun streamAnswer(
        prompt: String,
        onProgress: (GroundedAnswerStreamEvent) -> Unit,
    ): GroundedAnswerStreamEvent {
        suspend fun runAttempt(model: GenerativeModel): GroundedAnswerStreamEvent {
            val textBuffer = StringBuilder()
            val sourcesMap = linkedMapOf<String, GroundedSource>()
            val queriesSet = linkedSetOf<String>()

            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    textBuffer.append(delta)
                }
                val metadata = chunk.candidates.firstOrNull()?.groundingMetadata
                val (newSources, newQueries) = extractGrounding(metadata)
                newSources.forEach { sourcesMap.putIfAbsent(it.url, it) }
                queriesSet.addAll(newQueries)

                if (textBuffer.isNotEmpty()) {
                    onProgress(
                        GroundedAnswerStreamEvent(
                            accumulatedText = textBuffer.toString(),
                            sources = sourcesMap.values.toList(),
                            searchQueries = queriesSet.toList(),
                        )
                    )
                }
            }

            return GroundedAnswerStreamEvent(
                accumulatedText = textBuffer.toString(),
                sources = sourcesMap.values.toList(),
                searchQueries = queriesSet.toList(),
            )
        }

        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { runAttempt(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) { runAttempt(fallbackModel) }
    }
}
