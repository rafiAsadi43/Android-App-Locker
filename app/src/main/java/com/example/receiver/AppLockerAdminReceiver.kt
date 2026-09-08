package com.example.receiver

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.ui.lock.LockOverlayActivity

class AppLockerAdminReceiver : DeviceAdminReceiver() {

    companion object {
        private const val TAG = "AppLockerAdminReceiver"

        fun getComponentName(context: Context): ComponentName {
            return ComponentName(context, AppLockerAdminReceiver::class.java)
        }
    }

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.d(TAG, "Device Administrator privileges activated.")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Log.d(TAG, "Device Administrator privileges deactivated.")
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        Log.w(TAG, "Device Administrator deactivation requested. Triggering security verification UI.")

        // Launch authentication UI before allowing removal of admin privileges
        val authIntent = Intent(context, LockOverlayActivity::class.java).apply {
            putExtra(LockOverlayActivity.EXTRA_PACKAGE_NAME, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        try {
            context.startActivity(authIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch authentication UI on disable request", e)
        }

        return "Warning: Deactivating Device Administrator removes Anti-Uninstall protection. Verify your Master PIN/Biometric to proceed."
    }
}
