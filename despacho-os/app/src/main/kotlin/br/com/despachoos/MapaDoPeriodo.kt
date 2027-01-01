package br.com.despachoos

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.content.FileProvider
import java.io.File
import kotlin.math.hypot

/** Imagem com os pontos das ocorrências. [semPosicao]: endereços que não foram localizados e ficaram de fora. */
class MapaDoPeriodo(val imagem: Bitmap, val noMapa: Int, val aproximadas: Int, val semPosicao: Int)

private const val LADO = 1440
private const val TOPO = 150
private const val RODAPE = 190
private const val VERDE = 0xFF2E7D32.toInt()
private const val LARANJA = 0xFFEF6C00.toInt()
private const val CINZA = 0xFF78909C.toInt()
private const val VERMELHO = 0xFFC62828.toInt()

private class Marca(var x: Float, var y: Float, val ordens: MutableList<Ordem>)

/** Desenha tudo no celular, sem internet. A imagem não leva endereço, nome nem telefone. Chame fora da tela principal. */
fun desenharMapa(ordens: List<Ordem>, titulo: String, mapa: Mapa): MapaDoPeriodo? {
    val achadas = ordens.mapNotNull { o -> mapa.localizar(o.endereco, o.bairro)?.let { o to it } }
    if (achadas.isEmpty()) return null
    val lats = achadas.map { it.second.lat }; val lons = achadas.map { it.second.lon }
    val meioLat = (lats.min() + lats.max()) / 2; val meioLon = (lons.min() + lons.max()) / 2
    val largura = maxOf(5.0, (lats.max() - lats.min()) * 111.2 * 1.2, (lons.max() - lons.min()) * 96.3 * 1.2) // km
    val escala = LADO / largura
    fun x(l: Lugar) = (LADO / 2 + (l.lon - meioLon) * 96.3 * escala).toFloat()
    fun y(l: Lugar) = (TOPO + LADO / 2 - (l.lat - meioLat) * 111.2 * escala).toFloat()

    val b = Bitmap.createBitmap(LADO, TOPO + LADO + RODAPE, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    fun texto(t: String, tx: Float, ty: Float, tam: Float, cor: Int, negrito: Boolean = false, centro: Boolean = false) {
        p.style = Paint.Style.FILL; p.color = cor; p.textSize = tam; p.textAlign = if (centro) Paint.Align.CENTER else Paint.Align.LEFT
        p.typeface = if (negrito) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        c.drawText(t, tx, ty, p)
    }
    c.drawColor(Color.WHITE)
    c.save(); c.clipRect(0, TOPO, LADO, TOPO + LADO)
    c.drawColor(0xFFF1F4F5.toInt())
    p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.color = 0xFFBCC8CE.toInt(); p.strokeWidth = (escala / 45).toFloat().coerceIn(1.5f, 6f)
    for ((u, v) in mapa.tracos) c.drawLine(x(u), y(u), x(v), y(v), p)
    // Nome de bairro só onde cabe sem cobrir outro.
    val ocupados = mutableListOf<FloatArray>()
    for ((nome, l) in mapa.nomesDosBairros) {
        p.textSize = 26f; p.typeface = Typeface.DEFAULT_BOLD
        val meia = p.measureText(nome) / 2; val cx = x(l); val cy = y(l)
        if (cx - meia < 8 || cx + meia > LADO - 8 || cy < TOPO + 30 || cy > TOPO + LADO - 10 || ocupados.any { Math.abs(it[0] - cx) < it[2] + meia + 14 && Math.abs(it[1] - cy) < 38 }) continue
        ocupados += floatArrayOf(cx, cy, meia)
        p.style = Paint.Style.STROKE; p.strokeWidth = 7f; p.color = 0xFFF1F4F5.toInt(); p.textAlign = Paint.Align.CENTER; c.drawText(nome, cx, cy, p)
        texto(nome, cx, cy, 26f, 0xFF6B7F89.toInt(), negrito = true, centro = true)
    }
    // Ocorrências no mesmo lugar viram um ponto só, com a quantidade.
    val marcas = mutableListOf<Marca>()
    for ((o, l) in achadas) marcas.firstOrNull { hypot(it.x - x(l), it.y - y(l)) < 30 }?.ordens?.add(o) ?: run { marcas += Marca(x(l), y(l), mutableListOf(o)) }
    for (m in marcas.sortedBy { m -> m.ordens.any { it.alta } }) {
        val raio = if (m.ordens.size > 1) 27f else 20f
        p.style = Paint.Style.FILL
        p.color = if (m.ordens.any { it.alta }) VERMELHO else Color.WHITE; c.drawCircle(m.x, m.y, raio + 7, p)
        p.color = corDaMarca(m.ordens); c.drawCircle(m.x, m.y, raio, p)
        if (m.ordens.size > 1) texto("${m.ordens.size}", m.x, m.y + 11, 32f, Color.WHITE, negrito = true, centro = true)
    }
    c.restore()

    texto("Mapa das ocorrências", 40f, 66f, 50f, 0xFF0B4F6C.toInt(), negrito = true)
    texto(titulo, 40f, 118f, 34f, 0xFF47575F.toInt())
    val base = (TOPO + LADO).toFloat()
    var lx = 40f
    fun legenda(cor: Int, borda: Int, nome: String) {
        p.style = Paint.Style.FILL; p.color = borda; c.drawCircle(lx + 18, base + 46, 20f, p); p.color = cor; c.drawCircle(lx + 18, base + 46, 14f, p)
        texto(nome, lx + 48, base + 57, 32f, 0xFF17232A.toInt()); lx += 48 + p.measureText(nome) + 40
    }
    val abertas = achadas.count { it.first.emAberto }; val fechadas = achadas.count { it.first.situacao == Situacao.CONCLUIDA }; val canceladas = achadas.size - abertas - fechadas
    legenda(LARANJA, Color.WHITE, "Em aberto: $abertas"); legenda(VERDE, Color.WHITE, "Concluídas: $fechadas")
    if (canceladas > 0) legenda(CINZA, Color.WHITE, "Canceladas: $canceladas")
    legenda(Color.WHITE, VERMELHO, "Prioridade alta: ${achadas.count { it.first.alta }}")
    val aproximadas = achadas.count { !it.second.exato }; val fora = ordens.size - achadas.size
    texto(listOfNotNull("${achadas.size} no mapa", if (aproximadas > 0) "$aproximadas com posição aproximada" else null, if (fora > 0) "$fora sem posição, fora do mapa" else null).joinToString(" · "), 40f, base + 112, 30f, 0xFF47575F.toInt())
    texto("Ruas desenhadas a partir dos endereços. Dados: Overture Maps, OpenStreetMap.", 40f, base + 160, 24f, 0xFF76868E.toInt())
    return MapaDoPeriodo(b, achadas.size, aproximadas, fora)
}

private fun corDaMarca(l: List<Ordem>) = when {
    l.any { it.emAberto } -> LARANJA
    l.any { it.situacao == Situacao.CONCLUIDA } -> VERDE
    else -> CINZA
}

/** Abre o "Compartilhar" do celular com a imagem; por ali também dá para salvar. */
fun Context.compartilharMapa(b: Bitmap) {
    val pasta = File(cacheDir, "mapas").apply { mkdirs() }
    val arquivo = File(pasta, "mapa-das-ocorrencias.png")
    arquivo.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(this, "$packageName.arquivos", arquivo)
    val envio = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    envio.clipData = android.content.ClipData.newRawUri(null, uri)
    startActivity(Intent.createChooser(envio, "Compartilhar mapa"))
}
