package br.com.acordazumbi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import br.com.acordazumbi.core.BladeKind
import br.com.acordazumbi.core.Difficulty
import br.com.acordazumbi.core.Hat
import br.com.acordazumbi.core.Profile
import br.com.acordazumbi.core.Progress
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** Uma pessoa que joga neste aparelho. */
class Player(
    val id: String, var name: String, var skin: Int = 0, var hair: Int = 0, var hairColor: Int = 0, var outfit: Int = 0,
    var hat: Hat = Hat.NONE, var blade: BladeKind = BladeKind.FIREFLY, var progress: Progress = Progress(),
)

/** Tudo que o app guarda, sempre no aparelho: perfis, progresso, ajustes e o desenho do rosto. */
class Store(private val context: Context) {
    private val prefs = context.getSharedPreferences("jogo", Context.MODE_PRIVATE)
    private val faces = File(context.filesDir, "rostos").apply { mkdirs() }
    val players = mutableListOf<Player>()

    var sound by flag("som")
    var voice by flag("voz")
    var vibration by flag("vibracao")
    var difficulty: Difficulty
        get() = Difficulty.entries.getOrElse(prefs.getInt("dificuldade", 1)) { Difficulty.NORMAL }
        set(v) = prefs.edit().putInt("dificuldade", v.ordinal).apply()
    /** Identifica este celular para o outro reconhecer uma reconexão; não diz nada sobre a pessoa. */
    val device: String = prefs.getString("aparelho", null) ?: UUID.randomUUID().toString().also { prefs.edit().putString("aparelho", it).apply() }

    init {
        runCatching {
            val list = JSONArray(prefs.getString("perfis", "[]"))
            for (i in 0 until list.length()) list.getJSONObject(i).run {
                players += Player(getString("id"), getString("nome"), getInt("pele"), getInt("cabelo"), getInt("corCabelo"), getInt("roupa"),
                    Hat.entries.find { it.name == getString("chapeu") } ?: Hat.NONE,
                    BladeKind.entries.find { it.name == getString("espada") } ?: BladeKind.FIREFLY, Progress.decode(getString("progresso")))
            }
        }
        if (players.isEmpty()) add("Jogador 1")
    }

    val player get() = players.find { it.id == prefs.getString("atual", null) } ?: players.first()

    fun choose(p: Player) = prefs.edit().putString("atual", p.id).apply()

    fun add(name: String): Player {
        val n = players.size
        val p = Player(UUID.randomUUID().toString(), name, skin = n % 6, hair = n % 4, hairColor = n % 6, outfit = n % 6)
        players += p
        choose(p)
        save()
        return p
    }

    fun remove(p: Player) {
        deleteFace(p)
        players -= p
        if (players.isEmpty()) add("Jogador 1") else { choose(players.first()); save() }
    }

    fun save() {
        val list = JSONArray()
        for (p in players) list.put(JSONObject().put("id", p.id).put("nome", p.name).put("pele", p.skin).put("cabelo", p.hair)
            .put("corCabelo", p.hairColor).put("roupa", p.outfit).put("chapeu", p.hat.name).put("espada", p.blade.name)
            .put("progresso", p.progress.encode()))
        prefs.edit().putString("perfis", list.toString()).apply()
    }

    private fun faceFile(p: Player) = File(faces, "${p.id}.png")
    fun face(p: Player): Bitmap? = faceFile(p).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }
    fun saveFace(p: Player, face: Bitmap) = faceFile(p).outputStream().use { face.compress(Bitmap.CompressFormat.PNG, 100, it) }
    fun deleteFace(p: Player) = faceFile(p).delete()

    /** O que vai para a tela do jogo: nome, espada e o avatar já desenhado. */
    fun profile(p: Player): Profile {
        val out = ByteArrayOutputStream()
        AvatarArt.draw(p, face(p)).compress(Bitmap.CompressFormat.PNG, 100, out)
        return Profile(p.name.replace('|', ' '), p.blade, "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP))
    }

    private fun flag(key: String) = object : kotlin.properties.ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>) = prefs.getBoolean(key, true)
        override fun setValue(thisRef: Any?, property: kotlin.reflect.KProperty<*>, value: Boolean) = prefs.edit().putBoolean(key, value).apply()
    }
}
