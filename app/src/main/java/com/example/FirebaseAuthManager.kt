package com.example

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.fragment.app.FragmentActivity
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AuthAccountState(
    val configured: Boolean,
    val signedIn: Boolean,
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val provider: String = "",
    val boundToLocalData: Boolean = false
) {
    fun displayLabel(): String = when {
        name.isNotBlank() && email.isNotBlank() -> "$name ($email)"
        email.isNotBlank() -> email
        phone.isNotBlank() -> phone
        name.isNotBlank() -> name
        else -> ""
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("configured", configured)
        put("signedIn", signedIn)
        put("uid", uid)
        put("name", name)
        put("email", email)
        put("phone", phone)
        put("provider", provider)
        put("boundToLocalData", boundToLocalData)
    }
}

data class BilingualMessage(val en: String, val bn: String) {
    fun pick(lang: String): String = if (lang == "en") en else bn
}

sealed class PhoneStartResult {
    data class CodeSent(val verificationId: String) : PhoneStartResult()
    data class AutoVerified(val state: AuthAccountState, val firstBinding: Boolean) : PhoneStartResult()
    data class Error(val message: BilingualMessage) : PhoneStartResult()
}

sealed class AuthResult {
    data class Success(val state: AuthAccountState, val firstBinding: Boolean) : AuthResult()
    data class Canceled(val message: BilingualMessage) : AuthResult()
    data class Error(val message: BilingualMessage) : AuthResult()
}

class FirebaseAuthManager(
    private val context: Context,
    private val prefs: AuthPreferences
) {
    private val credentialManager by lazy { CredentialManager.create(context) }

    val isConfigured: Boolean
    private var auth: FirebaseAuth? = null

    private var storedVerificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null

    init {
        isConfigured = tryInitFirebase()
    }

    private fun getStringResourceByName(name: String): String? {
        val id = context.resources.getIdentifier(name, "string", context.packageName)
        if (id == 0) return null
        return try {
            context.getString(id).takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }
    }

    private fun tryInitFirebase(): Boolean {
        val appId = getStringResourceByName("google_app_id")
        val apiKey = getStringResourceByName("google_api_key")
        if (appId.isNullOrBlank() || apiKey.isNullOrBlank()) {
            return false
        }
        return try {
            val app = if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context)
            } else {
                FirebaseApp.getInstance()
            }
            if (app == null) {
                false
            } else {
                auth = FirebaseAuth.getInstance(app)
                true
            }
        } catch (e: Exception) {
            auth = null
            false
        }
    }

    fun hasGoogleClientId(): Boolean = !getStringResourceByName("default_web_client_id").isNullOrBlank()

    fun getAccountState(): AuthAccountState {
        if (!isConfigured) {
            return AuthAccountState(configured = false, signedIn = false)
        }
        val user = auth?.currentUser ?: return AuthAccountState(configured = true, signedIn = false)
        return buildStateFromUser(user)
    }

    private fun buildStateFromUser(user: FirebaseUser): AuthAccountState {
        val provider = when {
            user.providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID } -> "google"
            user.providerData.any { it.providerId == PhoneAuthProvider.PROVIDER_ID } -> "phone"
            user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID } -> "email"
            !user.email.isNullOrBlank() -> "email"
            !user.phoneNumber.isNullOrBlank() -> "phone"
            else -> ""
        }
        val bound = !prefs.boundAccountUid.isNullOrBlank() && prefs.boundAccountUid == user.uid
        return AuthAccountState(
            configured = true,
            signedIn = true,
            uid = user.uid,
            name = user.displayName.orEmpty(),
            email = user.email.orEmpty(),
            phone = user.phoneNumber.orEmpty(),
            provider = provider,
            boundToLocalData = bound
        )
    }

    private fun finalizeSignIn(user: FirebaseUser): Pair<AuthAccountState, Boolean> {
        val state = buildStateFromUser(user)
        val label = state.displayLabel().ifBlank { user.uid }
        val firstBinding = prefs.attachLocalDataIfFirstLogin(user.uid, label, state.provider)
        return state.copy(boundToLocalData = prefs.boundAccountUid == user.uid) to firstBinding
    }

    private suspend fun saveFirestoreProfileBestEffort(user: FirebaseUser, fullName: String) {
        try {
            val db = FirebaseFirestore.getInstance()
            val data = hashMapOf(
                "uid" to user.uid,
                "fullName" to fullName.ifBlank { user.displayName.orEmpty() },
                "email" to user.email.orEmpty(),
                "updatedAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(user.uid).set(data, SetOptions.merge()).await()
        } catch (_: Exception) {
            // Firestore may not be enabled yet; never block login/sign-up.
        }
    }

    private fun isValidEmail(email: String): Boolean {
        return android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()
    }

    suspend fun createAccountWithEmail(
        fullName: String,
        email: String,
        password: String,
        confirmPassword: String
    ): AuthResult {
        val firebaseAuth = auth ?: return AuthResult.Error(
            BilingualMessage(
                "Firebase is not configured yet. Add app/google-services.json and rebuild.",
                "Firebase এখনো সেটআপ করা হয়নি। app/google-services.json যোগ করে আবার বিল্ড করুন।"
            )
        )
        val name = fullName.trim()
        val mail = email.trim()
        if (name.length < 2) {
            return AuthResult.Error(
                BilingualMessage("Please enter your full name.", "আপনার পুরো নাম লিখুন।")
            )
        }
        if (!isValidEmail(mail)) {
            return AuthResult.Error(
                BilingualMessage("Please enter a valid email address.", "সঠিক ইমেইল ঠিকানা লিখুন।")
            )
        }
        if (password.length < 6) {
            return AuthResult.Error(
                BilingualMessage(
                    "Password must be at least 6 characters.",
                    "পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।"
                )
            )
        }
        if (password != confirmPassword) {
            return AuthResult.Error(
                BilingualMessage("Passwords do not match.", "পাসওয়ার্ড দুটি মেলেনি।")
            )
        }

        return try {
            val result = firebaseAuth.createUserWithEmailAndPassword(mail, password).await()
            val user = result.user ?: return AuthResult.Error(
                BilingualMessage(
                    "Account created, but user profile could not be loaded.",
                    "অ্যাকাউন্ট তৈরি হয়েছে, কিন্তু তথ্য লোড করা যায়নি।"
                )
            )
            try {
                val updates = UserProfileChangeRequest.Builder()
                    .setDisplayName(name)
                    .build()
                user.updateProfile(updates).await()
            } catch (_: Exception) {
                // Non-fatal
            }
            saveFirestoreProfileBestEffort(user, name)
            val (state, firstBinding) = finalizeSignIn(user)
            AuthResult.Success(state.copy(name = state.name.ifBlank { name }), firstBinding)
        } catch (e: Exception) {
            AuthResult.Error(mapFirebaseException(e))
        }
    }

    suspend fun signInWithEmail(email: String, password: String): AuthResult {
        val firebaseAuth = auth ?: return AuthResult.Error(
            BilingualMessage(
                "Firebase is not configured yet. Add app/google-services.json and rebuild.",
                "Firebase এখনো সেটআপ করা হয়নি। app/google-services.json যোগ করে আবার বিল্ড করুন।"
            )
        )
        val mail = email.trim()
        if (!isValidEmail(mail)) {
            return AuthResult.Error(
                BilingualMessage("Please enter a valid email address.", "সঠিক ইমেইল ঠিকানা লিখুন।")
            )
        }
        if (password.isEmpty()) {
            return AuthResult.Error(
                BilingualMessage("Please enter your password.", "আপনার পাসওয়ার্ড লিখুন।")
            )
        }
        return try {
            val result = firebaseAuth.signInWithEmailAndPassword(mail, password).await()
            val user = result.user ?: return AuthResult.Error(
                BilingualMessage(
                    "Sign-in completed without a user profile. Please try again.",
                    "সাইন-ইন সম্পন্ন হলেও ব্যবহারকারীর তথ্য পাওয়া যায়নি। আবার চেষ্টা করুন।"
                )
            )
            val (state, firstBinding) = finalizeSignIn(user)
            AuthResult.Success(state, firstBinding)
        } catch (e: Exception) {
            AuthResult.Error(mapFirebaseException(e))
        }
    }

    suspend fun sendPasswordReset(email: String): AuthResult {
        val firebaseAuth = auth ?: return AuthResult.Error(
            BilingualMessage(
                "Firebase is not configured yet.",
                "Firebase এখনো সেটআপ করা হয়নি।"
            )
        )
        val mail = email.trim()
        if (!isValidEmail(mail)) {
            return AuthResult.Error(
                BilingualMessage("Enter your email address first.", "আগে আপনার ইমেইল ঠিকানা লিখুন।")
            )
        }
        return try {
            firebaseAuth.sendPasswordResetEmail(mail).await()
            AuthResult.Canceled(
                BilingualMessage(
                    "Password reset email sent to $mail. Check your inbox or spam folder.",
                    "$mail ঠিকানায় পাসওয়ার্ড রিসেট ইমেইল পাঠানো হয়েছে। ইনবক্স বা স্প্যাম ফোল্ডার দেখুন।"
                )
            )
        } catch (e: Exception) {
            AuthResult.Error(mapFirebaseException(e))
        }
    }

    suspend fun signInWithGoogle(activity: FragmentActivity): AuthResult {
        val firebaseAuth = auth ?: return AuthResult.Error(
            BilingualMessage(
                "Firebase is not configured yet. Add app/google-services.json and rebuild.",
                "Firebase এখনো সেটআপ করা হয়নি। app/google-services.json যোগ করে আবার বিল্ড করুন।"
            )
        )

        val serverClientId = getStringResourceByName("default_web_client_id")
            ?: return AuthResult.Error(
                BilingualMessage(
                    "Google Sign-In is missing its Web Client ID. Enable Google in Firebase Console, add your SHA-1/SHA-256, then re-download google-services.json.",
                    "Google সাইন-ইনের Web Client ID পাওয়া যায়নি। Firebase Console-এ Google চালু করুন, SHA-1/SHA-256 যোগ করুন এবং নতুন google-services.json আপলোড করুন।"
                )
            )

        return try {
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(serverClientId)
                .setAutoSelectEnabled(false)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val response = credentialManager.getCredential(
                request = request,
                context = activity
            )

            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential =
                    GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                val authResult = firebaseAuth.signInWithCredential(firebaseCredential).await()
                val user = authResult.user
                    ?: return AuthResult.Error(
                        BilingualMessage(
                            "Google sign-in completed without a user profile. Please try again.",
                            "Google সাইন-ইন সম্পন্ন হলেও ব্যবহারকারীর তথ্য পাওয়া যায়নি। আবার চেষ্টা করুন।"
                        )
                    )
                val (state, firstBinding) = finalizeSignIn(user)
                AuthResult.Success(state, firstBinding)
            } else {
                AuthResult.Error(
                    BilingualMessage(
                        "Unexpected credential type returned by Google.",
                        "Google থেকে অপ্রত্যাশিত ধরনের লগইন তথ্য এসেছে।"
                    )
                )
            }
        } catch (e: GetCredentialCancellationException) {
            AuthResult.Canceled(
                BilingualMessage(
                    "Google sign-in canceled.",
                    "Google সাইন-ইন বাতিল করা হয়েছে।"
                )
            )
        } catch (e: NoCredentialException) {
            AuthResult.Error(
                BilingualMessage(
                    "No Google account is available on this device, or Google Sign-In is not configured with this app's SHA-1 in Firebase.",
                    "এই ফোনে কোনো Google অ্যাকাউন্ট পাওয়া যায়নি, অথবা Firebase-এ এই অ্যাপের SHA-1 যোগ করা হয়নি।"
                )
            )
        } catch (e: GoogleIdTokenParsingException) {
            AuthResult.Error(
                BilingualMessage(
                    "Could not read the Google sign-in token. Please try again.",
                    "Google সাইন-ইন টোকেন পড়া যায়নি। আবার চেষ্টা করুন।"
                )
            )
        } catch (e: GetCredentialException) {
            val detail = e.errorMessage?.toString().orEmpty()
            AuthResult.Error(
                BilingualMessage(
                    "Google sign-in failed${if (detail.isNotBlank()) ": $detail" else ". Check your internet connection and Firebase SHA-1 setup."}",
                    "Google সাইন-ইন ব্যর্থ হয়েছে${if (detail.isNotBlank()) ": $detail" else "। ইন্টারনেট সংযোগ ও Firebase SHA-1 সেটআপ যাচাই করুন।"}"
                )
            )
        } catch (e: Exception) {
            AuthResult.Error(mapFirebaseException(e))
        }
    }

    fun normalizePhoneNumber(rawInput: String): String? {
        val cleaned = rawInput.trim().replace(" ", "").replace("-", "")
        if (cleaned.isEmpty()) return null
        val normalized = when {
            cleaned.startsWith("+") -> cleaned
            cleaned.matches(Regex("^01\\d{9}$")) -> "+88$cleaned"
            cleaned.matches(Regex("^8801\\d{9}$")) -> "+$cleaned"
            else -> return null
        }
        return if (normalized.matches(Regex("^\\+[1-9]\\d{7,14}$"))) normalized else null
    }

    fun startPhoneVerification(
        activity: FragmentActivity,
        rawPhone: String,
        isResend: Boolean,
        onResult: (PhoneStartResult) -> Unit
    ) {
        val firebaseAuth = auth ?: run {
            onResult(
                PhoneStartResult.Error(
                    BilingualMessage(
                        "Firebase is not configured yet. Add app/google-services.json and rebuild.",
                        "Firebase এখনো সেটআপ করা হয়নি। app/google-services.json যোগ করে আবার বিল্ড করুন।"
                    )
                )
            )
            return
        }

        val phoneNumber = normalizePhoneNumber(rawPhone) ?: run {
            onResult(
                PhoneStartResult.Error(
                    BilingualMessage(
                        "Enter a valid phone number with country code (e.g. +8801712345678 or 01712345678).",
                        "সঠিক মোবাইল নম্বর দিন (যেমন +8801712345678 অথবা 01712345678)।"
                    )
                )
            )
            return
        }

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                firebaseAuth.signInWithCredential(credential)
                    .addOnSuccessListener { result ->
                        val user = result.user
                        if (user != null) {
                            val (state, firstBinding) = finalizeSignIn(user)
                            onResult(PhoneStartResult.AutoVerified(state, firstBinding))
                        } else {
                            onResult(
                                PhoneStartResult.Error(
                                    BilingualMessage(
                                        "Phone verification succeeded, but no user was returned.",
                                        "নম্বর যাচাই হয়েছে, কিন্তু ব্যবহারকারীর তথ্য পাওয়া যায়নি।"
                                    )
                                )
                            )
                        }
                    }
                    .addOnFailureListener { e ->
                        onResult(PhoneStartResult.Error(mapFirebaseException(e)))
                    }
            }

            override fun onVerificationFailed(e: FirebaseException) {
                onResult(PhoneStartResult.Error(mapFirebaseException(e)))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                storedVerificationId = verificationId
                resendToken = token
                onResult(PhoneStartResult.CodeSent(verificationId))
            }
        }

        try {
            val optionsBuilder = PhoneAuthOptions.newBuilder(firebaseAuth)
                .setPhoneNumber(phoneNumber)
                .setTimeout(60L, TimeUnit.SECONDS)
                .setActivity(activity)
                .setCallbacks(callbacks)

            if (isResend && resendToken != null) {
                optionsBuilder.setForceResendingToken(resendToken!!)
            }

            PhoneAuthProvider.verifyPhoneNumber(optionsBuilder.build())
        } catch (e: Exception) {
            onResult(PhoneStartResult.Error(mapFirebaseException(e)))
        }
    }

    suspend fun verifyOtpCode(code: String): AuthResult {
        val firebaseAuth = auth ?: return AuthResult.Error(
            BilingualMessage(
                "Firebase is not configured yet.",
                "Firebase এখনো সেটআপ করা হয়নি।"
            )
        )
        val trimmedCode = code.trim()
        if (!trimmedCode.matches(Regex("^\\d{6}$"))) {
            return AuthResult.Error(
                BilingualMessage(
                    "Please enter the 6-digit OTP code.",
                    "অনুগ্রহ করে ৬ ডিজিটের OTP কোড লিখুন।"
                )
            )
        }
        val verificationId = storedVerificationId
            ?: return AuthResult.Error(
                BilingualMessage(
                    "OTP session expired. Please request a new code.",
                    "OTP সেশনের সময় শেষ হয়ে গেছে। নতুন কোড পাঠান।"
                )
            )

        return try {
            val credential = PhoneAuthProvider.getCredential(verificationId, trimmedCode)
            val result = firebaseAuth.signInWithCredential(credential).await()
            val user = result.user
                ?: return AuthResult.Error(
                    BilingualMessage(
                        "Sign-in failed. Please request a new OTP.",
                        "সাইন-ইন ব্যর্থ হয়েছে। নতুন OTP পাঠিয়ে আবার চেষ্টা করুন।"
                    )
                )
            storedVerificationId = null
            resendToken = null
            val (state, firstBinding) = finalizeSignIn(user)
            AuthResult.Success(state, firstBinding)
        } catch (e: Exception) {
            AuthResult.Error(mapFirebaseException(e))
        }
    }

    fun clearPhoneSession() {
        storedVerificationId = null
        resendToken = null
    }

    fun signOut(): AuthAccountState {
        clearPhoneSession()
        if (isConfigured) {
            try {
                auth?.signOut()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return getAccountState()
    }

    private fun mapFirebaseException(e: Exception): BilingualMessage {
        if (e is FirebaseNetworkException) {
            return BilingualMessage(
                "No internet connection. Please check your network and try again.",
                "ইন্টারনেট সংযোগ নেই। নেটওয়ার্ক যাচাই করে আবার চেষ্টা করুন।"
            )
        }
        if (e is FirebaseTooManyRequestsException) {
            return BilingualMessage(
                "Too many SMS or sign-in attempts. Please wait a while before trying again.",
                "অনেকবার চেষ্টা করা হয়েছে। কিছুক্ষণ অপেক্ষা করে আবার চেষ্টা করুন।"
            )
        }
        if (e is FirebaseAuthInvalidCredentialsException) {
            return when (e.errorCode) {
                "ERROR_INVALID_VERIFICATION_CODE" -> BilingualMessage(
                    "Wrong OTP code. Please check the SMS and try again.",
                    "OTP কোডটি সঠিক নয়। SMS দেখে আবার লিখুন।"
                )

                "ERROR_SESSION_EXPIRED" -> BilingualMessage(
                    "OTP code expired. Tap Resend OTP to get a new one.",
                    "OTP কোডের মেয়াদ শেষ হয়ে গেছে। নতুন কোডের জন্য 'আবার পাঠান' ট্যাপ করুন।"
                )

                "ERROR_INVALID_PHONE_NUMBER" -> BilingualMessage(
                    "The phone number format is invalid. Use +8801XXXXXXXXX.",
                    "মোবাইল নম্বরের ফরম্যাট সঠিক নয়। +8801XXXXXXXXX আকারে দিন।"
                )

                else -> BilingualMessage(
                    "Invalid sign-in details. Please check and try again.",
                    "লগইন তথ্য সঠিক নয়। যাচাই করে আবার চেষ্টা করুন।"
                )
            }
        }
        if (e is FirebaseAuthException) {
            return when (e.errorCode) {
                "ERROR_OPERATION_NOT_ALLOWED" -> BilingualMessage(
                    "This sign-in method is not enabled in Firebase Console yet.",
                    "এই সাইন-ইন পদ্ধতি Firebase Console-এ এখনো চালু করা হয়নি।"
                )

                "ERROR_BILLING_NOT_ENABLED" -> BilingualMessage(
                    "Live SMS OTP requires Firebase Blaze billing plan. Use a test phone number in Firebase Console for free testing, or sign in with Google.",
                    "রিয়েল SMS OTP-এর জন্য Firebase Blaze বিলিং প্ল্যান প্রয়োজন। ফ্রিতে টেস্ট করতে Firebase Console-এ টেস্ট নম্বর যোগ করুন অথবা Google দিয়ে সাইন-ইন করুন।"
                )

                "ERROR_QUOTA_EXCEEDED" -> BilingualMessage(
                    "SMS quota exceeded for today. Please try again later or sign in with Google.",
                    "আজকের SMS কোটা শেষ হয়ে গেছে। পরে চেষ্টা করুন অথবা Google দিয়ে সাইন-ইন করুন।"
                )

                "ERROR_MISSING_CLIENT_IDENTIFIER",
                "ERROR_INVALID_APP_CREDENTIAL",
                "ERROR_APP_NOT_AUTHORIZED" -> BilingualMessage(
                    "App verification failed. Check that SHA-1 and SHA-256 from GitHub Actions are added in Firebase Console.",
                    "অ্যাপ যাচাই ব্যর্থ হয়েছে। GitHub Actions-এর SHA-1 ও SHA-256 Firebase Console-এ যোগ করা আছে কি না দেখুন।"
                )

                "ERROR_NETWORK_REQUEST_FAILED" -> BilingualMessage(
                    "Network error. Please check your internet connection.",
                    "নেটওয়ার্ক সমস্যা। ইন্টারনেট সংযোগ যাচাই করুন।"
                )

                "ERROR_USER_DISABLED" -> BilingualMessage(
                    "This account has been disabled.",
                    "এই অ্যাকাউন্টটি নিষ্ক্রিয় করা হয়েছে।"
                )

                "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" -> BilingualMessage(
                    "An account already exists with this email using a different sign-in method.",
                    "এই ইমেইল দিয়ে আগে থেকেই অন্য একটি পদ্ধতিতে অ্যাকাউন্ট খোলা আছে।"
                )

                "ERROR_EMAIL_ALREADY_IN_USE" -> BilingualMessage(
                    "An account already exists with this email address. Please sign in instead.",
                    "এই ইমেইল দিয়ে আগেই একটি অ্যাকাউন্ট খোলা আছে। অনুগ্রহ করে লগইন করুন।"
                )

                "ERROR_WEAK_PASSWORD" -> BilingualMessage(
                    "Password is too weak. Use at least 6 characters.",
                    "পাসওয়ার্ডটি খুবই দুর্বল। কমপক্ষে ৬ অক্ষরের পাসওয়ার্ড দিন।"
                )

                "ERROR_WRONG_PASSWORD",
                "ERROR_INVALID_CREDENTIAL" -> BilingualMessage(
                    "Incorrect email or password. Please check and try again.",
                    "ইমেইল বা পাসওয়ার্ড সঠিক নয়। যাচাই করে আবার চেষ্টা করুন।"
                )

                "ERROR_USER_NOT_FOUND" -> BilingualMessage(
                    "No account found with this email. Tap Create Account to register.",
                    "এই ইমেইল দিয়ে কোনো অ্যাকাউন্ট পাওয়া যায়নি। নতুন অ্যাকাউন্ট তৈরি করুন।"
                )

                "ERROR_INVALID_EMAIL" -> BilingualMessage(
                    "Please enter a valid email address.",
                    "সঠিক ইমেইল ঠিকানা লিখুন।"
                )

                else -> {
                    val msg = e.localizedMessage?.take(140).orEmpty()
                    BilingualMessage(
                        "Sign-in error (${e.errorCode})${if (msg.isNotBlank()) ": $msg" else ""}",
                        "সাইন-ইন ত্রুটি (${e.errorCode})${if (msg.isNotBlank()) ": $msg" else ""}"
                    )
                }
            }
        }
        val msg = e.localizedMessage?.take(140).orEmpty()
        if (msg.contains("BILLING_NOT_ENABLED", ignoreCase = true)) {
            return BilingualMessage(
                "Live SMS OTP requires Firebase Blaze billing plan. Use a test phone number for free testing, or sign in with Google.",
                "রিয়েল SMS OTP-এর জন্য Firebase Blaze বিলিং প্ল্যান প্রয়োজন। ফ্রিতে টেস্ট করতে টেস্ট নম্বর ব্যবহার করুন অথবা Google দিয়ে সাইন-ইন করুন।"
            )
        }
        return BilingualMessage(
            "Sign-in failed${if (msg.isNotBlank()) ": $msg" else ". Please try again."}",
            "সাইন-ইন ব্যর্থ হয়েছে${if (msg.isNotBlank()) ": $msg" else "। আবার চেষ্টা করুন।"}"
        )
    }
}
