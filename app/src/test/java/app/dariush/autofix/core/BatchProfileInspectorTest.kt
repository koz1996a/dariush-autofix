package app.dariush.autofix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchProfileInspectorTest {
    @Test
    fun inspectsMultipleEntriesAndIgnoresCommentsAndDuplicates() {
        val batch = """
            # exported profiles
            vless://id-one@example.com:443
            vless://id-one@example.com:443
            trojan://secret@example.org:443
            https://example.net/sub
            invalid-entry
        """.trimIndent()

        val result = BatchProfileInspector.inspect(batch)
        assertEquals(4, result.totalEntries)
        assertEquals(2, result.recognizedProfiles)
        assertEquals(1, result.subscriptionCandidates)
        assertEquals(1, result.rejectedEntries)
        assertTrue(result.safeSummary.contains("No connections were attempted"))
        assertTrue(!result.safeSummary.contains("secret"))
        assertTrue(!result.safeSummary.contains("example.com"))
    }

    @Test
    fun rejectsTooManyEntries() {
        val result = BatchProfileInspector.inspect((1..201).joinToString("\n") { "bad-$it" })
        assertEquals(201, result.totalEntries)
        assertTrue(result.safeSummary.contains("200-entry safety limit"))
    }
}
