package com.ivangames.frontline

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

object Cfg {
    var vol = 3
    val vols = floatArrayOf(0f, 0.33f, 0.66f, 1f)

    fun load(c: Context) {
        vol = c.getSharedPreferences("frontline", Context.MODE_PRIVATE).getInt("vol", 3).coerceIn(0, 3)
    }

    fun nextVol(c: Context) {
        vol = (vol + 1) % 4
        c.getSharedPreferences("frontline", Context.MODE_PRIVATE).edit().putInt("vol", vol).apply()
    }

    fun volLabel(): String = "ЗВУК: " + (vols[vol] * 100f).roundToInt() + "%"
}

object Snd {
    const val SHOT = 0
    const val BOOM = 1
    const val HIT = 2
    const val CLICK = 3
    const val PICKUP = 4
    private const val SR = 22050
    private const val N = 5
    private val rnd = Random(5)
    private var pool: SoundPool? = null
    private val ids = IntArray(N)
    private var inited = false

    fun init(ctx: Context) {
        if (inited) return
        inited = true
        Cfg.load(ctx)
        val sp = SoundPool.Builder()
            .setMaxStreams(12)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            ).build()
        pool = sp
        val dir = ctx.cacheDir
        val t = Thread {
            for (k in 0 until N) {
                try {
                    val f = File(dir, "tsnd" + k + ".wav")
                    writeWav(f, gen(k))
                    ids[k] = sp.load(f.absolutePath, 1)
                } catch (e: Exception) { }
            }
        }
        t.isDaemon = true
        t.start()
    }

    fun play(id: Int, v: Float, rate: Float = 1f) {
        val sp = pool ?: return
        val vv = (v * Cfg.vols[Cfg.vol]).coerceAtMost(1f)
        if (vv <= 0.01f || ids[id] == 0) return
        sp.play(ids[id], vv, vv, 1, 0, rate)
    }

    private fun nz(): Float = rnd.nextFloat() * 2f - 1f

    private fun mk(sec: Float, fn: (Float) -> Float): ShortArray {
        val n = (SR * sec).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i / SR.toFloat()
            var v = fn(t) * 0.9f
            if (i < 40) v *= i / 40f
            if (i > n - 40) v *= (n - i) / 40f
            out[i] = (v.coerceIn(-1f, 1f) * 32000f).toInt().toShort()
        }
        return out
    }

    private fun gen(k: Int): ShortArray {
        val tp = 2f * PI_F
        return when (k) {
            SHOT -> {
                var y = 0f
                mk(0.55f) { t -> y += 0.3f * (nz() - y); y * 3f * exp(-t * 16f) + sin(tp * 62f * t) * exp(-t * 9f) + sin(tp * 120f * t) * exp(-t * 22f) * 0.6f }
            }
            BOOM -> {
                var y = 0f
                mk(0.9f) { t -> y += 0.12f * (nz() - y); y * 6f * exp(-t * 5f) + sin(tp * 48f * t) * exp(-t * 4f) }
            }
            HIT -> mk(0.22f) { t -> sin(tp * 420f * t) * exp(-t * 32f) + sin(tp * 890f * t) * exp(-t * 48f) * 0.5f + nz() * exp(-t * 80f) * 0.4f }
            CLICK -> mk(0.05f) { t -> sin(tp * 1200f * t) * exp(-t * 90f) * 0.7f }
            else -> mk(0.2f) { t ->
                val u = if (t < 0.1f) t else t - 0.1f
                sin(tp * (if (t < 0.1f) 660f else 990f) * t) * exp(-u * 18f) * 0.6f
            }
        }
    }

    private fun writeWav(f: File, d: ShortArray) {
        val n = d.size * 2
        val b = ByteBuffer.allocate(44 + n).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray())
        b.putInt(36 + n)
        b.put("WAVE".toByteArray())
        b.put("fmt ".toByteArray())
        b.putInt(16)
        b.putShort(1)
        b.putShort(1)
        b.putInt(SR)
        b.putInt(SR * 2)
        b.putShort(2)
        b.putShort(16)
        b.put("data".toByteArray())
        b.putInt(n)
        for (s in d) b.putShort(s)
        FileOutputStream(f).use { it.write(b.array()) }
    }
}
