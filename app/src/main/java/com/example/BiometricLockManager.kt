package com.example

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import org.json.JSONObject

data class BiometricStatus(
    val supported: Boolean,
    val code: String,
    val messageEn: String,
    val messageBn: String
) {
    fun message(lang: String): String = if (lang == "en") messageEn else messageBn

    fun toJson(enabled: Boolean): JSONObject = JSONObject().apply {
        put("supported", supported)
        put("enabled", enabled)
        put("status", code)
        put("messageEn", messageEn)
        put("messageBn", messageBn)
    }
}

class BiometricLockManager(private val activity: FragmentActivity) {

    fun checkStatus(): BiometricStatus {
        val biometricManager = BiometricManager.from(activity)
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            val bioResult = biometricManager.canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            if (bioResult == BiometricManager.BIOMETRIC_SUCCESS) {
                BiometricManager.BIOMETRIC_SUCCESS
            } else {
                val keyguard = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                if (keyguard?.isDeviceSecure == true) {
                    BiometricManager.BIOMETRIC_SUCCESS
                } else {
                    bioResult
                }
            }
        }

        return when (result) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus(
                supported = true,
                code = "ok",
                messageEn = "Fingerprint, face, or device screen lock is ready.",
                messageBn = "ফিঙ্গারপ্রিন্ট, ফেস বা ফোনের স্ক্রিন লক প্রস্তুত আছে।"
            )

            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus(
                supported = false,
                code = "no_hardware",
                messageEn = "This device has no biometric sensor or screen lock set up, so app lock is skipped.",
                messageBn = "এই ফোনে বায়োমেট্রিক সেন্সর বা স্ক্রিন লক নেই, তাই অ্যাপ লক বাদ দেওয়া হয়েছে।"
            )

            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricStatus(
                supported = false,
                code = "hw_unavailable",
                messageEn = "Biometric sensor is currently unavailable. App lock is skipped for now.",
                messageBn = "বায়োমেট্রিক সেন্সর এখন ব্যবহার করা যাচ্ছে না। আপাতত অ্যাপ লক বাদ দেওয়া হয়েছে।"
            )

            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus(
                supported = false,
                code = "none_enrolled",
                messageEn = "No fingerprint, face, or device PIN/pattern is set on this phone. Add one in phone Settings to use app lock.",
                messageBn = "এই ফোনে কোনো ফিঙ্গারপ্রিন্ট, ফেস বা পিন/প্যাটার্ন সেট করা নেই। অ্যাপ লক চালু করতে ফোনের Settings থেকে লক যোগ করুন।"
            )

            BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> BiometricStatus(
                supported = false,
                code = "security_update_required",
                messageEn = "A system security update is required before biometrics can be used. App lock is skipped.",
                messageBn = "বায়োমেট্রিক ব্যবহার করতে ফোনের সিকিউরিটি আপডেট প্রয়োজন। অ্যাপ লক বাদ দেওয়া হয়েছে।"
            )

            BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED -> BiometricStatus(
                supported = false,
                code = "unsupported",
                messageEn = "Biometric or screen lock authentication is not supported on this Android version. App lock is skipped.",
                messageBn = "এই Android ভার্সনে বায়োমেট্রিক বা স্ক্রিন লক সাপোর্ট করে না। অ্যাপ লক বাদ দেওয়া হয়েছে।"
            )

            else -> BiometricStatus(
                supported = false,
                code = "unknown",
                messageEn = "App lock could not be enabled because no supported lock method was found.",
                messageBn = "সাপোর্টেড লক পদ্ধতি না থাকায় অ্যাপ লক চালু করা যায়নি।"
            )
        }
    }

    fun authenticate(
        lang: String,
        titleEn: String,
        titleBn: String,
        subtitleEn: String,
        subtitleBn: String,
        onSuccess: () -> Unit,
        onError: (errorCode: Int, messageEn: String, messageBn: String, isCancel: Boolean) -> Unit,
        onFailedAttempt: () -> Unit
    ) {
        val status = checkStatus()
        if (!status.supported) {
            onError(
                BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
                status.messageEn,
                status.messageBn,
                false
            )
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onFailedAttempt()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                val (msgEn, msgBn, isCancel) = mapError(errorCode, errString)
                onError(errorCode, msgEn, msgBn, isCancel)
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(if (lang == "en") titleEn else titleBn)
            .setSubtitle(if (lang == "en") subtitleEn else subtitleBn)
            .setConfirmationRequired(false)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }

        try {
            prompt.authenticate(builder.build())
        } catch (e: Exception) {
            onError(
                BiometricPrompt.ERROR_VENDOR,
                "Could not open the lock prompt: ${e.localizedMessage ?: "unknown error"}",
                "লক স্ক্রিন খোলা যায়নি: ${e.localizedMessage ?: "অজানা ত্রুটি"}",
                false
            )
        }
    }

    private fun mapError(errorCode: Int, errString: CharSequence): Triple<String, String, Boolean> {
        return when (errorCode) {
            BiometricPrompt.ERROR_USER_CANCELED,
            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
            BiometricPrompt.ERROR_CANCELED -> Triple(
                "Unlock canceled. Your data is safe.",
                "আনলক বাতিল করা হয়েছে। আপনার সব তথ্য নিরাপদ আছে।",
                true
            )

            BiometricPrompt.ERROR_LOCKOUT -> Triple(
                "Too many failed attempts. Wait 30 seconds and try again.",
                "অনেকবার ভুল চেষ্টা হয়েছে। ৩০ সেকেন্ড পর আবার চেষ্টা করুন।",
                false
            )

            BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> Triple(
                "Biometrics locked due to too many attempts. Use your phone PIN/pattern or lock and unlock your phone.",
                "অনেকবার ভুল চেষ্টার কারণে বায়োমেট্রিক লক হয়েছে। ফোনের পিন/প্যাটার্ন ব্যবহার করুন অথবা ফোন লক করে আবার খুলুন।",
                false
            )

            BiometricPrompt.ERROR_NO_BIOMETRICS,
            BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL -> Triple(
                "No fingerprint, face, or screen lock is set up on this device.",
                "এই ফোনে কোনো ফিঙ্গারপ্রিন্ট, ফেস বা স্ক্রিন লক সেট করা নেই।",
                false
            )

            BiometricPrompt.ERROR_HW_UNAVAILABLE,
            BiometricPrompt.ERROR_HW_NOT_PRESENT -> Triple(
                "Biometric hardware is unavailable right now.",
                "বায়োমেট্রিক সেন্সর এখন পাওয়া যাচ্ছে না।",
                false
            )

            BiometricPrompt.ERROR_TIMEOUT -> Triple(
                "Authentication timed out. Tap Unlock to try again.",
                "সময় শেষ হয়েছে। আবার চেষ্টা করতে আনলক বাটনে ট্যাপ করুন।",
                false
            )

            else -> {
                val fallback = errString.toString().ifBlank { "Authentication failed" }
                Triple(
                    "$fallback. Your data is safe.",
                    "যাচাই ব্যর্থ হয়েছে ($fallback)। আপনার সব তথ্য নিরাপদ আছে।",
                    false
                )
            }
        }
    }

    companion object {
        const val LOCK_TIMEOUT_MS = 30_000L
    }
}
