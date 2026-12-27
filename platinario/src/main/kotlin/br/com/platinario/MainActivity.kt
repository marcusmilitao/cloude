package br.com.platinario

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.concurrent.thread

private const val CASA = "platinario.local"
private const val ARQUIVO = 7

class MainActivity : Activity() {
    private lateinit var psn: Psn
    private lateinit var raiz: FrameLayout
    private lateinit var web: WebView
    private var login: View? = null
    private var escolha: ValueCallback<Array<Uri>>? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(estado: Bundle?) {
        super.onCreate(estado)
        psn = Psn(getSharedPreferences("psn", Context.MODE_PRIVATE))
        raiz = FrameLayout(this)
        raiz.setBackgroundColor(getColor(R.color.fundo))
        raiz.setOnApplyWindowInsetsListener { v, i ->
            if (Build.VERSION.SDK_INT >= 30) {
                val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                v.setPadding(b.left, b.top, b.right, b.bottom)
                WindowInsets.CONSUMED
            } else {
                @Suppress("DEPRECATION") v.setPadding(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom)
                @Suppress("DEPRECATION") i.consumeSystemWindowInsets()
            }
        }
        web = WebView(this)
        web.setBackgroundColor(getColor(R.color.fundo))
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.settings.textZoom = 100
        web.addJavascriptInterface(Ponte(), "Nativo")
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest) = if (r.url.host == CASA) atender(r.url) else null
            // A ponte só pode existir nas páginas do próprio app.
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = r.url.host != CASA
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(v: WebView, resposta: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                escolha?.onReceiveValue(null)
                escolha = resposta
                val i = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("video/*", "image/*"))
                return try { @Suppress("DEPRECATION") startActivityForResult(i, ARQUIVO); true } catch (e: Exception) { escolha = null; false }
            }
        }
        raiz.addView(web)
        setContentView(raiz)
        web.loadUrl("https://$CASA/index.html")
    }

    private fun resposta(status: Int, tipo: String, corpo: ByteArray, guarda: Boolean = false) = WebResourceResponse(
        tipo, "utf-8", status, if (status == 200) "OK" else "Erro",
        mapOf("Cache-Control" to if (guarda) "max-age=604800" else "no-store"), ByteArrayInputStream(corpo),
    )

    private fun atender(url: Uri): WebResourceResponse {
        val caminho = url.path.orEmpty().trimStart('/')
        return try {
            when {
                caminho.startsWith("psn/") -> {
                    val r = psn.ler(url.encodedPath!!.removePrefix("/psn/") + (url.encodedQuery?.let { "?$it" } ?: ""))
                    resposta(r.status, r.tipo, r.corpo)
                }
                caminho == "img" -> resposta(200, "image/*", imagem(url.getQueryParameter("u").orEmpty()), guarda = true)
                else -> resposta(200, tipoDe(caminho), assets.open("web/$caminho").use { it.readBytes() })
            }
        } catch (e: SemAcesso) { resposta(401, "text/plain", ByteArray(0))
        } catch (e: java.io.FileNotFoundException) { resposta(404, "text/plain", ByteArray(0))
        } catch (e: IOException) { resposta(503, "text/plain", ByteArray(0)) }
    }

    private fun tipoDe(nome: String) = when (nome.substringAfterLast('.')) {
        "html" -> "text/html"; "js" -> "text/javascript"; "css" -> "text/css"; "woff2" -> "font/woff2"; else -> "text/plain"
    }

    /** As imagens passam pelo app para o desenho poder ser exportado, e ficam em cache. */
    private fun imagem(url: String): ByteArray {
        if (!Psn.imagemPermitida(url)) throw java.io.FileNotFoundException()
        val nome = MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        val f = File(File(cacheDir, "imagens").apply { mkdirs() }, nome)
        if (f.exists()) return f.readBytes()
        val c = Psn.abrir(url)
        try {
            if (c.responseCode != 200) throw IOException("Imagem: ${c.responseCode}")
            val b = c.inputStream.use { it.readBytes() }
            val parte = File.createTempFile("img", null, f.parentFile)
            parte.writeBytes(b)
            parte.renameTo(f)
            return b
        } finally { c.disconnect() }
    }

    /* Login na página da Sony */

    @SuppressLint("SetJavaScriptEnabled")
    private fun abrirLogin() {
        if (login != null) return
        val sony = WebView(this)
        sony.settings.javaScriptEnabled = true
        sony.settings.domStorageEnabled = true
        CookieManager.getInstance().setAcceptThirdPartyCookies(sony, true)
        var retomou = false
        sony.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                val url = r.url.toString()
                if (url.startsWith(Psn.VOLTA)) {
                    val codigo = Psn.codigoDe(url)
                    if (codigo != null) concluir { psn.entrarComCodigo(codigo) } else dizer("A Sony não liberou o acesso. Tente \"Usar código\".")
                    return true
                }
                return r.url.scheme != "https"
            }
            override fun onPageFinished(v: WebView, url: String) {
                // Se a Sony terminar o login em outra página, retoma o pedido de acesso uma vez.
                val h = Uri.parse(url).host.orEmpty()
                val entrou = CookieManager.getInstance().getCookie("https://ca.account.sony.com").orEmpty().contains("npsso=")
                if (entrou && !retomou && (h == "www.playstation.com" || h == "store.playstation.com" || url.contains("/management"))) { retomou = true; v.loadUrl(psn.enderecoLogin) }
            }
        }
        val barra = LinearLayout(this)
        barra.gravity = Gravity.CENTER_VERTICAL
        barra.addView(Button(this).apply { text = "Voltar"; setOnClickListener { fecharLogin() } })
        barra.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        barra.addView(Button(this).apply { text = "Usar código"; setOnClickListener { pedirCodigo() } })
        val tela = LinearLayout(this)
        tela.orientation = LinearLayout.VERTICAL
        tela.setBackgroundColor(getColor(R.color.fundo))
        tela.addView(barra)
        tela.addView(sony, LinearLayout.LayoutParams(-1, 0, 1f))
        tela.tag = sony
        raiz.addView(tela)
        login = tela
        sony.loadUrl(psn.enderecoLogin)
    }

    private fun fecharLogin() {
        login?.let { raiz.removeView(it); (it.tag as WebView).destroy() }
        login = null
    }

    private fun pedirCodigo() {
        val campo = EditText(this).apply { hint = "Cole aqui"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
        AlertDialog.Builder(this)
            .setTitle("Entrar com código")
            .setMessage("1. No navegador, entre em playstation.com com sua conta.\n2. No mesmo navegador, abra a página do código.\n3. Copie o texto e cole aqui.\n\nEsse código dá acesso à sua conta. Não envie para ninguém.")
            .setView(campo)
            .setPositiveButton("Entrar") { _, _ ->
                val n = Psn.npssoDe(campo.text.toString())
                if (n == null) dizer("O código tem 64 letras e números. Copie de novo.") else concluir { psn.entrarComNpsso(n) }
            }
            .setNeutralButton("Abrir página") { _, _ ->
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://ca.account.sony.com/api/v1/ssocookie"))) } catch (e: Exception) { dizer("Nenhum navegador encontrado.") }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun concluir(entrar: () -> Unit) {
        thread {
            val erro = try { entrar(); null } catch (e: SemAcesso) { "A Sony recusou o código. Tente entrar de novo." } catch (e: Exception) { "Sem resposta da Sony. Confira a internet e tente de novo." }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (erro != null) dizer(erro) else { fecharLogin(); web.evaluateJavascript("aoEntrar()", null) }
            }
        }
    }

    private fun dizer(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    /** Funções que a página do app pode chamar. */
    inner class Ponte {
        @JavascriptInterface fun conectado() = psn.conectado
        @JavascriptInterface fun entrar() = runOnUiThread { abrirLogin() }
        @JavascriptInterface fun sair() {
            psn.sair()
            File(cacheDir, "imagens").deleteRecursively()
            File(cacheDir, "cartas").deleteRecursively()
            runOnUiThread { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush() }
        }
        @JavascriptInterface fun compartilhar(nome: String, tipo: String, base64: String) = tentar {
            val pasta = File(cacheDir, "cartas").apply { deleteRecursively(); mkdirs() }
            val f = File(pasta, File(nome).name).apply { writeBytes(Base64.decode(base64, Base64.DEFAULT)) }
            val uri = FileProvider.getUriForFile(this@MainActivity, "br.com.platinario.arquivos", f)
            val i = Intent(Intent.ACTION_SEND).setType(tipo).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            i.clipData = ClipData.newRawUri(null, uri)
            runOnUiThread { startActivity(Intent.createChooser(i, null)) }
        }
        @JavascriptInterface fun salvar(nome: String, tipo: String, base64: String): String {
            // Antes do Android 10, gravar na galeria exigiria permissão: abre o compartilhamento.
            if (Build.VERSION.SDK_INT < 29) return compartilhar(nome, tipo, base64)
            return tentar {
                val v = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, File(nome).name)
                    put(MediaStore.MediaColumns.MIME_TYPE, tipo)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, if (tipo.startsWith("video/")) "Movies/Platinário" else "Pictures/Platinário")
                }
                val uri = contentResolver.insert(if (tipo.startsWith("video/")) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: throw IOException()
                try { contentResolver.openOutputStream(uri)!!.use { it.write(Base64.decode(base64, Base64.DEFAULT)) } } catch (e: Exception) { contentResolver.delete(uri, null, null); throw e }
            }
        }
        private fun tentar(f: () -> Unit) = try { f(); "ok" } catch (e: Exception) { "erro" }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(pedido: Int, resultado: Int, dados: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(pedido, resultado, dados)
        if (pedido != ARQUIVO) return
        escolha?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultado, dados))
        escolha = null
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val l = login
        if (l != null) { val s = l.tag as WebView; if (s.canGoBack()) s.goBack() else fecharLogin(); return }
        web.evaluateJavascript("window.voltar ? voltar() : false") { if (it != "true") finish() }
    }

    override fun onDestroy() { fecharLogin(); web.destroy(); super.onDestroy() }
}
