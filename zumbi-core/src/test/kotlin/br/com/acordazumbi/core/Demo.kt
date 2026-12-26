package br.com.acordazumbi.core

import java.io.File

/**
 * Sobe o jogo com jogadores automáticos: http://127.0.0.1:PORTA
 * Argumentos: porta, fase, dificuldade, jogadores, arquivos PNG de avatar. Fase -1 fica no mapa.
 */
fun main(args: Array<String>) {
    val port = args.getOrNull(0)?.toInt() ?: 8080
    val stage = args.getOrNull(1)?.toInt() ?: 0
    val difficulty = Difficulty.entries[args.getOrNull(2)?.toInt() ?: 1]
    val players = args.getOrNull(3)?.toInt() ?: 1
    val web = File(System.getProperty("web") ?: "../zumbi/src/main/assets")
    fun picture(i: Int) = args.getOrNull(4 + i)?.let { "data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(File(it).readBytes()) } ?: ""
    lateinit var session: Session
    session = Session({ File(web, it).takeIf(File::exists)?.readBytes() }, object : SessionListener {
        override fun onJoin(request: JoinRequest) = request.approve()
        override fun onMode(mode: Mode) = println(mode)
        override fun onResult(result: StageResult) { println(result); session.awards(listOf("Bom dia!", "Ninja de Pantufa")) }
    }, port, beaconPort = port + 1000)
    session.setHost(Profile("Ana", BladeKind.entries[args.getOrNull(6)?.toInt() ?: 0], picture(0)), IntArray(Stage.COUNT) { if (it < stage) 1 + it % 3 else 0 })
    session.select(maxOf(0, stage))
    if (players > 1) {
        val link = WebSocketLink.connect("127.0.0.1", session.port)
        link.send("player|demo-celular-2|1|Beto|" + picture(1))
        Thread { link.readLoop {} }.start()
        Thread { while (true) { Thread.sleep(16); link.send("b 0.2 0.9 0.35 0.0 2.0") } }.start()
        Thread.sleep(500)
    }
    if (stage >= 0) { Thread.sleep(500); session.play(stage, difficulty) }
    // Os movimentos passam pelo detector de verdade; o robô só olha a tela.
    val tracker = BladeTracker(session::strike)
    val motion = Motion { t, g, a -> tracker.onSample(t, g, a); session.blade(tracker.pose); Thread.sleep(0, 1); pace(t) }
    val cuts = Cut.entries
    var i = 0
    motion.hold(5.5)
    while (true) { motion.cut(cuts[i++ % 4], i % 8 < 4); motion.to(0.1, 0.5, 0.3); if (i % 5 == 0) { motion.to(0.1, 1.4, 0.3); motion.hold(0.8) } }
}

private var origin = 0L
private fun pace(t: Long) {
    val now = System.nanoTime()
    if (origin == 0L) origin = now - t
    val ahead = t - (now - origin)
    if (ahead > 2_000_000) Thread.sleep(ahead / 1_000_000)
}
