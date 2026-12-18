package app.dariush.autofix.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class ShadowsocksProfileConverterTest {
    @Test fun convertsSIP002UserInfo() {
        val result = ShadowsocksProfileConverter.convert("ss://aes-128-gcm:secret@example.test:8388#test")
        assertTrue(result.safeMessage, result.success)
        val outbound = JSONObject(result.config!!).getJSONArray("outbounds").getJSONObject(0)
        assertEquals("shadowsocks", outbound.getString("type"))
        assertEquals("aes-128-gcm", outbound.getString("method"))
        assertEquals("secret", outbound.getString("password"))
    }
    @Test fun convertsBase64UserInfoEvenWhenItContainsSlashCharacters() {
        val userInfo = Base64.getEncoder().withoutPadding().encodeToString("chacha20-ietf-poly1305:pw".toByteArray())
        val result = ShadowsocksProfileConverter.convert("ss://$userInfo@example.test:8388")
        assertTrue(result.safeMessage, result.success)
        val outbound = JSONObject(result.config!!).getJSONArray("outbounds").getJSONObject(0)
        assertEquals("chacha20-ietf-poly1305", outbound.getString("method"))
        assertEquals("pw", outbound.getString("password"))
    }
    @Test fun convertsLegacyWholePayloadBase64() {
        val payload = Base64.getEncoder().withoutPadding().encodeToString("chacha20-ietf-poly1305:pw@example.test:8388".toByteArray())
        val result = ShadowsocksProfileConverter.convert("ss://$payload")
        assertTrue(result.safeMessage, result.success)
        assertEquals("example.test", JSONObject(result.config!!).getJSONArray("outbounds").getJSONObject(0).getString("server"))
    }
    @Test fun rejectsPluginAndUnsupportedCipher() {
        assertFalse(ShadowsocksProfileConverter.convert("ss://aes-128-gcm:pw@example.test:8388?plugin=obfs-local").success)
        assertFalse(ShadowsocksProfileConverter.convert("ss://unknown:pw@example.test:8388").success)
    }
}
