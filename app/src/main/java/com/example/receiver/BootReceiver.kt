package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.security.SecurityManager
import com.example.service.AppLockerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BootReceiver"
        val BOOT_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action in BOOT_ACTIONS) {
            Log.d(TAG, "Boot event detected ($action). Starting App Locker protection...")
            val securityManager = SecurityManager.getInstance(context)
            CoroutineScope(Dispatchers.IO).launch {
                val startAtBoot = securityManager.isStartAtBootEnabled()
                val isServiceEnabled = securityManager.isServiceEnabled()
                if (startAtBoot && isServiceEnabled) {
                    try {
                        AppLockerService.start(context)
                        Log.d(TAG, "AppLockerService started successfully on boot.")
                    } catch (e: Exception) {
                        Log.e(TAG, "Error launching AppLockerService on boot", e)
                    }

                    try {
                        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        if (launchIntent != null) {
                            context.startActivity(launchIntent)
                            Log.d(TAG, "App Locker MainActivity launched on boot.")
                        }
                    } catch (e: Exception) {
                        Log.d(TAG, "Background activity launch deferred: ${e.message}")
                    }
                }
            }
        }
    }
}
