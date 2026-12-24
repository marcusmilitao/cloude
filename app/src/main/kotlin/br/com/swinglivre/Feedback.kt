package br.com.swinglivre

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import br.com.swinglivre.core.Shot
import br.com.swinglivre.core.Sport
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Som de impacto sintetizado, vibração e voz do treinador. */
class Feedback(private val context: Context, private val settings: Settings) {
    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    private val pool = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val hits = Sport.entries.associateWith { pool.load(wav(it).path, 1) }
    private var voiceReady = false
    private var pending: String? = null
    private lateinit var tts: TextToSpeech

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                voiceReady = tts.setLanguage(Locale.forLanguageTag("pt-BR")) >= TextToSpeech.LANG_AVAILABLE
                pending?.let(::say)
                pending = null
            }
        }
    }

    fun impact(shot: Shot) {
        if (settings.sound) {
            val power = ((shot.headKmh - 20) / 90).coerceIn(0.0, 1.0).toFloat()
            val volume = 0.45f + 0.55f * power
            pool.play(hits.getValue(settings.sport), volume, volume, 1, 0, 0.9f + 0.25f * power)
        }
        vibrator.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun say(text: String) {
        if (!settings.voice) return
        if (voiceReady) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "coach") else pending = text
    }

    fun hush() {
        pending = null
        tts.stop()
    }

    fun release() {
        tts.shutdown()
        pool.release()
    }

    private fun wav(sport: Sport): File {
        val (tone, decay) = when (sport) {
            Sport.TENNIS -> 520.0 to 38.0
            Sport.PADEL -> 330.0 to 48.0
            Sport.PICKLEBALL -> 1150.0 to 60.0
        }
        val rate = 44100
        val random = Random(7)
        val samples = ShortArray(rate / 5) {
            val t = it / rate.toDouble()
            val body = 0.6 * sin(2 * PI * tone * t) + 0.25 * sin(2 * PI * tone * 2.3 * t)
            val click = random.nextDouble(-1.0, 1.0) * exp(-t * 260)
            ((body * exp(-t * decay) + 0.6 * click).coerceIn(-1.0, 1.0) * 32000).toInt().toShort()
        }
        val size = samples.size * 2
        val buffer = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(size)
        samples.forEach(buffer::putShort)
        return File(context.cacheDir, "hit_${sport.name}.wav").apply { writeBytes(buffer.array()) }
    }
}
