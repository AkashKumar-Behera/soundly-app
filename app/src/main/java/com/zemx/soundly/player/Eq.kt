package com.zemx.soundly.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import androidx.media3.exoplayer.ExoPlayer
import com.zemx.soundly.data.Session

/** Android's audio effects on the player's audio session: presets, band sliders, bass boost and loudness. Settings are saved per device. */
class Eq(private val exo: ExoPlayer, private val session: Session) {
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var loud: LoudnessEnhancer? = null

    val available get() = eq != null
    val bands: Int get() = eq?.numberOfBands?.toInt() ?: 0
    val minLevel: Int get() = eq?.bandLevelRange?.get(0)?.toInt() ?: -1500
    val maxLevel: Int get() = eq?.bandLevelRange?.get(1)?.toInt() ?: 1500
    fun centerHz(band: Int): Int = (eq?.getCenterFreq(band.toShort()) ?: 0) / 1000
    val presets: List<String> get() = eq?.let { e -> (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) } }.orEmpty()

    init {
        exo.addListener(object : androidx.media3.common.Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) { attach(audioSessionId) }
        })
        attach(exo.audioSessionId)
    }

    private fun attach(id: Int) {
        if (id == 0) return
        release()
        runCatching {
            eq = Equalizer(0, id)
            bass = BassBoost(0, id)
            loud = LoudnessEnhancer(id)
        }
        apply()
    }

    private fun release() { runCatching { eq?.release(); bass?.release(); loud?.release() }; eq = null; bass = null; loud = null }

    fun levels(): List<Int> {
        val e = eq ?: return emptyList()
        val saved = session.eqLevels.split(",").mapNotNull { it.toIntOrNull() }
        return (0 until e.numberOfBands).map { saved.getOrNull(it) ?: e.getBandLevel(it.toShort()).toInt() }
    }

    /** Re-apply the saved state to the effects. */
    fun apply() {
        val e = eq ?: return
        val on = session.eqPreset != "off"
        runCatching {
            e.enabled = on
            if (on) levels().forEachIndexed { i, l -> e.setBandLevel(i.toShort(), l.coerceIn(minLevel, maxLevel).toShort()) }
            bass?.apply { enabled = session.eqBass > 0; if (session.eqBass > 0) setStrength(session.eqBass.toShort()) }
            loud?.apply { enabled = session.eqLoud > 0; setTargetGain(session.eqLoud) }
        }
    }

    fun off() { session.eqPreset = "off"; apply() }

    fun usePreset(name: String) {
        val e = eq ?: return
        val i = presets.indexOf(name); if (i < 0) return
        runCatching { e.usePreset(i.toShort()) }
        session.eqPreset = name
        session.eqLevels = (0 until e.numberOfBands).joinToString(",") { e.getBandLevel(it.toShort()).toString() }
        apply()
    }

    fun setBand(band: Int, level: Int) {
        val cur = levels().toMutableList(); if (band !in cur.indices) return
        cur[band] = level
        session.eqLevels = cur.joinToString(","); session.eqPreset = "Custom"
        apply()
    }

    fun setBass(v: Int) { session.eqBass = v; if (session.eqPreset == "off") session.eqPreset = "Custom"; apply() }
    fun setLoud(v: Int) { session.eqLoud = v; if (session.eqPreset == "off") session.eqPreset = "Custom"; apply() }
}
