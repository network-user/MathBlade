package com.mathblade.app

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.Locale

/** Separate settings store: "mathblade" DataStore in GameViewModel owns the save. */
private val Context.settingsDataStore by preferencesDataStore(name = "mathblade_settings")

enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    RU("ru"),
    EN("en");

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

enum class EffectsQuality(val id: String) {
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high");

    companion object {
        fun fromId(id: String?): EffectsQuality = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

data class GameSettingsState(
    val musicEnabled: Boolean = true,
    val sfxEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val effectsQuality: EffectsQuality = EffectsQuality.MEDIUM,
    val cameraShakeEnabled: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM
)

/**
 * Settings on DataStore: music, sounds, haptics, effects quality, camera
 * shake, language. The settings screen consumes this on the "juice"
 * stage; language is applied at process start (attachBaseContext).
 */
class SettingsRepository(private val context: Context) {

    val settings: Flow<GameSettingsState> = context.settingsDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            GameSettingsState(
                musicEnabled = prefs[KEY_MUSIC] ?: true,
                sfxEnabled = prefs[KEY_SFX] ?: true,
                hapticsEnabled = prefs[KEY_HAPTICS] ?: true,
                effectsQuality = EffectsQuality.fromId(prefs[KEY_EFFECTS_QUALITY]),
                cameraShakeEnabled = prefs[KEY_CAMERA_SHAKE] ?: true,
                language = AppLanguage.fromCode(prefs[KEY_LANGUAGE])
            )
        }

    suspend fun setMusic(enabled: Boolean) = editSetting { it[KEY_MUSIC] = enabled }
    suspend fun setSfx(enabled: Boolean) = editSetting { it[KEY_SFX] = enabled }
    suspend fun setHaptics(enabled: Boolean) = editSetting { it[KEY_HAPTICS] = enabled }
    suspend fun setCameraShake(enabled: Boolean) = editSetting { it[KEY_CAMERA_SHAKE] = enabled }
    suspend fun setEffectsQuality(quality: EffectsQuality) = editSetting { it[KEY_EFFECTS_QUALITY] = quality.id }
    suspend fun setLanguage(language: AppLanguage) = editSetting { it[KEY_LANGUAGE] = language.code }

    private suspend fun editSetting(transform: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsDataStore.edit(transform)
    }

    companion object {
        private val KEY_MUSIC = booleanPreferencesKey("music_enabled")
        private val KEY_SFX = booleanPreferencesKey("sfx_enabled")
        private val KEY_HAPTICS = booleanPreferencesKey("haptics_enabled")
        private val KEY_EFFECTS_QUALITY = stringPreferencesKey("effects_quality")
        private val KEY_CAMERA_SHAKE = booleanPreferencesKey("camera_shake_enabled")
        private val KEY_LANGUAGE = stringPreferencesKey("language")

        /**
         * Blocking read for the very early call path (attachBaseContext,
         * before any coroutine scope exists). The settings file is tiny;
         * a short timeout guards against a stale disk and falls back to
         * the system language. On the main thread this blocks only for
         * one small file read.
         */
        fun readLanguageBlocking(context: Context): AppLanguage {
            return try {
                val code = runBlocking(Dispatchers.IO) {
                    withTimeout(1000L) {
                        context.settingsDataStore.data.catch { emit(emptyPreferences()) }
                            .first()[KEY_LANGUAGE]
                    }
                }
                AppLanguage.fromCode(code)
            } catch (_: Exception) {
                AppLanguage.SYSTEM
            }
        }

        fun wrapLocale(context: Context, language: AppLanguage): Context {
            if (language == AppLanguage.SYSTEM) return context
            val configuration = context.resources.configuration
            configuration.setLocale(Locale(language.code))
            return context.createConfigurationContext(configuration)
        }
    }
}
