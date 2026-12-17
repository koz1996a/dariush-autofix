package app.dariush.autofix.diagnostics

enum class CheckStatus { NOT_RUN, PASS, FAIL, INCONCLUSIVE }

data class DiagnosticResult(
    val dns: CheckStatus = CheckStatus.NOT_RUN,
    val tcp: CheckStatus = CheckStatus.NOT_RUN,
    val tls: CheckStatus = CheckStatus.NOT_RUN,
    val tunnel: CheckStatus = CheckStatus.NOT_RUN,
    val https: CheckStatus = CheckStatus.NOT_RUN,
    val youtube: CheckStatus = CheckStatus.NOT_RUN,
    val latencyMs: Long? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null
) {
    /** YouTube is reachable only after an HTTPS probe routed through the VPN succeeds. */
    fun isYoutubeVerifiedThroughTunnel(): Boolean =
        tunnel == CheckStatus.PASS &&
            tls == CheckStatus.PASS &&
            youtube == CheckStatus.PASS
}
