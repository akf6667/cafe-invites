package fr.akif.cafe

import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Brown = Color(0xFF3E2723)
private val Cream = Color(0xFFFFF8F0)
private val Caramel = Color(0xFFC58B4E)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // décode les photos des boissons en arrière-plan pour un affichage instantané
        Thread { DrinkImages.preload(applicationContext) }.start()
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Brown, secondary = Caramel, background = Cream, surface = Color.White,
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = Cream) { App() }
            }
        }
    }
}

@Composable
fun App(vm: AppViewModel = viewModel()) {
    val ctx = LocalContext.current
    LaunchedEffect(vm.toast) {
        vm.toast?.let { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show(); vm.toast = null }
    }
    var hostMode by remember { mutableStateOf(false) }
    when {
        !vm.isConfigured -> SetupScreen(vm)
        hostMode -> HostScreen(vm) { hostMode = false }
        else -> GuestScreen(vm) { hostMode = true }
    }
}

// ---------------------------------------------------------------- Configuration

@Composable
fun SetupScreen(vm: AppViewModel) {
    var mail by remember { mutableStateOf(vm.email) }
    var pass by remember { mutableStateOf("") }
    var manualSn by remember { mutableStateOf(vm.sn) }
    var advanced by remember { mutableStateOf(false) }
    val loggedIn = vm.encPassword.isNotEmpty()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppMark(56.dp)
            Spacer(Modifier.width(10.dp))
            Text("Café Invités", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Brown)
        }

        if (!loggedIn) {
            Text("1. Connecte-toi avec ton compte Cecotec", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Le même e-mail et mot de passe que dans l'appli Compactccino Connected.", color = Color.Gray)
            OutlinedTextField(mail, { mail = it }, label = { Text("E-mail Cecotec") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pass, { pass = it }, label = { Text("Mot de passe") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
            Button(onClick = { vm.login(mail, pass) }, enabled = !vm.busy && mail.isNotBlank() && pass.isNotBlank(),
                modifier = Modifier.fillMaxWidth()) {
                Text(if (vm.busy) "Connexion…" else "Se connecter")
            }
        } else {
            Text("Connecté : ${vm.email}", color = Color.Gray)
            Text("2. Choisis ta machine à café", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Card(
                Modifier.fillMaxWidth().clickable(enabled = !vm.busy) { vm.chooseModel("C01") },
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(3.dp)
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    DrinkIcon(Drinks.byId(103)!!, 72.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text("Cremmaet", color = Color.Gray, fontSize = 14.sp)
                        Text("Compactccino Connected", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Brown)
                        Text(if (vm.busy) "Connexion à la machine…" else "Touche pour l'utiliser", fontSize = 13.sp, color = Caramel)
                    }
                }
            }
            TextButton(onClick = { vm.logout() }) { Text("Changer de compte") }
        }
        vm.lastError?.let { Text(it, color = Color(0xFFB00020)) }

        // Options avancées : numéro de série, association, journal
        TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Masquer les options avancées" else "Options avancées") }
        if (advanced) {
            OutlinedTextField(manualSn, { manualSn = it }, label = { Text("Numéro de série ou texte du QR code") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.chooseDevice(manualSn) }, enabled = manualSn.isNotBlank()) { Text("Utiliser") }
                OutlinedButton(onClick = { vm.bindDevice(manualSn) }, enabled = manualSn.isNotBlank() && !vm.busy) { Text("Associer") }
            }
            val clip = LocalClipboardManager.current
            OutlinedButton(onClick = { clip.setText(AnnotatedString(vm.logs.joinToString("\n"))); vm.toast = "Journal copié" }) {
                Text("Copier le journal")
            }
            vm.logs.take(6).forEach { Text(it.take(400), fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
        }
    }
}

// ---------------------------------------------------------------- Invités

@Composable
fun GuestScreen(vm: AppViewModel, openHost: () -> Unit) {
    var category by remember { mutableStateOf<Category?>(null) }
    var selected by remember { mutableStateOf<Drink?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var askPin by remember { mutableStateOf(false) }
    var guestName by remember { mutableStateOf("") }
    var custom by remember { mutableStateOf(false) }
    var powder by remember { mutableIntStateOf(10) }
    var volume by remember { mutableIntStateOf(45) }
    var temp by remember { mutableIntStateOf(90) }
    LaunchedEffect(selected) {
        selected?.brew?.let { powder = it.powder; volume = it.volume; temp = it.temp }
        custom = false
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(Brown).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.padding(end = 10.dp).size(48.dp).background(Cream, CircleShape), contentAlignment = Alignment.Center) {
                AppMark(42.dp)
            }
            Column(Modifier.weight(1f)) {
                Text("Bienvenue !", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("Choisissez votre boisson", color = Color(0xFFFFE0B2), fontSize = 16.sp)
            }
            StatusDot(vm.connected)
            IconButton(onClick = { askPin = true }) { Icon(Icons.Filled.Lock, "Hôte", tint = Color.White) }
        }
        if (vm.alerts.isNotEmpty()) {
            Text("La machine a besoin d'un petit coup de main : prévenez l'hôte 🙂",
                Modifier.fillMaxWidth().background(Color(0xFFFFE0B2)).padding(10.dp), textAlign = TextAlign.Center)
        }
        LazyRow(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(category == null, { category = null }, label = { Text("Tout") }) }
            items(Category.values().toList()) { c ->
                FilterChip(category == c, { category = c }, label = { Text(c.label) })
            }
        }
        val list = Drinks.all.filter { category == null || it.category == category }
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.fillMaxSize().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(list) { d ->
                val ok = vm.available(d)
                Card(
                    Modifier.fillMaxWidth().height(232.dp).alpha(if (ok) 1f else 0.4f)
                        .clickable(enabled = ok) { selected = d },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(3.dp)
                ) {
                    Column(Modifier.fillMaxSize().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        DrinkIcon(d, 120.dp)
                        Text(d.name, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, fontSize = 16.sp, color = Brown)
                        if (!ok) Text("Épuisé pour l'instant", fontSize = 12.sp, color = Color.Gray)
                        else Text(d.desc, fontSize = 12.sp, color = Color(0xFF8D7B6F), textAlign = TextAlign.Center,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 15.sp)
                    }
                }
            }
        }
    }

    selected?.let { d ->
        AlertDialog(
            onDismissRequest = { selected = null },
            icon = { DrinkIcon(d, 150.dp) },
            title = { Text(d.name, color = Brown) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(d.desc, color = Color(0xFF5D4037))
                    if (d.extras.isNotEmpty()) {
                        Text("À ajouter dans la tasse : ${d.extras}.", fontSize = 13.sp, color = Caramel,
                            fontStyle = FontStyle.Italic)
                    }
                    OutlinedTextField(guestName, { guestName = it }, label = { Text("Votre prénom") }, singleLine = true)
                    d.brew?.let { def ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Personnaliser", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Switch(custom, { custom = it })
                        }
                        if (custom) {
                            BrewSlider("Café moulu", powder, 7f..14f, 6, "g") { powder = it }
                            BrewSlider("Quantité", volume, 30f..240f, 41, "ml") { volume = it }
                            BrewSlider("Température", temp, 85f..95f, 9, "°C") { temp = it }
                            TextButton(onClick = { powder = def.powder; volume = def.volume; temp = def.temp }) {
                                Text("Réglages d'origine (${def.label()})")
                            }
                        }
                    }
                    if (vm.autoSend) Text("Placez une tasse sous la machine : la boisson démarre tout de suite.")
                }
            },
            confirmButton = {
                Button(onClick = {
                    val brew = if (custom && d.brew != null) d.brew.copy(powder = powder, volume = volume, temp = temp) else null
                    vm.placeOrder(guestName, d, brew)
                    confirm = "Merci ${guestName.ifBlank { "" }} ! Votre ${d.name} " +
                        if (vm.autoSend) "est en préparation ☕" else "a été transmis à l'hôte ☕"
                    selected = null
                }) { Text("Commander") }
            },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Annuler") } }
        )
    }
    confirm?.let {
        AlertDialog(onDismissRequest = { confirm = null }, text = { Text(it, fontSize = 20.sp) },
            confirmButton = { Button(onClick = { confirm = null; guestName = "" }) { Text("OK") } })
    }
    if (askPin) PinDialog(vm.hostPin, onOk = { askPin = false; openHost() }, onCancel = { askPin = false })
}

@Composable
fun StatusDot(ok: Boolean) {
    Box(Modifier.padding(8.dp).size(14.dp).background(if (ok) Color(0xFF66BB6A) else Color(0xFFE57373), CircleShape))
}

@Composable
fun PinDialog(pin: String, onOk: () -> Unit, onCancel: () -> Unit) {
    var v by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Espace hôte") },
        text = {
            Column {
                OutlinedTextField(v, { v = it; wrong = false }, label = { Text("Code PIN") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                if (wrong) Text("Code incorrect", color = Color(0xFFB00020))
            }
        },
        confirmButton = { Button(onClick = { if (v == pin) onOk() else wrong = true }) { Text("Entrer") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Annuler") } }
    )
}

// ---------------------------------------------------------------- Hôte

@Composable
fun HostScreen(vm: AppViewModel, back: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Commandes", "Stock", "Récap", "Réglages", "Journal")
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(Brown).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = back) { Icon(Icons.Filled.ArrowBack, "Mode invité", tint = Color.White) }
            Text("Espace hôte", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(if (vm.connected) "Machine connectée" else "Machine déconnectée", color = Color.White, fontSize = 13.sp)
            StatusDot(vm.connected)
        }
        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp) {
            tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
        }
        when (tab) {
            0 -> OrdersTab(vm)
            1 -> StockTab(vm)
            2 -> RecapTab(vm)
            3 -> SettingsTab(vm)
            else -> LogTab(vm)
        }
    }
}

private val hm = SimpleDateFormat("HH:mm", Locale.FRANCE)

@Composable
fun OrdersTab(vm: AppViewModel) {
    val pending = vm.orders.filter { it.status == OrderStatus.EN_ATTENTE }
    val done = vm.orders.filter { it.status != OrderStatus.EN_ATTENTE }.reversed()
    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Envoi automatique", Modifier.weight(1f))
                Switch(vm.autoSend, { vm.autoSend = it; vm.saveSettings() })
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.startBrew() }, enabled = vm.connected) { Text("▶ Démarrer") }
                OutlinedButton(onClick = { vm.stopBrew() }, enabled = vm.connected) { Text("■ Arrêter") }
            }
        }
        item { Text("À préparer (${pending.size})", fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        if (pending.isEmpty()) item { Text("Aucune commande en attente.", color = Color.Gray) }
        items(pending, key = { it.id }) { o ->
            val d = Drinks.byId(o.drinkId)
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    d?.let { DrinkIcon(it, 52.dp) }
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        Text("${d?.name}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("${o.guest} • ${hm.format(Date(o.time))}" + (o.brew?.let { " • ${it.label()}" } ?: ""), color = Color.Gray)
                        d?.extras?.takeIf { it.isNotEmpty() }?.let {
                            Text("À ajouter : $it", fontSize = 13.sp, color = Caramel, fontStyle = FontStyle.Italic)
                        }
                    }
                    TextButton(onClick = { vm.cancelOrder(o) }) { Text("Annuler") }
                    Button(onClick = { vm.sendOrder(o) }, enabled = vm.connected) { Text("Envoyer") }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Historique", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = { vm.clearOrders() }) { Text("Effacer") }
            }
        }
        items(done, key = { it.id }) { o ->
            val d = Drinks.byId(o.drinkId)
            Text("${hm.format(Date(o.time))}  ${d?.name} – ${o.guest} : ${o.status.label} ${o.note}")
        }
    }
}

@Composable
fun Gauge(title: String, value: Int, max: Int, unit: String, hint: String, action: String, onAction: () -> Unit) {
    val ratio = if (max > 0) value.toFloat() / max else 0f
    val color = when { ratio < 0.15f -> Color(0xFFE53935); ratio < 0.35f -> Color(0xFFFB8C00); else -> Color(0xFF43A047) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            LinearProgressIndicator(progress = { ratio.coerceIn(0f, 1f) }, color = color,
                modifier = Modifier.fillMaxWidth().height(12.dp))
            Text("≈ $value / $max $unit  $hint")
            OutlinedButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
fun StockTab(vm: AppViewModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (vm.alerts.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("Alertes de la machine", fontWeight = FontWeight.Bold)
                    vm.alerts.keys.sorted().forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("⚠️ ${Alerts.labels[c] ?: c}", Modifier.weight(1f))
                            TextButton(onClick = { vm.clearAlert(c) }) { Text("Réglé") }
                        }
                    }
                }
            }
        }
        val capp = if (vm.milkLeft > 0) vm.milkLeft / 100 else 0
        Gauge("🥛 Lait (estimation)", vm.milkLeft, vm.milkCapacity, "ml", "→ environ $capp cappuccino(s)",
            "J'ai rempli le lait") { vm.refillMilk() }
        val cups = vm.beansLeft / 9
        Gauge("🫘 Grains de café (estimation)", vm.beansLeft, vm.beansCapacity, "g", "→ environ $cups café(s)",
            "J'ai rempli les grains") { vm.refillBeans() }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("💧 Eau", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("${vm.waterCups} boisson(s) depuis le dernier remplissage. La machine signale elle-même le manque d'eau.")
                OutlinedButton(onClick = { vm.refillWater() }) { Text("Réservoir rempli") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.requestStatus() }, enabled = vm.connected) { Text("Demander l'état") }
            OutlinedButton(onClick = { vm.connect() }, enabled = !vm.busy) { Text("Reconnecter") }
        }
        vm.lastError?.let { Text(it, color = Color(0xFFB00020)) }
    }
}

@Composable
fun RecapTab(vm: AppViewModel) {
    val rows = vm.served.entries.sortedByDescending { it.value }
    val total = rows.sumOf { it.value }
    val milk = rows.sumOf { (Drinks.byId(it.key)?.milkMl ?: 0) * it.value }
    val coffee = rows.sumOf { (Drinks.byId(it.key)?.coffeeG ?: 0) * it.value }
    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Text("$total boisson(s) servie(s)", fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Text("Lait consommé ≈ $milk ml • Café ≈ $coffee g", color = Color.Gray)
            Spacer(Modifier.height(8.dp))
        }
        items(rows) { (id, n) ->
            val d = Drinks.byId(id)
            Row(Modifier.fillMaxWidth()) {
                d?.let { DrinkIcon(it, 40.dp) }
                Text("${d?.name ?: id}", Modifier.weight(1f).padding(start = 8.dp), fontSize = 18.sp)
                Text("× $n", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        }
        item { Spacer(Modifier.height(12.dp)); OutlinedButton(onClick = { vm.resetRecap() }) { Text("Remettre le récap à zéro") } }
    }
}

@Composable
fun NumberField(label: String, value: Int, onChange: (Int) -> Unit) {
    var t by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(t, { t = it; it.toIntOrNull()?.let(onChange) }, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
}

@Composable
fun SettingsTab(vm: AppViewModel) {
    var sn by remember { mutableStateOf(vm.sn) }
    var pin by remember { mutableStateOf(vm.hostPin) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Compte : ${vm.email}", fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            DrinkIcon(Drinks.byId(103)!!, 48.dp)
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text("Cremmaet Compactccino Connected", fontWeight = FontWeight.SemiBold)
                Text(if (vm.connected) "Connectée" else "Déconnectée", color = if (vm.connected) Color(0xFF43A047) else Color.Gray, fontSize = 13.sp)
            }
            OutlinedButton(onClick = { vm.connect() }, enabled = !vm.busy) { Text("Reconnecter") }
        }
        var advanced by remember { mutableStateOf(false) }
        TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "Masquer les options avancées" else "Options avancées") }
        if (advanced) {
            Text("Identifiant utilisateur : ${vm.userId}", color = Color.Gray, fontSize = 13.sp)
            OutlinedTextField(sn, { sn = it }, label = { Text("N° de série de la machine") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(onClick = { vm.chooseDevice(sn) }) { Text("Enregistrer et reconnecter") }
                OutlinedButton(onClick = { vm.bindDevice(sn) }, enabled = !vm.busy) { Text("Associer") }
                OutlinedButton(onClick = { vm.refreshDevices() }) { Text("Chercher mes machines") }
            }
            vm.devices.forEach { d -> Text("• ${d.sn} ${d.name} ${d.model}", Modifier.clickable { sn = d.sn }) }
        }
        Divider()
        OutlinedTextField(pin, { if (it.length <= 8) pin = it }, label = { Text("Code PIN de l'espace hôte") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
        Button(onClick = { vm.hostPin = pin.ifEmpty { "0000" }; vm.saveSettings(); vm.toast = "PIN enregistré" }) { Text("Enregistrer le PIN") }
        Divider()
        NumberField("Capacité du réservoir à lait (ml)", vm.milkCapacity) { vm.milkCapacity = it; vm.saveSettings() }
        NumberField("Capacité du bac à grains (g)", vm.beansCapacity) { vm.beansCapacity = it; vm.saveSettings() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Envoyer les commandes automatiquement à la machine", Modifier.weight(1f))
            Switch(vm.autoSend, { vm.autoSend = it; vm.saveSettings() })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Identifiant MQTT distinct (si l'appli Cecotec est ouverte en même temps)", Modifier.weight(1f))
            Switch(vm.clientSuffix, { vm.clientSuffix = it; vm.saveSettings() })
        }
        Divider()
        OutlinedButton(onClick = { vm.logout() }) { Text("Se déconnecter du compte Cecotec") }
    }
}

@Composable
fun LogTab(vm: AppViewModel) {
    val clip = LocalClipboardManager.current
    var fk by remember { mutableStateOf("31") }
    var json by remember { mutableStateOf("{}") }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Envoi de test", fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(fk, { fk = it }, label = { Text("funkey") }, singleLine = true, modifier = Modifier.width(90.dp))
            OutlinedTextField(json, { json = it }, label = { Text("JSON") }, singleLine = true, modifier = Modifier.weight(1f))
            Button(onClick = { fk.toIntOrNull()?.let { vm.sendRaw(it, json) } }) { Text("Go") }
        }
        Row {
            OutlinedButton(onClick = { clip.setText(AnnotatedString(vm.logs.joinToString("\n"))); vm.toast = "Journal copié" }) {
                Text("Copier le journal")
            }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(vm.logs) { l -> Text(l, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(vertical = 2.dp)) }
        }
    }
}

@Composable
fun BrewSlider(label: String, value: Int, range: ClosedFloatingPointRange<Float>, steps: Int, unit: String, onChange: (Int) -> Unit) {
    Column {
        Row {
            Text(label, Modifier.weight(1f))
            Text("$value $unit", fontWeight = FontWeight.Bold, color = Brown)
        }
        Slider(value = value.toFloat(), onValueChange = { onChange(it.toInt()) }, valueRange = range, steps = steps)
    }
}
