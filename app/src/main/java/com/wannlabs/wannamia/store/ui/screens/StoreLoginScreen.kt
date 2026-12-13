package com.wannlabs.wannamia.store.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannlabs.wannamia.store.R
import com.wannlabs.wannamia.store.ui.theme.WannamiaColors

@Composable
fun StoreLoginScreen(
    authLoading: Boolean,
    authError: String?,
    authNotice: String?,
    allowSkip: Boolean = false,
    onSkip: () -> Unit = {},
    onSignIn: (email: String, password: String) -> Unit,
    onSignUp: (email: String, password: String) -> Unit,
    onRequestOtp: (email: String) -> Unit,
    onVerifyOtp: (email: String, code: String) -> Unit
) {
    var mode by remember { mutableStateOf("signin") } // "signin" | "signup" | "otp"
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var otpSent by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = WannamiaColors.Orange,
        unfocusedBorderColor = WannamiaColors.Border,
        focusedTextColor = WannamiaColors.TextPrimary,
        unfocusedTextColor = WannamiaColors.TextPrimary,
        focusedLabelColor = WannamiaColors.Amber,
        unfocusedLabelColor = WannamiaColors.TextSecondary,
        cursorColor = WannamiaColors.Orange
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(WannamiaColors.Bg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF1A1B1F),
                border = BorderStroke(1.5.dp, WannamiaColors.Amber.copy(alpha = 0.5f)),
                modifier = Modifier.size(82.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_wannlabs_logo),
                    contentDescription = "Wannlabs Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp))
                )
            }

            Text(
                text = "Wannamia Store",
                color = WannamiaColors.TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Sign in with your Wannlabs account to browse, install, and publish Olvie-verified apps.",
                color = WannamiaColors.TextSecondary,
                fontSize = 13.5.sp
            )

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = WannamiaColors.Surface,
                border = BorderStroke(1.dp, WannamiaColors.Border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("signin" to "Sign In", "signup" to "Create Free", "otp" to "Email Code").forEach { (key, label) ->
                            val selected = mode == key
                            OutlinedButton(
                                onClick = {
                                    mode = key
                                    otpSent = false
                                },
                                border = BorderStroke(1.dp, if (selected) WannamiaColors.Orange else WannamiaColors.Border),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    label,
                                    color = if (selected) WannamiaColors.Amber else WannamiaColors.TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Wannlabs Email") },
                        placeholder = { Text("you@wannlabs.com") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (mode != "otp") {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text(if (mode == "signup") "Password (8+ chars)" else "Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else if (otpSent) {
                        OutlinedTextField(
                            value = otpCode,
                            onValueChange = { otpCode = it.filter { c -> c.isDigit() }.take(8) },
                            label = { Text("6-Digit Verification Code") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    authError?.let {
                        Text(it, color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    authNotice?.let {
                        Text(it, color = WannamiaColors.Emerald, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }

                    Button(
                        onClick = {
                            when (mode) {
                                "signin" -> onSignIn(email, password)
                                "signup" -> onSignUp(email, password)
                                else -> {
                                    if (!otpSent) {
                                        otpSent = true
                                        onRequestOtp(email)
                                    } else {
                                        onVerifyOtp(email, otpCode)
                                    }
                                }
                            }
                        },
                        enabled = !authLoading && email.contains('@') &&
                            (mode == "otp" || password.length >= if (mode == "signup") 8 else 6),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WannamiaColors.Orange,
                            contentColor = Color(0xFF140E0B)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(
                            text = when {
                                authLoading -> "Authenticating…"
                                mode == "signup" -> "Create Free Wannlabs Account"
                                mode == "otp" && !otpSent -> "Send Sign-In Code"
                                mode == "otp" -> "Verify Code & Sign In"
                                else -> "Sign In to Wannamia Store"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (allowSkip) {
                TextButton(onClick = onSkip) {
                    Text(
                        text = "Continue Without Account",
                        color = WannamiaColors.Amber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = if (allowSkip) {
                    "Optional Wannlabs account · Zero Google tracking"
                } else {
                    "Free Wannlabs account required · Zero Google tracking"
                },
                color = WannamiaColors.TextSecondary,
                fontSize = 11.5.sp
            )
        }
    }
}
