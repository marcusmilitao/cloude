package br.com.acordazumbi

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast

/** Uma tela do app. [start]/[stop] acompanham a visibilidade e ligam e desligam sensores e animações. */
abstract class Screen(protected val app: MainActivity) {
    abstract val view: View
    open fun start() {}
    open fun stop() {}
    /** Saiu da pilha: hora de fechar conexões. */
    open fun closed() {}
    /** Devolve true se a tela tratou o botão voltar. */
    open fun onBack() = false
    /** Devolve true se o botão de volume serviu para outra coisa. */
    open fun onVolume() = false
}

class MainActivity : Activity() {
    lateinit var store: Store
    lateinit var feedback: Feedback
    lateinit var sensor: BladeSensor
    private lateinit var root: FrameLayout
    private val stack = ArrayDeque<Screen>()
    private var visible = false
    private var fullscreen = false
    private var photoFor: String? = null
    /** O aviso de segurança aparece uma vez a cada abertura do app. */
    var safetyShown = false
    private var locks = listOf<() -> Unit>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        feedback = Feedback(this, store)
        sensor = BladeSensor(this)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        photoFor = savedInstanceState?.getString("foto")
        if (photoFor == null) PhotoProvider.file(this).delete()
        root = FrameLayout(this).apply {
            setBackgroundColor(Palette.background)
            setOnApplyWindowInsetsListener { v, insets ->
                if (fullscreen) v.setPadding(0, 0, 0, 0)
                else if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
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
        stack.removeLast().closed()
        if (stack.isEmpty()) finish() else show()
    }

    fun replace(screen: Screen) {
        if (visible) stack.last().stop()
        stack.removeLast().closed()
        stack.addLast(screen)
        show()
    }

    val top get() = stack.last()

    private fun show() {
        root.removeAllViews()
        root.addView(stack.last().view, MATCH, MATCH)
        if (visible) stack.last().start()
    }

    /** Durante o jogo as barras do sistema somem, para a mão não acertar "voltar" nem "início". */
    fun playMode(on: Boolean, landscape: Boolean = false) {
        fullscreen = on
        requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 30) window.insetsController?.run {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (on) hide(WindowInsets.Type.systemBars()) else show(WindowInsets.Type.systemBars())
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (on) View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION else 0
        }
        root.requestApplyInsets()
    }

    /** Mantém o Wi-Fi acordado e rápido enquanto há conexão de jogo. */
    @Suppress("DEPRECATION")
    fun holdWifi(on: Boolean) {
        locks.forEach { it() }
        locks = emptyList()
        if (!on) return
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
        locks = listOfNotNull(
            runCatching {
                val fast = wifi.createWifiLock(if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF, "jogo")
                fast.acquire(); { if (fast.isHeld) fast.release() }
            }.getOrNull(),
            runCatching {
                val multicast = wifi.createMulticastLock("jogo")
                multicast.acquire(); { if (multicast.isHeld) multicast.release() }
            }.getOrNull(),
        )
    }

    fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    // --- foto do avatar ---

    fun takePhoto(player: Player) = askPhoto(player, Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        .putExtra(MediaStore.EXTRA_OUTPUT, PhotoProvider.uri)
        .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        .apply { clipData = android.content.ClipData.newRawUri("", PhotoProvider.uri) }, CAMERA)

    fun pickPhoto(player: Player) = askPhoto(player, Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
        .putExtra(Intent.EXTRA_LOCAL_ONLY, true), GALLERY)

    @Suppress("DEPRECATION")
    private fun askPhoto(player: Player, intent: Intent, code: Int) {
        photoFor = player.id
        try { startActivityForResult(intent, code) } catch (_: ActivityNotFoundException) { photoFor = null; toast("Nenhum app disponível para isso") }
    }

    @Deprecated("Sem AndroidX, este ainda é o caminho para todas as versões suportadas")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val player = store.players.find { it.id == photoFor }
        photoFor = null
        val uri: Uri? = if (code == CAMERA) PhotoProvider.uri else data?.data
        if (result == RESULT_OK && player != null && uri != null) {
            val photo = Photo.load(this, uri)
            if (photo == null) toast("Não consegui abrir essa foto") else open(CropScreen(this, player, photo))
        }
        PhotoProvider.file(this).delete()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("foto", photoFor)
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
        while (stack.isNotEmpty()) stack.removeLast().closed()
        sensor.stop()
        holdWifi(false)
        feedback.release()
        super.onDestroy()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val volume = e.keyCode == KeyEvent.KEYCODE_VOLUME_UP || e.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if (volume && stack.last().onVolume()) return true
        return super.dispatchKeyEvent(e)
    }

    @Deprecated("Sem AndroidX, este ainda é o caminho para todas as versões suportadas")
    override fun onBackPressed() {
        if (!stack.last().onBack()) close()
    }

    private companion object {
        const val CAMERA = 1
        const val GALLERY = 2
    }
}
