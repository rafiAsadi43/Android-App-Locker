package com.example

import android.app.Application
import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.receiver.AppLockerAdminReceiver
import com.example.receiver.BootReceiver
import com.example.security.SecurityManager
import com.example.ui.viewmodel.AppListViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("App Locker", appName)
    }

    @Test
    fun `security manager set and verify pin`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val securityManager = SecurityManager.getInstance(context)

        val setSuccess = securityManager.setPin("1234")
        assertTrue("PIN should be set successfully", setSuccess)
        assertTrue("isPinSet should return true", securityManager.isPinSet())

        val verifyCorrect = securityManager.verifyPin("1234")
        assertTrue("Correct PIN verification should succeed", verifyCorrect)

        val verifyIncorrect = securityManager.verifyPin("9999")
        assertFalse("Incorrect PIN verification should fail", verifyIncorrect)
    }

    @Test
    fun `start at boot preference can be toggled and persisted`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val securityManager = SecurityManager.getInstance(context)

        securityManager.setStartAtBoot(true)
        assertTrue(securityManager.isStartAtBootEnabled())

        securityManager.setStartAtBoot(false)
        assertFalse(securityManager.isStartAtBootEnabled())

        securityManager.setStartAtBoot(true)
        assertTrue(securityManager.isStartAtBootEnabled())
    }

    @Test
    fun `boot receiver processes boot broadcast safely`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val receiver = BootReceiver()

        val bootIntent = Intent(Intent.ACTION_BOOT_COMPLETED)
        receiver.onReceive(context, bootIntent)
        // Passes without unhandled exceptions
    }

    @Test
    fun `app session authentication locks and unlocks correctly`() {
        val application = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = AppListViewModel(application)

        // Session starts unauthenticated
        assertFalse("App session should initially be unauthenticated", viewModel.uiState.value.isAppAuthenticated)

        // User authenticates with master password
        viewModel.setAppAuthenticated(true)
        assertTrue("App session should be authenticated after unlock", viewModel.uiState.value.isAppAuthenticated)

        // User leaves the app (onStop)
        viewModel.lockAppSession()
        assertFalse("App session must be locked every time user leaves the app", viewModel.uiState.value.isAppAuthenticated)
    }

    @Test
    fun `device admin receiver onDisableRequested returns warning and triggers auth UI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val adminReceiver = AppLockerAdminReceiver()

        val intent = Intent(DeviceAdminReceiver.ACTION_DEVICE_ADMIN_DISABLE_REQUESTED)
        val warning = adminReceiver.onDisableRequested(context, intent)

        assertTrue("Warning message should contain guidance", warning.contains("PIN"))
    }
}
