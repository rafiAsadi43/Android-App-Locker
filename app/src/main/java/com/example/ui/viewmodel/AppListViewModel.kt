package com.example.ui.viewmodel

import android.Manifest
import android.app.Application
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.AppInfo
import com.example.model.FilterType
import com.example.receiver.AppLockerAdminReceiver
import com.example.security.BiometricHelper
import com.example.security.SecurityManager
import com.example.service.AppLockerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AppListUiState(
    val allApps: List<AppInfo> = emptyList(),
    val filteredApps: List<AppInfo> = emptyList(),
    val searchQuery: String = "",
    val filterType: FilterType = FilterType.ALL,
    val isLoading: Boolean = true,
    val hasUsageStatsPermission: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isDeviceAdminActive: Boolean = false,
    val isPinSet: Boolean = false,
    val isAppAuthenticated: Boolean = false,
    val isBiometricEnabled: Boolean = true,
    val isBiometricHardwareAvailable: Boolean = false,
    val isServiceEnabled: Boolean = true,
    val isStartAtBootEnabled: Boolean = true,
    val relockTimeoutSeconds: Int = 0,
    val lockedCount: Int = 0,
    val totalCount: Int = 0
)

class AppListViewModel(application: Application) : AndroidViewModel(application) {

    private val securityManager = SecurityManager.getInstance(application)
    private val biometricHelper = BiometricHelper(application)

    private val _uiState = MutableStateFlow(AppListUiState())
    val uiState: StateFlow<AppListUiState> = _uiState.asStateFlow()

    private var rawInstalledApps: List<AppInfo> = emptyList()

    init {
        _uiState.update {
            it.copy(isBiometricHardwareAvailable = biometricHelper.isBiometricAvailable())
        }

        observeSecurityPreferences()
        refreshPermissions()
        loadInstalledApplications()
    }

    private fun observeSecurityPreferences() {
        viewModelScope.launch {
            securityManager.lockedPackagesFlow.collectLatest { lockedSet ->
                updateLockedPackagesInList(lockedSet)
            }
        }

        viewModelScope.launch {
            securityManager.isPinSetFlow.collectLatest { pinSet ->
                _uiState.update { it.copy(isPinSet = pinSet) }
            }
        }

        viewModelScope.launch {
            securityManager.isBiometricEnabledFlow.collectLatest { bioEnabled ->
                _uiState.update { it.copy(isBiometricEnabled = bioEnabled) }
            }
        }

        viewModelScope.launch {
            securityManager.isServiceEnabledFlow.collectLatest { srvEnabled ->
                _uiState.update { it.copy(isServiceEnabled = srvEnabled) }
            }
        }

        viewModelScope.launch {
            securityManager.relockTimeoutFlow.collectLatest { timeout ->
                _uiState.update { it.copy(relockTimeoutSeconds = timeout) }
            }
        }

        viewModelScope.launch {
            securityManager.isStartAtBootFlow.collectLatest { bootEnabled ->
                _uiState.update { it.copy(isStartAtBootEnabled = bootEnabled) }
            }
        }
    }

    fun refreshPermissions() {
        val context = getApplication<Application>()
        val hasUsage = checkUsageStatsPermission(context)
        val hasOverlay = Settings.canDrawOverlays(context)
        val hasNotification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val isDeviceAdmin = dpm?.isAdminActive(AppLockerAdminReceiver.getComponentName(context)) == true

        _uiState.update {
            it.copy(
                hasUsageStatsPermission = hasUsage,
                hasOverlayPermission = hasOverlay,
                hasNotificationPermission = hasNotification,
                isDeviceAdminActive = isDeviceAdmin
            )
        }

        // If permissions granted and service enabled, ensure service is running
        if (hasUsage && hasOverlay && _uiState.value.isServiceEnabled && _uiState.value.lockedCount > 0) {
            AppLockerService.start(context)
        }
    }

    fun loadInstalledApplications() {
        _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                queryInstalledLaunchableApps()
            }
            rawInstalledApps = apps
            val lockedSet = securityManager.getLockedPackages()
            updateLockedPackagesInList(lockedSet)
        }
    }

    private fun queryInstalledLaunchableApps(): List<AppInfo> {
        val context = getApplication<Application>()
        val pm = context.packageManager
        val myPackage = context.packageName

        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = pm.queryIntentActivities(mainIntent, 0)
        val result = mutableListOf<AppInfo>()
        val seenPackages = mutableSetOf<String>()

        for (info in resolveInfos) {
            val pkg = info.activityInfo.packageName
            if (pkg == myPackage || seenPackages.contains(pkg)) continue
            seenPackages.add(pkg)

            try {
                val appName = info.loadLabel(pm).toString()
                val icon = info.loadIcon(pm)
                val isSystem = (info.activityInfo.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0

                result.add(
                    AppInfo(
                        packageName = pkg,
                        appName = appName,
                        isLocked = false,
                        isSystemApp = isSystem,
                        icon = icon
                    )
                )
            } catch (_: Exception) {
                // Continue if package retrieval fails
            }
        }

        return result.sortedBy { it.appName.lowercase() }
    }

    private fun updateLockedPackagesInList(lockedSet: Set<String>) {
        val updatedApps = rawInstalledApps.map { app ->
            app.copy(isLocked = lockedSet.contains(app.packageName))
        }

        rawInstalledApps = updatedApps
        val lockedCount = updatedApps.count { it.isLocked }
        val filtered = applyFilterAndSearch(updatedApps, _uiState.value.searchQuery, _uiState.value.filterType)

        _uiState.update {
            it.copy(
                allApps = updatedApps,
                filteredApps = filtered,
                lockedCount = lockedCount,
                totalCount = updatedApps.size,
                isLoading = false
            )
        }
    }

    fun setSearchQuery(query: String) {
        val filtered = applyFilterAndSearch(rawInstalledApps, query, _uiState.value.filterType)
        _uiState.update {
            it.copy(searchQuery = query, filteredApps = filtered)
        }
    }

    fun setFilterType(filter: FilterType) {
        val filtered = applyFilterAndSearch(rawInstalledApps, _uiState.value.searchQuery, filter)
        _uiState.update {
            it.copy(filterType = filter, filteredApps = filtered)
        }
    }

    private fun applyFilterAndSearch(
        list: List<AppInfo>,
        query: String,
        filter: FilterType
    ): List<AppInfo> {
        return list.filter { app ->
            val matchesFilter = when (filter) {
                FilterType.ALL -> true
                FilterType.LOCKED -> app.isLocked
                FilterType.UNLOCKED -> !app.isLocked
            }
            val matchesQuery = query.isBlank() ||
                    app.appName.contains(query, ignoreCase = true) ||
                    app.packageName.contains(query, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    fun toggleAppLock(packageName: String, isLocked: Boolean) {
        viewModelScope.launch {
            securityManager.setPackageLocked(packageName, isLocked)
            val context = getApplication<Application>()
            if (isLocked && _uiState.value.hasUsageStatsPermission && _uiState.value.hasOverlayPermission) {
                AppLockerService.start(context)
            }
        }
    }

    fun lockAllApps() {
        viewModelScope.launch {
            val allPackages = rawInstalledApps.map { it.packageName }
            securityManager.setAllPackagesLocked(allPackages, true)
            val context = getApplication<Application>()
            if (_uiState.value.hasUsageStatsPermission && _uiState.value.hasOverlayPermission) {
                AppLockerService.start(context)
            }
        }
    }

    fun unlockAllApps() {
        viewModelScope.launch {
            val allPackages = rawInstalledApps.map { it.packageName }
            securityManager.setAllPackagesLocked(allPackages, false)
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityManager.setBiometricEnabled(enabled)
        }
    }

    fun setServiceEnabled(enabled: Boolean) {
        viewModelScope.launch {
            securityManager.setServiceEnabled(enabled)
            val context = getApplication<Application>()
            if (enabled) {
                if (_uiState.value.hasUsageStatsPermission && _uiState.value.hasOverlayPermission) {
                    AppLockerService.start(context)
                }
            } else {
                AppLockerService.stop(context)
            }
        }
    }

    fun setRelockTimeout(seconds: Int) {
        viewModelScope.launch {
            securityManager.setRelockTimeout(seconds)
        }
    }

    fun setAppAuthenticated(authenticated: Boolean) {
        _uiState.update { it.copy(isAppAuthenticated = authenticated) }
    }

    fun lockAppSession() {
        _uiState.update { it.copy(isAppAuthenticated = false) }
    }

    fun setStartAtBoot(enabled: Boolean) {
        viewModelScope.launch {
            securityManager.setStartAtBoot(enabled)
        }
    }

    fun setPin(pin: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = securityManager.setPin(pin)
            onComplete(success)
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        return securityManager.verifyPin(pin)
    }

    private fun checkUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
