package com.sonic.app

import android.content.*
import android.media.MediaPlayer
import android.media.audiofx.*
import androidx.compose.runtime.*

/** Bộ xử lý âm thanh dùng chung: gắn EQ/Bass/Loudness/Spatial vào mọi phiên phát nhạc. */
object Fx {
    private val chains = HashMap<Int, Array<AudioEffect?>>()
    var levels by mutableStateOf(listOf(0, 0, 0, 0, 0))
    var bass by mutableIntStateOf(0)
    var loud by mutableIntStateOf(0)
    var spatial by mutableIntStateOf(0)
    var preset by mutableStateOf("Cân bằng")
    var deviceName = ""
    var freqs = listOf(60, 230, 910, 3600, 14000)
    var lo = -1500
    var hi = 1500
    private lateinit var sp: SharedPreferences
    private var key = ""
    private var dev = ""
    private var defP = "Cân bằng"
    var slot by mutableStateOf("Hằng ngày")
    var slots by mutableStateOf(listOf("Hằng ngày", "Tập gym", "Xem phim"))
    private fun saveSlots() = sp.edit().putString("slots", slots.joinToString("|")).apply()
    fun addSlot(n: String) {
        val t = n.trim().take(16).replace("|", "")
        if (t.isEmpty() || t in slots) return
        slots = slots + t; saveSlots(); selectSlot(t)
    }
    fun delSlot(n: String) {
        if (slots.size < 2) return
        slots = slots - n; saveSlots()
        if (slot == n) { slot = slots[0]; if (dev.isNotEmpty()) load(dev, defP) }
    }
    fun selectSlot(s: String) { if (dev.isEmpty()) { slot = s; return }; save(); slot = s; load(dev, defP) }

    val PRESETS = mapOf(
        "Cân bằng" to listOf(0, 0, 0, 0, 0), "Bass mạnh" to listOf(7, 4, 0, -1, 1),
        "Giọng hát" to listOf(-2, 0, 4, 3, 0), "Treble sáng" to listOf(-1, 0, 1, 5, 7),
        "Đêm khuya" to listOf(2, 1, -1, -3, -4)
    )

    fun init(c: Context) {
        if (::sp.isInitialized) return
        sp = c.getSharedPreferences("sonic", 0)
        sp.getString("slots", null)?.let { slots = it.split("|") }
        val m = MediaPlayer()
        try {
            val e = Equalizer(0, m.audioSessionId)
            lo = e.bandLevelRange[0].toInt(); hi = e.bandLevelRange[1].toInt()
            freqs = (0 until e.numberOfBands.toInt()).map { e.getCenterFreq(it.toShort()) / 1000 }
            levels = List(freqs.size) { 0 }
            e.release()
        } catch (_: Exception) {}
        m.release()
    }

    fun attach(s: Int) {
        if (s <= 0 || chains.containsKey(s)) return
        try {
            val e = Equalizer(0, s).apply { enabled = true }
            val b = try { BassBoost(0, s).apply { enabled = true } } catch (_: Exception) { null }
            val l = try { LoudnessEnhancer(s).apply { enabled = true } } catch (_: Exception) { null }
            val v = try { Virtualizer(0, s).apply { enabled = true } } catch (_: Exception) { null }
            chains[s] = arrayOf(e, b, l, v); push()
        } catch (_: Exception) {}
    }

    fun release(s: Int) { chains.remove(s)?.forEach { it?.release() } }

    fun push() {
        chains.values.forEach { c ->
            try {
                val e = c[0] as Equalizer
                levels.forEachIndexed { i, v -> if (i < e.numberOfBands) e.setBandLevel(i.toShort(), v.toShort()) }
                (c[1] as? BassBoost)?.setStrength(bass.toShort())
                (c[2] as? LoudnessEnhancer)?.setTargetGain(loud)
                (c[3] as? Virtualizer)?.setStrength(spatial.toShort())
            } catch (_: Exception) {}
        }
    }

    fun setBand(i: Int, v: Int) { levels = levels.toMutableList().also { it[i] = v.coerceIn(lo, hi) }; preset = "Tùy chỉnh"; push() }
    fun setFx(b: Int = bass, l: Int = loud, s: Int = spatial) { bass = b; loud = l; spatial = s; push() }

    fun applyPreset(n: String) {
        val p = PRESETS[n] ?: return
        val k = freqs.size
        levels = List(k) { i ->
            val x = if (k == 1) 0f else i * 4f / (k - 1)
            val a = x.toInt().coerceAtMost(3); val f = x - a
            ((p[a] * (1 - f) + p[a + 1] * f) * 100).toInt().coerceIn(lo, hi)
        }
        preset = n; push()
    }

    fun save() { sp.edit().putString(key, "${levels.joinToString(",")};$bass;$loud;$spatial;$preset").apply() }

    fun load(name: String, def: String) {
        dev = name; defP = def; key = "p_${name}_$slot"
        sp.getString(key, null)?.let { s ->
            val p = s.split(";"); val l = p[0].split(",").map { it.toInt() }
            if (l.size == freqs.size) { levels = l; bass = p[1].toInt(); loud = p[2].toInt(); spatial = p[3].toInt(); preset = p[4]; push(); return }
        }
        bass = if (def == "Bass mạnh") 500 else 0; loud = 0; spatial = 0; applyPreset(def)
    }
}

/** Nhận tín hiệu từ Spotify, YouTube Music... để áp EQ lên chính app đó. */
class SessionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Fx.init(c)
        val s = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
        if (i.action == AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION) Fx.attach(s) else Fx.release(s)
    }
}
