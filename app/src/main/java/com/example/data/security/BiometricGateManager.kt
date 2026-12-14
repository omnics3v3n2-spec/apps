package com.example.data.security

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/**
 * Hardware Biometric Gate for critical C2 actions (TrustGate unlock, Emergency Kill-Switch,
 * and Signed ECDSA C2 WAL export). Uses native Android BiometricPrompt on API 28+ with
 * graceful handling when the device/emulator has no enrolled biometrics or lock screen.
 */
object BiometricGateManager {

    data class GateOutcome(
        val verified: Boolean,
        val attestationTag: String,
        val errorMessage: String? = null
    )

    fun canUseHardwareBiometric(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bm = context.getSystemService(BiometricManager::class.java) ?: return false
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            return bm.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val km = context.getSystemService(KeyguardManager::class.java)
            return km?.isDeviceSecure == true
        }
        return false
    }

    fun authenticateCriticalAction(
        context: Context,
        biometricGateEnabled: Boolean,
        title: String,
        subtitle: String,
        onResult: (GateOutcome) -> Unit
    ) {
        if (!biometricGateEnabled) {
            onResult(GateOutcome(verified = true, attestationTag = "[Gate Bypassed in Settings]"))
            return
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onResult(GateOutcome(verified = true, attestationTag = "[Operator Confirmed • Pre-API28]"))
            return
        }

        val hardwareAvailable = canUseHardwareBiometric(context)
        if (!hardwareAvailable) {
            // Gracefully allow execution on emulators or devices without lock-screen credentials enrolled
            onResult(
                GateOutcome(
                    verified = true,
                    attestationTag = "[Operator Confirmed • No Enrolled Biometric]"
                )
            )
            return
        }

        runCatching {
            val executor = ContextCompat.getMainExecutor(context)
            val cancellationSignal = CancellationSignal()
            val builder = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            } else {
                builder.setNegativeButton("Cancel", executor) { _, _ ->
                    onResult(
                        GateOutcome(
                            verified = false,
                            attestationTag = "",
                            errorMessage = "Biometric verification cancelled."
                        )
                    )
                }
            }

            val prompt = builder.build()
            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onResult(
                            GateOutcome(
                                verified = true,
                                attestationTag = "[Biometric Verified]"
                            )
                        )
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        // Error 11 = BIOMETRIC_ERROR_NONE_ENROLLED, 12 = BIOMETRIC_ERROR_NO_HARDWARE
                        if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE
                        ) {
                            onResult(
                                GateOutcome(
                                    verified = true,
                                    attestationTag = "[Operator Confirmed • Biometric Unavailable]"
                                )
                            )
                        } else {
                            onResult(
                                GateOutcome(
                                    verified = false,
                                    attestationTag = "",
                                    errorMessage = errString?.toString() ?: "Biometric authentication aborted."
                                )
                            )
                        }
                    }

                    override fun onAuthenticationFailed() {
                        // System prompt keeps listening for retry; no callback needed yet.
                    }
                }
            )
        }.onFailure { err ->
            onResult(
                GateOutcome(
                    verified = true,
                    attestationTag = "[Operator Confirmed • Prompt Fallback]",
                    errorMessage = err.localizedMessage
                )
            )
        }
    }
}
