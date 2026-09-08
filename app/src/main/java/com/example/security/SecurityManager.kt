package com.example.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "app_locker_secure_prefs")

class SecurityManager(private val context: Context) {

    companion object {
        private val KEY_PIN_HASH = stringPreferencesKey("secure_pin_hash")
        private val KEY_PIN_SALT = stringPreferencesKey("secure_pin_salt")
        private val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        private val KEY_LOCKED_PACKAGES = stringSetPreferencesKey("locked_packages")
        private val KEY_SERVICE_ENABLED = booleanPreferencesKey("service_enabled")
        private val KEY_RELOCK_TIMEOUT = intPreferencesKey("relock_timeout_seconds")
        private val KEY_START_AT_BOOT = booleanPreferencesKey("start_at_boot")

        private const val PBKDF2_ITERATIONS = 10_000
        private const val KEY_LENGTH = 256

        @Volatile
        private var instance: SecurityManager? = null

        fun getInstance(context: Context): SecurityManager {
            return instance ?: synchronized(this) {
                instance ?: SecurityManager(context.applicationContext).also { instance = it }
            }
        }

        // In-memory runtime session unlock state
        @Volatile
        var currentUnlockedPackage: String? = null
            private set

        @Volatile
        var lastUnlockedTimeMillis: Long = 0L
            private set

        fun markPackageUnlocked(packageName: String) {
            currentUnlockedPackage = packageName
            lastUnlockedTimeMillis = System.currentTimeMillis()
        }

        fun clearUnlockedPackage() {
            currentUnlockedPackage = null
            lastUnlockedTimeMillis = 0L
        }

        fun isPackageUnlocked(packageName: String, timeoutSeconds: Int = 0): Boolean {
            if (currentUnlockedPackage != packageName) return false
            if (timeoutSeconds <= 0) return true
            val elapsed = System.currentTimeMillis() - lastUnlockedTimeMillis
            return elapsed <= (timeoutSeconds * 1000L)
        }
    }

    val lockedPackagesFlow: Flow<Set<String>> = context.dataStore.data.map { prefs ->
        prefs[KEY_LOCKED_PACKAGES] ?: emptySet()
    }

    val isPinSetFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        !prefs[KEY_PIN_HASH].isNullOrEmpty()
    }

    val isBiometricEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_BIOMETRIC_ENABLED] ?: true
    }

    val isServiceEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_SERVICE_ENABLED] ?: true
    }

    val relockTimeoutFlow: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[KEY_RELOCK_TIMEOUT] ?: 0
    }

    val isStartAtBootFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_START_AT_BOOT] ?: true
    }

    suspend fun isPinSet(): Boolean {
        val prefs = context.dataStore.data.first()
        return !prefs[KEY_PIN_HASH].isNullOrEmpty()
    }

    suspend fun getLockedPackages(): Set<String> {
        val prefs = context.dataStore.data.first()
        return prefs[KEY_LOCKED_PACKAGES] ?: emptySet()
    }

    suspend fun isServiceEnabled(): Boolean {
        val prefs = context.dataStore.data.first()
        return prefs[KEY_SERVICE_ENABLED] ?: true
    }

    suspend fun isStartAtBootEnabled(): Boolean {
        val prefs = context.dataStore.data.first()
        return prefs[KEY_START_AT_BOOT] ?: true
    }

    suspend fun getRelockTimeout(): Int {
        val prefs = context.dataStore.data.first()
        return prefs[KEY_RELOCK_TIMEOUT] ?: 0
    }

    suspend fun setPin(pin: String): Boolean {
        if (pin.length < 4) return false
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val hash = hashPin(pin, salt)

        context.dataStore.edit { prefs ->
            prefs[KEY_PIN_SALT] = bytesToHex(salt)
            prefs[KEY_PIN_HASH] = bytesToHex(hash)
        }
        return true
    }

    suspend fun verifyPin(inputPin: String): Boolean {
        val prefs = context.dataStore.data.first()
        val saltHex = prefs[KEY_PIN_SALT] ?: return false
        val storedHashHex = prefs[KEY_PIN_HASH] ?: return false

        val salt = hexToBytes(saltHex)
        val expectedHash = hexToBytes(storedHashHex)
        val computedHash = hashPin(inputPin, salt)

        return MessageDigest.isEqual(computedHash, expectedHash)
    }

    suspend fun setPackageLocked(packageName: String, locked: Boolean) {
        context.dataStore.edit { prefs ->
            val current = (prefs[KEY_LOCKED_PACKAGES] ?: emptySet()).toMutableSet()
            if (locked) {
                current.add(packageName)
            } else {
                current.remove(packageName)
            }
            prefs[KEY_LOCKED_PACKAGES] = current
        }
    }

    suspend fun setAllPackagesLocked(packageNames: Collection<String>, locked: Boolean) {
        context.dataStore.edit { prefs ->
            val current = (prefs[KEY_LOCKED_PACKAGES] ?: emptySet()).toMutableSet()
            if (locked) {
                current.addAll(packageNames)
            } else {
                current.removeAll(packageNames.toSet())
            }
            prefs[KEY_LOCKED_PACKAGES] = current
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_BIOMETRIC_ENABLED] = enabled
        }
    }

    suspend fun setServiceEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SERVICE_ENABLED] = enabled
        }
    }

    suspend fun setRelockTimeout(seconds: Int) {
        context.dataStore.edit { prefs ->
            prefs[KEY_RELOCK_TIMEOUT] = seconds
        }
    }

    suspend fun setStartAtBoot(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_START_AT_BOOT] = enabled
        }
    }

    private fun hashPin(pin: String, salt: ByteArray): ByteArray {
        return try {
            val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH)
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } catch (_: Exception) {
            // Fallback to SHA-256 with salt if PBKDF2 factory unavailable
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(salt)
            digest.digest(pin.toByteArray(Charsets.UTF_8))
        }
    }

    private fun bytesToHex(bytes: ByteArray): String {
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun hexToBytes(hex: String): ByteArray {
        val result = ByteArray(hex.length / 2)
        for (i in result.indices) {
            val index = i * 2
            result[i] = hex.substring(index, index + 2).toInt(16).toByte()
        }
        return result
    }
}
