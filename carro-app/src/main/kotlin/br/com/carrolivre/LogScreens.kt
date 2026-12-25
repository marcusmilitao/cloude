package br.com.carrolivre

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import br.com.carrolivre.core.DayTrips
import br.com.carrolivre.core.Maintenance
import br.com.carrolivre.core.MonthTrips
import br.com.carrolivre.core.PT
import br.com.carrolivre.core.Refuel
import br.com.carrolivre.core.Trip
import br.com.carrolivre.core.consumption
import br.com.carrolivre.core.refuelsCsv
import br.com.carrolivre.core.shortDate
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface Load<out T> {
    data object Waiting : Load<Nothing>
    data class Ready<T>(val value: T?) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

private suspend fun <T> CarModel.fetch(block: (br.com.carrolivre.core.CarService) -> T?): Load<T> = try {
    if (settings.blocked) Load.Failed("Entre de novo para ver as viagens.")
    else withContext(Dispatchers.IO) { Load.Ready(garage.service()?.let(block)) }
} catch (e: CancellationException) { throw e } catch (e: br.com.carrolivre.core.AccessDenied) {
    settings.blocked = true; changed(); Load.Failed(e.message.orEmpty())
} catch (e: IOException) { Load.Failed((e as? br.com.carrolivre.core.CarException)?.message ?: "Sem conexão com a Hyundai.") }

@Composable
fun TripsTab(model: CarModel) {
    val car = model.car ?: return
    var offset by rememberSaveable { mutableStateOf(0L) }
    val month = YearMonth.now().minusMonths(offset)
    var data by remember { mutableStateOf<Load<MonthTrips>>(Load.Waiting) }
    var day by remember(car, month) { mutableStateOf<LocalDate?>(null) }
    var retry by remember { mutableStateOf(0) }
    LaunchedEffect(car, month, retry) { data = Load.Waiting; data = model.fetch { it.month(car, month) } }
    val perKm = remember(model.version, car) { consumption(model.garage.db.refuels(car))?.costPerKm }

    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        TextButton({ offset++ }) { Text("Anterior") }
        Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", PT)).replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.titleLarge)
        TextButton({ offset-- }, enabled = offset > 0) { Text("Próximo") }
    }
    when (val d = data) {
        Load.Waiting -> Note("Buscando viagens…")
        is Load.Failed -> Block { Text(d.message); OutlinedButton({ retry++ }) { Text("Tentar de novo") } }
        is Load.Ready -> if (d.value == null) Block { Text("Nenhuma viagem neste mês.") } else {
            val trips = d.value
            Block {
                Text(km(trips.total.km), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                Summary(trips.total, perKm)
                Line("Viagens", trips.tripsPerDay.values.sum().toString())
                if (perKm == null) Note("Registre dois abastecimentos de tanque cheio no Diário para ver o custo.")
            }
            Block("Dias") {
                trips.tripsPerDay.filterValues { it > 0 }.keys.sortedDescending().forEach { date ->
                    val count = trips.tripsPerDay.getValue(date)
                    Line(date.format(DateTimeFormatter.ofPattern("EEEE, d", PT)), if (count == 1) "1 viagem" else "$count viagens",
                        Modifier.clickable { day = if (day == date) null else date }.padding(vertical = 12.dp))
                    if (day == date) Day(model, date, perKm)
                }
            }
        }
    }
}

@Composable
private fun Summary(t: Trip, perKm: Double?) {
    Line("Tempo dirigindo", duration(t.minutes))
    t.averageSpeed?.let { Line("Velocidade média", "%.0f km/h".format(PT, it)) }
    t.topSpeed?.let { Line("Velocidade máxima", "$it km/h") }
    perKm?.let { Line("Custo estimado", reais(it * t.km)) }
}

@Composable
private fun Day(model: CarModel, date: LocalDate, perKm: Double?) {
    val car = model.car ?: return
    var data by remember(date) { mutableStateOf<Load<DayTrips>>(Load.Waiting) }
    LaunchedEffect(date) { data = model.fetch { it.day(car, date) } }
    Column(Modifier.padding(start = 12.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (val d = data) {
            Load.Waiting -> Note("Buscando…")
            is Load.Failed -> Note(d.message)
            is Load.Ready -> if (d.value == null) Note("Sem detalhes deste dia.") else {
                Line("Total", km1(d.value.total.km)); Summary(d.value.total, perKm)
                d.value.trips.forEach { t ->
                    Line(t.time?.takeIf { it.length >= 4 }?.let { "${it.take(2)}:${it.substring(2, 4)}" } ?: "Viagem", "${km1(t.km)}, ${duration(t.minutes)}")
                }
            }
        }
    }
}

@Composable
fun LogTab(model: CarModel) {
    val car = model.car ?: return
    val db = model.garage.db
    val context = LocalContext.current
    val refuels = remember(model.version, car) { db.refuels(car) }
    val items = remember(model.version, car) { db.maintenance(car) }
    val odometer = model.snapshot?.odometer
    var removing by remember { mutableStateOf<Refuel?>(null) }
    var editing by remember { mutableStateOf<Maintenance?>(null) }
    var all by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(CreateDocument("text/csv")) { uri ->
        if (uri != null) model.message = runCatching {
            // BOM para o Excel abrir os acentos certo.
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(("\uFEFF" + refuelsCsv(refuels)).toByteArray()) }
        }.fold({ "Planilha salva." }, { "Não consegui salvar a planilha." })
    }

    if (model.refuelOpen && car.usesFuel) {
        RefuelForm(odometer, { model.refuelOpen = false }) { db.add(car, it); model.changed() }
        return
    }
    editing?.let { m ->
        MaintenanceForm(m, odometer, { editing = null }, { db.remove(m); model.changed() }) { db.save(car, it); model.changed() }
        return
    }
    if (car.usesFuel) Block("Abastecimentos") {
        val c = consumption(refuels)
        if (c != null) {
            Text("%.1f km/l".format(PT, c.kmPerLiter), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
            Line("Custo por km", reais(c.costPerKm)); Line("Medido em", km(c.km))
        } else Note("O consumo aparece depois de dois tanques cheios.")
        Button({ model.refuelOpen = true }) { Text("Registrar abastecimento") }
        (if (all) refuels else refuels.take(5)).forEach { r ->
            HorizontalDivider()
            Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Excluir") { removing = r }.padding(vertical = 8.dp)) {
                Line(shortDate(r.date), reais(r.cost))
                Note("${"%.2f".format(PT, r.liters)} l, ${km(r.odometer)}" + if (r.full) ", tanque cheio" else "")
            }
        }
        Row {
            if (refuels.size > 5) TextButton({ all = !all }) { Text(if (all) "Mostrar menos" else "Ver todos (${refuels.size})") }
            if (refuels.isNotEmpty()) TextButton({ export.launch("abastecimentos.csv") }) { Text("Exportar planilha") }
        }
    }
    Block("Manutenção") {
        if (items.isEmpty()) Note("Cadastre revisão, óleo, pneus ou seguro e receba um aviso antes de vencer. Os prazos estão no manual do carro.")
        items.forEach { m ->
            val today = LocalDate.now()
            HorizontalDivider()
            Column(Modifier.fillMaxWidth().clickable { editing = m }.padding(vertical = 8.dp)) {
                Text(m.name, fontWeight = FontWeight.Medium)
                val left = listOfNotNull(m.kmLeft(odometer)?.let { if (it > 0) "faltam ${km(it)}" else "passou ${km(-it)}" },
                    m.daysLeft(today)?.let { if (it >= 0) "vence em ${shortDate(m.dueDate!!)}" else "venceu em ${shortDate(m.dueDate!!)}" }).joinToString(", ")
                if (m.overdue(odometer, today) || m.soon(odometer, today)) Text(left, color = MaterialTheme.colorScheme.error) else Note(left)
            }
        }
        FilledTonalButton({ editing = Maintenance(0, "", 10_000, 12, odometer ?: 0.0, LocalDate.now()) }) { Text("Adicionar item") }
    }
    remember(model.version, car) { db.lowestBattery(car) }?.let { Block("Bateria 12 V") { Line("Menor carga em 30 dias", "$it%") } }

    removing?.let { r -> Ask("Excluir abastecimento?", "${shortDate(r.date)}, ${reais(r.cost)}", "Excluir", { removing = null }) { db.remove(r); model.changed() } }
}

private fun plain(v: Double?) = v?.takeIf { it > 0 }?.let { "%.0f".format(PT, it) }.orEmpty()

@Composable
private fun Form(title: String, valid: Boolean, dismiss: () -> Unit, save: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = dismiss)
    Block(title) {
        content()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ save(); dismiss() }, enabled = valid) { Text("Salvar") }
            TextButton(dismiss) { Text("Cancelar") }
        }
    }
}

@Composable
private fun RefuelForm(odometer: Double?, dismiss: () -> Unit, save: (Refuel) -> Unit) {
    var day by rememberSaveable { mutableStateOf(shortDate(LocalDate.now())) }
    var km by rememberSaveable { mutableStateOf(plain(odometer)) }
    var liters by rememberSaveable { mutableStateOf("") }
    var cost by rememberSaveable { mutableStateOf("") }
    var full by rememberSaveable { mutableStateOf(true) }
    val d = date(day)?.takeIf { it <= LocalDate.now() }
    val k = number(km); val l = number(liters)?.takeIf { it > 0 }; val c = number(cost)
    Form("Abastecimento", d != null && k != null && l != null && c != null, dismiss, { save(Refuel(0, d!!, k!!, l!!, c!!, full)) }) {
        Field("Data", day, KeyboardType.Text, d == null) { day = it }
        Field("Hodômetro (km)", km, KeyboardType.Decimal, km.isNotEmpty() && k == null) { km = it }
        Field("Litros", liters, KeyboardType.Decimal, liters.isNotEmpty() && l == null) { liters = it }
        Field("Valor total (R$)", cost, KeyboardType.Decimal, cost.isNotEmpty() && c == null) { cost = it }
        if (l != null && c != null) Note("${reais(c / l)} por litro")
        Toggle("Tanque cheio", null, full) { full = it }
    }
}

@Composable
private fun MaintenanceForm(m: Maintenance, odometer: Double?, dismiss: () -> Unit, remove: () -> Unit, save: (Maintenance) -> Unit) {
    var name by rememberSaveable(m.id) { mutableStateOf(m.name) }
    var everyKm by rememberSaveable(m.id) { mutableStateOf(m.everyKm?.toString().orEmpty()) }
    var months by rememberSaveable(m.id) { mutableStateOf(m.everyMonths?.toString().orEmpty()) }
    var lastKm by rememberSaveable(m.id) { mutableStateOf("%.0f".format(PT, m.lastKm)) }
    var lastDay by rememberSaveable(m.id) { mutableStateOf(shortDate(m.lastDate)) }
    val k = number(everyKm)?.toInt()?.takeIf { it in 1..999_999 }; val mo = months.trim().toIntOrNull()?.takeIf { it in 1..240 }
    val lk = number(lastKm); val ld = date(lastDay)
    val valid = name.isNotBlank() && (k != null || mo != null) && (everyKm.isBlank() || k != null) && (months.isBlank() || mo != null) && lk != null && ld != null
    Form(if (m.id == 0L) "Novo item" else "Manutenção", valid, dismiss, { save(m.copy(name = name.trim(), everyKm = k, everyMonths = mo, lastKm = lk!!, lastDate = ld!!)) }) {
        Field("O quê (ex.: revisão)", name) { name = it.take(40) }
        Field("A cada quantos km", everyKm, KeyboardType.Number, everyKm.isNotBlank() && k == null) { everyKm = it }
        Field("A cada quantos meses", months, KeyboardType.Number, months.isNotBlank() && mo == null) { months = it }
        Field("Último: km", lastKm, KeyboardType.Decimal, lk == null) { lastKm = it }
        Field("Último: data", lastDay, KeyboardType.Text, ld == null) { lastDay = it }
        if (m.id != 0L) Row {
            TextButton({ lastKm = plain(odometer).ifEmpty { lastKm }; lastDay = shortDate(LocalDate.now()) }) { Text("Fiz hoje") }
            TextButton({ remove(); dismiss() }) { Text("Excluir", color = MaterialTheme.colorScheme.error) }
        }
    }
}

private val DAYS = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(model: CarModel, askNotifications: () -> Unit) {
    val s = model.settings
    var leaving by remember { mutableStateOf(false) }
    var erase by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val context = LocalContext.current
    if (adding) { ReminderForm({ adding = false }) { s.reminders = s.reminders + it; model.reschedule(); askNotifications() }; return }
    model.version // relê os ajustes depois de cada mudança
    Block("Avisos") {
        if (!Notifications.allowed(context)) {
            Text("As notificações estão desligadas.", color = MaterialTheme.colorScheme.error)
            FilledTonalButton(askNotifications) { Text("Permitir notificações") }
        }
        Toggle("Vigiar em segundo plano", "Porta aberta, destrancado, bateria 12 V fraca, pneus, combustível e manutenção.", s.watch) { s.watch = it; model.reschedule() }
        if (s.watch) {
            Text("Conferir a cada")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30 to "30 min", 60 to "1 h", 180 to "3 h").forEach { (minutes, label) ->
                    FilterChip(s.interval == minutes, { s.interval = minutes; model.reschedule() }, { Text(label) })
                }
            }
            Note("Lê o que o carro já enviou à Hyundai, sem acordá-lo. O Android pode atrasar a conferência para poupar bateria.")
            Toggle("Confirmar com o carro", "Acorda o carro uma vez antes de avisar que ficou aberto ou destrancado.", s.confirm) { s.confirm = it; model.changed() }
        }
    }
    Block("Lembrete para climatizar") {
        Note("Avisa no horário; você confere se o carro está ao ar livre e liga com um toque.")
        s.reminders.forEachIndexed { i, r ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("%02d:%02d, ".format(r.hour, r.minute) + if (r.days.size == 7) "todo dia" else r.days.sorted().joinToString { DAYS[it - 1].lowercase() })
                TextButton({ s.reminders = s.reminders.filterIndexed { j, _ -> j != i }; model.reschedule() }) { Text("Excluir") }
            }
        }
        FilledTonalButton({ adding = true }) { Text("Adicionar horário") }
    }
    Block("Climas favoritos") {
        s.presets.forEach { p ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("${p.name}: ${p.temperature} °C, ${p.minutes} min", Modifier.weight(1f))
                TextButton({ s.presets = s.presets - p; model.changed() }) { Text("Excluir") }
            }
        }
    }
    Block("Conta") {
        Note("App independente, sem vínculo com a Hyundai. Se algo falhar, use o app oficial.")
        OutlinedButton({ leaving = true }) { Text("Sair") }
    }

    if (leaving) AlertDialog({ leaving = false }, title = { Text("Sair da conta?") }, text = {
        Column { Text("Senha e PIN serão apagados deste celular."); Toggle("Apagar também o diário e o histórico", "Não dá para desfazer.", erase) { erase = it } }
    }, confirmButton = { TextButton({ leaving = false; model.signOut(erase) }) { Text("Sair") } }, dismissButton = { TextButton({ leaving = false }) { Text("Cancelar") } })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderForm(dismiss: () -> Unit, save: (Reminder) -> Unit) {
    var time by rememberSaveable { mutableStateOf("07:30") }
    var days by remember { mutableStateOf((1..5).toSet()) }
    val match = Regex("""(\d{1,2}):(\d{2})""").matchEntire(time.trim())?.destructured?.let { (h, m) -> h.toInt() to m.toInt() }?.takeIf { it.first < 24 && it.second < 60 }
    Form("Novo lembrete", match != null && days.isNotEmpty(), dismiss, { save(Reminder(match!!.first, match.second, days)) }) {
        Field("Horário (hh:mm)", time, KeyboardType.Text, match == null) { time = it }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DAYS.forEachIndexed { i, name -> FilterChip(i + 1 in days, { days = if (i + 1 in days) days - (i + 1) else days + (i + 1) }, { Text(name) }) }
        }
    }
}
