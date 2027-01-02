package br.com.despachoos

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

enum class Situacao(val aba: String, val nome: String) {
    NOVA("Novas", "Nova"),
    /** Entregue a uma equipe: a primeira está em atendimento e as demais aguardam na fila dela (ver [filas]). */
    DESPACHADA("Em atendimento", "Em atendimento"),
    CONFERIR("A conferir", "A conferir"),
    CONCLUIDA("Concluídas", "Concluída"),
    CANCELADA("Canceladas", "Cancelada"),
}

data class Ordem(
    val id: Long = 0,
    val situacao: Situacao = Situacao.NOVA,
    val numero: String = "",
    val cliente: String = "",
    val telefone: String = "",
    val endereco: String = "",
    val bairro: String = "",
    val cidade: String = PORTO_ALEGRE,
    val servico: String = "",
    val alerta: String = "",
    val equipe: String = "",
    val mensagem: String = "",
    val remetente: String = "",
    val criadaEm: Long = System.currentTimeMillis(),
    val despachadaEm: Long = 0,
    val encerradaEm: Long = 0,
    val prioridade: String = "",
    val tipo: String = "",
    val protocolo156: String = "",
    val data: String = "",
    /** Quando chegou a vez dela na fila da equipe; 0 enquanto aguarda. */
    val iniciadaEm: Long = 0,
    /** Quando foi escolhida à mão como referência de distância; 0 se não foi. */
    val referenciaEm: Long = 0,
    /** Minutos de atendimento informados à mão; 0 usa o tempo do tipo. */
    val previsao: Int = 0,
) {
    val simulada get() = remetente == SIMULACAO
    val titulo get() = if (numero.isNotBlank()) numero else if (protocolo156.isNotBlank()) "156: $protocolo156" else "OS sem nº · #$id"
    val enderecoCompleto get() = listOf(endereco, bairro.takeIf { it.isNotBlank() && norm(it) !in norm(endereco) }, cidade.takeIf { norm(it) !in norm(endereco) })
        .filterNotNull().filter { it.isNotBlank() }.joinToString(", ")

    val ordemDePrioridade get() = norm(prioridade).split(Regex("[^a-z]+")).let { p ->
        if (p.any { it in setOf("urgente", "urgencia", "emergencia", "altissima") } || "muito" in p && "alta" in p) 0 else if ("alta" in p) 1 else if ("baixa" in p) 3 else 2
    }
    val emAberto get() = situacao != Situacao.CONCLUIDA && situacao != Situacao.CANCELADA
    /** Alta ou acima. */
    val alta get() = ordemDePrioridade < 2

    fun com(l: Lido) = copy(
        numero = l.numero, cliente = l.cliente, telefone = l.telefone, endereco = l.endereco, bairro = l.bairro, cidade = l.cidade,
        servico = l.servico, prioridade = l.prioridade, tipo = l.tipo, protocolo156 = l.protocolo156, data = l.data, alerta = l.alerta, situacao = if (l.alerta.isEmpty()) Situacao.NOVA else Situacao.CONFERIR,
    )
}

/** Remetente das mensagens criadas na tela de teste. */
const val SIMULACAO = "Simulação"

data class Evento(val quando: Long, val texto: String)
/**
 * Quem recebe a OS: no grupo da equipe, marcando o [responsavel], ou na conversa direta dele.
 * [citar]: em vez de mandar a OS, copia uma resposta curta para colar citando a mensagem original.
 * [base], [onde] e [ondeEm] servem para sugerir a equipe mais próxima.
 */
data class Equipe(
    val nome: String, val telefone: String = "", val responsavel: String = "", val noGrupo: Boolean = telefone.isBlank(),
    val citar: Boolean = false, val base: String = "", val onde: String = "", val ondeEm: Long = 0,
)

/** Envio aberto no WhatsApp que ainda não foi confirmado. */
data class Pendente(val ordem: Long, val equipe: String)

private val NOVAS_V2 = listOf("prioridade", "tipo", "protocolo156", "data")
private val COLUNAS = listOf("numero", "cliente", "telefone", "endereco", "bairro", "cidade", "servico", "alerta", "equipe", "mensagem", "remetente") + NOVAS_V2

/** Banco local com as ordens, o histórico e as mensagens já lidas. */
class Banco private constructor(context: Context) : SQLiteOpenHelper(context, "despacho.db", null, 5) {
    /** Muda a cada gravação; as telas observam para recarregar. */
    val versao = MutableStateFlow(0)

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE ordem(id INTEGER PRIMARY KEY AUTOINCREMENT, situacao TEXT NOT NULL, criada_em INTEGER NOT NULL, " +
                "despachada_em INTEGER NOT NULL, encerrada_em INTEGER NOT NULL, iniciada_em INTEGER NOT NULL DEFAULT 0, referencia_em INTEGER NOT NULL DEFAULT 0, previsao INTEGER NOT NULL DEFAULT 0, " + COLUNAS.joinToString { "$it TEXT NOT NULL" } + ")"
        )
        db.execSQL("CREATE TABLE evento(ordem INTEGER NOT NULL REFERENCES ordem(id) ON DELETE CASCADE, quando INTEGER NOT NULL, texto TEXT NOT NULL)")
        db.execSQL("CREATE TABLE lida(chave TEXT PRIMARY KEY, quando INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, antiga: Int, nova: Int) {
        if (antiga < 2) for (c in NOVAS_V2) db.execSQL("ALTER TABLE ordem ADD COLUMN $c TEXT NOT NULL DEFAULT ''")
        if (antiga < 5) db.execSQL("ALTER TABLE ordem ADD COLUMN previsao INTEGER NOT NULL DEFAULT 0")
        if (antiga < 4) db.execSQL("ALTER TABLE ordem ADD COLUMN referencia_em INTEGER NOT NULL DEFAULT 0")
        if (antiga < 3) {
            db.execSQL("ALTER TABLE ordem ADD COLUMN iniciada_em INTEGER NOT NULL DEFAULT 0")
            db.execSQL("UPDATE ordem SET iniciada_em=despachada_em WHERE situacao='CONCLUIDA'")
            avancarFilas(db, null)
        }
    }

    private fun valores(o: Ordem) = ContentValues().apply {
        put("situacao", o.situacao.name); put("criada_em", o.criadaEm); put("despachada_em", o.despachadaEm); put("encerrada_em", o.encerradaEm); put("iniciada_em", o.iniciadaEm); put("referencia_em", o.referenciaEm); put("previsao", o.previsao)
        listOf(o.numero, o.cliente, o.telefone, o.endereco, o.bairro, o.cidade, o.servico, o.alerta, o.equipe, o.mensagem, o.remetente, o.prioridade, o.tipo, o.protocolo156, o.data)
            .forEachIndexed { i, v -> put(COLUNAS[i], v) }
    }

    private fun ler(c: Cursor): Ordem {
        fun t(n: String) = c.getString(c.getColumnIndexOrThrow(n))
        fun l(n: String) = c.getLong(c.getColumnIndexOrThrow(n))
        return Ordem(
            l("id"), Situacao.valueOf(t("situacao")), t("numero"), t("cliente"), t("telefone"), t("endereco"), t("bairro"), t("cidade"),
            t("servico"), t("alerta"), t("equipe"), t("mensagem"), t("remetente"), l("criada_em"), l("despachada_em"), l("encerrada_em"),
            t("prioridade"), t("tipo"), t("protocolo156"), t("data"), l("iniciada_em"), l("referencia_em"), l("previsao").toInt(),
        )
    }

    fun ordens(): List<Ordem> = ordens(readableDatabase)

    private fun ordens(db: SQLiteDatabase): List<Ordem> = db.rawQuery("SELECT * FROM ordem ORDER BY criada_em DESC, id DESC", null)
        .use { c -> buildList { while (c.moveToNext()) add(ler(c)) } }

    fun ordem(id: Long): Ordem? = readableDatabase.rawQuery("SELECT * FROM ordem WHERE id=?", arrayOf("$id")).use { if (it.moveToFirst()) ler(it) else null }

    fun eventos(id: Long): List<Evento> = readableDatabase.rawQuery("SELECT quando, texto FROM evento WHERE ordem=? ORDER BY quando, rowid", arrayOf("$id"))
        .use { c -> buildList { while (c.moveToNext()) add(Evento(c.getLong(0), c.getString(1))) } }

    private inline fun <T> gravar(bloco: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        return try { bloco(db).also { db.setTransactionSuccessful() } } finally { db.endTransaction(); versao.update { it + 1 } }
    }

    /**
     * Garante uma só OS em atendimento por equipe: se a vaga abriu, a primeira da fila assume.
     * [agora] é quando a vaga abriu; nulo, para dados antigos, calcula pelo que está registrado.
     */
    private fun avancarFilas(db: SQLiteDatabase, agora: Long?) {
        val todas = ordens(db)
        for ((equipe, fila) in filas(todas)) {
            val primeira = fila.first()
            for (o in fila.drop(1)) if (o.iniciadaEm > 0) db.execSQL("UPDATE ordem SET iniciada_em=0 WHERE id=${o.id}")
            if (primeira.iniciadaEm > 0) continue
            val inicio = maxOf(primeira.despachadaEm, agora ?: todas.filter { it.equipe == equipe }.maxOf { it.encerradaEm })
            db.execSQL("UPDATE ordem SET iniciada_em=$inicio WHERE id=${primeira.id}")
            if (agora != null && primeira.despachadaEm < agora) evento(db, primeira.id, Evento(agora, "Saiu da fila: em atendimento com $equipe"))
        }
    }

    /** Insere (id 0) ou atualiza a ordem e registra o que aconteceu. */
    fun salvar(o: Ordem, evento: String): Long = gravar { db -> salvar(db, o, evento).also { avancarFilas(db, null) } }

    private fun salvar(db: SQLiteDatabase, o: Ordem, evento: String): Long {
        val id = if (o.id == 0L) db.insertOrThrow("ordem", null, valores(o)) else o.id.also { db.update("ordem", valores(o), "id=?", arrayOf("$it")) }
        evento(db, id, Evento(System.currentTimeMillis(), evento))
        return id
    }

    private fun evento(db: SQLiteDatabase, id: Long, e: Evento) {
        db.insertOrThrow("evento", null, ContentValues().apply { put("ordem", id); put("quando", e.quando); put("texto", e.texto) })
    }

    fun excluir(ids: Collection<Long>) = gravar { db -> for (id in ids) db.delete("ordem", "id=?", arrayOf("$id")); avancarFilas(db, System.currentTimeMillis()) }

    /** Outra ordem ainda válida com o mesmo protocolo. */
    fun repetida(numero: String, protocolo156: String, menos: Long = 0, comSimuladas: Boolean = false): Ordem? =
        readableDatabase.rawQuery("SELECT * FROM ordem WHERE ((numero<>'' AND numero=?) OR (protocolo156<>'' AND protocolo156=?)) AND id<>? AND situacao<>'CANCELADA'" + (if (comSimuladas) "" else " AND remetente<>'$SIMULACAO'") + " LIMIT 1", arrayOf(numero.trim(), protocolo156.trim(), "$menos"))
            .use { if (it.moveToFirst()) ler(it) else null }

    /** Cadastra uma mensagem do grupo. O WhatsApp reenvia as anteriores a cada aviso, então cada uma só entra uma vez. */
    fun receber(grupo: String, remetente: String, texto: String, quando: Long, origem: String = "Recebida do grupo", forcar: Boolean = false): Long? {
        val chave = MessageDigest.getInstance("SHA-256").digest("${norm(grupo)}|$quando|$texto".toByteArray()).joinToString("") { "%02x".format(it) }
        var o = Ordem(mensagem = texto, remetente = remetente, criadaEm = quando).com(Leitor.ler(texto))
        repetida(o.numero, o.protocolo156, comSimuladas = o.simulada)?.let { o = o.copy(situacao = Situacao.CONFERIR, alerta = "Já existe uma OS com este protocolo") }
        val db = writableDatabase
        val nova = db.insertWithOnConflict("lida", null, ContentValues().apply { put("chave", chave); put("quando", quando) }, SQLiteDatabase.CONFLICT_IGNORE) != -1L
        return if (nova || forcar) salvar(o, origem) else null
    }

    /** O que já virou OS, para comparar com a conversa exportada sem reler o banco a cada mensagem. */
    fun conhecidas(): Conhecidas {
        val k = Conhecidas()
        readableDatabase.rawQuery("SELECT numero, protocolo156, mensagem FROM ordem WHERE remetente<>?", arrayOf(SIMULACAO))
            .use { c -> while (c.moveToNext()) k.incluir(c.getString(0), c.getString(1), c.getString(2)) }
        return k
    }

    /** Cadastra várias de uma vez, numa gravação só. */
    fun recuperar(grupo: String, mensagens: List<MensagemExportada>): Int = gravar { _ ->
        mensagens.count { receber(grupo, it.remetente, it.texto, it.quando, "Recuperada da conversa exportada", forcar = true) != null }
    }

    /** Cadastra as ocorrências de um texto colado que ainda não estão no app. */
    fun colar(grupo: String, pedacos: List<Leitor.Pedaco>): Int = gravar { _ ->
        val k = conhecidas()
        pedacos.count { p ->
            val l = Leitor.ler(p.texto)
            if (k.tem(l.numero, l.protocolo156, p.texto)) return@count false
            k.incluir(l.numero, l.protocolo156, p.texto)
            receber(grupo, p.remetente, p.texto, p.quando ?: System.currentTimeMillis(), "Colada do WhatsApp", forcar = true) != null
        }
    }

    /** Desfaz uma OS que juntou várias mensagens: ela fica com a própria e as outras são cadastradas. Devolve quantas novas entraram. */
    fun separar(id: Long, grupo: String): Int = gravar { db ->
        val o = ordem(id) ?: return@gravar 0
        val (partes, sobras) = Leitor.separar(o.mensagem)
        if (partes.size < 2) return@gravar 0
        val propria = partes.firstOrNull { p -> Leitor.ler(p.texto).numero.let { it.isNotBlank() && o.numero.startsWith(it) } } ?: partes[0]
        val lida = o.com(Leitor.ler(propria.texto)).copy(mensagem = propria.texto, criadaEm = propria.quando ?: o.criadaEm)
        salvar(db, if (o.situacao == Situacao.CONFERIR) lida else lida.copy(situacao = o.situacao), "Separada: a mensagem tinha ${partes.size} ocorrências" + sobras.joinToString("") { "\nTrecho que sobrou: $it" })
        colar(grupo, partes - propria)
    }

    /** Muda a situação de uma ou mais OS; despachadas juntas, entram na fila na ordem recebida. As que estão em "A conferir" ficam de fora: precisam ser conferidas antes. */
    fun mudar(ids: Collection<Long>, situacao: Situacao, equipe: String = ""): Int = gravar { db ->
        val agora = System.currentTimeMillis()
        ids.mapNotNull(::ordem).filter { it.situacao != Situacao.CONFERIR }.onEachIndexed { i, o ->
            when (situacao) {
                Situacao.NOVA, Situacao.CONFERIR -> salvar(db, o.copy(situacao = Situacao.NOVA, equipe = "", despachadaEm = 0, encerradaEm = 0, iniciadaEm = 0, referenciaEm = 0), "Voltou para Novas")
                // Reenviar para a mesma equipe não tira a OS do lugar dela na fila.
                Situacao.DESPACHADA -> if (o.situacao == situacao && o.equipe == equipe) evento(db, o.id, Evento(agora, "Enviada de novo para $equipe"))
                    else salvar(db, o.copy(situacao = situacao, equipe = equipe, despachadaEm = agora + i, encerradaEm = 0, iniciadaEm = 0, referenciaEm = 0), "Despachada para $equipe")
                Situacao.CONCLUIDA -> salvar(db, o.copy(situacao = situacao, encerradaEm = agora), if (o.equipe.isBlank()) "Concluída" else "Concluída por ${o.equipe}")
                Situacao.CANCELADA -> salvar(db, o.copy(situacao = situacao, encerradaEm = agora), "Cancelada")
            }
        }.size.also { avancarFilas(db, agora) }
    }

    /** Passa a etiqueta de referência para esta OS, até o próximo despacho para a equipe. */
    fun usarComoReferencia(id: Long) = gravar { db ->
        val o = ordem(id)?.takeIf { it.situacao == Situacao.DESPACHADA } ?: return@gravar
        val depois = filas(ordens(db))[o.equipe].orEmpty().maxOf { it.pesoDeReferencia } + 1
        salvar(db, o.copy(referenciaEm = maxOf(depois, System.currentTimeMillis())), "Escolhida como referência de distância da ${o.equipe}")
    }

    fun excluirSimuladas() = gravar { db -> db.delete("ordem", "remetente=?", arrayOf(SIMULACAO)).also { avancarFilas(db, System.currentTimeMillis()) } }

    fun exportar(): JSONArray = JSONArray().apply {
        for (o in ordens()) put(JSONObject().apply {
            val v = valores(o)
            for (k in v.keySet()) put(k, v.get(k))
            put("eventos", JSONArray().apply { eventos(o.id).forEach { put(JSONObject().put("quando", it.quando).put("texto", it.texto)) } })
        })
    }

    /** Troca todas as ordens pelas da cópia; se a cópia estiver inválida, nada muda. */
    fun importar(lista: JSONArray) = gravar { db ->
        db.delete("ordem", null, null)
        for (i in lista.length() - 1 downTo 0) {
            val j = lista.getJSONObject(i)
            val cv = ContentValues().apply {
                put("situacao", Situacao.valueOf(j.getString("situacao")).name)
                for (k in listOf("criada_em", "despachada_em", "encerrada_em")) put(k, j.getLong(k))
                put("iniciada_em", if (j.has("iniciada_em")) j.getLong("iniciada_em") else if (j.getString("situacao") == "CONCLUIDA") j.getLong("despachada_em") else 0)
                put("referencia_em", j.optLong("referencia_em")); put("previsao", j.optInt("previsao"))
                for (k in COLUNAS) put(k, if (k in NOVAS_V2) j.optString(k) else j.getString(k))
            }
            val id = db.insertOrThrow("ordem", null, cv)
            val ev = j.getJSONArray("eventos")
            for (k in 0 until ev.length()) evento(db, id, Evento(ev.getJSONObject(k).getLong("quando"), ev.getJSONObject(k).getString("texto")))
        }
        avancarFilas(db, null)
    }

    companion object {
        @Volatile private var unico: Banco? = null
        fun de(c: Context): Banco = unico ?: synchronized(this) { unico ?: Banco(c.applicationContext).also { unico = it } }
        internal fun fecharParaTeste() { unico?.close(); unico = null }
    }
}

class Conhecidas {
    private val protocolos = HashSet<String>()
    private val textos = HashSet<String>()
    private fun chaves(cad: String, p156: String) = listOf("cad:" to cad.trim(), "156:" to p156.trim()).filter { it.second.isNotEmpty() }.map { it.first + it.second }
    private fun soTexto(s: String) = s.filter { it.isLetterOrDigit() }

    fun tem(cad: String, p156: String, texto: String) = chaves(cad, p156).any { it in protocolos } || soTexto(texto) in textos
    fun incluir(cad: String, p156: String, texto: String) { protocolos += chaves(cad, p156); soTexto(texto).let { if (it.isNotEmpty()) textos += it } }
}

/** Ajustes do aparelho: grupo lido, equipes e sinais de funcionamento da leitura. */
class Ajustes(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var grupo: String
        get() = p.getString("grupo", BuildConfig.GRUPO)!!
        set(v) = p.edit { putString("grupo", v.trim()) }

    var equipes: List<Equipe>
        get() = p.getString("equipes", null)?.let { s -> JSONArray(s).let { a -> List(a.length()) { a.getJSONObject(it).run {
                val fone = getString("telefone")
                Equipe(getString("nome"), fone, optString("responsavel"), optBoolean("noGrupo", fone.isBlank()), optBoolean("citar"), optString("base"), optString("onde"), optLong("ondeEm"))
            } } } }
            ?: listOf(Equipe("Equipe 1"), Equipe("Equipe 2"), Equipe("Equipe 3"))
        set(v) = p.edit { putString("equipes", JSONArray(v.map { JSONObject().put("nome", it.nome).put("telefone", it.telefone).put("responsavel", it.responsavel).put("noGrupo", it.noGrupo).put("citar", it.citar).put("base", it.base).put("onde", it.onde).put("ondeEm", it.ondeEm) }).toString()) }

    /** Gravado antes de abrir o WhatsApp, para a pergunta não se perder se o Android fechar o app. */
    var pendente: Pendente?
        get() = p.getString("pendente", null)?.split('|', limit = 2)?.let { Pendente(it[0].toLong(), it[1]) }
        set(v) = p.edit(commit = true) { if (v == null) remove("pendente") else putString("pendente", "${v.ordem}|${v.equipe}") }

    /** Começo da resposta curta, no modo de responder citando. */
    var frase: String
        get() = p.getString("frase", "Favor atender")!!
        set(v) = p.edit { putString("frase", v) }

    /** Minutos a partir dos quais a espera ou o atendimento aparece em destaque; 0 desliga. */
    var limiteEspera: Int
        get() = p.getInt("limite_espera", 0)
        set(v) = p.edit { putInt("limite_espera", v) }
    var limiteAtendimento: Int
        get() = p.getInt("limite_atendimento", 0)
        set(v) = p.edit { putInt("limite_atendimento", v) }

    /** Velocidade média das equipes na cidade, em km/h, para estimar o deslocamento. */
    var velocidade: Int
        get() = p.getInt("velocidade", 25)
        set(v) = p.edit { putInt("velocidade", if (v > 0) v else 25) }

    /** Tempo médio de atendimento por tipo de ocorrência. */
    var temposPorTipo: List<TempoDoTipo>
        get() = p.getString("tempos", null)?.let { s -> JSONArray(s).let { a -> List(a.length()) { a.getJSONObject(it).run { TempoDoTipo(getString("tipo"), getInt("minutos")) } } } }.orEmpty()
        set(v) = p.edit { putString("tempos", JSONArray(v.map { JSONObject().put("tipo", it.tipo).put("minutos", it.minutos) }).toString()) }
    /** Minutos de atendimento dos tipos sem cadastro. */
    var tempoPadrao: Int
        get() = p.getInt("tempo_padrao", 60)
        set(v) = p.edit { putInt("tempo_padrao", if (v > 0) v else 60) }

    /** No despacho, ordenar por quem libera antes; desligado, pela mais próxima. */
    var porLiberacao: Boolean
        get() = p.getBoolean("por_liberacao", false)
        set(v) = p.edit { putBoolean("por_liberacao", v) }

    /** Aviso com som quando entra OS pelo grupo. */
    var avisarNova: Boolean
        get() = p.getBoolean("avisar_nova", true)
        set(v) = p.edit { putBoolean("avisar_nova", v) }
    /** O pedido de permissão para avisar aparece sozinho uma única vez. */
    var pediuAviso: Boolean
        get() = p.getBoolean("pediu_aviso", false)
        set(v) = p.edit { putBoolean("pediu_aviso", v) }

    /** Acréscimo sobre a linha reta, em %, para estimar o caminho pelas ruas. */
    var acrescimo: Int
        get() = p.getInt("acrescimo", ACRESCIMO)
        set(v) = p.edit { putInt("acrescimo", v.coerceIn(0, 200)) }

    /** Consulta à TomTom; desligada, o app não usa a internet. */
    var usarRotas: Boolean
        get() = p.getBoolean("usar_rotas", false)
        set(v) = p.edit { putBoolean("usar_rotas", v) }
    /** Chave da TomTom: só vale com [usarRotas] ligado. */
    var chaveRotas: String
        get() = p.getString("chave_rotas", "")!!
        set(v) = p.edit { putString("chave_rotas", v.trim()) }

    /** Com isto desligado, despachar só muda a OS no app, sem abrir o WhatsApp. */
    var enviarMensagem: Boolean
        get() = p.getBoolean("enviar_mensagem", false)
        set(v) = p.edit { putBoolean("enviar_mensagem", v) }

    /** Última notificação do WhatsApp, de qualquer conversa: mostra se a leitura está viva mesmo com o grupo quieto. */
    var ultimoAviso: Long
        get() = p.getLong("ultimo_aviso", 0)
        set(v) = p.edit { putLong("ultimo_aviso", v) }
    var ultimaFalha: Long
        get() = p.getLong("ultima_falha", 0)
        set(v) = p.edit { putLong("ultima_falha", v) }
    /** Outro grupo em que chegou um comunicado; vazio se não houve. */
    var grupoParecido: String
        get() = p.getString("grupo_parecido", "")!!
        set(v) { if (v != grupoParecido) p.edit { putString("grupo_parecido", v) } }

    var ultimaLeitura: Long
        get() = p.getLong("ultima", 0)
        set(v) = p.edit { putLong("ultima", v) }

    /** Nomes de grupos vistos enquanto nenhum está configurado, para escolher em vez de digitar. */
    var gruposVistos: List<String>
        get() = p.getString("vistos", null)?.let { s -> JSONArray(s).let { a -> List(a.length()) { i -> a.getString(i) } } }.orEmpty()
        set(v) = p.edit { putString("vistos", JSONArray(v.take(15)).toString()) }
}
