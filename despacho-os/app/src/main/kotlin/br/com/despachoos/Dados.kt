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
    DESPACHADA("Em campo", "Em campo"),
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
) {
    val titulo get() = if (numero.isNotBlank()) "OS $numero" else "OS sem nº · #$id"
    val enderecoCompleto get() = listOf(endereco, bairro.takeIf { it.isNotBlank() && norm(it) !in norm(endereco) }, cidade.takeIf { norm(it) !in norm(endereco) })
        .filterNotNull().filter { it.isNotBlank() }.joinToString(", ")

    fun com(l: Lido) = copy(
        numero = l.numero, cliente = l.cliente, telefone = l.telefone, endereco = l.endereco, bairro = l.bairro, cidade = l.cidade,
        servico = l.servico, alerta = l.alerta, situacao = if (l.alerta.isEmpty()) Situacao.NOVA else Situacao.CONFERIR,
    )
}

data class Evento(val quando: Long, val texto: String)
data class Equipe(val nome: String, val telefone: String = "")

private val COLUNAS = listOf("numero", "cliente", "telefone", "endereco", "bairro", "cidade", "servico", "alerta", "equipe", "mensagem", "remetente")

/** Banco local com as ordens, o histórico e as mensagens já lidas. */
class Banco private constructor(context: Context) : SQLiteOpenHelper(context, "despacho.db", null, 1) {
    /** Muda a cada gravação; as telas observam para recarregar. */
    val versao = MutableStateFlow(0)

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE ordem(id INTEGER PRIMARY KEY AUTOINCREMENT, situacao TEXT NOT NULL, criada_em INTEGER NOT NULL, " +
                "despachada_em INTEGER NOT NULL, encerrada_em INTEGER NOT NULL, " + COLUNAS.joinToString { "$it TEXT NOT NULL" } + ")"
        )
        db.execSQL("CREATE TABLE evento(ordem INTEGER NOT NULL REFERENCES ordem(id) ON DELETE CASCADE, quando INTEGER NOT NULL, texto TEXT NOT NULL)")
        db.execSQL("CREATE TABLE lida(chave TEXT PRIMARY KEY, quando INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, antiga: Int, nova: Int) = Unit

    private fun valores(o: Ordem) = ContentValues().apply {
        put("situacao", o.situacao.name); put("criada_em", o.criadaEm); put("despachada_em", o.despachadaEm); put("encerrada_em", o.encerradaEm)
        listOf(o.numero, o.cliente, o.telefone, o.endereco, o.bairro, o.cidade, o.servico, o.alerta, o.equipe, o.mensagem, o.remetente)
            .forEachIndexed { i, v -> put(COLUNAS[i], v) }
    }

    private fun ler(c: Cursor): Ordem {
        fun t(n: String) = c.getString(c.getColumnIndexOrThrow(n))
        fun l(n: String) = c.getLong(c.getColumnIndexOrThrow(n))
        return Ordem(
            l("id"), Situacao.valueOf(t("situacao")), t("numero"), t("cliente"), t("telefone"), t("endereco"), t("bairro"), t("cidade"),
            t("servico"), t("alerta"), t("equipe"), t("mensagem"), t("remetente"), l("criada_em"), l("despachada_em"), l("encerrada_em"),
        )
    }

    fun ordens(): List<Ordem> = readableDatabase.rawQuery("SELECT * FROM ordem ORDER BY criada_em DESC, id DESC", null)
        .use { c -> buildList { while (c.moveToNext()) add(ler(c)) } }

    fun ordem(id: Long): Ordem? = readableDatabase.rawQuery("SELECT * FROM ordem WHERE id=?", arrayOf("$id")).use { if (it.moveToFirst()) ler(it) else null }

    fun eventos(id: Long): List<Evento> = readableDatabase.rawQuery("SELECT quando, texto FROM evento WHERE ordem=? ORDER BY quando, rowid", arrayOf("$id"))
        .use { c -> buildList { while (c.moveToNext()) add(Evento(c.getLong(0), c.getString(1))) } }

    private inline fun <T> gravar(bloco: (SQLiteDatabase) -> T): T {
        val db = writableDatabase
        db.beginTransaction()
        return try { bloco(db).also { db.setTransactionSuccessful() } } finally { db.endTransaction(); versao.update { it + 1 } }
    }

    /** Insere (id 0) ou atualiza a ordem e registra o que aconteceu. */
    fun salvar(o: Ordem, evento: String): Long = gravar { db -> salvar(db, o, evento) }

    private fun salvar(db: SQLiteDatabase, o: Ordem, evento: String): Long {
        val id = if (o.id == 0L) db.insertOrThrow("ordem", null, valores(o)) else o.id.also { db.update("ordem", valores(o), "id=?", arrayOf("$it")) }
        evento(db, id, Evento(System.currentTimeMillis(), evento))
        return id
    }

    private fun evento(db: SQLiteDatabase, id: Long, e: Evento) {
        db.insertOrThrow("evento", null, ContentValues().apply { put("ordem", id); put("quando", e.quando); put("texto", e.texto) })
    }

    fun excluir(id: Long) = gravar { it.delete("ordem", "id=?", arrayOf("$id")) }

    /** Outra ordem ainda válida com o mesmo número. */
    fun repetida(numero: String, menos: Long = 0): Ordem? = if (numero.isBlank()) null else
        readableDatabase.rawQuery("SELECT * FROM ordem WHERE numero=? AND id<>? AND situacao<>'CANCELADA' LIMIT 1", arrayOf(numero.trim(), "$menos"))
            .use { if (it.moveToFirst()) ler(it) else null }

    /** Cadastra uma mensagem do grupo. O WhatsApp reenvia as anteriores a cada aviso, então cada uma só entra uma vez. */
    fun receber(grupo: String, remetente: String, texto: String, quando: Long): Long? {
        val chave = MessageDigest.getInstance("SHA-256").digest("${norm(grupo)}|$quando|$texto".toByteArray()).joinToString("") { "%02x".format(it) }
        var o = Ordem(mensagem = texto, remetente = remetente, criadaEm = quando).com(Leitor.ler(texto))
        repetida(o.numero)?.let { o = o.copy(situacao = Situacao.CONFERIR, alerta = "Já existe uma OS com o número ${o.numero}") }
        val db = writableDatabase
        val nova = db.insertWithOnConflict("lida", null, ContentValues().apply { put("chave", chave); put("quando", quando) }, SQLiteDatabase.CONFLICT_IGNORE) != -1L
        return if (nova) salvar(o, "Recebida do grupo") else null
    }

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
                for (k in COLUNAS) put(k, j.getString(k))
            }
            val id = db.insertOrThrow("ordem", null, cv)
            val ev = j.getJSONArray("eventos")
            for (k in 0 until ev.length()) evento(db, id, Evento(ev.getJSONObject(k).getLong("quando"), ev.getJSONObject(k).getString("texto")))
        }
    }

    companion object {
        @Volatile private var unico: Banco? = null
        fun de(c: Context): Banco = unico ?: synchronized(this) { unico ?: Banco(c.applicationContext).also { unico = it } }
        internal fun fecharParaTeste() { unico?.close(); unico = null }
    }
}

/** Ajustes do aparelho: grupo lido, equipes e sinais de funcionamento da leitura. */
class Ajustes(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var grupo: String
        get() = p.getString("grupo", "")!!
        set(v) = p.edit { putString("grupo", v.trim()) }

    var equipes: List<Equipe>
        get() = p.getString("equipes", null)?.let { s -> JSONArray(s).let { a -> List(a.length()) { a.getJSONObject(it).run { Equipe(getString("nome"), getString("telefone")) } } } }
            ?: listOf(Equipe("Equipe 1"), Equipe("Equipe 2"), Equipe("Equipe 3"))
        set(v) = p.edit { putString("equipes", JSONArray(v.map { JSONObject().put("nome", it.nome).put("telefone", it.telefone) }).toString()) }

    var ultimaLeitura: Long
        get() = p.getLong("ultima", 0)
        set(v) = p.edit { putLong("ultima", v) }

    /** Nomes de grupos vistos enquanto nenhum está configurado, para escolher em vez de digitar. */
    var gruposVistos: List<String>
        get() = p.getString("vistos", null)?.let { s -> JSONArray(s).let { a -> List(a.length()) { i -> a.getString(i) } } }.orEmpty()
        set(v) = p.edit { putString("vistos", JSONArray(v.take(15)).toString()) }
}
