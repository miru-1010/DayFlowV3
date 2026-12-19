package com.dayflow.app

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.dayflowDataStore: DataStore<Preferences> by preferencesDataStore(name = "dayflow_prefs")

/** DataStore 기반 설정 / 날씨 캐시 저장소. */
class DayflowPreferences(context: Context) {

    private val store: DataStore<Preferences> = context.applicationContext.dayflowDataStore

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val data: Flow<Preferences> = store.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val settings: Flow<AppSettings> = data.map { readSettings(it) }.distinctUntilChanged()

    val cachedWeather: Flow<WeatherSnapshot?> = data.map { prefs ->
        prefs[KEY_WEATHER]?.let { raw ->
            runCatching { json.decodeFromString(WeatherSnapshot.serializer(), raw) }.getOrNull()
        }
    }.distinctUntilChanged()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        store.edit { prefs ->
            val updated = transform(readSettings(prefs))
            writeSettings(prefs, updated)
        }
    }

    suspend fun saveWeatherCache(snapshot: WeatherSnapshot) {
        val raw = json.encodeToString(WeatherSnapshot.serializer(), snapshot)
        store.edit { prefs -> prefs[KEY_WEATHER] = raw }
    }

    suspend fun clearAll() {
        store.edit { it.clear() }
    }

    // ── 읽기/쓰기 ────────────────────────────────────────────

    private fun readSettings(p: Preferences): AppSettings {
        val d = AppSettings()
        return AppSettings(
            themeMode = p[KEY_THEME].toEnum(d.themeMode),
            accentPreset = p[KEY_ACCENT].toEnum(d.accentPreset),
            fontScale = (p[KEY_FONT_SCALE] ?: d.fontScale).coerceIn(0.8f, 1.5f),
            use24HourFormat = p[KEY_24H] ?: d.use24HourFormat,
            weekStartDay = (p[KEY_WEEK_START] ?: d.weekStartDay).coerceIn(1, 7),
            defaultLocation = p[KEY_LOCATION] ?: d.defaultLocation,
            homeWifiSsid = p[KEY_HOME_WIFI] ?: d.homeWifiSsid,
            morningBriefingMinute = (p[KEY_MORNING_MIN] ?: d.morningBriefingMinute).coerceIn(0, 1439),
            eveningBriefingMinute = (p[KEY_EVENING_MIN] ?: d.eveningBriefingMinute).coerceIn(0, 1439),
            morningBriefingEnabled = p[KEY_MORNING_ON] ?: d.morningBriefingEnabled,
            eveningBriefingEnabled = p[KEY_EVENING_ON] ?: d.eveningBriefingEnabled,
            dailyStudyGoalMinutes = (p[KEY_STUDY_GOAL] ?: d.dailyStudyGoalMinutes).coerceAtLeast(0),
            weatherAutoRefresh = p[KEY_WEATHER_AUTO] ?: d.weatherAutoRefresh,
            notificationsEnabled = p[KEY_NOTIFY] ?: d.notificationsEnabled
        )
    }

    private fun writeSettings(p: MutablePreferences, s: AppSettings) {
        p[KEY_THEME] = s.themeMode.name
        p[KEY_ACCENT] = s.accentPreset.name
        p[KEY_FONT_SCALE] = s.fontScale.coerceIn(0.8f, 1.5f)
        p[KEY_24H] = s.use24HourFormat
        p[KEY_WEEK_START] = s.weekStartDay.coerceIn(1, 7)
        p[KEY_LOCATION] = s.defaultLocation
        p[KEY_HOME_WIFI] = s.homeWifiSsid
        p[KEY_MORNING_MIN] = s.morningBriefingMinute.coerceIn(0, 1439)
        p[KEY_EVENING_MIN] = s.eveningBriefingMinute.coerceIn(0, 1439)
        p[KEY_MORNING_ON] = s.morningBriefingEnabled
        p[KEY_EVENING_ON] = s.eveningBriefingEnabled
        p[KEY_STUDY_GOAL] = s.dailyStudyGoalMinutes.coerceAtLeast(0)
        p[KEY_WEATHER_AUTO] = s.weatherAutoRefresh
        p[KEY_NOTIFY] = s.notificationsEnabled
    }

    private inline fun <reified E : Enum<E>> String?.toEnum(default: E): E =
        if (this == null) default else enumValues<E>().firstOrNull { it.name == this } ?: default

    private companion object {
        val KEY_THEME = stringPreferencesKey("theme_mode")
        val KEY_ACCENT = stringPreferencesKey("accent_preset")
        val KEY_FONT_SCALE = floatPreferencesKey("font_scale")
        val KEY_24H = booleanPreferencesKey("use_24h")
        val KEY_WEEK_START = intPreferencesKey("week_start_day")
        val KEY_LOCATION = stringPreferencesKey("default_location")
        val KEY_HOME_WIFI = stringPreferencesKey("home_wifi_ssid")
        val KEY_MORNING_MIN = intPreferencesKey("morning_briefing_minute")
        val KEY_EVENING_MIN = intPreferencesKey("evening_briefing_minute")
        val KEY_MORNING_ON = booleanPreferencesKey("morning_briefing_enabled")
        val KEY_EVENING_ON = booleanPreferencesKey("evening_briefing_enabled")
        val KEY_STUDY_GOAL = intPreferencesKey("daily_study_goal_minutes")
        val KEY_WEATHER_AUTO = booleanPreferencesKey("weather_auto_refresh")
        val KEY_NOTIFY = booleanPreferencesKey("notifications_enabled")
        val KEY_WEATHER = stringPreferencesKey("cached_weather_json")
    }
}
