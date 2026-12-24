package br.com.swinglivre

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.FrameLayout
import br.com.swinglivre.core.Shot
import br.com.swinglivre.core.Swing

/** Uma tela do app. [start]/[stop] acompanham a visibilidade e devem ligar e desligar sensores e animações. */
abstract class Screen(protected val app: MainActivity) {
    abstract val view: View
    open fun start() {}
    open fun stop() {}
    /** Devolve true se a tela tratou o botão voltar. */
    open fun onBack() = false
}

class MainActivity : Activity() {
    lateinit var settings: Settings
    lateinit var history: History
    lateinit var feedback: Feedback
    lateinit var sensor: SwingSensor
    private lateinit var root: FrameLayout
    private val stack = ArrayDeque<Screen>()
    private var visible = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        history = History(this)
        feedback = Feedback(this, settings)
        sensor = SwingSensor(this)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        root = FrameLayout(this).apply {
            setBackgroundColor(Palette.background)
            setOnApplyWindowInsetsListener { v, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        setContentView(root)
        open(HomeScreen(this))
    }

    fun open(screen: Screen) {
        if (visible) stack.lastOrNull()?.stop()
        stack.addLast(screen)
        show()
    }

    fun close() {
        if (visible) stack.last().stop()
        stack.removeLast()
        if (stack.isEmpty()) finish() else show()
    }

    fun replace(screen: Screen) {
        if (visible) stack.last().stop()
        stack.removeLast()
        stack.addLast(screen)
        show()
    }

    private fun show() {
        root.removeAllViews()
        root.addView(stack.last().view, MATCH, MATCH)
        if (visible) stack.last().start()
    }

    /** Liga a detecção: som no impacto, registro no histórico e aviso à tela. */
    fun listen(onSwing: (Swing) -> Unit = {}, onShot: (Shot) -> Unit) {
        val sport = settings.sport
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        sensor.start(settings.swingConfig(), feedback::impact, { history.add(sport, it); onShot(it) }, onSwing)
    }

    fun stopListening() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        sensor.stop()
    }

    override fun onResume() {
        super.onResume()
        visible = true
        stack.last().start()
    }

    override fun onPause() {
        visible = false
        stack.lastOrNull()?.stop()
        super.onPause()
    }

    override fun onDestroy() {
        feedback.release()
        history.close()
        super.onDestroy()
    }

    @Deprecated("Sem AndroidX, este ainda é o caminho para todas as versões suportadas")
    override fun onBackPressed() {
        if (!stack.last().onBack()) close()
    }
}
