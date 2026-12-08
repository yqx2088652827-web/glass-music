package com.yinyue.music.data.settings

import android.content.Context

enum class ThemeMode { System, Light, Dark }

data class AppSettings(
    val onboardingCompleted: Boolean = false,
    val minDurationSeconds: Int = 30,
    val includeShortAudio: Boolean = false,
    val cloudMatchingEnabled: Boolean = false,
    val wifiOnly: Boolean = true,
    val autoFetchLyrics: Boolean = true,
    val gaplessPlayback: Boolean = true,
    val crossfadeSeconds: Int = 0,
    val ignoredFolderKeys: Set<String> = emptySet(),
    val themeMode: ThemeMode = ThemeMode.System,
    val nickname: String = "",
    val avatarPath: String? = null,
)

class SettingsRepository(context: Context) {

    private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        onboardingCompleted = preferences.getBoolean(KEY_ONBOARDING, false),
        minDurationSeconds = preferences.getInt(KEY_MIN_DURATION, 30),
        includeShortAudio = preferences.getBoolean(KEY_INCLUDE_SHORT, false),
        cloudMatchingEnabled = preferences.getBoolean(KEY_CLOUD_MATCHING, false),
        wifiOnly = preferences.getBoolean(KEY_WIFI_ONLY, true),
        autoFetchLyrics = preferences.getBoolean(KEY_AUTO_LYRICS, true),
        gaplessPlayback = preferences.getBoolean(KEY_GAPLESS, true),
        crossfadeSeconds = preferences.getInt(KEY_CROSSFADE, 0),
        ignoredFolderKeys = preferences.getStringSet(KEY_IGNORED_FOLDERS, emptySet())
            ?.toSet()
            .orEmpty(),
        themeMode = runCatching {
            ThemeMode.valueOf(preferences.getString(KEY_THEME_MODE, ThemeMode.System.name).orEmpty())
        }.getOrDefault(ThemeMode.System),
        nickname = preferences.getString(KEY_NICKNAME, "").orEmpty(),
        avatarPath = preferences.getString(KEY_AVATAR_PATH, null),
    )

    fun save(settings: AppSettings) {
        preferences.edit()
            .putBoolean(KEY_ONBOARDING, settings.onboardingCompleted)
            .putInt(KEY_MIN_DURATION, settings.minDurationSeconds)
            .putBoolean(KEY_INCLUDE_SHORT, settings.includeShortAudio)
            .putBoolean(KEY_CLOUD_MATCHING, settings.cloudMatchingEnabled)
            .putBoolean(KEY_WIFI_ONLY, settings.wifiOnly)
            .putBoolean(KEY_AUTO_LYRICS, settings.autoFetchLyrics)
            .putBoolean(KEY_GAPLESS, settings.gaplessPlayback)
            .putInt(KEY_CROSSFADE, settings.crossfadeSeconds)
            .putStringSet(KEY_IGNORED_FOLDERS, settings.ignoredFolderKeys)
            .putString(KEY_THEME_MODE, settings.themeMode.name)
            .putString(KEY_NICKNAME, settings.nickname)
            .apply {
                if (settings.avatarPath == null) remove(KEY_AVATAR_PATH)
                else putString(KEY_AVATAR_PATH, settings.avatarPath)
            }
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "music_settings"
        const val KEY_ONBOARDING = "onboarding_completed"
        const val KEY_MIN_DURATION = "min_duration"
        const val KEY_INCLUDE_SHORT = "include_short"
        const val KEY_CLOUD_MATCHING = "cloud_matching"
        const val KEY_WIFI_ONLY = "wifi_only"
        const val KEY_AUTO_LYRICS = "auto_lyrics"
        const val KEY_GAPLESS = "gapless"
        const val KEY_CROSSFADE = "crossfade_seconds"
        const val KEY_IGNORED_FOLDERS = "ignored_folder_keys"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_NICKNAME = "nickname"
        const val KEY_AVATAR_PATH = "avatar_path"
    }
}
