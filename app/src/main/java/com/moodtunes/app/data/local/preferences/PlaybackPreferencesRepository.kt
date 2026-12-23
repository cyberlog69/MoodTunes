package com.moodtunes.app.data.local.preferences

import android.content.Context
import android.content.SharedPreferences
import com.moodtunes.app.data.local.db.SongJsonSerializer
import com.moodtunes.app.domain.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Last playback queue snapshot restored when the app process restarts. */
data class SavedPlaybackQueue(
    val songs: List<Song>,
    val index: Int,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: Int
)

/**
 * Persists playback-related settings (speed, crossfade, equalizer, audio effects, visualizer)
 * that should survive app restarts.
 */
@Singleton
class PlaybackPreferencesRepository @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("moodtunes_playback", Context.MODE_PRIVATE)

    var playbackSpeed: Float
        get() = prefs.getFloat("playback_speed", 1f)
        set(value) {
            prefs.edit().putFloat("playback_speed", value).apply()
        }

    var playbackPitch: Float
        get() = prefs.getFloat("playback_pitch", 1f)
        set(value) {
            prefs.edit().putFloat("playback_pitch", value).apply()
        }

    var crossfadeEnabled: Boolean
        get() = prefs.getBoolean("crossfade_enabled", false)
        set(value) {
            prefs.edit().putBoolean("crossfade_enabled", value).apply()
        }

    var crossfadeDurationMs: Int
        get() = prefs.getInt("crossfade_duration_ms", 1500)
        set(value) {
            prefs.edit().putInt("crossfade_duration_ms", value).apply()
        }

    var equalizerEnabled: Boolean
        get() = prefs.getBoolean("eq_enabled", false)
        set(value) {
            prefs.edit().putBoolean("eq_enabled", value).apply()
        }

    var bassBoostEnabled: Boolean
        get() = prefs.getBoolean("bass_boost_enabled", false)
        set(value) {
            prefs.edit().putBoolean("bass_boost_enabled", value).apply()
        }

    var bassBoostStrength: Short
        get() = prefs.getInt("bass_boost_strength", 0).toShort()
        set(value) {
            prefs.edit().putInt("bass_boost_strength", value.toInt()).apply()
        }

    var virtualizerEnabled: Boolean
        get() = prefs.getBoolean("virtualizer_enabled", false)
        set(value) {
            prefs.edit().putBoolean("virtualizer_enabled", value).apply()
        }

    var virtualizerStrength: Short
        get() = prefs.getInt("virtualizer_strength", 0).toShort()
        set(value) {
            prefs.edit().putInt("virtualizer_strength", value.toInt()).apply()
        }

    var reverbPreset: Short
        get() = prefs.getInt("reverb_preset", 0).toShort()
        set(value) {
            prefs.edit().putInt("reverb_preset", value.toInt()).apply()
        }

    private val _skipSilenceFlow = kotlinx.coroutines.flow.MutableStateFlow(prefs.getBoolean("skip_silence_enabled", false))
    val skipSilenceFlow: kotlinx.coroutines.flow.StateFlow<Boolean> = _skipSilenceFlow

    var skipSilenceEnabled: Boolean
        get() = prefs.getBoolean("skip_silence_enabled", false)
        set(value) {
            prefs.edit().putBoolean("skip_silence_enabled", value).apply()
            _skipSilenceFlow.value = value
        }

    var visualizerMode: Int
        get() = prefs.getInt("visualizer_mode", 1) // 0: OFF, 1: BARS, 2: PULSE_AURA, 3: PARTICLES
        set(value) {
            prefs.edit().putInt("visualizer_mode", value).apply()
        }

    var loudnessNormalizationEnabled: Boolean
        get() = prefs.getBoolean("loudness_normalization_enabled", false)
        set(value) {
            prefs.edit().putBoolean("loudness_normalization_enabled", value).apply()
        }

    var loudnessGainMb: Int
        get() = prefs.getInt("loudness_gain_mb", 300)
        set(value) {
            prefs.edit().putInt("loudness_gain_mb", value).apply()
        }

    var gaplessPlaybackEnabled: Boolean
        get() = prefs.getBoolean("gapless_playback_enabled", true)
        set(value) {
            prefs.edit().putBoolean("gapless_playback_enabled", value).apply()
        }

    var selectedPresetName: String
        get() = prefs.getString("selected_eq_preset", "Flat") ?: "Flat"
        set(value) {
            prefs.edit().putString("selected_eq_preset", value).apply()
        }

    fun saveEqualizerLevels(levels: List<Float>) {
        prefs.edit()
            .putString("eq_levels", levels.joinToString(",") { it.toString() })
            .apply()
    }

    fun loadEqualizerLevels(bandCount: Int): List<Float> {
        val raw = prefs.getString("eq_levels", "") ?: ""
        if (raw.isBlank()) return List(bandCount) { 0f }
        val parsed = raw.split(",").mapNotNull { it.toFloatOrNull() }
        return if (parsed.size == bandCount) parsed else List(bandCount) { 0f }
    }

    // ── Queue persistence ────────────────────────────────────────────────────

    fun savePlaybackQueue(
        songs: List<Song>,
        index: Int,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: Int
    ) {
        if (songs.isEmpty()) {
            clearSavedPlaybackQueue()
            return
        }
        val capped = songs.take(MAX_SAVED_QUEUE_SIZE)
        val safeIndex = index.coerceIn(0, capped.lastIndex)
        val json = JSONObject().apply {
            put("version", 1)
            put("songs", JSONArray().apply {
                capped.forEach { put(SongJsonSerializer.serialize(it)) }
            })
            put("index", safeIndex)
            put("positionMs", positionMs.coerceAtLeast(0L))
            put("shuffle", shuffleEnabled)
            put("repeatMode", repeatMode)
        }.toString()
        prefs.edit().putString(KEY_SAVED_QUEUE, json).apply()
    }

    fun loadPlaybackQueue(): SavedPlaybackQueue? = runCatching {
        val raw = prefs.getString(KEY_SAVED_QUEUE, null) ?: return null
        val json = JSONObject(raw)
        val array = json.optJSONArray("songs") ?: return null
        val songs = (0 until array.length()).mapNotNull { i ->
            SongJsonSerializer.deserialize(array.optString(i))
        }
        if (songs.isEmpty()) return null
        val index = json.optInt("index", 0).coerceIn(0, songs.lastIndex)
        SavedPlaybackQueue(
            songs = songs,
            index = index,
            positionMs = json.optLong("positionMs", 0L).coerceAtLeast(0L),
            shuffleEnabled = json.optBoolean("shuffle", false),
            repeatMode = json.optInt("repeatMode", 0)
        )
    }.getOrNull()

    fun clearSavedPlaybackQueue() {
        prefs.edit().remove(KEY_SAVED_QUEUE).apply()
    }

    private companion object {
        const val KEY_SAVED_QUEUE = "saved_queue"
        const val MAX_SAVED_QUEUE_SIZE = 200
    }
}
