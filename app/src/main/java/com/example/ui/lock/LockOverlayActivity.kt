package com.example.ui.lock

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.example.security.BiometricHelper
import com.example.security.SecurityManager
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class LockOverlayActivity : FragmentActivity() {

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_target_package_name"
    }

    private lateinit var securityManager: SecurityManager
    private lateinit var biometricHelper: BiometricHelper
    private var targetPackage: String = ""
    private var hasAutoPromptedBiometric = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                        WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        securityManager = SecurityManager.getInstance(applicationContext)
        biometricHelper = BiometricHelper(this)
        targetPackage = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: ""

        // Handle back press - close overlay and go to Home to protect target app
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                exitToHomeScreen()
            }
        })

        val (targetAppName, targetAppIcon) = resolveTargetAppDetails(targetPackage)

        setContent {
            MyApplicationTheme {
                LockOverlayScreen(
                    targetAppName = targetAppName,
                    targetAppIcon = targetAppIcon,
                    isBiometricAvailable = biometricHelper.isBiometricAvailable(),
                    onVerifyPin = { pin ->
                        lifecycleScope.launch {
                            val isValid = securityManager.verifyPin(pin)
                            if (isValid) {
                                onUnlockSuccess()
                            }
                        }
                    },
                    onRequestBiometric = {
                        triggerBiometrics()
                    },
                    onExit = {
                        exitToHomeScreen()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (!hasAutoPromptedBiometric) {
            hasAutoPromptedBiometric = true
            lifecycleScope.launch {
                val isBiometricEnabled = securityManager.isBiometricEnabledFlow.first()
                if (isBiometricEnabled && biometricHelper.isBiometricAvailable()) {
                    triggerBiometrics()
                }
            }
        }
    }

    private fun triggerBiometrics() {
        biometricHelper.showBiometricPrompt(
            activity = this,
            title = getString(R.string.biometric_prompt_title),
            subtitle = getString(R.string.biometric_prompt_subtitle),
            negativeButtonText = "Use PIN",
            onSuccess = {
                onUnlockSuccess()
            },
            onError = { _, _ ->
                // User opted to use PIN or dismissed prompt
            },
            onFailed = {
                // Biometric failed, can retry or use PIN
            }
        )
    }

    private fun onUnlockSuccess() {
        if (targetPackage.isNotEmpty()) {
            SecurityManager.markPackageUnlocked(targetPackage)
        }
        finish()
    }

    private fun exitToHomeScreen() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    private fun resolveTargetAppDetails(pkgName: String): Pair<String, Drawable?> {
        if (pkgName.isEmpty()) return Pair("Protected Application", null)
        return try {
            val pm = packageManager
            val appInfo = pm.getApplicationInfo(pkgName, 0)
            val label = pm.getApplicationLabel(appInfo).toString()
            val icon = pm.getApplicationIcon(appInfo)
            Pair(label, icon)
        } catch (_: Exception) {
            Pair("Protected Application", null)
        }
    }
}

@Composable
fun LockOverlayScreen(
    targetAppName: String,
    targetAppIcon: Drawable?,
    isBiometricAvailable: Boolean,
    onVerifyPin: suspend (String) -> Unit,
    onRequestBiometric: () -> Unit,
    onExit: () -> Unit
) {
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val shakeOffset = remember { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0F172A), // Dark Slate
            Color(0xFF0B0F19),
            Color(0xFF030712)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(brush = backgroundBrush)
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .testTag("lock_overlay_screen")
    ) {
        // Top exit action
        IconButton(
            onClick = onExit,
            modifier = Modifier
                .align(Alignment.TopStart)
                .testTag("lock_exit_button")
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Exit to Home",
                tint = Color.White.copy(alpha = 0.7f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // App Identity & Lock Badge
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 16.dp)
            ) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    if (targetAppIcon != null) {
                        Image(
                            bitmap = targetAppIcon.toBitmap(96, 96).asImageBitmap(),
                            contentDescription = targetAppName,
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .border(2.dp, Color(0xFF38BDF8).copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF1E293B)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .offset(x = 6.dp, y = 6.dp)
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0284C7)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = targetAppName,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    ),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "This application is locked",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color(0xFF94A3B8)
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )

                Spacer(modifier = Modifier.height(28.dp))

                // PIN Indicator Dots with shake animation
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                        .testTag("pin_dots_row")
                ) {
                    val maxDots = 4
                    for (i in 0 until maxDots) {
                        val isFilled = i < enteredPin.length
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isFilled) Color(0xFF38BDF8) else Color(0xFF334155)
                                )
                                .border(
                                    width = 1.5.dp,
                                    color = if (isFilled) Color(0xFF38BDF8) else Color(0xFF64748B),
                                    shape = CircleShape
                                )
                        )
                    }
                }

                // Error Message
                AnimatedVisibility(visible = errorMessage != null) {
                    Text(
                        text = errorMessage ?: "",
                        color = Color(0xFFF87171),
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .testTag("lock_error_message")
                    )
                }
            }

            // Numeric Keypad
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val keyRows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("bio", "0", "del")
                )

                for (row in keyRows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (key in row) {
                            when (key) {
                                "bio" -> {
                                    if (isBiometricAvailable) {
                                        KeypadActionButton(
                                            icon = Icons.Default.Fingerprint,
                                            contentDescription = "Biometric Unlock",
                                            testTag = "keypad_bio_button",
                                            onClick = onRequestBiometric
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.size(72.dp))
                                    }
                                }
                                "del" -> {
                                    KeypadActionButton(
                                        icon = Icons.Default.Backspace,
                                        contentDescription = "Delete",
                                        testTag = "keypad_delete_button",
                                        onClick = {
                                            if (enteredPin.isNotEmpty()) {
                                                enteredPin = enteredPin.dropLast(1)
                                                errorMessage = null
                                            }
                                        }
                                    )
                                }
                                else -> {
                                    KeypadDigitButton(
                                        digit = key,
                                        testTag = "keypad_digit_$key",
                                        onClick = {
                                            if (enteredPin.length < 6) {
                                                val newPin = enteredPin + key
                                                enteredPin = newPin
                                                errorMessage = null

                                                if (newPin.length >= 4) {
                                                    coroutineScope.launch {
                                                        onVerifyPin(newPin)
                                                        // If it didn't finish immediately, PIN might be incorrect
                                                        // Check after short delay
                                                        kotlinx.coroutines.delay(150)
                                                        if (newPin.length == 4) {
                                                            errorMessage = "Incorrect PIN. Try again."
                                                            shakeOffset.animateTo(
                                                                targetValue = 0f,
                                                                animationSpec = keyframes {
                                                                    durationMillis = 350
                                                                    0f at 0
                                                                    -20f at 50
                                                                    20f at 100
                                                                    -15f at 150
                                                                    15f at 200
                                                                    -10f at 250
                                                                    10f at 300
                                                                    0f at 350
                                                                }
                                                            )
                                                            enteredPin = ""
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KeypadDigitButton(
    digit: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0xFF1E293B).copy(alpha = 0.8f),
        modifier = Modifier
            .size(72.dp)
            .testTag(testTag),
        tonalElevation = 4.dp
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            )
        }
    }
}

@Composable
fun KeypadActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0xFF334155).copy(alpha = 0.5f),
        modifier = Modifier
            .size(72.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(30.dp)
            )
        }
    }
}
