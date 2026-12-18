package app.dariush.autofix.core

data class PublicSubscriptionSource(
    val name: String,
    val url: String,
    val note: String
)

/**
 * Public community feeds. These are untrusted profile lists, not VPN providers.
 * Only HTTPS raw-content URLs are used; fetched profiles still require local tests.
 */
object PublicSubscriptionSources {
    val all = listOf(
        PublicSubscriptionSource(
            name = "Free-v2ray-Configs — Top 100 (verified)",
            url = "https://raw.githubusercontent.com/0xRadikal/Free-v2ray-Configs/main/top100.txt",
            note = "Top 100 entries reported as passing three proxied-request rounds."
        ),
        PublicSubscriptionSource(
            name = "ShadowsocksAggregator — filtered list",
            url = "https://raw.githubusercontent.com/mahdibland/ShadowsocksAggregator/master/Eternity.txt",
            note = "Public filtered Shadowsocks list; availability can change."
        )
    )
}
