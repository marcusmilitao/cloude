package br.com.acordazumbi.core

import br.com.swinglivre.core.Vec3
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** Quem joga, como aparece na tela. [avatar] é um data URL com o desenho, nunca a foto. */
class Profile(val name: String, val blade: BladeKind, val avatar: String)

enum class Mode { MAP, READY, PLAY, PAUSE, RESULT }

/** Pedido de uma tela ou celular para entrar; só entra se alguém aprovar no celular principal. */
class JoinRequest(val number: Int, val name: String?, private val answer: (Boolean) -> Unit) {
    /** Nome nulo: é uma tela. */
    val isScreen get() = name == null
    fun approve() = answer(true)
    fun deny() = answer(false)
}

/** Avisos para o celular principal. Chegam na thread do jogo ou da rede. */
interface SessionListener {
    fun onMode(mode: Mode) {}
    fun onEvent(event: GameEvent) {}
    fun onResult(result: StageResult) {}
    fun onJoin(request: JoinRequest) {}
    fun onPeers() {}
    fun recenter() {}
}

/**
 * O jogo inteiro no celular principal: estado, conexões e envio para as telas.
 * Tudo que muda o estado passa por [post] e roda numa única thread.
 */
class Session(
    asset: (String) -> ByteArray?, private val listener: SessionListener, port: Int = 8080,
    private val beaconPort: Int = Discovery.PORT, autoStart: Boolean = true,
) {
    private class Remote(val id: String, var link: WebSocketLink)
    private inner class Slot(var profile: Profile, val remote: Remote?) {
        @Volatile var pose = BladePose(Vec3.Y, 0.0, 0.0)
        var aim = 0.0
        var centered = false
        var awards = listOf<String>()
        val connected get() = remote == null || remote.link.open
        fun center() = if (remote == null) listener.recenter() else remote.link.send("center")
    }

    private val actions = ConcurrentLinkedQueue<() -> Unit>()
    private val screens = CopyOnWriteArrayList<WebSocketLink>()
    private val trusted = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private val slots = CopyOnWriteArrayList<Slot>()
    private var numbers = (10..99).shuffled().iterator()
    private var stars = IntArray(Stage.COUNT)
    private var difficulty = Difficulty.NORMAL
    private var stage = Stage.build(0)
    private var game: Game? = null
    private var clock = 0.0
    private var countdown = -1.0
    @Volatile var mode = Mode.MAP; private set
    @Volatile var selected = 0; private set
    @Volatile private var running = true

    val screenCount get() = screens.count { it.open }
    val partner get() = slots.firstOrNull { it.remote != null && it.connected }?.profile?.name

    private val server = LocalServer(asset, port, ::greet)
    private val beacon = Discovery.Beacon(server.port, beaconPort)
    val port get() = server.port

    init {
        if (autoStart) thread(isDaemon = true, name = "jogo", priority = 7) {
            var last = System.nanoTime()
            while (running) {
                Thread.sleep(15)
                val now = System.nanoTime()
                step(((now - last) / 1e9).coerceAtMost(0.1))
                last = now
            }
        }
    }

    fun post(action: () -> Unit) { actions += action }

    // --- comandos do celular principal ---

    fun trust(id: String) { trusted += id }

    fun setHost(profile: Profile, stars: IntArray) = post {
        if (slots.isEmpty()) slots += Slot(profile, null) else slots[0].profile = profile
        this.stars = stars.copyOf()
        broadcastPlayers()
    }

    fun blade(pose: BladePose) { slots.firstOrNull()?.pose = pose }
    fun strike(s: Strike) = post { strike(0, s) }
    fun awards(labels: List<String>) = post { slots.firstOrNull()?.awards = labels }
    fun select(index: Int) = post { if (mode == Mode.MAP) selected = index }

    fun play(index: Int, difficulty: Difficulty) = post { prepare(index, difficulty) }

    fun pause() = post {
        if (mode == Mode.PLAY || mode == Mode.READY) change(Mode.PAUSE)
    }

    /** Volta passando pela preparação, para dar tempo de se posicionar e recentrar. */
    fun resume() = post { if (mode == Mode.PAUSE) ready() }

    fun map() = post {
        game = null
        if (slots.removeIf { !it.connected }) broadcastPlayers()
        change(Mode.MAP)
    }

    fun close() {
        running = false
        beacon.close()
        server.close()
    }

    // --- conexões ---

    private fun greet(link: WebSocketLink) {
        var role: ((String) -> Unit)? = null
        var asked = false
        link.readLoop { text ->
            val now = role
            if (now != null) now(text)
            else if (!asked) {
                asked = true
                val f = text.split("|", limit = 5)
                val id = f.getOrElse(1) { "" }.take(40)
                val player = f[0] == "player"
                if (f[0] != "screen" && !player || id.length < 8 || player && f.size < 5) return@readLoop link.close()
                val name = if (player) f[3].take(16) else null
                fun enter() {
                    trusted += id
                    if (player) role = joinPlayer(link, id, Profile(name!!, BladeKind.entries.getOrElse(f[2].toIntOrNull() ?: 0) { BladeKind.FIREFLY }, picture(f[4])))
                    else { role = {}; post { screens += link; link.send("{\"t\":\"ok\"}"); sendPlayers(link); listener.onPeers() } }
                }
                if (id in trusted) enter()
                else {
                    val number = synchronized(this) { if (!numbers.hasNext()) numbers = (10..99).shuffled().iterator(); numbers.next() }
                    link.send(if (player) "wait $number" else "{\"t\":\"wait\",\"n\":$number}")
                    listener.onJoin(JoinRequest(number, name) { yes -> if (yes && link.open) enter() else link.close() })
                }
            }
        }
        post {
            screens -= link
            val slot = slots.find { it.remote?.link === link }
            if (slot != null) {
                if (mode == Mode.PLAY || mode == Mode.READY) change(Mode.PAUSE)
                else if (mode == Mode.MAP) { slots -= slot; broadcastPlayers() }
            }
            listener.onPeers()
        }
    }

    private fun joinPlayer(link: WebSocketLink, id: String, profile: Profile): (String) -> Unit {
        post {
            val known = slots.find { it.remote?.id == id }
            when {
                known != null -> { known.remote!!.link = link; known.profile = profile }
                slots.size >= MAX_PLAYERS || slots.isEmpty() -> { link.send("full"); return@post }
                mode == Mode.MAP || mode == Mode.RESULT -> slots += Slot(profile, Remote(id, link))
                else -> { link.send("busy"); return@post }
            }
            link.send("ok ${slots.indexOfFirst { it.remote?.id == id }}")
            link.send("mode ${mode.name}")
            broadcastPlayers()
            listener.onPeers()
        }
        return { text ->
            val slot = slots.find { it.remote?.link === link }
            val f = text.split(" ")
            if (slot != null) runCatching {
                fun d(i: Int) = f[i].toDouble().also { require(it.isFinite()) }
                when (f[0]) {
                    "b" -> slot.pose = BladePose(Vec3(d(1), d(2), d(3)).normalized(), d(4), d(5))
                    "k" -> Strike(f[1] == "1", d(2), d(3), d(4), d(5), d(6).coerceIn(0.0, 1.0)).let { s -> post { strike(slots.indexOf(slot), s) } }
                    "awards" -> text.removePrefix("awards ").split("|").filter { it.isNotBlank() }.take(6).map { it.take(40) }.let { post { slot.awards = it } }
                    "pause" -> pause()
                }
            }
        }
    }

    /** Só aceita imagem embutida, para um aparelho não mandar a tela buscar algo de fora. */
    private fun picture(url: String) = url.takeIf { it.matches(Regex("data:image/png;base64,[A-Za-z0-9+/=]*")) } ?: ""

    // --- jogo ---

    fun step(dt: Double) {
        while (true) (actions.poll() ?: break)()
        clock += dt
        when (mode) {
            Mode.READY -> aim(dt)
            Mode.PLAY -> {
                val g = game!!
                g.tick(dt, slots.take(g.players).map { it.pose })
                if (g.over) finish(g)
            }
            else -> {}
        }
        if (screens.isNotEmpty()) snapshot().let { s -> screens.forEach { it.latest(s) } }
    }

    private fun change(next: Mode) {
        mode = next
        clock = 0.0
        slots.forEach { it.remote?.link?.send("mode ${next.name}") }
        listener.onMode(next)
    }

    private fun prepare(index: Int, d: Difficulty) {
        if (slots.isEmpty()) return
        if (slots.removeIf { !it.connected }) broadcastPlayers()
        difficulty = d
        selected = index
        stage = Stage.build(index, slots.size, d)
        game = Game(stage, d, slots.size, ::event)
        ready()
    }

    private fun ready() {
        countdown = -1.0
        slots.forEach { it.aim = 0.0; it.centered = false; it.awards = emptyList() }
        change(Mode.READY)
    }

    private fun aim(dt: Double) {
        if (countdown >= 0) {
            countdown -= dt
            if (countdown < 0) change(Mode.PLAY)
            return
        }
        if (clock < AIM_DELAY) return
        for (s in slots) if (!s.centered) {
            s.aim = if (s.pose.pointing || !s.connected) (s.aim + dt / 0.8).coerceAtMost(1.0) else (s.aim - dt * 2).coerceAtLeast(0.0)
            if (s.aim >= 1) { s.centered = true; s.center() }
        }
        if (slots.all { it.centered }) countdown = 3.0
    }

    private fun strike(player: Int, s: Strike) {
        if (player < 0) return
        val g = game
        if (mode == Mode.PLAY && g != null && player < g.players) g.strike(player, s)
        else if (mode == Mode.RESULT && clock > 3 && s.cut == Cut.VERTICAL)
            prepare(if (g?.won == true && selected + 1 < Stage.COUNT) selected + 1 else selected, difficulty)
    }

    private fun event(e: GameEvent) {
        val o = Json().put("t", "e").put("k", e.type.name).put("p", e.player).put("f", e.foe?.ordinal ?: -1)
            .put("x", e.x).put("d", e.depth).put("v", e.value).put("s", e.text).toString()
        screens.forEach { it.send(o) }
        slots.forEachIndexed { i, s -> if (e.player < 0 || e.player == i) s.remote?.link?.send("ev ${e.type.name} ${e.value}") }
        listener.onEvent(e)
    }

    private fun finish(g: Game) {
        g.tallies.forEachIndexed { i, t ->
            val r = StageResult(stage.index, g.stars, g.players > 1, difficulty, t.score, t.woken, t.blocks, t.specials, g.bestCombo, t.cuts.toList(), t.looks.toList())
            val remote = slots.getOrNull(i)?.remote
            if (i == 0) { stars[r.stage] = maxOf(stars[r.stage], r.stars); listener.onResult(r) } else remote?.link?.send("result ${r.encode()}")
        }
        change(Mode.RESULT)
    }

    // --- telas ---

    private fun broadcastPlayers() = screens.forEach(::sendPlayers)

    private fun sendPlayers(link: WebSocketLink) = link.send(Json().put("t", "players").raw("list", slots.joinToString(",", "[", "]") {
        Json().put("name", it.profile.name).put("blade", it.profile.blade.ordinal).put("img", it.profile.avatar).toString()
    }).toString())

    private fun snapshot(): String {
        val o = Json().put("t", "s").put("m", mode.name).put("c", clock).put("sel", selected).put("stars", stars.joinToString(""))
            .put("st", stage.index).put("title", stage.title).put("wd", stage.world.ordinal).put("hard", difficulty.ordinal)
            .put("easy", if (difficulty == Difficulty.EASY) 1 else 0)
            .raw("bl", slots.joinToString(",", "[", "]") { "[${n(it.pose.dir.x)},${n(it.pose.dir.y)},${n(it.pose.dir.z)}]" })
        if (mode == Mode.READY) o.raw("aim", slots.joinToString(",", "[", "]") { n(it.aim) }).put("cd", countdown)
            .put("nf", if (game?.time == 0.0) stage.newFoe?.ordinal ?: -1 else -1)
        if (mode == Mode.PAUSE) o.put("gone", slots.firstOrNull { !it.connected }?.profile?.name ?: "")
        val g = game
        if (g != null) {
            o.put("h", g.hearts).put("cb", g.combo).put("mx", g.multiplier).put("li", g.light).put("wv", g.wave).put("pg", g.progress)
                .put("gt", g.time)
                .raw("sc", g.tallies.joinToString(",", "[", "]") { "${it.score}" })
                .raw("a", g.actors.joinToString(",", "[", "]") {
                    "[${it.id},${it.foe.ordinal},${n(it.lane)},${n(it.depth)},${it.hits},${n(it.dizzy)},${it.look}]" })
            if (stage.isBoss) o.raw("b", "[${g.bossLeft},${stage.bossHits},${g.bossMark?.ordinal ?: -1},${n(g.bossDizzy)}]")
            if (mode == Mode.RESULT) o.put("won", if (g.won) 1 else 0).put("rs", g.stars).put("bc", g.bestCombo)
                .put("last", if (selected + 1 >= Stage.COUNT) 1 else 0)
                .raw("wk", g.tallies.joinToString(",", "[", "]") { "${it.woken}" })
                .raw("aw", slots.joinToString(",", "[", "]") { s -> s.awards.joinToString(",", "[", "]") { Json.quote(it) } })
        }
        return o.toString()
    }

    private fun n(v: Double) = Json.number(v)

    companion object {
        const val MAX_PLAYERS = 2
        const val AIM_DELAY = 2.0
    }
}

/** O mínimo para escrever um objeto JSON. */
class Json {
    private val out = StringBuilder("{")
    fun raw(key: String, value: String) = apply {
        if (out.length > 1) out.append(',')
        out.append('"').append(key).append("\":").append(value)
    }
    fun put(key: String, value: String) = raw(key, quote(value))
    fun put(key: String, value: Int) = raw(key, value.toString())
    fun put(key: String, value: Double) = raw(key, number(value))
    override fun toString() = "$out}"

    companion object {
        /** Três casas bastam, e isto é bem mais rápido que String.format a cada quadro. */
        fun number(v: Double) = (Math.round(v * 1000) / 1000.0).toString()

        fun quote(s: String) = buildString {
            append('"')
            for (c in s) when {
                c == '"' || c == '\\' -> append('\\').append(c)
                c < ' ' -> append("\\u%04x".format(c.code))
                else -> append(c)
            }
            append('"')
        }
    }
}
