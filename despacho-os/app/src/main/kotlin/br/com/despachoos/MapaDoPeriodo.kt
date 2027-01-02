package br.com.despachoos

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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

/** Fundo comum das imagens: ruas e bairros em volta dos pontos, com espaço para título e rodapé. */
private class Quadro(pontos: List<Lugar>, rodape: Int, mapa: Mapa) {
    private val meioLat = (pontos.minOf { it.lat } + pontos.maxOf { it.lat }) / 2
    private val meioLon = (pontos.minOf { it.lon } + pontos.maxOf { it.lon }) / 2
    private val largura = maxOf(5.0, (pontos.maxOf { it.lat } - pontos.minOf { it.lat }) * 111.2 * 1.2, (pontos.maxOf { it.lon } - pontos.minOf { it.lon }) * 96.3 * 1.2) // km
    private val escala = LADO / largura
    val imagem: Bitmap = Bitmap.createBitmap(LADO, TOPO + LADO + rodape, Bitmap.Config.ARGB_8888)
    val c = Canvas(imagem)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val base = (TOPO + LADO).toFloat()

    fun x(l: Lugar) = (LADO / 2 + (l.lon - meioLon) * 96.3 * escala).toFloat()
    fun y(l: Lugar) = (TOPO + LADO / 2 - (l.lat - meioLat) * 111.2 * escala).toFloat()

    fun texto(t: String, tx: Float, ty: Float, tam: Float, cor: Int, negrito: Boolean = false, centro: Boolean = false) {
        p.style = Paint.Style.FILL; p.color = cor; p.textSize = tam; p.textAlign = if (centro) Paint.Align.CENTER else Paint.Align.LEFT
        p.typeface = if (negrito) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        c.drawText(t, tx, ty, p)
    }

    /** Corta com reticências o que não cabe na largura. */
    fun caber(t: String, tam: Float, max: Float, negrito: Boolean = false): String {
        p.textSize = tam; p.typeface = if (negrito) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        if (p.measureText(t) <= max) return t
        return t.take(p.breakText(t, true, max - p.measureText("…"), null)).trimEnd() + "…"
    }

    fun bola(bx: Float, by: Float, raio: Float, cor: Int, borda: Int, t: String = "") {
        p.style = Paint.Style.FILL; p.color = borda; c.drawCircle(bx, by, raio + 7, p); p.color = cor; c.drawCircle(bx, by, raio, p)
        if (t.isNotEmpty()) texto(t, bx, by + 11, 32f, Color.WHITE, negrito = true, centro = true)
    }

    private val ocupadas = mutableListOf<RectF>()
    /** Reserva o lugar de um ponto, para nenhuma etiqueta cair em cima dele. */
    fun reservar(l: Lugar, raio: Float) { ocupadas += RectF(x(l) - raio, y(l) - raio, x(l) + raio, y(l) + raio) }

    /** Nome ao lado do ponto, no primeiro lado livre: direita, esquerda, abaixo ou acima. */
    fun etiqueta(t: String, l: Lugar, raio: Float, cor: Int) {
        val texto = caber(t, 32f, 420f, true); val larg = p.measureText(texto) + 28; val alt = 48f
        val px = x(l); val py = y(l); val d = raio + 12
        fun caixa(e: Float, a: Float) = RectF(e, a, e + larg, a + alt)
        val opcoes = (0..6).flatMap { n -> val v = n * (alt + 6)
            listOf(caixa(px + d, py - alt / 2 + v), caixa(px - d - larg, py - alt / 2 + v), caixa(px - larg / 2, py + d + v), caixa(px - larg / 2, py - d - alt - v)) }
        val r = opcoes.firstOrNull { o -> o.left >= 6 && o.right <= LADO - 6 && o.top >= TOPO + 6 && o.bottom <= base - 6 && ocupadas.none { RectF.intersects(it, o) } } ?: opcoes[0]
        ocupadas += r
        p.style = Paint.Style.FILL; p.color = Color.WHITE; c.drawRoundRect(r.left - 4, r.top - 4, r.right + 4, r.bottom + 4, 14f, 14f, p)
        p.color = cor; c.drawRoundRect(r, 11f, 11f, p)
        texto(texto, r.left + 14, r.top + 35, 32f, Color.WHITE, negrito = true)
    }

    init {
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
        c.restore()
    }

    fun titulo(t: String, sub: String) {
        texto(t, 40f, 66f, 50f, 0xFF0B4F6C.toInt(), negrito = true)
        texto(caber(sub, 34f, LADO - 80f), 40f, 118f, 34f, 0xFF47575F.toInt())
    }
    fun fonte(ty: Float) = texto("Ruas desenhadas a partir dos endereços. Dados: Overture Maps, OpenStreetMap.", 40f, ty, 24f, 0xFF76868E.toInt())
}

/** Desenha tudo no celular, sem internet. A imagem não leva endereço, nome nem telefone. Chame fora da tela principal. */
fun desenharMapa(ordens: List<Ordem>, titulo: String, mapa: Mapa): MapaDoPeriodo? {
    val achadas = ordens.mapNotNull { o -> mapa.localizar(o.endereco, o.bairro)?.let { o to it } }
    if (achadas.isEmpty()) return null
    val q = Quadro(achadas.map { it.second }, RODAPE, mapa)
    // Ocorrências no mesmo lugar viram um ponto só, com a quantidade.
    val marcas = mutableListOf<Marca>()
    for ((o, l) in achadas) marcas.firstOrNull { hypot(it.x - q.x(l), it.y - q.y(l)) < 30 }?.ordens?.add(o) ?: run { marcas += Marca(q.x(l), q.y(l), mutableListOf(o)) }
    for (m in marcas.sortedBy { m -> m.ordens.any { it.alta } }) {
        val varias = m.ordens.size > 1
        q.bola(m.x, m.y, if (varias) 27f else 20f, corDaMarca(m.ordens), if (m.ordens.any { it.alta }) VERMELHO else Color.WHITE, if (varias) "${m.ordens.size}" else "")
    }

    q.titulo("Mapa das ocorrências", titulo)
    val base = q.base
    var lx = 40f
    fun legenda(cor: Int, borda: Int, nome: String) {
        q.bola(lx + 18, base + 46, 13f, cor, borda)
        q.texto(nome, lx + 48, base + 57, 32f, 0xFF17232A.toInt()); lx += 48 + q.p.measureText(nome) + 40
    }
    val abertas = achadas.count { it.first.emAberto }; val fechadas = achadas.count { it.first.situacao == Situacao.CONCLUIDA }; val canceladas = achadas.size - abertas - fechadas
    legenda(LARANJA, Color.WHITE, "Em aberto: $abertas"); legenda(VERDE, Color.WHITE, "Concluídas: $fechadas")
    if (canceladas > 0) legenda(CINZA, Color.WHITE, "Canceladas: $canceladas")
    legenda(Color.WHITE, VERMELHO, "Prioridade alta: ${achadas.count { it.first.alta }}")
    val aproximadas = achadas.count { !it.second.exato }; val fora = ordens.size - achadas.size
    q.texto(listOfNotNull("${achadas.size} no mapa", if (aproximadas > 0) "$aproximadas com posição aproximada" else null, if (fora > 0) "$fora sem posição, fora do mapa" else null).joinToString(" · "), 40f, base + 112, 30f, 0xFF47575F.toInt())
    q.fonte(base + 160)
    return MapaDoPeriodo(q.imagem, achadas.size, aproximadas, fora)
}

/** Uma equipe na comparação de um despacho. [de] nulo: não se sabe onde ela está. [origem] é o endereço para abrir no Google Maps. */
data class Trajeto(val equipe: String, val de: Lugar?, val origem: String, val detalhe: String) {
    /** "(Equipe 2) Rua Tal, 100" */
    val nome get() = "($equipe) " + origem.removeSuffix(", $PORTO_ALEGRE").ifBlank { "posição desconhecida" }
}

private val CORES = listOf(0xFF1565C0, 0xFF6A1B9A, 0xFF00796B, 0xFFAD6800, 0xFF5D4037, 0xFF37474F).map { it.toInt() }

/** A OS nova ligada em linha reta à referência de cada equipe, na ordem recebida (a mais próxima primeiro). */
fun desenharTrajetos(destino: Lugar, endereco: String, trajetos: List<Trajeto>, mapa: Mapa): Bitmap {
    val q = Quadro(trajetos.mapNotNull { it.de } + destino, 90 + trajetos.size * 110, mapa)
    val dx = q.x(destino); val dy = q.y(destino)
    // Do último para o primeiro, para a mais próxima ficar por cima.
    for ((i, t) in trajetos.withIndex().reversed()) t.de?.let { l ->
        q.p.style = Paint.Style.STROKE
        for ((larg, cor) in listOf(18f to Color.WHITE, 10f to CORES[i % CORES.size])) { q.p.strokeWidth = larg; q.p.color = cor; q.c.drawLine(q.x(l), q.y(l), dx, dy, q.p) }
    }
    q.bola(dx, dy, 34f, VERMELHO, Color.WHITE, "OS")
    for ((i, t) in trajetos.withIndex().reversed()) t.de?.let { q.bola(q.x(it), q.y(it), 27f, CORES[i % CORES.size], Color.WHITE, "${i + 1}") }
    // O número é só a ordem de distância; o nome evita confundir com o da equipe.
    q.reservar(destino, 41f); for (t in trajetos) t.de?.let { q.reservar(it, 34f) }
    trajetos.forEachIndexed { i, t -> t.de?.let { q.etiqueta(t.equipe, it, 34f, CORES[i % CORES.size]) } }
    q.titulo("Distância das equipes até a OS", endereco)
    trajetos.forEachIndexed { i, t ->
        val ty = q.base + 20 + i * 110
        q.bola(70f, ty + 46, 27f, if (t.de == null) CINZA else CORES[i % CORES.size], Color.WHITE, if (t.de == null) "?" else "${i + 1}")
        q.texto(q.caber(t.nome, 36f, LADO - 160f, true), 120f, ty + 42, 36f, 0xFF17232A.toInt(), negrito = true)
        q.texto(q.caber(t.detalhe, 32f, LADO - 160f), 120f, ty + 86, 32f, 0xFF47575F.toInt())
    }
    q.fonte(q.base + 60 + trajetos.size * 110)
    return q.imagem
}

/** A rota de uma equipe: saída, paradas numeradas e horários. Nulo se nenhum endereço foi localizado. */
fun desenharRota(r: Programacao, agora: Long, mapa: Mapa): Bitmap? {
    val pontos = r.etapas.mapNotNull { it.lugar }
    if (pontos.isEmpty()) return null
    val saida = r.partida.ponto
    val q = Quadro(listOfNotNull(saida) + pontos, 90 + r.etapas.size * 150, mapa)
    fun cor(e: Etapa) = if (e.ordem.alta) VERMELHO else CORES[0]
    val caminho = listOfNotNull(saida) + pontos
    for ((larg, cor) in listOf(18f to Color.WHITE, 10f to CORES[0])) for ((a, b) in caminho.zipWithNext()) {
        q.p.style = Paint.Style.STROKE; q.p.strokeWidth = larg; q.p.color = cor; q.c.drawLine(q.x(a), q.y(a), q.x(b), q.y(b), q.p)
    }
    saida?.let { q.bola(q.x(it), q.y(it), 22f, CINZA, Color.WHITE); q.reservar(it, 30f) }
    for (i in r.etapas.indices.reversed()) r.etapas[i].lugar?.let { q.bola(q.x(it), q.y(it), 27f, cor(r.etapas[i]), Color.WHITE, "${i + 1}"); q.reservar(it, 34f) }
    for (e in r.etapas) e.lugar?.let { q.etiqueta("${horaPrevista(e.inicio, agora)} a ${horaPrevista(e.fim, agora)}", it, 34f, cor(e)) }
    saida?.let { q.etiqueta("Saída", it, 30f, CINZA) }
    q.titulo("Rota da ${r.equipe}", "Término previsto: ${horaPrevista(r.termina!!, agora)}")
    r.etapas.forEachIndexed { i, e ->
        val ty = q.base + 20 + i * 150
        q.bola(70f, ty + 46, 27f, if (e.lugar == null) CINZA else cor(e), Color.WHITE, "${i + 1}")
        q.texto(q.caber(e.ordem.enderecoCompleto, 36f, LADO - 160f, true), 120f, ty + 42, 36f, 0xFF17232A.toInt(), negrito = true)
        q.texto(e.previsto(agora), 120f, ty + 84, 32f, 0xFF17232A.toInt())
        q.texto(q.caber(e.percurso() + if (e.lugar == null) " (fora do mapa)" else "", 30f, LADO - 160f), 120f, ty + 124, 30f, 0xFF47575F.toInt())
    }
    q.fonte(q.base + 60 + r.etapas.size * 150)
    return q.imagem
}

private fun corDaMarca(l: List<Ordem>) = when {
    l.any { it.emAberto } -> LARANJA
    l.any { it.situacao == Situacao.CONCLUIDA } -> VERDE
    else -> CINZA
}

/** Abre o "Compartilhar" do celular com a imagem; por ali também dá para salvar. */
fun Context.compartilharMapa(b: Bitmap, nome: String = "mapa-das-ocorrencias") {
    val pasta = File(cacheDir, "mapas").apply { mkdirs() }
    val arquivo = File(pasta, "$nome.png")
    arquivo.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(this, "$packageName.arquivos", arquivo)
    val envio = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    envio.clipData = android.content.ClipData.newRawUri(null, uri)
    startActivity(Intent.createChooser(envio, "Compartilhar mapa"))
}
