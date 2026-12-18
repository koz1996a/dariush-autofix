package app.dariush.autofix.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class VmessProfileConverterTest {
    private fun link(json: String): String =
        "vmess://" + Base64.getEncoder().withoutPadding().encodeToString(json.toByteArray(Charsets.UTF_8))

    @Test
    fun convertsTlsWebSocketProfileToSingBoxJson() {
        val input = link("""{"add":"edge.example.test","port":443,"id":"00000000-0000-4000-8000-000000000001","aid":"0","scy":"auto","net":"ws","host":"cdn.example.test","path":"/ws","tls":"tls","sni":"edge.example.test","fp":"chrome"}""")
        val result = VmessProfileConverter.convert(input)
        assertTrue(result.safeMessage, result.success)
        val root = JSONObject(result.config!!)
        val outbound = root.getJSONArray("outbounds").getJSONObject(0)
        assertEquals("vmess", outbound.getString("type"))
        assertEquals("edge.example.test", outbound.getString("server"))
        assertEquals("ws", outbound.getJSONObject("transport").getString("type"))
        assertEquals("/ws", outbound.getJSONObject("transport").getString("path"))
        assertEquals("edge.example.test", outbound.getJSONObject("tls").getString("server_name"))
    }

    @Test
    fun rejectsLegacyAlterId() {
        val input = link("""{"add":"edge.example.test","port":443,"id":"00000000-0000-4000-8000-000000000001","aid":"64","net":"tcp"}""")
        val result = VmessProfileConverter.convert(input)
        assertFalse(result.success)
        assertNull(result.config)
    }

    @Test
    fun rejectsMalformedPayload() {
        assertFalse(VmessProfileConverter.convert("vmess://not-base64").success)
    }
}
