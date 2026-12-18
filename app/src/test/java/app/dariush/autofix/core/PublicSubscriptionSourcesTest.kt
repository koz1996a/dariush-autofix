package app.dariush.autofix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicSubscriptionSourcesTest {
    @Test
    fun catalogContainsDistinctHttpsFeeds() {
        val sources = PublicSubscriptionSources.all
        assertTrue(sources.size >= 8)
        assertEquals(sources.size, sources.map { it.name }.distinct().size)
        assertEquals(sources.size, sources.map { it.url }.distinct().size)
        sources.forEach { source ->
            assertTrue(source.name.isNotBlank())
            assertTrue(source.url.startsWith("https://raw.githubusercontent.com/"))
            assertTrue(source.note.isNotBlank())
        }
    }
}
