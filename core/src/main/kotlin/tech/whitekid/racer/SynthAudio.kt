package tech.whitekid.racer

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.AudioDevice
import kotlin.math.PI
import kotlin.math.sin

/** Tiny software synth: engine, nitro hiss, beeps, crash thump and a looping arcade tune. No audio files. */
class SynthAudio {
    @Volatile var rpmHz = 40f
    @Volatile var throttle = 0f
    @Volatile var nitro = false
    @Volatile var master = 0.8f
    @Volatile var musicOn = true
    @Volatile var engineOn = false
    @Volatile var skid = false
    @Volatile private var splashLeft = 0
    @Volatile private var glassLeft = 0
    @Volatile private var beepFreq = 0f
    @Volatile private var beepLeft = 0
    @Volatile private var thumpLeft = 0
    @Volatile private var running = true
    private var device: AudioDevice? = null
    private var thread: Thread? = null
    private val sr = 22050.0

    fun beep(freq: Float, seconds: Float) {
        beepFreq = freq
        beepLeft = (seconds * sr).toInt()
    }

    fun splash() {
        splashLeft = 9000
    }

    fun thump() {
        thumpLeft = 4000
    }

    /** Window cracking / shattering: bright noise burst plus a ringing tinkle. */
    fun glassBreak() {
        glassLeft = 16000
    }

    fun start() {
        try {
            device = Gdx.audio.newAudioDevice(22050, true)
        } catch (e: Throwable) {
            device = null
            return
        }
        val melody = doubleArrayOf(220.0, 261.6, 329.6, 392.0, 329.6, 261.6, 196.0, 261.6, 220.0, 293.7, 349.2, 440.0, 349.2, 293.7, 220.0, 293.7)
        val th = Thread {
            val buf = ShortArray(512)
            var ph1 = 0.0
            var ph2 = 0.0
            var bph = 0.0
            var mph = 0.0
            var noise = 1
            var ms = 0L
            var sph = 0.0
            var lp = 0.0
            var glp = 0.0
            var gph = 0.0
            val stepLen = (sr * 0.17).toLong()
            while (running) {
                val vol = master.toDouble()
                for (i in buf.indices) {
                    var s = 0.0
                    if (engineOn) {
                        val f = rpmHz.toDouble()
                        ph1 += f / sr
                        if (ph1 >= 1.0) ph1 -= 1.0
                        ph2 += f * 0.5 / sr
                        if (ph2 >= 1.0) ph2 -= 1.0
                        val saw = ph1 * 2.0 - 1.0
                        val sq = if (ph2 < 0.5) 0.4 else -0.4
                        s += (saw * 0.22 + sq * 0.15) * (0.5 + 0.5 * throttle)
                        if (nitro) {
                            noise = noise * 1103515245 + 12345
                            s += (((noise ushr 16) and 0x7fff) / 32768.0 - 0.5) * 0.3
                        }
                    }
                    if (beepLeft > 0) {
                        bph += beepFreq / sr
                        s += sin(2.0 * PI * bph) * 0.35
                        beepLeft--
                    }
                    if (thumpLeft > 0) {
                        noise = noise * 1103515245 + 12345
                        s += (((noise ushr 16) and 0x7fff) / 32768.0 - 0.5) * 1.2 * (thumpLeft / 4000.0)
                        thumpLeft--
                    }
                    if (skid && engineOn) {
                        noise = noise * 1103515245 + 12345
                        sph += 820.0 / sr
                        if (sph >= 1.0) sph -= 1.0
                        s += (((noise ushr 16) and 0x7fff) / 32768.0 - 0.5) * 0.12 + sin(2.0 * PI * sph) * 0.04
                    }
                    if (splashLeft > 0) {
                        noise = noise * 1103515245 + 12345
                        lp += ((((noise ushr 16) and 0x7fff) / 32768.0 - 0.5) - lp) * 0.15
                        s += lp * 1.6 * (splashLeft / 9000.0)
                        splashLeft--
                    }
                    if (glassLeft > 0) {
                        noise = noise * 1103515245 + 12345
                        val gn = (((noise ushr 16) and 0x7fff) / 32768.0 - 0.5)
                        val hp = gn - glp
                        glp += (gn - glp) * 0.5
                        val env = glassLeft / 16000.0
                        gph += (2400.0 + 1800.0 * sin(glassLeft * 0.01)) / sr
                        if (gph >= 1.0) gph -= 1.0
                        s += hp * 1.1 * env * env + sin(2.0 * PI * gph) * 0.12 * env
                        glassLeft--
                    }
                    if (musicOn) {
                        val step = ((ms / stepLen) % melody.size).toInt()
                        val within = (ms % stepLen).toDouble() / stepLen
                        mph += melody[step] / sr
                        if (mph >= 1.0) mph -= 1.0
                        val sqm = if (mph < 0.5) 1.0 else -1.0
                        s += sqm * 0.07 * (1.0 - within)
                    }
                    ms++
                    buf[i] = (s.coerceIn(-1.0, 1.0) * vol * 12000.0).toInt().toShort()
                }
                try {
                    device?.writeSamples(buf, 0, buf.size)
                } catch (e: Throwable) {
                    running = false
                }
            }
        }
        th.isDaemon = true
        th.start()
        thread = th
    }

    fun dispose() {
        running = false
        try {
            thread?.join(400)
        } catch (e: Throwable) {
        }
        try {
            device?.dispose()
        } catch (e: Throwable) {
        }
    }
}
