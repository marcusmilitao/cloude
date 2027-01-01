package br.com.carrolivre

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import br.com.carrolivre.core.Car
import br.com.carrolivre.core.Climate
import br.com.carrolivre.core.Place
import br.com.carrolivre.core.Snapshot
import kotlin.math.roundToInt

typealias Auth = (String, () -> Unit) -> Unit

@Composable
fun Screens(model: CarModel, auth: Auth, askNotifications: () -> Unit) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(model.message) {
        model.message?.let { snack.showSnackbar(it, withDismissAction = true, duration = SnackbarDuration.Long); model.message = null }
    }
    LaunchedEffect(model.signedIn) { if (model.signedIn && !model.settings.demo) askNotifications() }
    Scaffold(
        Modifier.imePadding(),
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            if (model.signedIn) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(model.tab == tab, { model.tab = tab }, label = { Text(tab.label) }, icon = {
                        Icon(when (tab) {
                            Tab.CAR -> Icons.Default.Home
                            Tab.TRIPS -> Icons.Default.Place
                            Tab.LOG -> Icons.AutoMirrored.Default.List
                            Tab.SETTINGS -> Icons.Default.Settings
                        }, null)
                    })
                }
            }
        },
    ) { padding ->
        Page(padding) {
            if (!model.signedIn) { SignIn(model); return@Page }
            if (model.busy != null) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Note(model.busy.orEmpty()); LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (model.settings.demo) Block(color = MaterialTheme.colorScheme.tertiaryContainer) {
                Text("Demonstração: este carro e estes números são inventados.")
                TextButton({ model.signOut(true) }) { Text("Entrar com minha conta") }
            }
            when (model.tab) {
                Tab.CAR -> model.photo?.let { PhotoPage(model, it) } ?: CarTab(model, auth)
                Tab.TRIPS -> TripsTab(model)
                Tab.LOG -> LogTab(model)
                Tab.SETTINGS -> SettingsTab(model, askNotifications)
            }
        }
    }
}

@Composable
private fun SignIn(model: CarModel) {
    var email by rememberSaveable { mutableStateOf("") }
    // Senha e PIN ficam fora do estado salvo pelo sistema.
    var password by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    val free = model.busy == null
    Text("Carro Livre", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp))
    Text("Seu Hyundai, com avisos, diário de gastos e modo vigia.", style = MaterialTheme.typography.titleMedium)
    Note("Use a mesma conta do Bluelink Brasil. App independente, sem vínculo com a Hyundai.")
    Field("E-mail", email, KeyboardType.Email) { email = it }
    OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Senha") }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    OutlinedTextField(pin, { new -> pin = new.filter(Char::isDigit).take(8) }, Modifier.fillMaxWidth(), label = { Text("PIN do Bluelink") }, singleLine = true,
        supportingText = { Text("O mesmo que o app oficial pede para trancar e destrancar.") },
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
    Button({ model.signIn(email, password, pin) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = free && email.isNotBlank() && password.isNotEmpty() && pin.length >= 4) {
        Text(model.busy ?: "Entrar")
    }
    TextButton({ model.startDemo() }, Modifier.fillMaxWidth(), enabled = free) { Text("Ver com um carro de demonstração") }
    Note("Senha e PIN ficam cifrados neste celular e só são enviados à Hyundai.")
}

private enum class Confirm { UNLOCK, OPEN_WINDOWS, CLOSE_WINDOWS, WAKE, PHOTO }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarTab(model: CarModel, auth: Auth) {
    val car = model.car ?: return
    val s = model.snapshot
    val context = LocalContext.current
    val free = model.busy == null
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    if (model.settings.cars.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        model.settings.cars.forEach { FilterChip(it == car, { model.select(it) }, { Text(it.name) }, enabled = free) }
    }
    Text(car.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
    if (remember(model.version) { model.settings.blocked }) Block(color = MaterialTheme.colorScheme.errorContainer) {
        Text("A Hyundai recusou o login. A vigilância está parada.")
        TextButton({ model.signOut(false) }) { Text("Entrar de novo") }
    }

    if (s == null) Block { Text("Ainda sem leitura do carro."); Button({ model.refresh(false) }, enabled = free) { Text("Atualizar") } }
    else Status(car, s)

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ model.command("Trancando…", "O carro confirmou: trancado.") { lock(it) } }, Modifier.weight(1f).heightIn(min = 56.dp), enabled = free) { Text("Trancar") }
        FilledTonalButton({ confirm = Confirm.UNLOCK }, Modifier.weight(1f).heightIn(min = 56.dp), enabled = free) { Text("Destrancar") }
    }
    Block(if (car.startsEngine) "Motor e ar-condicionado" else "Climatização") {
        if (s?.climateOn == true) Note(if (car.startsEngine) "Ar ligado na última leitura." else "Ligada na última leitura.")
        else if (car.startsEngine) Note("Dá a partida à distância por até 10 min, com ou sem o ar.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ model.climateOpen = true }, Modifier.weight(1f), enabled = free) { Text(if (car.startsEngine) "Ligar motor" else "Ligar") }
            OutlinedButton({ model.command("Desligando…", if (car.startsEngine) "Motor desligado." else "Climatização desligada.") { stopClimate(it) } }, Modifier.weight(1f), enabled = free) {
                Text(if (car.startsEngine) "Desligar motor" else "Desligar")
            }
        }
    }
    Block("Câmeras 360°") {
        val photos = remember(model.version, car) { model.garage.db.photos(car) }
        FilledTonalButton({ confirm = Confirm.PHOTO }, Modifier.fillMaxWidth(), enabled = free) { Text("Tirar foto agora") }
        photos.firstOrNull()?.let { last -> TextButton({ model.photo = last }) { Text("Ver fotos (${photos.size})") } }
            ?: Note("Frente, traseira, laterais e vista de cima. As fotos ficam só neste celular.")
    }
    Block("Mais comandos") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ confirm = Confirm.CLOSE_WINDOWS }, enabled = free) { Text("Fechar vidros") }
            OutlinedButton({ confirm = Confirm.OPEN_WINDOWS }, enabled = free) { Text("Abrir vidros") }
            OutlinedButton({ model.command("Piscando…", "Pisca-alerta acionado.") { flash(it) } }, enabled = free) { Text("Pisca-alerta") }
            OutlinedButton({ confirm = Confirm.WAKE }, enabled = free) { Text("Ler o carro agora") }
        }
    }
    val guarding = remember(model.version, car) { model.settings.guard(car) != null }
    Block { Toggle("Modo vigia", if (model.settings.demo) "Na demonstração não há vigilância em segundo plano."
        else "Avisa se o carro andar ou for ligado. Confere a cada ${model.settings.interval} min; não substitui rastreador.", guarding, model::guard) }
    s?.place?.let { place ->
        Block("Onde está") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton({ context.map(place, car.name) }) { Text("Abrir no mapa") }
                OutlinedButton({ context.share("${car.name}: ${link(place)}") }) { Text("Compartilhar") }
            }
            val places = remember(model.version, car) { model.garage.db.places(car).drop(1) }
            if (places.isNotEmpty()) { Text("Paradas anteriores", fontWeight = FontWeight.Medium); places.forEach { (at, p) ->
                Text(moment(at), Modifier.fillMaxWidth().clickable { context.map(p, car.name) }.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.primary)
            } }
        }
    }

    when (confirm) {
        Confirm.UNLOCK -> Ask("Destrancar ${car.name}?", "Todas as portas serão destrancadas.", "Destrancar", { confirm = null }) {
            auth("Destrancar ${car.name}") { model.command("Destrancando…", "O carro confirmou: destrancado.") { unlock(it) } }
        }
        Confirm.OPEN_WINDOWS -> Ask("Abrir todos os vidros?", "O carro fica aberto até você fechar os vidros.", "Abrir", { confirm = null }) {
            auth("Abrir os vidros de ${car.name}") { model.command("Abrindo vidros…", "Vidros abertos.") { windows(it, true) } }
        }
        Confirm.CLOSE_WINDOWS -> Ask("Fechar todos os vidros?", "Confirme que não há ninguém, nem animal, com o corpo na janela.", "Fechar", { confirm = null }) {
            model.command("Fechando vidros…", "Vidros fechados.") { windows(it, false) }
        }
        Confirm.WAKE -> Ask("Ler o carro agora?", "Acorda o carro para uma leitura nova. Muitas vezes por dia gasta a bateria 12 V.", "Ler agora", { confirm = null }) { model.refresh(true) }
        Confirm.PHOTO -> {
            // Os mesmos limites do app oficial para a bateria 12 V.
            val battery = s?.battery12v
            if (battery != null && battery < 40) AlertDialog({ confirm = null }, title = { Text("Bateria 12 V fraca") },
                text = { Text("Está em $battery% na última leitura. A foto pode deixar o carro sem partida.") },
                confirmButton = { TextButton({ confirm = null }) { Text("Entendi") } })
            else Ask("Tirar foto agora?", "Os retrovisores se abrem e o pisca-alerta acende. Confirme que nada encosta neles. O carro precisa estar desligado." +
                if (battery != null && battery < 65) "\n\nA bateria 12 V está em $battery%, e a foto gasta um pouco dela." else "", "Tirar foto", { confirm = null }) {
                auth("Foto das câmeras de ${car.name}") { model.takePhoto() }
            }
        }
        null -> Unit
    }
    if (model.climateOpen) ClimateDialog(model, car, auth)
}

@Composable
private fun Status(car: Car, s: Snapshot) {
    val alarm = s.locked == false || s.open.isNotEmpty()
    Block(color = if (alarm) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer) {
        Text(when (s.locked) { true -> "Trancado"; false -> "Destrancado"; null -> "Trava desconhecida" },
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(when {
            s.open.isNotEmpty() -> "Aberto: " + s.open.joinToString().lowercase()
            s.opensKnown -> "Portas e vidros fechados"
            else -> "O carro não informou todas as portas e vidros"
        })
        Text(listOfNotNull(when (s.engineOn) { true -> "Motor ligado"; false -> "Motor desligado"; null -> null }, s.at?.let { "leitura de ${ago(it)}" }).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium)
    }
    if (s.remoteAvailable == false) Note("O carro informou que o controle remoto está indisponível. Costuma voltar depois de dar a partida.")
    Block {
        if (car.usesFuel) s.fuelPercent?.let { Level("Combustível", it) }
        if (car.hasBattery) s.chargePercent?.let { Level("Bateria", it) }
        if (s.charging == true) Line("Carregando", s.chargeMinutes?.let { "faltam ${duration(it)}" } ?: "sim")
        s.rangeKm?.let { Line("Autonomia", km(it.toDouble())) }
        s.odometer?.let { Line("Hodômetro", km(it)) }
        s.battery12v?.let { Line("Bateria 12 V", "$it%") }
        s.outsideTemperature?.let { Line("Temperatura externa", "${it.roundToInt()} °C") }
        s.tirePressures.forEach { (tire, value) -> Line("Pneu $tire", value) }
        if (s.warnings.isEmpty()) Note("Nenhum aviso de pneus, fluidos ou luzes.")
        else s.warnings.forEach { Text(it, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium) }
    }
}

@Composable
private fun Level(label: String, percent: Int) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Line(label, "$percent%")
    LinearProgressIndicator({ percent / 100f }, Modifier.fillMaxWidth(), drawStopIndicator = {})
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClimateDialog(model: CarModel, car: Car, auth: Auth) {
    var temperature by remember { mutableFloatStateOf(22f) }
    var minutes by remember { mutableFloatStateOf(10f) }
    var defrost by remember { mutableStateOf(false) }
    var air by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf<String?>(null) }
    val presets = remember(model.version) { model.settings.presets }
    val chosen = Climate(temperature.roundToInt(), minutes.roundToInt(), defrost, air)
    AlertDialog({ model.climateOpen = false }, title = { Text(if (car.startsEngine) "Ligar o motor" else "Climatizar") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (car.startsEngine) Text("Isto liga o motor. Nunca use em garagem fechada: o escapamento solta monóxido de carbono, que mata.",
                color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
            if (car.startsEngine) Toggle("Ligar o ar junto", null, air) { air = it }
            if (air) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { p ->
                    FilterChip(Climate(p.temperature, p.minutes, p.defrost) == chosen,
                        { temperature = p.temperature.toFloat(); minutes = p.minutes.toFloat(); defrost = p.defrost }, { Text(p.name) })
                }
            }
            if (air) Text("${chosen.temperature} °C")
            if (air) Slider(temperature, { temperature = it }, Modifier.semantics { contentDescription = "Temperatura" }, valueRange = 17f..27f, steps = 9)
            Text("${chosen.minutes} min")
            Slider(minutes, { minutes = it }, Modifier.semantics { contentDescription = "Duração" }, valueRange = 2f..10f, steps = 7)
            if (air) Toggle("Desembaçar", null, defrost) { defrost = it }
            if (!air) Unit
            else if (name == null) TextButton({ name = "" }) { Text("Salvar como favorito") }
            else {
                Field("Nome do favorito", name.orEmpty()) { name = it.take(20) }
                TextButton({
                    model.settings.presets = presets.filter { it.name != name } + Preset(name!!.trim(), chosen.temperature, chosen.minutes, defrost)
                    name = null; model.changed()
                }, enabled = !name.isNullOrBlank()) { Text("Salvar") }
            }
        }
    }, confirmButton = {
        TextButton({ model.climateOpen = false; auth("Ligar ${car.name}") { model.startClimate(chosen) } }, enabled = model.busy == null) {
            Text(if (car.startsEngine) "Está ao ar livre, ligar" else "Ligar")
        }
    }, dismissButton = { TextButton({ model.climateOpen = false }) { Text("Cancelar") } })
}

private fun link(p: Place) = "https://www.google.com/maps/search/?api=1&query=${p.latitude},${p.longitude}"

private fun Context.map(p: Place, name: String) {
    val point = "${p.latitude},${p.longitude}"
    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$point?q=$point(${Uri.encode(name)})"))) }
    catch (_: ActivityNotFoundException) { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link(p)))) } }
}

private fun Context.share(text: String) =
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
