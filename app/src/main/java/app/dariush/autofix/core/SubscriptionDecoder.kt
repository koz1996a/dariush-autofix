package app.dariush.autofix.core

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Base64

data class SubscriptionDecodeResult(
    val profiles: List<String>,
    val wasBase64: Boolean,
    val rejectedEntries: Int,
    val safeSummary: String
)

/**
 * Decodes the common Base64-wrapped subscription format or plain newline text.
 * This class performs no network access and never includes profile contents in summaries.
 */
object SubscriptionDecoder {
    private const val MAX_BODY_BYTES = 1_048_576
    private const val MAX_ENTRIES = 200

    fun decode(body: String): SubscriptionDecodeResult {
        if (body.toByteArray(Charsets.UTF_8).size > MAX_BODY_BYTES) {
            return failure("Subscription response exceeds the 1 MiB safety limit.")
        }
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return failure("Subscription response is empty.")

        val plainProfiles = extractProfiles(trimmed)
        if (plainProfiles.isNotEmpty()) {
            return result(plainProfiles, false, countRejected(trimmed, plainProfiles))
        }

        val decoded = decodeBase64(trimmed) ?: return failure(
            "Response was neither a recognized profile list nor valid Base64 subscription data."
        )
        if (decoded.toByteArray(Charsets.UTF_8).size > MAX_BODY_BYTES) {
            return failure("Decoded subscription exceeds the 1 MiB safety limit.")
        }
        val profiles = extractProfiles(decoded)
        if (profiles.isEmpty()) {
            return failure("Base64 data decoded, but no supported profile links were found.")
        }
        return result(profiles, true, countRejected(decoded, profiles))
    }

    private fun extractProfiles(text: String): List<String> {
        val entries = text.lineSequence()
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .distinct()
            .toList()
        if (entries.size > MAX_ENTRIES) return emptyList()
        return entries.filter { ProfileParser.inspect(it).recognized }
    }

    private fun countRejected(text: String, profiles: List<String>): Int {
        val entries = text.lineSequence()
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .distinct()
            .toList()
        return (entries.size - profiles.size).coerceAtLeast(0)
    }

    private fun decodeBase64(value: String): String? {
        val compact = value.filterNot(Char::isWhitespace)
        val bytes = try {
            Base64.getDecoder().decode(compact)
        } catch (_: IllegalArgumentException) {
            try {
                Base64.getUrlDecoder().decode(compact)
            } catch (_: IllegalArgumentException) {
                return null
            }
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun result(
        profiles: List<String>,
        wasBase64: Boolean,
        rejected: Int
    ) = SubscriptionDecodeResult(
        profiles = profiles,
        wasBase64 = wasBase64,
        rejectedEntries = rejected,
        safeSummary = "Decoded ${profiles.size} supported profile entries" +
            (if (wasBase64) " from Base64 subscription data" else " from plain-text subscription data") +
            "; ignored $rejected unsupported entries. No network request or connection was made."
    )

    private fun failure(message: String) = SubscriptionDecodeResult(
        emptyList(), false, 0, message
    )
}
