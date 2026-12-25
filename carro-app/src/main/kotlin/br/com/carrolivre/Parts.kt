package br.com.carrolivre

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import br.com.carrolivre.core.PT
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val Light = lightColorScheme(
    primary = Color(0xFF0B4F4A), onPrimary = Color.White, primaryContainer = Color(0xFFCFE6E1), onPrimaryContainer = Color(0xFF06322F),
    secondaryContainer = Color(0xFFDDE5E1), onSecondaryContainer = Color(0xFF1B2623),
    tertiaryContainer = Color(0xFFFFE2B8), onTertiaryContainer = Color(0xFF4A2F00),
    background = Color(0xFFF3F5F2), onBackground = Color(0xFF17201D), surface = Color(0xFFF3F5F2), onSurface = Color(0xFF17201D),
    onSurfaceVariant = Color(0xFF52605B), surfaceContainerLow = Color.White, surfaceContainer = Color(0xFFE9EDE9), surfaceContainerHigh = Color(0xFFFFFFFF),
    outline = Color(0xFF75837D), outlineVariant = Color(0xFFD3DAD6))
private val Dark = darkColorScheme(
    primary = Color(0xFF8AD3C8), onPrimary = Color(0xFF05302C), primaryContainer = Color(0xFF17463F), onPrimaryContainer = Color(0xFFCDEBE5),
    secondaryContainer = Color(0xFF2A3632), onSecondaryContainer = Color(0xFFDDE7E3),
    tertiaryContainer = Color(0xFF55390A), onTertiaryContainer = Color(0xFFFFDFAE),
    background = Color(0xFF0F1513), onBackground = Color(0xFFE6ECE9), surface = Color(0xFF0F1513), onSurface = Color(0xFFE6ECE9),
    onSurfaceVariant = Color(0xFFA5B3AD), surfaceContainerLow = Color(0xFF19211E), surfaceContainer = Color(0xFF151C1A), surfaceContainerHigh = Color(0xFF222B28),
    outline = Color(0xFF87958F), outlineVariant = Color(0xFF34403B))

@Composable
fun AppTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)

@Composable
fun Page(padding: PaddingValues, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)

@Composable
fun Block(title: String? = null, color: Color = MaterialTheme.colorScheme.surfaceContainerLow, content: @Composable ColumnScope.() -> Unit) =
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = color) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }

@Composable
fun Line(label: String, value: String, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
    Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, fontWeight = FontWeight.Medium)
}

@Composable
fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Toggle(label: String, detail: String?, on: Boolean, change: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = change).heightIn(min = 48.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(label); if (detail != null) Note(detail) }
        Switch(on, null)
    }

@Composable
fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text, error: Boolean = false, change: (String) -> Unit) =
    OutlinedTextField(value, change, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, isError = error,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard))

@Composable
fun Ask(title: String, text: String, confirm: String, dismiss: () -> Unit, action: () -> Unit) = AlertDialog(
    onDismissRequest = dismiss, title = { Text(title) }, text = { Text(text) },
    confirmButton = { TextButton({ dismiss(); action() }) { Text(confirm) } }, dismissButton = { TextButton(dismiss) { Text("Cancelar") } })

fun km(v: Double) = "%,.0f km".format(PT, v)
fun km1(v: Double) = "%,.1f km".format(PT, v)
fun reais(v: Double) = "R$ " + "%,.2f".format(PT, v)
fun duration(minutes: Int) = if (minutes < 60) "$minutes min" else "${minutes / 60} h ${"%02d".format(minutes % 60)}"
/** Aceita "1.234,5", "1234,5" e "45.32". */
fun number(text: String): Double? = text.trim().let {
    if (',' in it) it.replace(".", "").replace(',', '.') else if (Regex("""\d{1,3}(\.\d{3})+""").matches(it)) it.replace(".", "") else it
}.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }
/** Só dígitos e barras: 25/12/2026. */
fun date(text: String): LocalDate? = runCatching { LocalDate.parse(text.trim(), DateTimeFormatter.ofPattern("d/M/uuuu")) }.getOrNull()
fun ago(at: Instant, now: Instant = Instant.now()): String = Duration.between(at, now).toMinutes().let {
    when { it < 1 -> "agora"; it < 60 -> "há $it min"; it < 48 * 60 -> "há ${it / 60} h"; else -> "há ${it / 1440} dias" }
}
fun moment(at: Instant): String = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", PT).withZone(ZoneId.systemDefault()).format(at)
