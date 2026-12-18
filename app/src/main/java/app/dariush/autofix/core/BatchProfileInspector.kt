package app.dariush.autofix.core

data class BatchInspection(
    val totalEntries: Int,
    val recognizedProfiles: Int,
    val subscriptionCandidates: Int,
    val rejectedEntries: Int,
    val safeSummary: String
)

/**
 * Inspects newline-separated profile links without connecting to any endpoint.
 * Raw entries and credentials are deliberately excluded from the result.
 */
object BatchProfileInspector {
    private const val MAX_BATCH_BYTES = 1_048_576
    private const val MAX_ENTRIES = 200

    fun inspect(raw: String): BatchInspection {
        if (raw.toByteArray(Charsets.UTF_8).size > MAX_BATCH_BYTES) {
            return BatchInspection(0, 0, 0, 0, "Batch exceeds the 1 MiB safety limit.")
        }

        val entries = raw.lineSequence()
            .map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .distinct()
            .toList()

        if (entries.isEmpty()) {
            return BatchInspection(0, 0, 0, 0, "No profile entries found.")
        }
        if (entries.size > MAX_ENTRIES) {
            return BatchInspection(
                entries.size, 0, 0, entries.size,
                "Batch contains more than the 200-entry safety limit. Split it into smaller batches."
            )
        }

        var recognized = 0
        var subscriptions = 0
        var rejected = 0
        entries.forEach { entry ->
            val result = ProfileParser.inspect(entry)
            when {
                result.recognized -> recognized++
                result.format == "subscription URL" -> subscriptions++
                else -> rejected++
            }
        }

        return BatchInspection(
            entries.size, recognized, subscriptions, rejected,
            "Batch inspection complete: $recognized profile links recognized, " +
                "$subscriptions subscription URLs pending secure import, $rejected unsupported or invalid entries. " +
                "No connections were attempted."
        )
    }
}
