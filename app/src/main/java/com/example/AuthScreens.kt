package com.example

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Permanent Brand Theme: Vivid Orange Dark.
 */
data class KharachpatiPalette(
    val bg: Color,
    val card: Color,
    val surface2: Color,
    val border: Color,
    val text: Color,
    val textLight: Color,
    val primary: Color,
    val onPrimary: Color,
    val expense: Color,
    val success: Color,
    val infoBg: Color,
    val errorBg: Color
)

private val VividOrangeDarkPalette = KharachpatiPalette(
    bg = Color(0xFF161616),
    card = Color(0xFF273F4F),
    surface2 = Color(0xFF1E313E),
    border = Color(0xFF355266),
    text = Color(0xFFEFEEEA),
    textLight = Color(0xFFB8B8B3),
    primary = Color(0xFFFE7743),
    onPrimary = Color(0xFF161616),
    expense = Color(0xFFE57373),
    success = Color(0xFF55C98A),
    infoBg = Color(0xFF1E313E),
    errorBg = Color(0xFF3A2024)
)

enum class OverlayMode {
    NONE,
    LOCK,
    LOGIN
}

enum class LoginTab {
    LOGIN,
    SIGNUP,
    PHONE
}

data class AuthUiState(
    val mode: OverlayMode = OverlayMode.NONE,
    val loginTab: LoginTab = LoginTab.LOGIN,
    val lang: String = "bn",
    val isDark: Boolean = true,
    val lockError: String = "",
    val loginBusy: Boolean = false,
    val loginError: String = "",
    val loginInfo: String = "",
    val nameInput: String = "",
    val emailInput: String = "",
    val passwordInput: String = "",
    val confirmPasswordInput: String = "",
    val phoneInput: String = "",
    val otpInput: String = "",
    val otpStep: Boolean = false,
    val hasGoogleClientId: Boolean = false
)

@Composable
fun AuthOverlayRoot(
    state: AuthUiState,
    onToggleLang: () -> Unit,
    onRetryUnlock: () -> Unit,
    onSelectLoginTab: (LoginTab) -> Unit,
    onNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onEmailLogin: () -> Unit,
    onEmailSignUp: () -> Unit,
    onForgotPassword: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onPhoneChange: (String) -> Unit,
    onOtpChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onResendOtp: () -> Unit,
    onVerifyOtp: () -> Unit,
    onBackToPhone: () -> Unit,
    onContinueWithoutAccount: () -> Unit
) {
    val palette = VividOrangeDarkPalette
    when (state.mode) {
        OverlayMode.NONE -> Unit
        OverlayMode.LOCK -> LockOverlayScreen(
            state = state,
            palette = palette,
            onToggleLang = onToggleLang,
            onRetryUnlock = onRetryUnlock
        )

        OverlayMode.LOGIN -> LoginOverlayScreen(
            state = state,
            palette = palette,
            onToggleLang = onToggleLang,
            onSelectLoginTab = onSelectLoginTab,
            onNameChange = onNameChange,
            onEmailChange = onEmailChange,
            onPasswordChange = onPasswordChange,
            onConfirmPasswordChange = onConfirmPasswordChange,
            onEmailLogin = onEmailLogin,
            onEmailSignUp = onEmailSignUp,
            onForgotPassword = onForgotPassword,
            onGoogleSignIn = onGoogleSignIn,
            onPhoneChange = onPhoneChange,
            onOtpChange = onOtpChange,
            onSendOtp = onSendOtp,
            onResendOtp = onResendOtp,
            onVerifyOtp = onVerifyOtp,
            onBackToPhone = onBackToPhone,
            onContinueWithoutAccount = onContinueWithoutAccount
        )
    }
}

@Composable
private fun AuthCardShell(
    palette: KharachpatiPalette,
    lang: String,
    onToggleLang: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .safeDrawingPadding()
            .imePadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.card)
                .border(1.dp, palette.border, RoundedCornerShape(20.dp))
                .clickable(onClick = onToggleLang)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (lang == "en") "বাংলা" else "EN",
                color = palette.text,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .verticalScroll(rememberScrollState()),
            shape = RoundedCornerShape(24.dp),
            color = palette.card,
            border = BorderStroke(1.dp, palette.border),
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BrandHeader(palette = palette, lang = lang)
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 14.dp),
                    color = palette.border
                )
                content()
            }
        }
    }
}

@Composable
private fun BrandHeader(palette: KharachpatiPalette, lang: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.primary),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.AccountBalanceWallet,
                contentDescription = null,
                tint = palette.onPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = if (lang == "en") "Kharachpati" else "খরচপাতি",
                color = palette.text,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = if (lang == "en") "Track every taka, effortlessly" else "প্রতিটি টাকার সহজ হিসাব",
                color = palette.textLight,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun LockOverlayScreen(
    state: AuthUiState,
    palette: KharachpatiPalette,
    onToggleLang: () -> Unit,
    onRetryUnlock: () -> Unit
) {
    val isEn = state.lang == "en"
    AuthCardShell(palette = palette, lang = state.lang, onToggleLang = onToggleLang) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(palette.surface2),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = palette.primary,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (isEn) "App Locked" else "অ্যাপ লক করা আছে",
            color = palette.text,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isEn) {
                "Verify with fingerprint, face, or device PIN/pattern to view your records."
            } else {
                "আপনার হিসাব দেখতে ফিঙ্গারপ্রিন্ট, ফেস অথবা ফোনের পিন/প্যাটার্ন দিয়ে আনলক করুন।"
            },
            color = palette.textLight,
            fontSize = 13.5.sp,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp
        )

        if (state.lockError.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.errorBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = state.lockError,
                    color = palette.expense,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onRetryUnlock,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = palette.primary,
                contentColor = palette.onPrimary
            )
        ) {
            Icon(
                imageVector = Icons.Rounded.Fingerprint,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isEn) "Unlock" else "আনলক করুন",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun LoginOverlayScreen(
    state: AuthUiState,
    palette: KharachpatiPalette,
    onToggleLang: () -> Unit,
    onSelectLoginTab: (LoginTab) -> Unit,
    onNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onEmailLogin: () -> Unit,
    onEmailSignUp: () -> Unit,
    onForgotPassword: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onPhoneChange: (String) -> Unit,
    onOtpChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onResendOtp: () -> Unit,
    onVerifyOtp: () -> Unit,
    onBackToPhone: () -> Unit,
    onContinueWithoutAccount: () -> Unit
) {
    val isEn = state.lang == "en"
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = palette.primary,
        unfocusedBorderColor = palette.border,
        focusedContainerColor = palette.surface2,
        unfocusedContainerColor = palette.surface2,
        focusedTextColor = palette.text,
        unfocusedTextColor = palette.text,
        focusedLabelColor = palette.primary,
        unfocusedLabelColor = palette.textLight,
        cursorColor = palette.primary
    )

    AuthCardShell(palette = palette, lang = state.lang, onToggleLang = onToggleLang) {
        Text(
            text = when (state.loginTab) {
                LoginTab.SIGNUP -> if (isEn) "Create Your Account" else "নতুন অ্যাকাউন্ট তৈরি করুন"
                LoginTab.PHONE -> if (isEn) "Phone Sign-In" else "মোবাইল নম্বর দিয়ে সাইন-ইন"
                LoginTab.LOGIN -> if (isEn) "Sign in to your account" else "আপনার অ্যাকাউন্টে সাইন-ইন করুন"
            },
            color = palette.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isEn) {
                "Your existing local records stay safe on this phone."
            } else {
                "আপনার আগের লোকাল হিসাব এই ফোনেই নিরাপদ থাকবে।"
            },
            color = palette.textLight,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Mode switcher: Login / Create Account / Phone
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.surface2)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                LoginTab.LOGIN to (if (isEn) "Login" else "লগইন"),
                LoginTab.SIGNUP to (if (isEn) "Sign Up" else "সাইন-আপ"),
                LoginTab.PHONE to (if (isEn) "Phone" else "ফোন")
            ).forEach { (tab, label) ->
                val selected = state.loginTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) palette.primary else Color.Transparent)
                        .clickable(enabled = !state.loginBusy) { onSelectLoginTab(tab) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) palette.onPrimary else palette.textLight,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (state.loginTab) {
            LoginTab.LOGIN -> {
                OutlinedTextField(
                    value = state.emailInput,
                    onValueChange = onEmailChange,
                    enabled = !state.loginBusy,
                    singleLine = true,
                    label = { Text(if (isEn) "Email Address" else "ইমেইল ঠিকানা") },
                    placeholder = { Text("name@gmail.com", color = palette.textLight.copy(alpha = 0.6f)) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Email, contentDescription = null, tint = palette.textLight, modifier = Modifier.size(18.dp))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.passwordInput,
                    onValueChange = onPasswordChange,
                    enabled = !state.loginBusy,
                    singleLine = true,
                    label = { Text(if (isEn) "Password" else "পাসওয়ার্ড") },
                    visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.textLight, modifier = Modifier.size(18.dp))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TextButton(onClick = onForgotPassword, enabled = !state.loginBusy) {
                        Text(
                            text = if (isEn) "Forgot Password?" else "পাসওয়ার্ড ভুলে গেছেন?",
                            color = palette.primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Button(
                    onClick = onEmailLogin,
                    enabled = !state.loginBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = palette.onPrimary
                    )
                ) {
                    if (state.loginBusy) {
                        CircularProgressIndicator(color = palette.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Text(if (isEn) "Login" else "লগইন করুন", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            LoginTab.SIGNUP -> {
                OutlinedTextField(
                    value = state.nameInput,
                    onValueChange = onNameChange,
                    enabled = !state.loginBusy,
                    singleLine = true,
                    label = { Text(if (isEn) "Full Name" else "পুরো নাম") },
                    leadingIcon = {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = palette.textLight, modifier = Modifier.size(18.dp))
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.emailInput,
                    onValueChange = onEmailChange,
                    enabled = !state.loginBusy,
                    singleLine = true,
                    label = { Text(if (isEn) "Email Address" else "ইমেইল ঠিকানা") },
                    placeholder = { Text("name@gmail.com", color = palette.textLight.copy(alpha = 0.6f)) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Email, contentDescription = null, tint = palette.textLight, modifier = Modifier.size(18.dp))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.passwordInput,
                    onValueChange = onPasswordChange,
                    enabled = !state.loginBusy,
                    singleLine = true,
                    label = { Text(if (isEn) "Password (min 6 chars)" else "পাসওয়ার্ড (কমপক্ষে ৬ অক্ষর)") },
                    visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.textLight, modifier = Modifier.size(18.dp))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.confirmPasswordInput,
                    onValueChange = onConfirmPasswordChange,
                    enabled = !state.loginBusy,
                    singleLine = true,
                    label = { Text(if (isEn) "Confirm Password" else "পাসওয়ার্ড নিশ্চিত করুন") },
                    visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = palette.textLight, modifier = Modifier.size(18.dp))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onEmailSignUp,
                    enabled = !state.loginBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = palette.onPrimary
                    )
                ) {
                    if (state.loginBusy) {
                        CircularProgressIndicator(color = palette.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Text(if (isEn) "Create Account" else "অ্যাকাউন্ট তৈরি করুন", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            LoginTab.PHONE -> {
                if (!state.otpStep) {
                    OutlinedTextField(
                        value = state.phoneInput,
                        onValueChange = onPhoneChange,
                        enabled = !state.loginBusy,
                        singleLine = true,
                        label = { Text(if (isEn) "Phone Number" else "মোবাইল নম্বর") },
                        placeholder = { Text("+8801712345678", color = palette.textLight.copy(alpha = 0.6f)) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Phone, contentDescription = null, tint = palette.textLight, modifier = Modifier.size(18.dp))
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onSendOtp,
                        enabled = !state.loginBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.onPrimary
                        )
                    ) {
                        if (state.loginBusy) {
                            CircularProgressIndicator(color = palette.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        } else {
                            Text(if (isEn) "Send SMS OTP" else "SMS OTP পাঠান", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = state.otpInput,
                        onValueChange = { value ->
                            if (value.length <= 6 && value.all { it.isDigit() }) onOtpChange(value)
                        },
                        enabled = !state.loginBusy,
                        singleLine = true,
                        label = { Text(if (isEn) "6-digit OTP Code" else "৬ ডিজিটের OTP কোড") },
                        placeholder = { Text("123456", color = palette.textLight.copy(alpha = 0.6f)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onVerifyOtp,
                        enabled = !state.loginBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.onPrimary
                        )
                    ) {
                        if (state.loginBusy) {
                            CircularProgressIndicator(color = palette.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        } else {
                            Text(if (isEn) "Verify & Sign In" else "যাচাই করে সাইন-ইন করুন", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = onBackToPhone, enabled = !state.loginBusy) {
                            Text(if (isEn) "Change number" else "নম্বর পরিবর্তন", color = palette.textLight, fontSize = 12.5.sp)
                        }
                        TextButton(onClick = onResendOtp, enabled = !state.loginBusy) {
                            Text(if (isEn) "Resend OTP" else "আবার পাঠান", color = palette.primary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Google Sign-In Divider + Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HorizontalDivider(modifier = Modifier.weight(1f), color = palette.border)
            Text(
                text = if (isEn) "  OR  " else "  অথবা  ",
                color = palette.textLight,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            HorizontalDivider(modifier = Modifier.weight(1f), color = palette.border)
        }

        OutlinedButton(
            onClick = onGoogleSignIn,
            enabled = !state.loginBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.5.dp, palette.border),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = palette.surface2,
                contentColor = palette.text
            )
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(palette.bg),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "G", color = palette.primary, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = if (isEn) "Continue with Google" else "Google দিয়ে চালিয়ে যান",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }

        if (state.loginInfo.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.infoBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = state.loginInfo,
                    color = palette.success,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (state.loginError.isNotBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.errorBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = state.loginError,
                    color = palette.expense,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        TextButton(onClick = onContinueWithoutAccount, enabled = !state.loginBusy) {
            Text(
                text = if (isEn) "Continue without account for now" else "এখন অ্যাকাউন্ট ছাড়াই চালিয়ে যান",
                color = palette.textLight,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
