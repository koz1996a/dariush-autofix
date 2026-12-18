package app.dariush.autofix.core

/**
 * Engine boundary. Implementations must never log raw profile data or secrets.
 * The selected engine will be integrated behind this interface.
 */
interface EngineAdapter {
    suspend fun validateProfile(rawProfile: String): ProfileValidation
    suspend fun start(profileId: String): EngineStartResult
    suspend fun stop()
}

data class ProfileValidation(
    val valid: Boolean,
    val supportedProtocol: String? = null,
    val safeMessage: String
)

sealed interface EngineStartResult {
    data object Started : EngineStartResult
    data class Failed(val safeMessage: String) : EngineStartResult
}
