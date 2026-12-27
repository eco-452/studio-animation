package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.SoundEffectType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

object SoundEffectEngine {
    const val SAMPLE_RATE = 44100
    private val cache = ConcurrentHashMap<SoundEffectType, ShortArray>()

    fun getPcm(type: SoundEffectType): ShortArray =
        cache.getOrPut(type) { synthesize(type) }

    fun play(type: SoundEffectType, scope: CoroutineScope) {
        scope.launch(Dispatchers.Default) {
            runCatching {
                val pcm = getPcm(type)
                val byteSize = pcm.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(byteSize, AudioTrack.getMinBufferSize(
                        SAMPLE_RATE,
                        AudioFormat.CHANNEL_OUT_MONO,
                        AudioFormat.ENCODING_PCM_16BIT
                    )))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                kotlinx.coroutines.delay(type.durationMs + 80L)
                track.stop()
                track.release()
            }
        }
    }

    private fun synthesize(type: SoundEffectType): ShortArray {
        val count = ((SAMPLE_RATE * type.durationMs) / 1000L).toInt().coerceAtLeast(100)
        val out = ShortArray(count)
        val rand = Random(42)

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val norm = i.toDouble() / count
            val sample: Double = when (type) {
                SoundEffectType.POP -> {
                    val freq = 220.0 + norm * 640.0
                    val env = exp(-t * 22.0) * sin(norm * PI)
                    sin(2 * PI * freq * t) * env * 0.9
                }
                SoundEffectType.BOING -> {
                    val freq = 190.0 + sin(t * 28.0) * 140.0 + norm * 160.0
                    val env = exp(-t * 4.2)
                    sin(2 * PI * freq * t) * env * 0.78
                }
                SoundEffectType.DRUM -> {
                    // Ba-dum-tss comedy drum hit
                    val s1 = if (t < 0.18) {
                        val lt = t
                        sin(2 * PI * (120.0 * exp(-lt * 8.0) + 48.0) * lt) * exp(-lt * 10.0)
                    } else 0.0
                    val s2 = if (t in 0.18..0.38) {
                        val lt = t - 0.18
                        sin(2 * PI * (95.0 * exp(-lt * 7.0) + 42.0) * lt) * exp(-lt * 8.0)
                    } else 0.0
                    val tss = if (t > 0.34) {
                        val lt = t - 0.34
                        (rand.nextDouble() * 2.0 - 1.0) * exp(-lt * 9.0) * 0.45
                    } else 0.0
                    (s1 + s2 + tss) * 0.85
                }
                SoundEffectType.CLAP -> {
                    val burst = ((i % 4600) / 4600.0)
                    val env = if (norm < 0.85) exp(-burst * 14.0) else exp(-(norm - 0.85) * 18.0)
                    val noise = rand.nextDouble() * 2.0 - 1.0
                    noise * env * 0.65
                }
                SoundEffectType.WHISTLE -> {
                    val freq = if (norm < 0.5) 750.0 + norm * 1800.0 else 1650.0 - (norm - 0.5) * 1500.0
                    val env = sin(norm * PI)
                    sin(2 * PI * freq * t) * env * 0.62
                }
                SoundEffectType.LAUGH -> {
                    // Playful bouncing chuckle cadence
                    val pulse = sin(2 * PI * 6.5 * t).coerceAtLeast(0.0)
                    val freq = 380.0 + 180.0 * pulse - norm * 90.0
                    val env = pulse * (1.0 - norm * 0.4)
                    (sin(2 * PI * freq * t) + 0.35 * sin(4 * PI * freq * t)) * env * 0.52
                }
                SoundEffectType.BELL -> {
                    val env = exp(-t * 4.5)
                    (sin(2 * PI * 880.0 * t) + 0.5 * sin(2 * PI * 1760.0 * t) + 0.25 * sin(2 * PI * 2640.0 * t)) * env * 0.45
                }
                SoundEffectType.HORN -> {
                    val env = (if (norm < 0.08) norm / 0.08 else if (norm > 0.88) (1.0 - norm) / 0.12 else 1.0)
                    val sq = sin(2 * PI * 320.0 * t) + 0.45 * sin(2 * PI * 410.0 * t) + 0.2 * sin(2 * PI * 640.0 * t)
                    sq * env * 0.45
                }
                SoundEffectType.SAD_TROMBONE -> {
                    val freq = when {
                        t < 0.30 -> 311.13 // D#4
                        t < 0.60 -> 293.66 // D4
                        t < 0.90 -> 277.18 // C#4
                        else -> 261.63 - (t - 0.90) * 16.0 // C4 slide down
                    }
                    val vib = if (t >= 0.90) sin(2 * PI * 6.5 * t) * 5.0 else 0.0
                    val env = if (t > 1.15) ((1.30 - t) / 0.15).coerceIn(0.0, 1.0) else 0.85
                    val wave = sin(2 * PI * (freq + vib) * t) + 0.4 * sin(4 * PI * (freq + vib) * t)
                    wave * env * 0.50
                }
            }
            out[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        return out
    }
}
