package com.example.fieldsync.data.security

import android.content.Context
import android.content.SharedPreferences
import com.example.fieldsync.data.models.ConflictResolutionPolicy
import com.example.fieldsync.data.models.SyncConfig
import com.example.fieldsync.data.models.ThemeMode
import com.example.fieldsync.data.models.UserRole

class SecurePreferences(
    context: Context,
    private val crypto: CryptoProvider
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getUserRole(): UserRole {
        val name = prefs.getString(KEY_USER_ROLE, UserRole.FIELD_WORKER.name) ?: UserRole.FIELD_WORKER.name
        return runCatching { UserRole.valueOf(name) }.getOrDefault(UserRole.FIELD_WORKER)
    }

    fun setUserRole(role: UserRole) {
        prefs.edit().putString(KEY_USER_ROLE, role.name).apply()
    }

    fun getWorkerName(): String =
        prefs.getString(KEY_WORKER_NAME, "Field worker")?.takeIf { it.isNotBlank() } ?: "Field worker"

    fun setWorkerName(name: String) {
        prefs.edit().putString(KEY_WORKER_NAME, InputSanitizer.sanitizeText(name.trim(), 80)).apply()
    }

    fun isLargeTextMode(): Boolean = prefs.getBoolean(KEY_LARGE_TEXT, true)

    fun setLargeTextMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LARGE_TEXT, enabled).apply()
    }

    fun isVoicePromptsEnabled(): Boolean = prefs.getBoolean(KEY_VOICE_PROMPTS, true)

    fun setVoicePromptsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOICE_PROMPTS, enabled).apply()
    }

    fun getThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        return runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun getSyncConfig(): SyncConfig {
        val url = decryptSafely(prefs.getString(KEY_BACKEND_URL, "").orEmpty())
        val token = getAuthToken()
        val autoSync = prefs.getBoolean(KEY_AUTO_SYNC, true)
        val wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, false)
        val policyRaw = prefs.getString(KEY_CONFLICT_POLICY, ConflictResolutionPolicy.MANUAL.name)
            ?: ConflictResolutionPolicy.MANUAL.name
        val policy = runCatching { ConflictResolutionPolicy.valueOf(policyRaw) }
            .getOrDefault(ConflictResolutionPolicy.MANUAL)

        return SyncConfig(
            baseUrl = url,
            autoSyncEnabled = autoSync,
            wifiOnlySync = wifiOnly,
            conflictPolicy = policy,
            hasAuthToken = token.isNotBlank()
        )
    }

    fun saveBackendUrl(url: String) {
        val encoded = if (url.isBlank()) "" else crypto.encrypt(url.trim().trimEnd('/'))
        prefs.edit().putString(KEY_BACKEND_URL, encoded).apply()
    }

    fun getAuthToken(): String =
        decryptSafely(prefs.getString(KEY_AUTH_TOKEN, "").orEmpty())

    fun saveAuthToken(token: String) {
        val encoded = if (token.isBlank()) "" else crypto.encrypt(token.trim())
        prefs.edit().putString(KEY_AUTH_TOKEN, encoded).apply()
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
    }

    fun setWifiOnlySync(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, enabled).apply()
    }

    fun setConflictPolicy(policy: ConflictResolutionPolicy) {
        prefs.edit().putString(KEY_CONFLICT_POLICY, policy.name).apply()
    }

    fun getLastSyncTimestamp(): Long = prefs.getLong(KEY_LAST_SYNC_AT, 0L)

    fun setLastSyncTimestamp(timestamp: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC_AT, timestamp).apply()
    }

    fun hasAdminPin(): Boolean = !prefs.getString(KEY_ADMIN_PIN_HASH, null).isNullOrBlank()

    fun setAdminPin(pin: String) {
        prefs.edit().putString(KEY_ADMIN_PIN_HASH, PinHasher.hashPin(pin)).apply()
    }

    fun clearAdminPin() {
        prefs.edit().remove(KEY_ADMIN_PIN_HASH).apply()
    }

    fun verifyAdminPin(pin: String): Boolean {
        val stored = prefs.getString(KEY_ADMIN_PIN_HASH, null) ?: return false
        return PinHasher.verifyPin(pin, stored)
    }

    fun isLegacyJsonMigrated(): Boolean = prefs.getBoolean(KEY_LEGACY_MIGRATED, false)

    fun markLegacyJsonMigrated() {
        prefs.edit().putBoolean(KEY_LEGACY_MIGRATED, true).apply()
    }

    private fun decryptSafely(raw: String): String {
        if (raw.isEmpty()) return ""
        return runCatching { crypto.decrypt(raw) }.getOrDefault("")
    }

    companion object {
        private const val PREFS_NAME = "fieldsync_db_prefs"
        private const val KEY_USER_ROLE = "user_role"
        private const val KEY_WORKER_NAME = "worker_name"
        private const val KEY_LARGE_TEXT = "large_text_mode"
        private const val KEY_VOICE_PROMPTS = "voice_prompts_enabled"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_BACKEND_URL = "backend_base_url"
        private const val KEY_AUTH_TOKEN = "backend_auth_token"
        private const val KEY_AUTO_SYNC = "auto_sync_enabled"
        private const val KEY_WIFI_ONLY = "wifi_only_sync"
        private const val KEY_CONFLICT_POLICY = "conflict_policy"
        private const val KEY_LAST_SYNC_AT = "last_sync_timestamp"
        private const val KEY_ADMIN_PIN_HASH = "admin_pin_hash"
        private const val KEY_LEGACY_MIGRATED = "legacy_json_migrated"
    }
}
