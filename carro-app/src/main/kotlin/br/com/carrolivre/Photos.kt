package br.com.carrolivre

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import br.com.carrolivre.core.Photo
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Recorta uma vista. Se o arquivo não tiver as medidas anunciadas, mostra a imagem inteira. */
fun crop(file: File, sizes: List<Int>, view: Photo.View): Bitmap? {
    val whole = BitmapFactory.decodeFile(file.path) ?: return null
    val v = Photo(ByteArray(0), sizes).views.first { it.view == view }
    if (v.x + v.width > whole.width || v.height > whole.height) return whole
    return Bitmap.createBitmap(whole, v.x, 0, v.width, v.height).also { if (it != whole) whole.recycle() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoPage(model: CarModel, photo: SavedPhoto) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val car = model.car ?: return
    val file = model.garage.db.file(photo)
    var view by rememberSaveable { mutableStateOf(Photo.View.FRONT) }
    var erase by remember { mutableStateOf(false) }
    // null = abrindo; Result vazio = arquivo ilegível
    val image by produceState<Result<Bitmap?>?>(null, photo, view) { value = null; value = withContext(Dispatchers.IO) { Result.success(crop(file, photo.sizes, view)) } }
    BackHandler { model.photo = null }

    TextButton({ model.photo = null }) { Text("Voltar") }
    Text("Câmeras 360°", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
    Note(moment(photo.at))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Photo.View.entries.forEach { FilterChip(it == view, { view = it }, { Text(it.label) }) }
    }
    val bitmap = image?.getOrNull()
    if (bitmap != null) Image(bitmap.asImageBitmap(), "Câmera: ${view.label}",
        Modifier.fillMaxWidth().aspectRatio(bitmap.width.toFloat() / bitmap.height).clip(RoundedCornerShape(16.dp)))
    else Note(if (image == null) "Abrindo…" else "Não foi possível abrir esta foto.")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton({ scope.launch {
            val copy = withContext(Dispatchers.IO) { runCatching { copyToShare(context, bitmap!!, photo, view) }.getOrNull() }
            if (copy == null) model.message = "Não foi possível compartilhar a foto." else context.sharePhoto(copy)
        } }, enabled = bitmap != null) { Text("Compartilhar") }
        OutlinedButton({ erase = true }) { Text("Apagar") }
    }
    val others = remember(model.version, photo, car) { model.garage.db.photos(car).filter { it != photo } }
    if (others.isNotEmpty()) Block("Outras fotos") {
        others.forEach { Text(moment(it.at), Modifier.fillMaxWidth().clickable { model.photo = it }.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.primary) }
    }
    if (erase) Ask("Apagar esta foto?", "As cinco vistas somem deste celular.", "Apagar", { erase = false }) { model.delete(photo) }
}

private fun copyToShare(context: Context, bitmap: Bitmap, photo: SavedPhoto, view: Photo.View): File {
    val dir = File(context.cacheDir, "shared").apply { mkdirs() }
    // Guarda só a cópia mais recente; o app que recebeu já teve tempo de ler as antigas.
    dir.listFiles()?.forEach { it.delete() }
    return File(dir, "carro-${photo.at.epochSecond}-${view.name.lowercase()}.jpg").also { f ->
        f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    }
}

private fun Context.sharePhoto(file: File) {
    val uri = FileProvider.getUriForFile(this, "$packageName.photos", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri(null, uri) }
    startActivity(Intent.createChooser(send, null))
}
