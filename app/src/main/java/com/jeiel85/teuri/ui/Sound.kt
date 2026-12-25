package com.jeiel85.teuri.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** What the room asks to hear. The screen knows only this, so that it can be drawn where nothing can sound (the previews). */
interface Sounds {
    /** An ornament of a kind is hung. */
    fun hang(kind: Int)
    /** A star goes onto the tip. */
    fun top()
    /** An ornament is taken off. */
    fun off()
    /** The lights go on or off. */
    fun lights(on: Boolean)
    /** The tree holds no more. */
    fun full()
}

/** Small sounds made here instead of shipped as files. */
class Sound(context: Context) : Sounds {
    var on = true
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val dir = context.cacheDir
    private val tings = arrayOfNulls<Int>(5)
    @Volatile private var crown: Int? = null
    @Volatile private var pop: Int? = null
    @Volatile private var up: Int? = null
    @Volatile private var down: Int? = null
    @Volatile private var knock: Int? = null

    init {
        // Making the waves takes a moment on a slow phone, so the game starts without waiting for them.
        thread(name = "sound", priority = Thread.MIN_PRIORITY) {
            /** A small glass bell. */
            fun note(t: Double, at: Double, pitch: Double) = if (t < at) 0.0 else (t - at).let { d -> (sin(2 * PI * pitch * d) + .35 * sin(2 * PI * pitch * 2.76 * d) * exp(-9 * d)) * exp(-6 * d) * (d / .003).coerceAtMost(1.0) }
            // Hanging: one note of five, by the kind of ornament.
            for ((n, pitch) in listOf(523.3, 587.3, 659.3, 784.0, 880.0).withIndex()) tings[n] = load("ting$n-v1", .6) { t -> note(t, 0.0, pitch) * .3 }
            // The star on the tip: four notes going up.
            crown = load("crown-v1", 1.3) { t -> (note(t, 0.0, 1046.5) + note(t, .09, 1318.5) + note(t, .18, 1568.0) + note(t, .27, 2093.0)) * .2 }
            // Taken off: a soft drop.
            pop = load("pop-v1", .18) { t -> sin(2 * PI * (520 - 1500 * t) * t) * exp(-24 * t) * (t / .003).coerceAtMost(1.0) * .4 }
            // The lights: two notes up for on, down for off.
            up = load("up-v1", .8) { t -> (note(t, 0.0, 659.3) + note(t, .1, 987.8)) * .24 }
            down = load("down-v1", .8) { t -> (note(t, 0.0, 987.8) + note(t, .1, 659.3)) * .2 }
            // Full: a dull knock.
            knock = load("knock-v1", .2) { t -> sin(2 * PI * 170 * t) * exp(-26 * t) * (t / .003).coerceAtMost(1.0) * .5 }
        }
    }

    override fun hang(kind: Int) = play(tings[kind % tings.size], .55f)
    override fun top() = play(crown, .6f)
    override fun off() = play(pop, .5f)
    override fun lights(on: Boolean) = play(if (on) up else down, .55f)
    override fun full() = play(knock, .6f)
    fun release() = pool.release()

    private fun play(id: Int?, volume: Float) { if (on && id != null) pool.play(id, volume, volume, 1, 0, 1f) }

    private fun load(name: String, seconds: Double, wave: (Double) -> Double): Int? = try {
        val file = File(dir, "$name.wav"); val n = (RATE * seconds).toInt()
        // Written once and kept; a half-written file from a killed app never gets the final name.
        if (!file.exists()) {
            val part = File.createTempFile(name, ".part", dir)
            DataOutputStream(part.outputStream().buffered()).use { o ->
                fun le(v: Int, bytes: Int) = repeat(bytes) { o.write(v shr (8 * it)) }
                o.writeBytes("RIFF"); le(36 + n * 2, 4); o.writeBytes("WAVEfmt "); le(16, 4); le(1, 2); le(1, 2); le(RATE, 4); le(RATE * 2, 4); le(2, 2); le(16, 2); o.writeBytes("data"); le(n * 2, 4)
                for (i in 0 until n) le((wave(i / RATE.toDouble()).coerceIn(-1.0, 1.0) * ((n - i) / 1500.0).coerceAtMost(1.0) * 32000).toInt(), 2)
            }
            if (!part.renameTo(file)) throw IOException("cannot rename $part")
        }
        pool.load(file.path, 1)
    } catch (e: IOException) { Log.w("Teuri", "no sound: $name could not be written", e); null }

    private companion object { const val RATE = 22050 }
}
