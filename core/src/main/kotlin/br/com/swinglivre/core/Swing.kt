package br.com.swinglivre.core

/**
 * @param radius distância efetiva (m) entre o eixo de rotação do braço e a cabeça da raquete
 * @param ballFactor velocidade da bola / velocidade da cabeça da raquete
 */
enum class Sport(val label: String, val radius: Double, val ballFactor: Double) {
    TENNIS("Tênis", 0.95, 1.35),
    PADEL("Padel", 0.85, 1.20),
    PICKLEBALL("Pickleball", 0.80, 1.10),
}

enum class ShotType(val label: String, val plural: String) {
    FOREHAND("Forehand", "forehands"),
    BACKHAND("Backhand", "backhands"),
    OVERHEAD("Saque / smash", "saques"),
    VOLLEY("Voleio", "voleios"),
}

enum class Spin(val label: String) { TOPSPIN("Topspin"), FLAT("Chapado"), SLICE("Slice") }

enum class Sensitivity(val label: String, val minHeadSpeed: Double) {
    HIGH("Alta (golpes leves)", 6.0),
    MEDIUM("Média", 9.0),
    LOW("Baixa (só golpes fortes)", 13.0),
}

data class SwingConfig(
    val sport: Sport = Sport.TENNIS,
    val leftHanded: Boolean = false,
    val sensitivity: Sensitivity = Sensitivity.MEDIUM,
    /** Limite do giroscópio em rad/s; acima disso a velocidade real é desconhecida. */
    val gyroLimit: Double = Double.MAX_VALUE,
)

/** Resultado conhecido já no instante do impacto. Velocidades em km/h, estimadas. */
data class Shot(
    val type: ShotType,
    val spin: Spin,
    val headKmh: Double,
    val ballKmh: Double,
    val saturated: Boolean,
) {
    val ballText get() = (if (saturated) "≥ " else "") + Math.round(ballKmh)
    val headText get() = (if (saturated) "≥ " else "") + Math.round(headKmh)
}

class SwingSample(val timeMs: Double, val orientation: Quat, val speedKmh: Double)

/** Golpe completo, com o trajeto para o replay. */
class Swing(val shot: Shot, val samples: List<SwingSample>, val contactIndex: Int)
