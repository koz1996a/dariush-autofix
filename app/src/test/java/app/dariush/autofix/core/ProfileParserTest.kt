package app.dariush.autofix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileParserTest {
    @Test
    fun recognizesVlessUriWithoutExposingCredentials() {
        val result = ProfileParser.inspect("vless://secret-id@example.com:443?security=tls")
        assertTrue(result.recognized)
        assertEquals("vless", result.format)
        assertFalse(result.safeSummary.contains("secret-id"))
        assertFalse(result.safeSummary.contains("example.com"))
    }

    @Test
    fun recognizesValidVmessBase64Json() {
        val json = """{"add":"example.com","port":443,"id":"00000000-0000-0000-0000-000000000001"}"""
        val payload = java.util.Base64.getEncoder().encodeToString(json.toByteArray(Charsets.UTF_8))
        val result = ProfileParser.inspect("vmess://$payload")
        assertTrue(result.recognized)
        assertEquals("vmess", result.format)
        assertFalse(result.safeSummary.contains("example.com"))
    }

    @Test
    fun rejectsMalformedVmessPayload() {
        val result = ProfileParser.inspect("vmess://not-base64")
        assertFalse(result.recognized)
    }

    @Test
    fun recognizesSingBoxJson() {
        val result = ProfileParser.inspect("""{"outbounds":[{"type":"direct","tag":"direct"}]}""")
        assertTrue(result.recognized)
        assertEquals("sing-box JSON", result.format)
    }

    @Test
    fun rejectsMalformedJson() {
        val result = ProfileParser.inspect("""{"outbounds":""")
        assertFalse(result.recognized)
    }

    @Test
    fun doesNotClaimSubscriptionUrlIsImported() {
        val result = ProfileParser.inspect("https://example.com/subscription")
        assertFalse(result.recognized)
        assertEquals("subscription URL", result.format)
    }

    @Test
    fun rejectsUnsupportedScheme() {
        val result = ProfileParser.inspect("unknown://user@example.com:443")
        assertFalse(result.recognized)
    }

    @Test
    fun rejectsOversizedInputBeforeParsing() {
        val result = ProfileParser.inspect("x".repeat(1_048_577))
        assertFalse(result.recognized)
        assertTrue(result.safeSummary.contains("1 MiB"))
    }
}
