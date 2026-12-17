package app.dariush.autofix.core

import android.content.Context
import io.nekohasekai.libbox.Libbox

/**
 * Uses the official sing-box native parser to validate complete JSON configs.
 * URI/subscription parsing remains a separate import step.
 */
object SingBoxConfigValidator {
    data class Result(val valid: Boolean, val safeMessage: String)

    fun validate(context: Context, rawConfig: String): Result {
        val config = rawConfig.trim()
        if (config.isEmpty()) return Result(false, "Paste a sing-box JSON configuration first.")
        if (config.toByteArray(Charsets.UTF_8).size > 1_048_576) {
            return Result(false, "Configuration exceeds the 1 MiB safety limit.")
        }
        if (!config.startsWith("{")) {
            return Result(
                false,
                "This check validates complete sing-box JSON only. Import VLESS/Trojan/SS links or subscription text using the import tools."
            )
        }
        return try {
            LibboxRuntime.initialize(context.applicationContext)
            Libbox.checkConfig(config)
            Result(true, "sing-box v1.14.9 accepted this JSON configuration. No VPN tunnel was started.")
        } catch (_: Exception) {
            Result(false, "sing-box rejected this configuration or could not initialize. Check the JSON and try again.")
        } catch (_: LinkageError) {
            Result(false, "The sing-box native library could not be loaded on this device.")
        }
    }
}
