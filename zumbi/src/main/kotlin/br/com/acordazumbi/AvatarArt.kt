package br.com.acordazumbi

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import br.com.acordazumbi.core.Hat
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Desenha o herói de corpo inteiro em 400×500, com fundo transparente. A cabeça fica em (200, 180). */
object AvatarArt {
    val SKINS = listOf("#FBDCC0", "#F7CFA6", "#E0A878", "#B97A4C", "#8A5634", "#5E3A24").map(Color::parseColor)
    val HAIR_COLORS = listOf("#3A2416", "#1F1A24", "#7A4A2A", "#E8B04A", "#C4552D", "#D9D3CF", "#FF6FB0", "#4DB8FF").map(Color::parseColor)
    val OUTFITS = listOf("#FF6F61", "#4DB8FF", "#8FD14F", "#B06BFF", "#FFB03B", "#2EC4B6").map(Color::parseColor)
    val HAIRS = listOf("Curto", "Cacheado", "Longo", "Marias-chiquinhas", "Sem cabelo")
    private val INK = Color.parseColor("#2A1746")

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND }

    private fun Canvas.shape(p: Path, color: Int, width: Float = 8f) {
        fill.color = color
        drawPath(p, fill)
        if (width > 0) { line.color = INK; line.strokeWidth = width; drawPath(p, line) }
    }
    private fun Canvas.oval(x: Float, y: Float, rx: Float, ry: Float, color: Int, width: Float = 8f) =
        shape(Path().apply { addOval(RectF(x - rx, y - ry, x + rx, y + ry), Path.Direction.CW) }, color, width)
    private fun Canvas.box(l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int, width: Float = 8f) =
        shape(Path().apply { addRoundRect(RectF(l, t, r, b), radius, radius, Path.Direction.CW) }, color, width)
    private fun Canvas.poly(color: Int, width: Float, vararg v: Float) = shape(Path().apply {
        moveTo(v[0], v[1]); for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1]); close()
    }, color, width)
    private fun Canvas.limb(x1: Float, y1: Float, x2: Float, y2: Float, w: Float, color: Int) {
        line.color = INK; line.strokeWidth = w + 14; drawLine(x1, y1, x2, y2, line)
        line.color = color; line.strokeWidth = w; drawLine(x1, y1, x2, y2, line)
    }
    private fun Canvas.star(x: Float, y: Float, r: Float, color: Int, points: Int = 5, inner: Float = 0.48f, width: Float = 6f) =
        poly(color, width, *FloatArray(points * 4) { i ->
            val k = i / 2
            val a = -PI / 2 + k * PI / points
            val q = if (k % 2 == 0) r else r * inner
            if (i % 2 == 0) x + (cos(a) * q).toFloat() else y + (sin(a) * q).toFloat()
        })
    private fun darker(c: Int) = Color.rgb(Color.red(c) * 7 / 10, Color.green(c) * 7 / 10, Color.blue(c) * 7 / 10)

    fun draw(p: Player, face: Bitmap?): Bitmap {
        val out = Bitmap.createBitmap(400, 500, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val skin = SKINS[p.skin % SKINS.size]
        val cloth = OUTFITS[p.outfit % OUTFITS.size]
        val cape = OUTFITS[(p.outfit + 3) % OUTFITS.size]
        val hair = HAIR_COLORS[p.hairColor % HAIR_COLORS.size]
        c.shape(Path().apply { moveTo(150f, 290f); quadTo(70f, 380f, 66f, 468f); quadTo(200f, 440f, 334f, 468f); quadTo(330f, 380f, 250f, 290f); close() }, cape)
        c.limb(172f, 410f, 170f, 470f, 34f, darker(cloth)); c.limb(228f, 410f, 230f, 470f, 34f, darker(cloth))
        c.box(132f, 456f, 192f, 492f, 16f, 0xFF6B4A34.toInt()); c.box(208f, 456f, 268f, 492f, 16f, 0xFF6B4A34.toInt())
        c.limb(262f, 318f, 320f, 262f, 30f, cloth); c.limb(138f, 318f, 92f, 374f, 30f, cloth); c.oval(88f, 382f, 19f, 19f, skin)
        c.save(); c.rotate(18f, 326f, 250f) // Espadinha erguida.
        c.poly(0xFFFFF3A0.toInt(), 6f, 315f, 226f, 326f, 96f, 337f, 226f); c.box(300f, 224f, 352f, 238f, 7f, 0xFFFFB03B.toInt(), 6f); c.restore()
        c.oval(324f, 256f, 20f, 20f, skin)
        c.box(130f, 284f, 270f, 428f, 44f, cloth); c.box(134f, 384f, 266f, 406f, 4f, 0xFF6B4A34.toInt(), 6f); c.star(200f, 344f, 27f, 0xFFFFD34D.toInt())
        head(c, p, face, skin, hair)
        hat(c, p.hat)
        return out
    }

    private fun head(c: Canvas, p: Player, face: Bitmap?, skin: Int, hair: Int) {
        if (face != null) {
            val r = RectF(200f - 100, 180f - 114, 200f + 100, 180f + 114)
            val shader = BitmapShader(face, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val k = r.height() / face.height
            shader.setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate(200f - face.width * k / 2, r.top) })
            fill.shader = shader
            fill.color = Color.WHITE
            c.drawOval(r, fill)
            fill.shader = null
            line.color = INK; line.strokeWidth = 10f; c.drawOval(r, line)
            return
        }
        when (p.hair) {
            1 -> for (i in 0 until 9) { val a = PI + i * PI / 8; c.oval(200 + (cos(a) * 92).toFloat(), 160 + (sin(a) * 82).toFloat(), 34f, 34f, hair) }
            2 -> c.box(88f, 86f, 312f, 296f, 90f, hair)
            3 -> { c.oval(86f, 150f, 36f, 46f, hair); c.oval(314f, 150f, 36f, 46f, hair) }
        }
        c.oval(102f, 188f, 18f, 24f, skin); c.oval(298f, 188f, 18f, 24f, skin)
        c.oval(200f, 180f, 98f, 100f, skin)
        if (p.hair != 4) c.shape(Path().apply {
            moveTo(104f, 162f); cubicTo(96f, 50f, 304f, 50f, 296f, 162f)
            if (p.hair == 1) { quadTo(270f, 118f, 240f, 132f); quadTo(210f, 108f, 180f, 132f); quadTo(140f, 112f, 104f, 162f) }
            else { quadTo(262f, 128f, 246f, 108f); quadTo(190f, 146f, 104f, 162f) }
            close()
        }, hair)
        for (x in listOf(162f, 238f)) { c.oval(x, 186f, 17f, 21f, Color.WHITE, 5f); c.oval(x + 3, 189f, 9f, 12f, INK, 0f); c.oval(x + 6, 184f, 4f, 4f, Color.WHITE, 0f) }
        c.oval(136f, 218f, 16f, 10f, 0x66FF6E8C, 0f); c.oval(264f, 218f, 16f, 10f, 0x66FF6E8C, 0f)
        c.shape(Path().apply { moveTo(172f, 220f); quadTo(200f, 262f, 228f, 220f); quadTo(200f, 230f, 172f, 220f); close() }, 0xFFC23B5E.toInt(), 6f)
    }

    private fun hat(c: Canvas, hat: Hat) {
        when (hat) {
            Hat.NONE -> {}
            Hat.CAP -> {
                c.shape(Path().apply { moveTo(102f, 122f); cubicTo(130f, 10f, 250f, 0f, 318f, 60f); quadTo(340f, 90f, 332f, 134f); quadTo(312f, 92f, 298f, 122f); close() }, 0xFF6C8CFF.toInt())
                c.oval(332f, 144f, 18f, 18f, Color.WHITE); c.box(92f, 106f, 308f, 138f, 16f, Color.WHITE)
            }
            Hat.BAND -> { c.poly(0xFFE0405A.toInt(), 7f, 300f, 124f, 366f, 100f, 356f, 134f, 374f, 160f, 300f, 142f); c.box(98f, 112f, 302f, 142f, 10f, 0xFFE0405A.toInt()) }
            Hat.ROOSTER -> { for ((x, y) in listOf(160f to 66f, 240f to 66f, 200f to 48f)) c.oval(x, y, 30f, 36f, 0xFFFF4D4D.toInt()); c.box(140f, 68f, 260f, 94f, 13f, 0xFFFF4D4D.toInt(), 0f) }
            Hat.POT -> { c.limb(300f, 60f, 368f, 48f, 14f, 0xFF5A4A6A.toInt()); c.box(110f, 24f, 290f, 108f, 24f, 0xFFA9B4C6.toInt()); c.box(98f, 98f, 302f, 120f, 11f, 0xFFCFD8E6.toInt()) }
            Hat.CROWN -> { c.poly(0xFFFFD34D.toInt(), 8f, 122f, 100f, 108f, 14f, 158f, 54f, 200f, 6f, 242f, 54f, 292f, 14f, 278f, 100f); c.oval(200f, 78f, 11f, 11f, 0xFFFF5B6E.toInt(), 4f) }
            Hat.HELMET -> { c.shape(Path().apply { moveTo(96f, 150f); cubicTo(90f, 30f, 310f, 30f, 304f, 150f); lineTo(262f, 128f); lineTo(138f, 128f); close() }, 0xFFB8C4D8.toInt()); c.poly(0xFFE0405A.toInt(), 7f, 188f, 52f, 200f, 4f, 270f, 20f, 214f, 54f) }
            Hat.SUN -> { c.star(200f, 56f, 54f, 0xFFFF9F3B.toInt(), 10, 0.66f); c.oval(200f, 56f, 30f, 30f, 0xFFFFD34D.toInt(), 5f) }
        }
    }
}
