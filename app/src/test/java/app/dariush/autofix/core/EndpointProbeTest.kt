package app.dariush.autofix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class EndpointProbeTest {
    @Test
    fun givesActionableGuidanceForSubscriptionUrl() {
        val result = EndpointProbe.test("https://example.com/subscription")
        assertEquals(0, result.tested)
        assertTrue(result.summary.contains("Import HTTPS subscription"))
    }

    @Test
    fun decodesBase64SubscriptionBeforeTestingEndpoint() {
        val plainProfile = "vless://test-id@127.0.0.1:1"
        val encoded = Base64.getEncoder()
            .encodeToString(plainProfile.toByteArray(Charsets.UTF_8))

        val result = EndpointProbe.test(encoded)
        assertEquals(1, result.total)
        assertEquals(1, result.tested)
        assertTrue(result.summary.contains("Base64"))
    }

    @Test
    fun explainsWhenNoSupportedProfileCanBeTested() {
        val result = EndpointProbe.test("this-is-not-a-profile")
        assertEquals(0, result.tested)
        assertTrue(result.summary.contains("هیچ لینک پروفایل پشتیبانی‌شده‌ای"))
    }
}
