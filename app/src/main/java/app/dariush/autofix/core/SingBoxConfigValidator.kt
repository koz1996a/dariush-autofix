package app.dariush.autofix.core

import android.content.Context
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.SetupOptions

/**
 * Uses the official sing-box native parser to validate complete JSON configs.
 * URI/subscription parsing remains a separate import step.
 */
object SingBoxConfigValidator {
    data class Result(val valid: Boolean, val safeMessage: String)

    @Volatile
    private var initialized = false

    @Synchronized
    private fun initialize(context: Context) {
        if (initialized) return
        val options = SetupOptions().apply {
            basePath = context.filesDir.absolutePath
            workingPath = context.filesDir.absolutePath
            tempPath = context.cacheDir.absolutePath
            fixAndroidStack = true
        }
        Libbox.setup(options)
        initialized = true
    }

    fun validate(context: Context, rawConfig: String): Result {
        val config = rawConfig.trim()
        if (config.isEmpty()) return Result(false, "Paste a sing-box JSON configuration first.")
        if (!config.startsWith("{")) {
            return Result(
                false,
                "This check validates complete sing-box JSON only. Import VLESS/Trojan/SS links or subscription text using the import tools."
            )
        }
        return try {
            initialize(context.applicationContext)
            Libbox.checkConfig(config)
            Result(true, "sing-box v1.14.9 accepted this JSON configuration. No VPN tunnel was started.")
        } catch (_: Exception) {
            Result(false, "sing-box rejected this configuration or could not initialize. Check the JSON and try again.")
        } catch (_: LinkageError) {
            Result(false, "The sing-box native library could not be loaded on this device.")
        }
    }
}
