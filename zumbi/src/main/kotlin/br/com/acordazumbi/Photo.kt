package br.com.acordazumbi

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.media.ExifInterface
import android.media.FaceDetector
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import br.com.acordazumbi.core.Cartoon
import java.io.File
import kotlin.concurrent.thread

/** Empresta ao app de câmera um único arquivo temporário, apagado assim que a foto é lida. */
class PhotoProvider : ContentProvider() {
    override fun onCreate() = true
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(context!!), ParcelFileDescriptor.parseMode(mode))
    override fun getType(uri: Uri) = "image/jpeg"
    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0

    companion object {
        val uri: Uri = Uri.parse("content://br.com.acordazumbi.foto/foto.jpg")
        fun file(context: Context) = File(context.cacheDir, "foto.jpg")
    }
}

object Photo {
    private const val LIMIT = 1200

    /** Abre a foto já reduzida e na posição certa. Só fica na memória. */
    fun load(context: Context, uri: Uri): Bitmap? = runCatching {
        val open = { context.contentResolver.openInputStream(uri)!! }
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, size) }
        var sample = 1
        while (maxOf(size.outWidth, size.outHeight) / (sample * 2) >= LIMIT) sample *= 2
        val raw = open().use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }!!
        val m = Matrix()
        when (runCatching { open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrDefault(1)) {
            2 -> m.setScale(-1f, 1f)
            3 -> m.setRotate(180f)
            4 -> m.setScale(1f, -1f)
            5 -> { m.setRotate(90f); m.postScale(-1f, 1f) }
            6 -> m.setRotate(90f)
            7 -> { m.setRotate(-90f); m.postScale(-1f, 1f) }
            8 -> m.setRotate(-90f)
        }
        if (m.isIdentity) raw else Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
    }.getOrNull()

    /** Centro e distância entre os olhos do primeiro rosto, usando o detector do próprio Android. */
    fun findFace(photo: Bitmap): Pair<PointF, Float>? = runCatching {
        val w = photo.width and 1.inv() // o detector exige largura par
        val copy = Bitmap.createBitmap(w, photo.height, Bitmap.Config.RGB_565)
        Canvas(copy).drawBitmap(photo, 0f, 0f, null)
        val faces = arrayOfNulls<FaceDetector.Face>(1)
        if (FaceDetector(w, copy.height, 1).findFaces(copy, faces) == 0) null
        else PointF().also { faces[0]!!.getMidPoint(it) } to faces[0]!!.eyesDistance()
    }.getOrNull()

    fun cartoon(square: Bitmap): Bitmap {
        val n = square.width
        val px = IntArray(n * n)
        square.getPixels(px, 0, n, 0, 0, n, n)
        return Bitmap.createBitmap(Cartoon.draw(px, n), n, n, Bitmap.Config.ARGB_8888)
    }
}

/** Mostra a foto atrás de um molde oval; um dedo arrasta e dois aumentam. */
class CropView(context: Context, private val photo: Bitmap) : View(context) {
    private val matrix = Matrix()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val guide = RectF()
    private var placed = false
    private var lastX = 0f
    private var lastY = 0f
    private var pointer = -1
    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            matrix.postScale(d.scaleFactor, d.scaleFactor, d.focusX, d.focusY)
            invalidate()
            return true
        }
    })

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        val side = minOf(w, h) * 0.86f
        guide.set((w - side) / 2, (h - side) / 2, (w + side) / 2, (h + side) / 2)
        if (placed || w == 0) return
        placed = true
        val face = Photo.findFace(photo)
        // Entre os olhos fica um pouco acima do meio do rosto.
        val k = if (face != null) side * 0.36f / face.second else side / minOf(photo.width, photo.height)
        val cx = face?.first?.x ?: (photo.width / 2f)
        val cy = (face?.first?.y ?: (photo.height / 2f)) + (face?.second ?: 0f) * 0.35f
        matrix.setTranslate(-cx, -cy)
        matrix.postScale(k, k)
        matrix.postTranslate(guide.centerX(), guide.centerY())
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        pinch.onTouchEvent(e)
        val i = e.findPointerIndex(pointer)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { parent.requestDisallowInterceptTouchEvent(true); track(e, 0) }
            MotionEvent.ACTION_MOVE -> if (i >= 0) {
                if (!pinch.isInProgress) { matrix.postTranslate(e.getX(i) - lastX, e.getY(i) - lastY); invalidate() }
                track(e, i)
            }
            MotionEvent.ACTION_POINTER_UP -> if (e.getPointerId(e.actionIndex) == pointer) track(e, if (e.actionIndex == 0) 1 else 0)
        }
        return true
    }

    private fun track(e: MotionEvent, i: Int) { pointer = e.getPointerId(i); lastX = e.getX(i); lastY = e.getY(i) }

    override fun onDraw(canvas: Canvas) {
        canvas.drawBitmap(photo, matrix, paint)
        val oval = RectF(guide).apply { inset(width() * 0.06f, 0f) }
        val shade = Path().apply { fillType = Path.FillType.EVEN_ODD; addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW); addOval(oval, Path.Direction.CW) }
        paint.style = Paint.Style.FILL
        paint.color = 0xB01E1442.toInt()
        canvas.drawPath(shade, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = context.dp(4).toFloat()
        paint.color = Palette.sun
        canvas.drawOval(oval, paint)
        paint.color = Color.WHITE
    }

    fun crop(size: Int): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        c.drawColor(Color.GRAY)
        val m = Matrix(matrix)
        m.postTranslate(-guide.left, -guide.top)
        m.postScale(size / guide.width(), size / guide.height())
        c.drawBitmap(photo, m, Paint(Paint.FILTER_BITMAP_FLAG))
        return out
    }
}

class CropScreen(app: MainActivity, private val player: Player, private val photo: Bitmap) : Screen(app) {
    private val crop = CropView(app, photo)
    private var working = false
    override val view: LinearLayout = app.column {
        setPadding(app.dp(20), app.dp(12), app.dp(20), app.dp(20))
        adjust()
    }

    private fun LinearLayout.adjust() {
        removeAllViews()
        title("Encaixe o rosto")
        text("Arraste com um dedo e aumente com dois.", 16, Palette.muted)
        addView(crop, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = app.dp(12) })
        button("Virar desenho") {
            if (working) return@button
            working = true
            (it as android.widget.TextView).text = "Desenhando…"
            val square = crop.crop(320)
            thread(name = "desenho") {
                val face = Photo.cartoon(square)
                Handler(Looper.getMainLooper()).post { working = false; preview(face) }
            }
        }
        button("Cancelar", primary = false) { app.close() }
    }

    private fun LinearLayout.preview(face: Bitmap) {
        if (app.top !== this@CropScreen) return
        removeAllViews()
        title("Ficou assim!")
        text("A foto é descartada agora. Só este desenho fica guardado, e só neste celular.", 16, Palette.muted)
        addView(ImageView(app).apply { setImageBitmap(AvatarArt.draw(player, face)); contentDescription = "Novo avatar" },
            LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = app.dp(12) })
        button("Usar este desenho") { app.store.saveFace(player, face); app.close() }
        button("Ajustar de novo", primary = false) { adjust() }
    }
}
