package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream

class AndroidFileBridge(
    private val activity: MainActivity,
    private val webView: WebView
) {
    private val chunkBuffer = ByteArrayOutputStream()

    @JavascriptInterface
    fun begin() {
        synchronized(chunkBuffer) {
            chunkBuffer.reset()
        }
    }

    @JavascriptInterface
    fun chunk(base64String: String) {
        try {
            val bytes = Base64.decode(base64String, Base64.DEFAULT)
            synchronized(chunkBuffer) {
                chunkBuffer.write(bytes)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @JavascriptInterface
    fun finish(fileName: String, mimeType: String, mode: String) {
        val bytes = synchronized(chunkBuffer) {
            chunkBuffer.toByteArray()
        }
        activity.runOnUiThread {
            activity.saveFileWithDocumentTree(fileName, mimeType, mode, bytes)
        }
    }
}

class AndroidAuthBridge(
    private val activity: MainActivity
) {
    @JavascriptInterface
    fun isBiometricSupported(): Boolean = activity.isBiometricSupported()

    @JavascriptInterface
    fun getBiometricStatus(): String = activity.getBiometricStatusJson()

    @JavascriptInterface
    fun setBiometricEnabled(enabled: Boolean) {
        activity.runOnUiThread {
            activity.requestSetBiometricEnabled(enabled)
        }
    }

    @JavascriptInterface
    fun isFirebaseConfigured(): Boolean = activity.isFirebaseConfigured()

    @JavascriptInterface
    fun getAccountState(): String = activity.getAccountStateJson()

    @JavascriptInterface
    fun openSignIn() {
        activity.runOnUiThread {
            activity.showLoginScreen()
        }
    }

    @JavascriptInterface
    fun signOut() {
        activity.runOnUiThread {
            activity.performSignOut()
        }
    }

    @JavascriptInterface
    fun setLanguage(lang: String) {
        activity.runOnUiThread {
            activity.syncLanguage(lang)
        }
    }

    @JavascriptInterface
    fun setDarkTheme(isDark: Boolean) {
        activity.runOnUiThread {
            activity.syncDarkTheme(isDark)
        }
    }
}

class MainActivity : FragmentActivity() {
    private lateinit var webView: WebView
    private lateinit var webViewContainer: FrameLayout
    private lateinit var rootContainer: FrameLayout
    private lateinit var overlayComposeView: ComposeView
    private lateinit var authPrefs: AuthPreferences
    private lateinit var biometricLockManager: BiometricLockManager
    private lateinit var firebaseAuthManager: FirebaseAuthManager

    private val authUiState = mutableStateOf(AuthUiState())

    private var isAppUnlocked: Boolean = true
    private var lastBackgroundedAtMs: Long = 0L
    private var promptInFlight: Boolean = false
    private var pendingBiometricSkipNotice: BilingualMessage? = null

    private var pendingFileBytes: ByteArray? = null
    private var pendingFileName: String = ""
    private var pendingMimeType: String = ""
    private var pendingMode: String = "download"

    private var fileUploadCallback: ValueCallback<Array<Uri>>? = null

    private val createDocumentLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        if (uri != null && pendingFileBytes != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                var success = false
                var error = false
                try {
                    contentResolver.openOutputStream(uri)?.use { outputStream ->
                        outputStream.write(pendingFileBytes!!)
                        outputStream.flush()
                    }
                    success = true
                } catch (e: Exception) {
                    e.printStackTrace()
                    error = true
                }

                withContext(Dispatchers.Main) {
                    if (success) {
                        when (pendingMode) {
                            "share" -> shareSavedFile(uri, pendingMimeType)
                            "open" -> openSavedFile(uri, pendingMimeType)
                        }
                        webView.evaluateJavascript("if(window.onNativeSave) window.onNativeSave(true, false);", null)
                    } else {
                        webView.evaluateJavascript("if(window.onNativeSave) window.onNativeSave(false, true);", null)
                    }
                    pendingFileBytes = null
                }
            }
        } else {
            webView.evaluateJavascript("if(window.onNativeSave) window.onNativeSave(false, false);", null)
            pendingFileBytes = null
        }
    }

    private val filePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                fileUploadCallback?.onReceiveValue(arrayOf(uri))
            } else {
                fileUploadCallback?.onReceiveValue(null)
            }
        } else {
            fileUploadCallback?.onReceiveValue(null)
        }
        fileUploadCallback = null
    }

    fun saveFileWithDocumentTree(fileName: String, mimeType: String, mode: String, bytes: ByteArray) {
        pendingFileBytes = bytes
        pendingFileName = fileName
        pendingMimeType = mimeType
        pendingMode = mode
        try {
            createDocumentLauncher.launch(fileName)
        } catch (e: Exception) {
            e.printStackTrace()
            webView.evaluateJavascript("if(window.onNativeSave) window.onNativeSave(false, true);", null)
            pendingFileBytes = null
        }
    }

    private fun shareSavedFile(uri: Uri, mimeType: String) {
        try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share File"))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun openSavedFile(uri: Uri, mimeType: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // ==================== AndroidAuth Bridge Helpers ====================

    fun isBiometricSupported(): Boolean = biometricLockManager.checkStatus().supported

    fun getBiometricStatusJson(): String {
        val status = biometricLockManager.checkStatus()
        return status.toJson(authPrefs.biometricEnabled).toString()
    }

    fun isFirebaseConfigured(): Boolean = firebaseAuthManager.isConfigured

    fun getAccountStateJson(): String = firebaseAuthManager.getAccountState().toJson().toString()

    fun syncLanguage(lang: String) {
        val normalized = if (lang == "en") "en" else "bn"
        authPrefs.language = normalized
        authUiState.value = authUiState.value.copy(lang = normalized)
    }

    fun syncDarkTheme(isDark: Boolean) {
        authPrefs.isDarkTheme = isDark
        authUiState.value = authUiState.value.copy(isDark = isDark)
        applySystemBarAppearance(isDark)
    }

    private fun applySystemBarAppearance(isDark: Boolean) {
        val bgColor = 0xFF161616.toInt()
        if (::rootContainer.isInitialized) {
            rootContainer.setBackgroundColor(bgColor)
        }
        window.decorView.setBackgroundColor(bgColor)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }

    fun requestSetBiometricEnabled(enabled: Boolean) {
        val lang = authPrefs.language
        val status = biometricLockManager.checkStatus()
        if (enabled) {
            if (!status.supported) {
                authPrefs.biometricEnabled = false
                notifyBiometricChanged(status.message(lang), isError = true)
                return
            }
            if (promptInFlight) return
            promptInFlight = true
            biometricLockManager.authenticate(
                lang = lang,
                titleEn = "Enable App Lock",
                titleBn = "অ্যাপ লক চালু করুন",
                subtitleEn = "Verify to turn on biometric & screen lock",
                subtitleBn = "অ্যাপ লক চালু করতে যাচাই করুন",
                onSuccess = {
                    promptInFlight = false
                    authPrefs.biometricEnabled = true
                    isAppUnlocked = true
                    updateOverlayAndSecurity()
                    notifyBiometricChanged(
                        if (lang == "en") "App lock enabled." else "অ্যাপ লক চালু হয়েছে।",
                        isError = false
                    )
                },
                onError = { _, msgEn, msgBn, isCancel ->
                    promptInFlight = false
                    authPrefs.biometricEnabled = false
                    updateOverlayAndSecurity()
                    notifyBiometricChanged(
                        if (lang == "en") msgEn else msgBn,
                        isError = !isCancel
                    )
                },
                onFailedAttempt = {
                    // Prompt stays open for retry; never crash or wipe data
                }
            )
        } else {
            if (!status.supported) {
                authPrefs.biometricEnabled = false
                isAppUnlocked = true
                updateOverlayAndSecurity()
                notifyBiometricChanged(
                    if (lang == "en") "App lock turned off." else "অ্যাপ লক বন্ধ করা হয়েছে।",
                    isError = false
                )
                return
            }
            if (promptInFlight) return
            promptInFlight = true
            biometricLockManager.authenticate(
                lang = lang,
                titleEn = "Turn Off App Lock",
                titleBn = "অ্যাপ লক বন্ধ করুন",
                subtitleEn = "Verify to disable app lock",
                subtitleBn = "অ্যাপ লক বন্ধ করতে যাচাই করুন",
                onSuccess = {
                    promptInFlight = false
                    authPrefs.biometricEnabled = false
                    isAppUnlocked = true
                    updateOverlayAndSecurity()
                    notifyBiometricChanged(
                        if (lang == "en") "App lock turned off." else "অ্যাপ লক বন্ধ করা হয়েছে।",
                        isError = false
                    )
                },
                onError = { _, msgEn, msgBn, isCancel ->
                    promptInFlight = false
                    updateOverlayAndSecurity()
                    notifyBiometricChanged(
                        if (lang == "en") msgEn else msgBn,
                        isError = !isCancel
                    )
                },
                onFailedAttempt = {
                    // Prompt stays open for retry
                }
            )
        }
    }

    fun showLoginScreen() {
        if (!firebaseAuthManager.isConfigured) {
            val lang = authPrefs.language
            val msg = if (lang == "en") {
                "Firebase is not configured yet (app/google-services.json is missing)."
            } else {
                "Firebase এখনো সেটআপ করা হয়নি (app/google-services.json অনুপস্থিত)।"
            }
            notifyAccountChanged(msg, isError = true)
            return
        }
        authUiState.value = authUiState.value.copy(
            mode = OverlayMode.LOGIN,
            lang = authPrefs.language,
            isDark = authPrefs.isDarkTheme,
            loginBusy = false,
            loginError = "",
            loginInfo = "",
            otpStep = false,
            otpInput = "",
            hasGoogleClientId = firebaseAuthManager.hasGoogleClientId()
        )
        updateOverlayAndSecurity()
    }

    fun performSignOut() {
        val lang = authPrefs.language
        firebaseAuthManager.signOut()
        // Never clear local WebView data or bound account owner record
        val msg = if (lang == "en") {
            "Signed out. Your local data is still safe on this phone."
        } else {
            "সাইন-আউট হয়েছে। আপনার সব হিসাব এই ফোনেই নিরাপদ আছে।"
        }
        notifyAccountChanged(msg, isError = false)
    }

    private fun startBiometricUnlockPrompt() {
        if (isFinishing || isDestroyed || promptInFlight) return
        val status = biometricLockManager.checkStatus()
        if (!status.supported) {
            // Device no longer has biometrics/PIN — skip lock safely and tell the user why
            isAppUnlocked = true
            authUiState.value = authUiState.value.copy(mode = OverlayMode.NONE, lockError = "")
            updateOverlayAndSecurity()
            notifyBiometricChanged(status.message(authPrefs.language), isError = true)
            return
        }

        val lang = authPrefs.language
        promptInFlight = true
        authUiState.value = authUiState.value.copy(lockError = "")
        biometricLockManager.authenticate(
            lang = lang,
            titleEn = "Unlock Kharachpati",
            titleBn = "খরচপাতি আনলক করুন",
            subtitleEn = "Use fingerprint, face, or device screen lock",
            subtitleBn = "ফিঙ্গারপ্রিন্ট, ফেস বা ফোনের স্ক্রিন লক ব্যবহার করুন",
            onSuccess = {
                promptInFlight = false
                isAppUnlocked = true
                lastBackgroundedAtMs = 0L
                authUiState.value = authUiState.value.copy(mode = OverlayMode.NONE, lockError = "")
                updateOverlayAndSecurity()
                flushPendingBiometricNotice()
            },
            onError = { _, msgEn, msgBn, _ ->
                promptInFlight = false
                isAppUnlocked = false
                authUiState.value = authUiState.value.copy(
                    mode = OverlayMode.LOCK,
                    lockError = if (lang == "en") msgEn else msgBn
                )
                updateOverlayAndSecurity()
            },
            onFailedAttempt = {
                val failMsg = if (lang == "en") {
                    "Not recognized. Please try again."
                } else {
                    "মেলেনি। আবার চেষ্টা করুন।"
                }
                authUiState.value = authUiState.value.copy(lockError = failMsg)
            }
        )
    }

    private fun handleEmailLogin() {
        if (authUiState.value.loginBusy) return
        val lang = authUiState.value.lang
        val email = authUiState.value.emailInput
        val password = authUiState.value.passwordInput
        authUiState.value = authUiState.value.copy(loginBusy = true, loginError = "", loginInfo = "")
        lifecycleScope.launch {
            when (val result = firebaseAuthManager.signInWithEmail(email, password)) {
                is AuthResult.Success -> {
                    val msg = if (result.firstBinding) {
                        if (lang == "en") {
                            "Signed in! Your existing local data is now linked to this account."
                        } else {
                            "সাইন-ইন সম্পন্ন! আপনার আগের লোকাল হিসাব এই অ্যাকাউন্টের সাথে যুক্ত হয়েছে।"
                        }
                    } else {
                        if (lang == "en") "Signed in with email." else "ইমেইল দিয়ে সাইন-ইন সম্পন্ন হয়েছে।"
                    }
                    onLoginFinished(msg)
                }

                is AuthResult.Canceled -> {
                    authUiState.value = authUiState.value.copy(
                        loginBusy = false,
                        loginInfo = result.message.pick(lang),
                        loginError = ""
                    )
                }

                is AuthResult.Error -> {
                    authUiState.value = authUiState.value.copy(
                        loginBusy = false,
                        loginError = result.message.pick(lang),
                        loginInfo = ""
                    )
                }
            }
        }
    }

    private fun handleEmailSignUp() {
        if (authUiState.value.loginBusy) return
        val lang = authUiState.value.lang
        val st = authUiState.value
        authUiState.value = st.copy(loginBusy = true, loginError = "", loginInfo = "")
        lifecycleScope.launch {
            when (val result = firebaseAuthManager.createAccountWithEmail(
                fullName = st.nameInput,
                email = st.emailInput,
                password = st.passwordInput,
                confirmPassword = st.confirmPasswordInput
            )) {
                is AuthResult.Success -> {
                    val msg = if (lang == "en") {
                        "Account created! Welcome to Kharachpati."
                    } else {
                        "অ্যাকাউন্ট তৈরি হয়েছে! খরচপাতিতে স্বাগতম।"
                    }
                    onLoginFinished(msg)
                }

                is AuthResult.Canceled -> {
                    authUiState.value = authUiState.value.copy(
                        loginBusy = false,
                        loginInfo = result.message.pick(lang),
                        loginError = ""
                    )
                }

                is AuthResult.Error -> {
                    authUiState.value = authUiState.value.copy(
                        loginBusy = false,
                        loginError = result.message.pick(lang),
                        loginInfo = ""
                    )
                }
            }
        }
    }

    private fun handleForgotPassword() {
        if (authUiState.value.loginBusy) return
        val lang = authUiState.value.lang
        val email = authUiState.value.emailInput
        authUiState.value = authUiState.value.copy(loginBusy = true, loginError = "", loginInfo = "")
        lifecycleScope.launch {
            when (val result = firebaseAuthManager.sendPasswordReset(email)) {
                is AuthResult.Success -> {
                    authUiState.value = authUiState.value.copy(
                        loginBusy = false,
                        loginInfo = if (lang == "en") "Password reset email sent." else "পাসওয়ার্ড রিসেট ইমেইল পাঠানো হয়েছে।"
                    )
                }

                is AuthResult.Canceled -> {
                    authUiState.value = authUiState.value.copy(
                        loginBusy = false,
                        loginInfo = result.message.pick(lang),
                        loginError = ""
                    )
                }

                is AuthResult.Error -> {
                    authUiState.value = authUiState.value.copy(
                        loginBusy = false,
                        loginError = result.message.pick(lang),
                        loginInfo = ""
                    )
                }
            }
        }
    }

    private fun handleGoogleSignIn() {
        if (authUiState.value.loginBusy) return
        val lang = authUiState.value.lang
        authUiState.value = authUiState.value.copy(loginBusy = true, loginError = "", loginInfo = "")
        lifecycleScope.launch {
            val result = firebaseAuthManager.signInWithGoogle(this@MainActivity)
            when (result) {
                is AuthResult.Success -> {
                    val msg = if (result.firstBinding) {
                        if (lang == "en") {
                            "Signed in! Your existing local data is now linked to this account."
                        } else {
                            "সাইন-ইন সম্পন্ন! আপনার আগের লোকাল হিসাব এই অ্যাকাউন্টের সাথে যুক্ত হয়েছে।"
                        }
                    } else {
                        if (lang == "en") "Signed in with Google." else "Google দিয়ে সাইন-ইন সম্পন্ন হয়েছে।"
                    }
                    onLoginFinished(msg)
                }

                is AuthResult.Canceled -> {
                    authUiState.value = authUiState.value.copy(
                        loginBusy = false,
                        loginInfo = result.message.pick(lang),
                        loginError = ""
                    )
                }

                is AuthResult.Error -> {
                    authUiState.value = authUiState.value.copy(
                        loginBusy = false,
                        loginError = result.message.pick(lang),
                        loginInfo = ""
                    )
                }
            }
        }
    }

    private fun handleSendOtp(isResend: Boolean) {
        if (authUiState.value.loginBusy) return
        val lang = authUiState.value.lang
        val rawPhone = authUiState.value.phoneInput
        authUiState.value = authUiState.value.copy(loginBusy = true, loginError = "", loginInfo = "")

        firebaseAuthManager.startPhoneVerification(
            activity = this,
            rawPhone = rawPhone,
            isResend = isResend
        ) { result ->
            runOnUiThread {
                when (result) {
                    is PhoneStartResult.CodeSent -> {
                        val normalized = firebaseAuthManager.normalizePhoneNumber(rawPhone) ?: rawPhone
                        val info = if (lang == "en") {
                            "OTP sent to $normalized. Enter the 6-digit code."
                        } else {
                            "$normalized নম্বরে OTP পাঠানো হয়েছে। ৬ ডিজিটের কোড লিখুন।"
                        }
                        authUiState.value = authUiState.value.copy(
                            loginBusy = false,
                            otpStep = true,
                            loginInfo = info,
                            loginError = ""
                        )
                    }

                    is PhoneStartResult.AutoVerified -> {
                        val msg = if (result.firstBinding) {
                            if (lang == "en") {
                                "Phone verified! Your existing local data is now linked to this account."
                            } else {
                                "নম্বর যাচাই সম্পন্ন! আপনার আগের লোকাল হিসাব এই অ্যাকাউন্টের সাথে যুক্ত হয়েছে।"
                            }
                        } else {
                            if (lang == "en") "Signed in with phone number." else "মোবাইল নম্বর দিয়ে সাইন-ইন সম্পন্ন হয়েছে।"
                        }
                        onLoginFinished(msg)
                    }

                    is PhoneStartResult.Error -> {
                        authUiState.value = authUiState.value.copy(
                            loginBusy = false,
                            loginError = result.message.pick(lang),
                            loginInfo = ""
                        )
                    }
                }
            }
        }
    }

    private fun handleVerifyOtp() {
        if (authUiState.value.loginBusy) return
        val lang = authUiState.value.lang
        val code = authUiState.value.otpInput
        authUiState.value = authUiState.value.copy(loginBusy = true, loginError = "", loginInfo = "")
        lifecycleScope.launch {
            when (val result = firebaseAuthManager.verifyOtpCode(code)) {
                is AuthResult.Success -> {
                    val msg = if (result.firstBinding) {
                        if (lang == "en") {
                            "Phone verified! Your existing local data is now linked to this account."
                        } else {
                            "নম্বর যাচাই সম্পন্ন! আপনার আগের লোকাল হিসাব এই অ্যাকাউন্টের সাথে যুক্ত হয়েছে।"
                        }
                    } else {
                        if (lang == "en") "Signed in with phone number." else "মোবাইল নম্বর দিয়ে সাইন-ইন সম্পন্ন হয়েছে।"
                    }
                    onLoginFinished(msg)
                }

                is AuthResult.Canceled -> {
                    authUiState.value = authUiState.value.copy(
                        loginBusy = false,
                        loginInfo = result.message.pick(lang)
                    )
                }

                is AuthResult.Error -> {
                    authUiState.value = authUiState.value.copy(
                        loginBusy = false,
                        loginError = result.message.pick(lang)
                    )
                }
            }
        }
    }

    private fun onLoginFinished(toastMsg: String) {
        authUiState.value = authUiState.value.copy(
            mode = OverlayMode.NONE,
            loginBusy = false,
            loginError = "",
            loginInfo = "",
            otpStep = false,
            otpInput = ""
        )
        checkAndApplyBiometricOnEntry()
        notifyAccountChanged(toastMsg, isError = false)
    }

    private fun checkAndApplyBiometricOnEntry() {
        if (authPrefs.biometricEnabled) {
            val status = biometricLockManager.checkStatus()
            if (status.supported) {
                isAppUnlocked = false
                authUiState.value = authUiState.value.copy(mode = OverlayMode.LOCK, lockError = "")
                updateOverlayAndSecurity()
                startBiometricUnlockPrompt()
            } else {
                isAppUnlocked = true
                authUiState.value = authUiState.value.copy(mode = OverlayMode.NONE, lockError = "")
                pendingBiometricSkipNotice = BilingualMessage(status.messageEn, status.messageBn)
                updateOverlayAndSecurity()
                flushPendingBiometricNotice()
            }
        } else {
            isAppUnlocked = true
            authUiState.value = authUiState.value.copy(mode = OverlayMode.NONE, lockError = "")
            updateOverlayAndSecurity()
        }
    }

    private fun updateOverlayAndSecurity() {
        val mode = authUiState.value.mode
        val hideWebView = mode != OverlayMode.NONE
        if (::webView.isInitialized) {
            webView.visibility = if (hideWebView) View.INVISIBLE else View.VISIBLE
        }
        if (::overlayComposeView.isInitialized) {
            overlayComposeView.visibility = if (hideWebView) View.VISIBLE else View.GONE
        }
        if (hideWebView) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun flushPendingBiometricNotice() {
        val notice = pendingBiometricSkipNotice ?: return
        pendingBiometricSkipNotice = null
        notifyBiometricChanged(notice.pick(authPrefs.language), isError = true)
    }

    private fun notifyBiometricChanged(message: String, isError: Boolean) {
        if (!::webView.isInitialized) return
        val statusJson = getBiometricStatusJson()
        val msgJson = JSONObject.quote(message)
        val js = "if(window.onAndroidBiometricChanged) window.onAndroidBiometricChanged($statusJson, $msgJson, $isError);"
        webView.post { webView.evaluateJavascript(js, null) }
    }

    private fun notifyAccountChanged(message: String, isError: Boolean) {
        if (!::webView.isInitialized) return
        val accountJson = getAccountStateJson()
        val msgJson = JSONObject.quote(message)
        val js = "if(window.onAndroidAccountChanged) window.onAndroidAccountChanged($accountJson, $msgJson, $isError);"
        webView.post { webView.evaluateJavascript(js, null) }
    }

    // ==================== Lifecycle ====================

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        authPrefs = AuthPreferences(this)
        biometricLockManager = BiometricLockManager(this)
        firebaseAuthManager = FirebaseAuthManager(this, authPrefs)

        authUiState.value = AuthUiState(
            lang = authPrefs.language,
            isDark = authPrefs.isDarkTheme,
            hasGoogleClientId = firebaseAuthManager.hasGoogleClientId()
        )

        webView = WebView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    flushPendingBiometricNotice()
                    view?.evaluateJavascript(
                        "if(window.onAndroidAuthReady) window.onAndroidAuthReady();",
                        null
                    )
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    fileUploadCallback?.onReceiveValue(null)
                    fileUploadCallback = filePathCallback
                    try {
                        val intent = fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                            type = "*/*"
                            addCategory(Intent.CATEGORY_OPENABLE)
                        }
                        filePickerLauncher.launch(intent)
                    } catch (e: Exception) {
                        e.printStackTrace()
                        fileUploadCallback?.onReceiveValue(null)
                        fileUploadCallback = null
                        return false
                    }
                    return true
                }
            }

            addJavascriptInterface(AndroidFileBridge(this@MainActivity, this), "AndroidFile")
            addJavascriptInterface(AndroidAuthBridge(this@MainActivity), "AndroidAuth")
            loadUrl("file:///android_asset/index.html")
        }

        webViewContainer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            addView(webView)
        }
        ViewCompat.setOnApplyWindowInsetsListener(webViewContainer) { view, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom)
            WindowInsetsCompat.CONSUMED
        }

        overlayComposeView = ComposeView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                AuthOverlayRoot(
                    state = authUiState.value,
                    onToggleLang = {
                        val next = if (authUiState.value.lang == "en") "bn" else "en"
                        syncLanguage(next)
                    },
                    onRetryUnlock = { startBiometricUnlockPrompt() },
                    onSelectLoginTab = { tab ->
                        authUiState.value = authUiState.value.copy(
                            loginTab = tab,
                            loginError = "",
                            loginInfo = ""
                        )
                    },
                    onNameChange = { authUiState.value = authUiState.value.copy(nameInput = it) },
                    onEmailChange = { authUiState.value = authUiState.value.copy(emailInput = it) },
                    onPasswordChange = { authUiState.value = authUiState.value.copy(passwordInput = it) },
                    onConfirmPasswordChange = { authUiState.value = authUiState.value.copy(confirmPasswordInput = it) },
                    onEmailLogin = { handleEmailLogin() },
                    onEmailSignUp = { handleEmailSignUp() },
                    onForgotPassword = { handleForgotPassword() },
                    onGoogleSignIn = { handleGoogleSignIn() },
                    onPhoneChange = { authUiState.value = authUiState.value.copy(phoneInput = it) },
                    onOtpChange = { authUiState.value = authUiState.value.copy(otpInput = it) },
                    onSendOtp = { handleSendOtp(isResend = false) },
                    onResendOtp = { handleSendOtp(isResend = true) },
                    onVerifyOtp = { handleVerifyOtp() },
                    onBackToPhone = {
                        firebaseAuthManager.clearPhoneSession()
                        authUiState.value = authUiState.value.copy(
                            otpStep = false,
                            otpInput = "",
                            loginError = "",
                            loginInfo = ""
                        )
                    },
                    onContinueWithoutAccount = {
                        firebaseAuthManager.clearPhoneSession()
                        authUiState.value = authUiState.value.copy(
                            mode = OverlayMode.NONE,
                            loginBusy = false,
                            loginError = "",
                            loginInfo = "",
                            otpStep = false,
                            otpInput = ""
                        )
                        checkAndApplyBiometricOnEntry()
                    }
                )
            }
        }

        rootContainer = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            addView(webViewContainer)
            addView(overlayComposeView)
        }
        setContentView(rootContainer)
        applySystemBarAppearance(authPrefs.isDarkTheme)
        ViewCompat.requestApplyInsets(webViewContainer)

        // Cold-start flow:
        // 1) If Firebase is configured and user is signed out, show login screen first.
        // 2) Otherwise, if biometric lock is enabled (and device supports it), lock before showing WebView.
        val accountState = firebaseAuthManager.getAccountState()
        if (accountState.configured && !accountState.signedIn) {
            isAppUnlocked = false
            authUiState.value = authUiState.value.copy(mode = OverlayMode.LOGIN)
            updateOverlayAndSecurity()
        } else {
            checkAndApplyBiometricOnEntry()
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (authUiState.value.mode) {
                    OverlayMode.LOGIN -> {
                        if (authUiState.value.otpStep) {
                            firebaseAuthManager.clearPhoneSession()
                            authUiState.value = authUiState.value.copy(
                                otpStep = false,
                                otpInput = "",
                                loginError = "",
                                loginInfo = ""
                            )
                        } else {
                            isEnabled = false
                            onBackPressedDispatcher.onBackPressed()
                        }
                    }

                    OverlayMode.LOCK -> {
                        // Do not reveal hidden WebView; let back button exit the app safely
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }

                    OverlayMode.NONE -> {
                        webView.evaluateJavascript("(function(){ return window.modalStack && window.modalStack.length > 0; })()") { result ->
                            if (result == "true") {
                                webView.evaluateJavascript("popModal()", null)
                            } else {
                                if (webView.canGoBack()) {
                                    webView.goBack()
                                } else {
                                    isEnabled = false
                                    onBackPressedDispatcher.onBackPressed()
                                }
                            }
                        }
                    }
                }
            }
        })
    }

    override fun onPause() {
        super.onPause()
        // Hide screenshots in the recents view whenever biometric lock is enabled
        if (authPrefs.biometricEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && isAppUnlocked) {
            lastBackgroundedAtMs = SystemClock.elapsedRealtime()
        }
    }

    override fun onStart() {
        super.onStart()
        if (lastBackgroundedAtMs > 0L) {
            val elapsed = SystemClock.elapsedRealtime() - lastBackgroundedAtMs
            lastBackgroundedAtMs = 0L
            if (elapsed >= BiometricLockManager.LOCK_TIMEOUT_MS &&
                authPrefs.biometricEnabled &&
                authUiState.value.mode != OverlayMode.LOGIN
            ) {
                val status = biometricLockManager.checkStatus()
                if (status.supported) {
                    isAppUnlocked = false
                    authUiState.value = authUiState.value.copy(mode = OverlayMode.LOCK, lockError = "")
                    updateOverlayAndSecurity()
                    startBiometricUnlockPrompt()
                } else {
                    isAppUnlocked = true
                    authUiState.value = authUiState.value.copy(mode = OverlayMode.NONE, lockError = "")
                    updateOverlayAndSecurity()
                    notifyBiometricChanged(status.message(authPrefs.language), isError = true)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (authUiState.value.mode == OverlayMode.NONE && isAppUnlocked) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
