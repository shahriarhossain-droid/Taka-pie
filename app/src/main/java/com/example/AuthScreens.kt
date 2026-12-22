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
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Matches Kharachpati's exact Warm Paper & Slate Ink palette from index.html.
 */
data class KharachpatiPalette(
    val bg: Color,
    val card: Color,
    val surface2: Color,
    val border: Color,
    val text: Color,
    val textLight: Color,
    val primary: Color,
    val expense: Color,
    val infoBg: Color,
    val errorBg: Color
)

private val LightPalette = KharachpatiPalette(
    bg = Color(0xFFF6F5F0),
    card = Color(0xFFFFFFFF),
    surface2 = Color(0xFFECEAE2),
    border = Color(0xFFDCD9CE),
    text = Color(0xFF181A1F),
    textLight = Color(0xFF575B66),
    primary = Color(0xFF1E4D3B),
    expense = Color(0xFFB91C1C),
    infoBg = Color(0xFFE7F0EC),
    errorBg = Color(0xFFFAECEC)
)

private val DarkPalette = KharachpatiPalette(
    bg = Color(0xFF16181D),
    card = Color(0xFF1F2228),
    surface2 = Color(0xFF262A31),
    border = Color(0xFF333842),
    text = Color(0xFFF2F1EC),
    textLight = Color(0xFFB7BBC4),
    primary = Color(0xFF2F6B4F),
    expense = Color(0xFFE05252),
    infoBg = Color(0xFF1D2C26),
    errorBg = Color(0xFF2F1F21)
)

enum class OverlayMode {
    NONE,
    LOCK,
    LOGIN
}

data class AuthUiState(
    val mode: OverlayMode = OverlayMode.NONE,
    val lang: String = "bn",
    val isDark: Boolean = false,
    val lockError: String = "",
    val loginBusy: Boolean = false,
    val loginError: String = "",
    val loginInfo: String = "",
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
    onGoogleSignIn: () -> Unit,
    onPhoneChange: (String) -> Unit,
    onOtpChange: (String) -> Unit,
    onSendOtp: () -> Unit,
    onResendOtp: () -> Unit,
    onVerifyOtp: () -> Unit,
    onBackToPhone: () -> Unit,
    onContinueWithoutAccount: () -> Unit
) {
    val palette = if (state.isDark) DarkPalette else LightPalette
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
        // Subtle language toggle at top right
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
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                BrandHeader(palette = palette, lang = lang)
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 18.dp),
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
                tint = Color.White,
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
                contentColor = Color.White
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
            text = if (isEn) "Sign in to your account" else "আপনার অ্যাকাউন্টে সাইন-ইন করুন",
            color = palette.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isEn) {
                "Your existing local records stay safe on this phone and will be linked on your first login."
            } else {
                "আপনার আগের লোকাল হিসাব এই ফোনেই নিরাপদ থাকবে এবং প্রথম লগইনে এই অ্যাকাউন্টের সাথে যুক্ত হবে।"
            },
            color = palette.textLight,
            fontSize = 12.5.sp,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp
        )

        Spacer(modifier = Modifier.height(18.dp))

        if (!state.otpStep) {
            // Google Sign-In button
            OutlinedButton(
                onClick = onGoogleSignIn,
                enabled = !state.loginBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, palette.border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = palette.card,
                    contentColor = palette.text
                )
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(palette.surface2),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "G",
                        color = palette.primary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isEn) "Continue with Google" else "Google দিয়ে চালিয়ে যান",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = palette.border)
                Text(
                    text = if (isEn) "  OR  " else "  অথবা  ",
                    color = palette.textLight,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider(modifier = Modifier.weight(1f), color = palette.border)
            }

            // Phone number input
            OutlinedTextField(
                value = state.phoneInput,
                onValueChange = onPhoneChange,
                enabled = !state.loginBusy,
                singleLine = true,
                label = {
                    Text(if (isEn) "Phone Number" else "মোবাইল নম্বর")
                },
                placeholder = {
                    Text("+8801712345678", color = palette.textLight.copy(alpha = 0.6f))
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Phone,
                        contentDescription = null,
                        tint = palette.textLight,
                        modifier = Modifier.size(18.dp)
                    )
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
                    contentColor = Color.White
                )
            ) {
                if (state.loginBusy) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = if (isEn) "Send SMS OTP" else "SMS OTP পাঠান",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        } else {
            // OTP step
            OutlinedTextField(
                value = state.otpInput,
                onValueChange = { value ->
                    if (value.length <= 6 && value.all { it.isDigit() }) {
                        onOtpChange(value)
                    }
                },
                enabled = !state.loginBusy,
                singleLine = true,
                label = {
                    Text(if (isEn) "6-digit OTP Code" else "৬ ডিজিটের OTP কোড")
                },
                placeholder = {
                    Text("123456", color = palette.textLight.copy(alpha = 0.6f))
                },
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
                    contentColor = Color.White
                )
            ) {
                if (state.loginBusy) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = if (isEn) "Verify & Sign In" else "যাচাই করে সাইন-ইন করুন",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onBackToPhone, enabled = !state.loginBusy) {
                    Text(
                        text = if (isEn) "Change number" else "নম্বর পরিবর্তন",
                        color = palette.textLight,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                TextButton(onClick = onResendOtp, enabled = !state.loginBusy) {
                    Text(
                        text = if (isEn) "Resend OTP" else "আবার পাঠান",
                        color = palette.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (state.loginInfo.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.infoBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = state.loginInfo,
                    color = palette.primary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (state.loginError.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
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

        Spacer(modifier = Modifier.height(10.dp))
        TextButton(onClick = onContinueWithoutAccount, enabled = !state.loginBusy) {
            Text(
                text = if (isEn) "Continue without account for now" else "এখন অ্যাকাউন্ট ছাড়াই চালিয়ে যান",
                color = palette.textLight,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
