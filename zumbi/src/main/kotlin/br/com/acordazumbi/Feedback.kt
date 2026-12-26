package br.com.acordazumbi

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import br.com.acordazumbi.core.BladeKind
import br.com.acordazumbi.core.Foe
import br.com.acordazumbi.core.GameEvent.Type
import br.com.acordazumbi.core.Mode
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Som da lâmina, vibração e voz, que saem do celular. A música e os acertos saem da tela do jogo. */
class Feedback(private val context: Context, private val store: Store) {
    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    private val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val swings = BladeKind.entries.associateWith { pool.load(wav(it).path, 1) }
    private var voiceReady = false
    private var pending: String? = null
    private var lastHint = 0L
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

    fun swing(kind: BladeKind, power: Double) {
        if (store.sound) pool.play(swings.getValue(kind), (0.5 + power / 2).toFloat(), (0.5 + power / 2).toFloat(), 1, 0, (0.9 + 0.3 * power).toFloat())
    }

    fun event(type: Type, value: Int = 0) {
        when (type) {
            Type.WAKE, Type.CRACK -> buzz(35)
            Type.BOSS_HIT -> buzz(70)
            Type.BLOCK -> buzz(60, 140)
            Type.BONK -> buzz(0, 25, 50, 25)
            Type.HURT -> buzz(250)
            Type.SPECIAL -> buzz(0, 60, 60, 60, 60, 160)
            else -> {}
        }
        when (type) {
            Type.READY_SPECIAL -> say("Alvorada pronta! Erga a espada!")
            Type.SPECIAL -> say("Alvorada!")
            Type.BOSS_THROW -> hint("Defenda!")
            Type.WAVE -> say("Onda $value!")
            Type.WIN -> say(if (value == 3) "Três estrelas! Todo mundo acordado!" else "Todo mundo acordado!")
            Type.LOSE -> say("Você cochilou! Vamos tentar de novo?")
            else -> {}
        }
    }

    fun mode(mode: Mode, title: String = "", foe: Foe? = null) {
        if (mode == Mode.READY) {
            val news = foe?.let { " Novidade: ${it.label}. ${it.hint}" } ?: ""
            say("$title.$news Aponte a espada para a tela e segure firme.")
        } else if (mode == Mode.PLAY) say("Acorda!")
    }

    /** Dica durante a ação: não repete em cima da anterior. */
    fun hint(text: String) {
        val now = System.currentTimeMillis()
        if (now - lastHint < 2500) return
        lastHint = now
        say(text)
    }

    fun say(text: String) {
        if (!store.voice) return
        if (voiceReady) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voz") else pending = text
    }

    fun hush() {
        pending = null
        tts.stop()
    }

    fun release() {
        tts.shutdown()
        pool.release()
    }

    private fun buzz(vararg pattern: Long) {
        if (!store.vibration) return
        vibrator.vibrate(if (pattern.size == 1) VibrationEffect.createOneShot(pattern[0], VibrationEffect.DEFAULT_AMPLITUDE)
            else VibrationEffect.createWaveform(if (pattern[0] == 0L) pattern else longArrayOf(0) + pattern, -1))
    }

    private fun wav(kind: BladeKind): File {
        val rate = 44100
        val random = Random(7)
        var low = 0.0
        val samples = ShortArray(rate * 3 / 10) {
            val t = it / rate.toDouble()
            val shape = sin(PI * (t / 0.3)).let { s -> s * s }
            low += (random.nextDouble(-1.0, 1.0) - low) * (0.08 + 0.3 * shape)
            val air = low * shape * 1.3
            val own = when (kind) {
                BladeKind.FIREFLY -> sin(2 * PI * 1568 * t) * exp(-t * 14) * 0.3
                BladeKind.COMET -> sin(2 * PI * (700 + 2600 * t) * t) * shape * 0.3
                BladeKind.THUNDER -> (if (sin(2 * PI * 95 * t) > 0.2) 1 else -1) * random.nextDouble() * shape * 0.4
                BladeKind.SPOON -> sin(2 * PI * 420 * t) * exp(-t * 45) * 0.9
            }
            ((air + own).coerceIn(-1.0, 1.0) * 30000).toInt().toShort()
        }
        val size = samples.size * 2
        val buffer = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray()).putInt(36 + size).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(size)
        samples.forEach(buffer::putShort)
        return File(context.cacheDir, "golpe_${kind.name}.wav").apply { writeBytes(buffer.array()) }
    }
}
