package app.dariush.autofix.core

data class PublicSubscriptionSource(
    val name: String,
    val url: String,
    val note: String
)

/**
 * Public community feeds. These are untrusted profile lists, not VPN providers.
 * All URLs are HTTPS raw-content feeds. Fetched entries must still be validated
 * and tested locally; repository labels do not guarantee current availability.
 */
object PublicSubscriptionSources {
    val all = listOf(
        PublicSubscriptionSource(
            name = "Raydikalx — Top 100 (mixed)",
            url = "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/top100.txt",
            note = "Small mixed-protocol list; upstream reports three proxied-request checks."
        ),
        PublicSubscriptionSource(
            name = "Raydikalx — VLESS",
            url = "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/protocols/vless.txt",
            note = "VLESS-only feed."
        ),
        PublicSubscriptionSource(
            name = "Raydikalx — VMess",
            url = "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/protocols/vmess.txt",
            note = "VMess-only feed; parser recognition is not conversion support."
        ),
        PublicSubscriptionSource(
            name = "Raydikalx — Trojan",
            url = "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/protocols/trojan.txt",
            note = "Trojan-only feed; conversion support is not yet available."
        ),
        PublicSubscriptionSource(
            name = "Raydikalx — Shadowsocks",
            url = "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/protocols/shadowsocks.txt",
            note = "Shadowsocks-only feed; conversion support is not yet available."
        ),
        PublicSubscriptionSource(
            name = "Barry Far — VLESS",
            url = "https://raw.githubusercontent.com/barry-far/V2ray-config/main/Splitted-By-Protocol/vless.txt",
            note = "Community VLESS feed, updated upstream."
        ),
        PublicSubscriptionSource(
            name = "Barry Far — VMess",
            url = "https://raw.githubusercontent.com/barry-far/V2ray-config/main/Splitted-By-Protocol/vmess.txt",
            note = "Community VMess feed, updated upstream."
        ),
        PublicSubscriptionSource(
            name = "ShadowsocksAggregator — filtered list",
            url = "https://raw.githubusercontent.com/mahdibland/ShadowsocksAggregator/master/Eternity.txt",
            note = "Public filtered Shadowsocks list; availability can change."
        )
    )
}
