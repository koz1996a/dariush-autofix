package app.dariush.autofix.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VlessProfileConverterTest {
    private val validUuid = "65a4c576-23de-4aa6-a2f5-9cc120c81c16"

    @Test
    fun convertsTlsWebSocketProfileIntoFullTunnelConfig() {
        val result = VlessProfileConverter.convert(
            "vless://$validUuid@example.com:443?encryption=none&security=tls&type=ws&host=cdn.example.com&path=%2Fedge&sni=cdn.example.com#test"
        )
        assertTrue(result.safeMessage, result.success)
        val root = JSONObject(result.config!!)
        val outbound = root.getJSONArray("outbounds").getJSONObject(0)
        assertEquals("vless", outbound.getString("type"))
        assertEquals(validUuid, outbound.getString("uuid"))
        assertEquals("cdn.example.com", outbound.getJSONObject("transport").getJSONObject("headers").getString("Host"))
        assertEquals("/edge", outbound.getJSONObject("transport").getString("path"))
        assertTrue(outbound.getJSONObject("tls").getBoolean("enabled"))
        assertEquals("proxy", root.getJSONObject("route").getString("final"))
        assertEquals("tun", root.getJSONArray("inbounds").getJSONObject(0).getString("type"))
    }

    @Test
    fun convertsRealityProfile() {
        val result = VlessProfileConverter.convert(
            "vless://$validUuid@example.com:443?security=reality&type=tcp&pbk=publicKey&sid=1234&sni=example.com&fp=chrome"
        )
        assertTrue(result.safeMessage, result.success)
        val tls = JSONObject(result.config!!).getJSONArray("outbounds").getJSONObject(0).getJSONObject("tls")
        assertTrue(tls.getJSONObject("reality").getBoolean("enabled"))
        assertEquals("publicKey", tls.getJSONObject("reality").getString("public_key"))
    }

    @Test
    fun rejectsUnspecifiedServerAddress() {
        val result = VlessProfileConverter.convert("vless://$validUuid@0.0.0.0:1?security=none&type=ws")
        assertFalse(result.success)
        assertTrue(result.safeMessage.contains("unspecified"))
    }

    @Test
    fun removesClipboardWhitespaceAndLineWrapsBeforeParsing() {
        val wrapped = "vless://$validUuid@example.com:443?security=none&\n type=ws"
        val result = VlessProfileConverter.convert(wrapped)
        assertTrue(result.safeMessage, result.success)
        val outbound = JSONObject(result.config!!).getJSONArray("outbounds").getJSONObject(0)
        assertEquals("example.com", outbound.getString("server"))
        assertEquals("ws", outbound.getJSONObject("transport").getString("type"))
    }

    @Test
    fun selectsFirstVlessFromMultilineSubscriptionWithoutConcatenatingProfiles() {
        val batch = """
            vless://$validUuid@first.example.com:443?security=tls&type=ws&host=cdn.example.com&path=%2Fstream&sni=cdn.example.com&fp=ios
            trojan://password@first.example.com:443?security=tls&type=ws
            vless://$validUuid@second.example.com:443?security=tls&type=ws
        """.trimIndent()
        val result = VlessProfileConverter.convert(batch)
        assertTrue(result.safeMessage, result.success)
        val outbound = JSONObject(result.config!!).getJSONArray("outbounds").getJSONObject(0)
        assertEquals("first.example.com", outbound.getString("server"))
        assertTrue(result.safeMessage.contains("first VLESS profile"))
    }

    @Test
    fun rejectsUnsupportedTransport() {
        val result = VlessProfileConverter.convert("vless://$validUuid@example.com:443?security=none&type=grpc")
        assertFalse(result.success)
    }
}
