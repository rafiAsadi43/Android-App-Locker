package com.example.ui.screens

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.receiver.AppLockerAdminReceiver
import com.example.ui.lock.KeypadActionButton
import com.example.ui.lock.KeypadDigitButton

@Composable
fun OnboardingScreen(
    hasUsageStatsPermission: Boolean,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    isDeviceAdminActive: Boolean = false,
    isPinSet: Boolean,
    onSavePin: (String, (Boolean) -> Unit) -> Unit,
    onComplete: () -> Unit
) {
    val context = LocalContext.current
    var currentStep by remember(isPinSet, hasUsageStatsPermission, hasOverlayPermission) {
        mutableStateOf(
            if (!isPinSet) OnboardingStep.PIN_SETUP
            else OnboardingStep.PERMISSIONS
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Refreshed in onResume */ }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF0F172A),
                        Color(0xFF1E293B),
                        Color(0xFF0F172A)
                    )
                )
            )
            .testTag("onboarding_screen")
    ) {
        AnimatedContent(
            targetState = currentStep,
            label = "onboarding_step_anim"
        ) { step ->
            when (step) {
                OnboardingStep.PIN_SETUP -> {
                    PinSetupView(
                        onPinConfirmed = { pin ->
                            onSavePin(pin) { success ->
                                if (success) {
                                    currentStep = OnboardingStep.PERMISSIONS
                                }
                            }
                        }
                    )
                }
                OnboardingStep.PERMISSIONS -> {
                    PermissionsGuideView(
                        hasUsageStats = hasUsageStatsPermission,
                        hasOverlay = hasOverlayPermission,
                        hasNotification = hasNotificationPermission,
                        isDeviceAdmin = isDeviceAdminActive,
                        onRequestUsageStats = {
                            openUsageStatsSettings(context)
                        },
                        onRequestOverlay = {
                            openOverlaySettings(context)
                        },
                        onRequestNotification = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        },
                        onRequestDeviceAdmin = {
                            openDeviceAdminSettings(context)
                        },
                        onFinish = onComplete
                    )
                }
            }
        }
    }
}

enum class OnboardingStep {
    PIN_SETUP,
    PERMISSIONS
}

@Composable
private fun PinSetupView(
    onPinConfirmed: (String) -> Unit
) {
    var step by remember { mutableStateOf(1) } // 1 = Enter PIN, 2 = Confirm PIN
    var firstPin by remember { mutableStateOf("") }
    var secondPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val currentPin = if (step == 1) firstPin else secondPin

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Header
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0284C7).copy(alpha = 0.2f))
                    .border(2.dp, Color(0xFF38BDF8), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(36.dp)
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = if (step == 1) "Create Master PIN" else "Confirm Master PIN",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            )

            Text(
                text = if (step == 1)
                    "Establish a 4-digit PIN to secure your locked apps"
                else
                    "Re-enter your 4-digit PIN to verify",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Color(0xFF94A3B8)
                ),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )

            Spacer(modifier = Modifier.height(28.dp))

            // PIN Indicator Dots
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until 4) {
                    val isFilled = i < currentPin.length
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(if (isFilled) Color(0xFF38BDF8) else Color(0xFF334155))
                            .border(
                                width = 1.5.dp,
                                color = if (isFilled) Color(0xFF38BDF8) else Color(0xFF64748B),
                                shape = CircleShape
                            )
                    )
                }
            }

            AnimatedVisibility(visible = errorMessage != null) {
                Text(
                    text = errorMessage ?: "",
                    color = Color(0xFFF87171),
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.padding(top = 12.dp)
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
                listOf("", "0", "del")
            )

            for (row in keyRows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    for (key in row) {
                        when (key) {
                            "" -> Spacer(modifier = Modifier.size(72.dp))
                            "del" -> {
                                KeypadActionButton(
                                    icon = androidx.compose.material.icons.Icons.Default.Lock,
                                    contentDescription = "Delete",
                                    testTag = "pin_setup_del",
                                    onClick = {
                                        if (step == 1 && firstPin.isNotEmpty()) {
                                            firstPin = firstPin.dropLast(1)
                                            errorMessage = null
                                        } else if (step == 2 && secondPin.isNotEmpty()) {
                                            secondPin = secondPin.dropLast(1)
                                            errorMessage = null
                                        }
                                    }
                                )
                            }
                            else -> {
                                KeypadDigitButton(
                                    digit = key,
                                    testTag = "setup_digit_$key",
                                    onClick = {
                                        if (step == 1) {
                                            if (firstPin.length < 4) {
                                                val next = firstPin + key
                                                firstPin = next
                                                errorMessage = null
                                                if (next.length == 4) {
                                                    step = 2
                                                }
                                            }
                                        } else {
                                            if (secondPin.length < 4) {
                                                val next = secondPin + key
                                                secondPin = next
                                                errorMessage = null
                                                if (next.length == 4) {
                                                    if (next == firstPin) {
                                                        onPinConfirmed(next)
                                                    } else {
                                                        errorMessage = "PINs do not match. Try again."
                                                        secondPin = ""
                                                        step = 1
                                                        firstPin = ""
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

@Composable
private fun PermissionsGuideView(
    hasUsageStats: Boolean,
    hasOverlay: Boolean,
    hasNotification: Boolean,
    isDeviceAdmin: Boolean,
    onRequestUsageStats: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestNotification: () -> Unit,
    onRequestDeviceAdmin: () -> Unit,
    onFinish: () -> Unit
) {
    val scrollState = rememberScrollState()
    val allRequiredGranted = hasUsageStats && hasOverlay

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color(0xFF0284C7).copy(alpha = 0.2f))
                .border(2.dp, Color(0xFF38BDF8), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Layers,
                contentDescription = null,
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(32.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Required Permissions",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        )

        Text(
            text = "To monitor locked apps and present the security overlay, Android requires two essential permissions.",
            style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFF94A3B8)),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
        )

        // Permission Card 1: Usage Access
        PermissionCard(
            title = "Usage Access",
            description = "Enables detection when a protected application is brought to the foreground.",
            icon = Icons.Default.Timeline,
            isGranted = hasUsageStats,
            actionLabel = "Enable in Settings",
            testTag = "grant_usage_stats_button",
            onRequest = onRequestUsageStats
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Permission Card 2: Display Over Other Apps
        PermissionCard(
            title = "Display Over Other Apps",
            description = "Allows the security lock screen to cover locked applications immediately.",
            icon = Icons.Default.Layers,
            isGranted = hasOverlay,
            actionLabel = "Enable Overlay",
            testTag = "grant_overlay_button",
            onRequest = onRequestOverlay
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Spacer(modifier = Modifier.height(16.dp))
            PermissionCard(
                title = "Foreground Notifications",
                description = "Keeps the background monitoring engine active and uninterrupted.",
                icon = Icons.Default.Notifications,
                isGranted = hasNotification,
                actionLabel = "Allow Notifications",
                testTag = "grant_notification_button",
                onRequest = onRequestNotification
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Anti-Uninstall Device Administrator Card & Toggle
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("onboarding_device_admin_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                if (isDeviceAdmin) Color(0xFF10B981) else Color(0xFF334155)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isDeviceAdmin) Color(0xFF10B981).copy(alpha = 0.2f)
                                else Color(0xFF0284C7).copy(alpha = 0.2f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isDeviceAdmin) Icons.Default.CheckCircle else Icons.Default.Security,
                            contentDescription = null,
                            tint = if (isDeviceAdmin) Color(0xFF10B981) else Color(0xFF38BDF8),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Anti-Uninstall Protection",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        )
                        Text(
                            text = if (isDeviceAdmin) "Device Admin Active (Protected)" else "Activate Device Administrator",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (isDeviceAdmin) Color(0xFF10B981) else Color(0xFF94A3B8)
                            )
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = isDeviceAdmin,
                        onCheckedChange = { onRequestDeviceAdmin() },
                        modifier = Modifier.testTag("onboarding_device_admin_toggle")
                    )
                }
                Text(
                    text = "Protects App Locker against unauthorized uninstallation or tampering. Any attempt to deactivate device administrator privileges will strictly require your Master PIN or Biometric identity.",
                    style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFF94A3B8)),
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onFinish,
            enabled = allRequiredGranted,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("onboarding_continue_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF0284C7),
                disabledContainerColor = Color(0xFF334155)
            ),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(
                text = if (allRequiredGranted) "Proceed to App Locker" else "Grant Required Permissions Above",
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PermissionCard(
    title: String,
    description: String,
    icon: ImageVector,
    isGranted: Boolean,
    actionLabel: String,
    testTag: String,
    onRequest: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isGranted) Color(0xFF10B981).copy(alpha = 0.5f) else Color(0xFF475569)
        )
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isGranted) Color(0xFF10B981).copy(alpha = 0.2f)
                            else Color(0xFF0284C7).copy(alpha = 0.2f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isGranted) Color(0xFF34D399) else Color(0xFF38BDF8),
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    )
                    Text(
                        text = if (isGranted) "Permission Active" else "Action Required",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = if (isGranted) Color(0xFF34D399) else Color(0xFFFBBF24),
                            fontWeight = FontWeight.Medium
                        )
                    )
                }

                if (isGranted) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Granted",
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFF94A3B8)),
                modifier = Modifier.padding(top = 10.dp, bottom = 12.dp)
            )

            if (!isGranted) {
                OutlinedButton(
                    onClick = onRequest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(testTag),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Color(0xFF38BDF8)
                    ),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF0284C7))
                ) {
                    Text(actionLabel, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

private fun openUsageStatsSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        context.startActivity(intent)
    }
}

private fun openOverlaySettings(context: Context) {
    try {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        context.startActivity(intent)
    } catch (_: Exception) {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
        context.startActivity(intent)
    }
}

private fun openDeviceAdminSettings(context: Context) {
    try {
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(
                DevicePolicyManager.EXTRA_DEVICE_ADMIN,
                AppLockerAdminReceiver.getComponentName(context)
            )
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Activate Device Administrator to protect App Locker against unauthorized uninstallation."
            )
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        val intent = Intent(Settings.ACTION_SECURITY_SETTINGS)
        context.startActivity(intent)
    }
}
