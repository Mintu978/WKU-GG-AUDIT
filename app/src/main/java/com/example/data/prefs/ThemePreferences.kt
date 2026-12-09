package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.io.IOException

internal val Context.wkuThemeDataStore by preferencesDataStore(
    name = "wku_audit_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler(
        produceNewData = { emptyPreferences() }
    )
)

class ThemePreferences(context: Context) {
    private val appContext = context.applicationContext
    private val fastCache by lazy {
        appContext.getSharedPreferences("wku_audit_fast_prefs", Context.MODE_PRIVATE)
    }
    private val darkModeKey = booleanPreferencesKey("dark_mode_enabled")
    private val rememberMeKey = booleanPreferencesKey("remember_me_enabled")
    private val rememberedEmailKey = stringPreferencesKey("remembered_staff_email")
    private val portalUnlockedUidKey = stringPreferencesKey("portal_unlocked_uid")

    fun getCachedDarkMode(): Boolean =
        runCatching { fastCache.getBoolean("dark_mode_enabled", false) }.getOrDefault(false)

    fun getCachedUserProfile(uid: String): UserProfile? {
        if (uid.isBlank()) return null
        val cachedUid = fastCache.getString("cached_profile_uid", null) ?: return null
        if (cachedUid != uid) return null
        val role = fastCache.getString("cached_profile_role", null) ?: return null
        val status = fastCache.getString("cached_profile_status", null) ?: return null
        return UserProfile(
            uid = cachedUid,
            displayName = fastCache.getString("cached_profile_name", "").orEmpty(),
            email = fastCache.getString("cached_profile_email", "").orEmpty(),
            role = role,
            requestedRole = fastCache.getString("cached_profile_req_role", role).orEmpty(),
            status = status,
            department = fastCache.getString("cached_profile_dept", "").orEmpty(),
            batch = fastCache.getString("cached_profile_batch", "").orEmpty(),
            serviceDepartment = fastCache.getString("cached_profile_service_dept", "").orEmpty(),
            responsibility = fastCache.getString("cached_profile_responsibility", "").orEmpty(),
            phone = fastCache.getString("cached_profile_phone", "").orEmpty(),
            sex = fastCache.getString("cached_profile_sex", "").orEmpty(),
            idNumber = fastCache.getString("cached_profile_id_num", "").orEmpty(),
            yenesehaAbat = fastCache.getString("cached_profile_yeneseha", "").orEmpty(),
            assignedGroup = fastCache.getString("cached_profile_group", "").orEmpty(),
            portalPasswordHash = fastCache.getString("cached_profile_pw_hash", "").orEmpty()
        )
    }

    fun saveCachedUserProfile(profile: UserProfile) {
        fastCache.edit()
            .putString("cached_profile_uid", profile.uid)
            .putString("cached_profile_name", profile.displayName)
            .putString("cached_profile_email", profile.email)
            .putString("cached_profile_role", profile.role)
            .putString("cached_profile_req_role", profile.requestedRole)
            .putString("cached_profile_status", profile.status)
            .putString("cached_profile_dept", profile.department)
            .putString("cached_profile_batch", profile.batch)
            .putString("cached_profile_service_dept", profile.serviceDepartment)
            .putString("cached_profile_responsibility", profile.responsibility)
            .putString("cached_profile_phone", profile.phone)
            .putString("cached_profile_sex", profile.sex)
            .putString("cached_profile_id_num", profile.idNumber)
            .putString("cached_profile_yeneseha", profile.yenesehaAbat)
            .putString("cached_profile_group", profile.assignedGroup)
            .putString("cached_profile_pw_hash", profile.portalPasswordHash)
            .apply()
    }

    fun clearCachedUserProfile() {
        fastCache.edit()
            .remove("cached_profile_uid")
            .remove("cached_profile_name")
            .remove("cached_profile_email")
            .remove("cached_profile_role")
            .remove("cached_profile_req_role")
            .remove("cached_profile_status")
            .remove("cached_profile_dept")
            .remove("cached_profile_batch")
            .remove("cached_profile_service_dept")
            .remove("cached_profile_responsibility")
            .remove("cached_profile_phone")
            .remove("cached_profile_sex")
            .remove("cached_profile_id_num")
            .remove("cached_profile_yeneseha")
            .remove("cached_profile_group")
            .remove("cached_profile_pw_hash")
            .apply()
    }

    // Default to Light Mode
    val darkModeFlow: Flow<Boolean> = appContext.wkuThemeDataStore.data
        .catch { err ->
            if (err is IOException) emit(emptyPreferences()) else throw err
        }
        .map { prefs ->
            val enabled = prefs[darkModeKey] ?: false
            if (fastCache.getBoolean("dark_mode_enabled", false) != enabled) {
                fastCache.edit().putBoolean("dark_mode_enabled", enabled).apply()
            }
            enabled
        }
        .flowOn(Dispatchers.IO)

    val rememberMeFlow: Flow<Boolean> = appContext.wkuThemeDataStore.data
        .catch { err -> if (err is IOException) emit(emptyPreferences()) else throw err }
        .map { prefs -> prefs[rememberMeKey] ?: true }

    val rememberedEmailFlow: Flow<String> = appContext.wkuThemeDataStore.data
        .catch { err -> if (err is IOException) emit(emptyPreferences()) else throw err }
        .map { prefs -> prefs[rememberedEmailKey] ?: "" }

    val portalUnlockedUidFlow: Flow<String> = appContext.wkuThemeDataStore.data
        .catch { err -> if (err is IOException) emit(emptyPreferences()) else throw err }
        .map { prefs -> prefs[portalUnlockedUidKey] ?: "" }

    suspend fun setDarkMode(enabled: Boolean) {
        fastCache.edit().putBoolean("dark_mode_enabled", enabled).apply()
        appContext.wkuThemeDataStore.edit { prefs ->
            prefs[darkModeKey] = enabled
        }
    }

    suspend fun setRememberMe(enabled: Boolean) {
        appContext.wkuThemeDataStore.edit { prefs ->
            prefs[rememberMeKey] = enabled
            if (!enabled) {
                prefs.remove(rememberedEmailKey)
                prefs.remove(portalUnlockedUidKey)
            }
        }
    }

    suspend fun setRememberedEmail(email: String) {
        appContext.wkuThemeDataStore.edit { prefs ->
            val trimmed = email.trim()
            if (trimmed.isBlank()) {
                prefs.remove(rememberedEmailKey)
            } else {
                prefs[rememberedEmailKey] = trimmed
            }
        }
    }

    suspend fun setPortalUnlockedUid(uid: String?) {
        appContext.wkuThemeDataStore.edit { prefs ->
            val trimmed = uid?.trim().orEmpty()
            if (trimmed.isBlank()) {
                prefs.remove(portalUnlockedUidKey)
            } else {
                prefs[portalUnlockedUidKey] = trimmed
            }
        }
    }
}
