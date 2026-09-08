package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun MasterLockScreen(
    onUnlockSuccess: () -> Unit,
    onVerifyPin: suspend (String) -> Boolean,
    isBiometricEnabled: Boolean,
    isBiometricHardwareAvailable: Boolean,
    onRequestBiometric: (onSuccess: () -> Unit) -> Unit,
    onExitApp: () -> Unit
) {
    // Prevent bypass: Back button exits the app safely
    BackHandler {
        onExitApp()
    }

    var inputPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isVerifying by remember { mutableStateOf(false) }
    val shakeOffset = remember { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    var hasAutoTriggeredBio by remember { mutableStateOf(false) }

    // Auto-prompt biometric on appear if enabled
    LaunchedEffect(isBiometricEnabled, isBiometricHardwareAvailable) {
        if (isBiometricEnabled && isBiometricHardwareAvailable && !hasAutoTriggeredBio) {
            hasAutoTriggeredBio = true
            onRequestBiometric {
                onUnlockSuccess()
            }
        }
    }

    fun handleDigit(digit: String) {
        if (inputPin.length < 6 && !isVerifying) {
            errorMessage = null
            val newPin = inputPin + digit
            inputPin = newPin

            if (newPin.length >= 4) {
                // Auto-verify if 4 digits entered, or user can continue up to 6
                coroutineScope.launch {
                    isVerifying = true
                    val valid = onVerifyPin(newPin)
                    if (valid) {
                        onUnlockSuccess()
                    } else if (newPin.length == 6) {
                        // Max digits reached and still invalid
                        triggerErrorShake(shakeOffset)
                        errorMessage = "Incorrect Master PIN. Try again."
                        inputPin = ""
                    }
                    isVerifying = false
                }
            }
        }
    }

    fun handleDelete() {
        if (inputPin.isNotEmpty() && !isVerifying) {
            inputPin = inputPin.dropLast(1)
            errorMessage = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF070A12),
                        Color(0xFF0F172A),
                        Color(0xFF070A12)
                    )
                )
            )
            .testTag("master_lock_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Master Security Shield Icon
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .background(
                        color = Color(0xFF1E293B),
                        shape = CircleShape
                    )
                    .border(
                        width = 2.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFF38BDF8), Color(0xFF818CF8))
                        ),
                        shape = CircleShape
                    )
                    .testTag("master_lock_icon"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = "Security Shield",
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(44.dp)
                )
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Master Lock",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "App Locker",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Enter Master PIN to access application",
                fontSize = 14.sp,
                color = Color(0xFF94A3B8),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(28.dp))

            // PIN Dots with shake animation on failure
            Row(
                modifier = Modifier
                    .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                repeat(4) { index ->
                    val isFilled = index < inputPin.length
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(
                                if (isFilled) Color(0xFF38BDF8) else Color(0xFF1E293B)
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (isFilled) Color(0xFF38BDF8) else Color(0xFF475569),
                                shape = CircleShape
                            )
                            .testTag("master_pin_dot_$index")
                    )
                }
            }

            // Error feedback
            AnimatedVisibility(visible = errorMessage != null) {
                Text(
                    text = errorMessage.orEmpty(),
                    color = Color(0xFFF87171),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .testTag("master_lock_error_message")
                )
            }

            Spacer(modifier = Modifier.height(36.dp))

            // Numeric Keypad
            val digits = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("bio", "0", "del")
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                digits.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        row.forEach { item ->
                            when (item) {
                                "bio" -> {
                                    if (isBiometricEnabled && isBiometricHardwareAvailable) {
                                        Surface(
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clip(CircleShape)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = ripple(bounded = true, color = Color(0xFF38BDF8))
                                                ) {
                                                    onRequestBiometric {
                                                        onUnlockSuccess()
                                                    }
                                                }
                                                .testTag("master_biometric_button"),
                                            shape = CircleShape,
                                            color = Color(0xFF1E293B).copy(alpha = 0.6f)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.Fingerprint,
                                                    contentDescription = "Unlock with Biometrics",
                                                    tint = Color(0xFF38BDF8),
                                                    modifier = Modifier.size(32.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.size(72.dp))
                                    }
                                }
                                "del" -> {
                                    Surface(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = ripple(bounded = true, color = Color(0xFFF43F5E))
                                            ) {
                                                handleDelete()
                                            }
                                            .testTag("master_backspace_button"),
                                        shape = CircleShape,
                                        color = Color(0xFF1E293B).copy(alpha = 0.6f)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Backspace,
                                                contentDescription = "Delete digit",
                                                tint = Color(0xFFCBD5E1),
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    Surface(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = ripple(bounded = true, color = Color.White)
                                            ) {
                                                handleDigit(item)
                                            }
                                            .border(
                                                width = 1.dp,
                                                color = Color(0xFF334155),
                                                shape = CircleShape
                                            )
                                            .testTag("master_key_$item"),
                                        shape = CircleShape,
                                        color = Color(0xFF1E293B)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = item,
                                                fontSize = 26.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Subtext indication
            Text(
                text = "Protected with PBKDF2 On-Device Encryption",
                fontSize = 11.sp,
                color = Color(0xFF64748B),
                textAlign = TextAlign.Center
            )
        }
    }
}

private suspend fun triggerErrorShake(anim: Animatable<Float, *>) {
    anim.animateTo(
        targetValue = 0f,
        animationSpec = keyframes {
            durationMillis = 350
            0f at 0
            (-20f) at 50
            20f at 100
            (-15f) at 150
            15f at 200
            (-8f) at 250
            8f at 300
            0f at 350
        }
    )
}
