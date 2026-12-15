package fr.akif.cafe

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class OrderStatus(val label: String) { EN_ATTENTE("En attente"), ENVOYEE("Envoyée"), ERREUR("Erreur"), ANNULEE("Annulée") }

data class Order(
    val id: String,
    val guest: String,
    val drinkId: Int,
    val time: Long,
    val status: OrderStatus,
    val note: String = "",
    /** Réglages personnalisés (null = réglages de la machine). */
    val brew: Brew? = null,
)

/** Compactccino Connected de la maison (lue sur le QR code « Connecter l'application »). */
const val HOME_SN = "6cd63C019b514f40a3ad2025020715715000020285"

class AppViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("cafe", Context.MODE_PRIVATE)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)

    // --- Journal ---
    val logs = mutableStateListOf<String>()
    fun log(s: String) {
        val line = "${timeFmt.format(Date())}  $s"
        viewModelScope.launch(Dispatchers.Main) {
            logs.add(0, line)
            while (logs.size > 400) logs.removeAt(logs.size - 1)
        }
    }

    private val api = CecotecApi(::log)
    private var machine: MachineClient? = null
    private val connectLock = Mutex()

    // --- Réglages / compte ---
    var email by mutableStateOf(prefs.getString("email", "") ?: "")
    var encPassword by mutableStateOf(prefs.getString("encPassword", "") ?: "")
    var userId by mutableStateOf(prefs.getString("userId", "") ?: "")
    var sn by mutableStateOf(prefs.getString("sn", "") ?: "")
    var hostPin by mutableStateOf(prefs.getString("pin", "0000") ?: "0000")
    var autoSend by mutableStateOf(prefs.getBoolean("autoSend", false))
    var clientSuffix by mutableStateOf(prefs.getBoolean("clientSuffix", false))
    var milkCapacity by mutableStateOf(prefs.getInt("milkCapacity", 500))
    var milkLeft by mutableStateOf(prefs.getInt("milkLeft", 500))
    var beansCapacity by mutableStateOf(prefs.getInt("beansCapacity", 250))
    var beansLeft by mutableStateOf(prefs.getInt("beansLeft", 250))
    var waterCups by mutableStateOf(prefs.getInt("waterCups", 0))

    val devices = mutableStateListOf<CecotecApi.Device>()
    var connected by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var lastError by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)

    // --- Commandes, récap, alertes ---
    val orders = mutableStateListOf<Order>()
    val served = mutableStateMapOf<Int, Int>()
    val alerts = mutableStateMapOf<String, Long>()

    val isConfigured get() = email.isNotEmpty() && encPassword.isNotEmpty() && sn.isNotEmpty()

    // copies simples (hors état Compose) pour la reconnexion depuis un fil d'arrière-plan
    @Volatile private var credMail = prefs.getString("email", "") ?: ""
    @Volatile private var credEnc = prefs.getString("encPassword", "") ?: ""

    init {
        api.onKicked = { reLogin(credMail, credEnc) }
        loadOrders()
        if (isConfigured) connect()
    }

    private fun save() {
        credMail = email; credEnc = encPassword
        prefs.edit()
            .putString("email", email).putString("encPassword", encPassword)
            .putString("userId", userId).putString("sn", sn).putString("pin", hostPin)
            .putBoolean("autoSend", autoSend).putBoolean("clientSuffix", clientSuffix)
            .putInt("milkCapacity", milkCapacity).putInt("milkLeft", milkLeft)
            .putInt("beansCapacity", beansCapacity).putInt("beansLeft", beansLeft)
            .putInt("waterCups", waterCups)
            .apply()
    }

    fun saveSettings() = save()

    private fun saveOrders() {
        val arr = JSONArray()
        orders.takeLast(300).forEach {
            arr.put(JSONObject().put("id", it.id).put("guest", it.guest).put("drink", it.drinkId)
                .put("time", it.time).put("status", it.status.name).put("note", it.note)
                .apply { it.brew?.let { b -> put("brew", b.toJson()) } })
        }
        val s = JSONObject()
        served.forEach { (k, v) -> s.put(k.toString(), v) }
        prefs.edit().putString("orders", arr.toString()).putString("served", s.toString()).apply()
    }

    private fun loadOrders() {
        runCatching {
            val arr = JSONArray(prefs.getString("orders", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                orders += Order(o.getString("id"), o.optString("guest"), o.getInt("drink"), o.getLong("time"),
                    OrderStatus.valueOf(o.getString("status")), o.optString("note"),
                    o.optJSONObject("brew")?.let { Brew.fromJson(it) })
            }
            val s = JSONObject(prefs.getString("served", "{}") ?: "{}")
            s.keys().forEach { k -> served[k.toInt()] = s.getInt(k) }
        }
    }

    // --- Compte Cecotec ---
    fun login(mail: String, password: String) {
        busy = true; lastError = null
        val curSn = sn
        viewModelScope.launch {
            try {
                val (session, list) = withContext(Dispatchers.IO) {
                    api.deviceSn = curSn
                    val s = api.login(mail.trim(), password)
                    s to runCatching { api.devices() }.getOrElse { log("Liste des machines : ${it.message}"); emptyList() }
                }
                email = mail.trim()
                encPassword = withContext(Dispatchers.Default) { api.encryptPassword(password) }
                userId = session.userId
                devices.clear(); devices.addAll(list)
                if (sn.isEmpty() && list.size == 1) sn = list.first().sn
                save()
                toast = "Connecté au compte Cecotec"
            } catch (e: Exception) {
                lastError = e.message ?: e.toString()
                log("Erreur connexion : $lastError")
            } finally { busy = false }
        }
    }

    fun chooseDevice(newSn: String) {
        // accepte aussi le texte brut du QR code de la machine
        val clean = api.snFromQr(newSn) ?: newSn.trim()
        sn = clean; prefs.edit().putString("knownSn", clean).apply(); save(); connect()
    }

    /**
     * Choix par modèle : l'appli retrouve seule le numéro de série
     * (liste du compte, sinon dernière machine utilisée, sinon la machine de la maison).
     */
    fun chooseModel(model: String) {
        busy = true; lastError = null
        val mail = email; val enc = encPassword
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                runCatching { if (api.token == null) reLogin(mail, enc); api.devices() }.getOrElse { emptyList() }
            }
            devices.clear(); devices.addAll(list)
            val found = list.firstOrNull { it.model.startsWith(model) || it.sn.contains(model) }?.sn
                ?: prefs.getString("knownSn", null)?.takeIf { it.isNotBlank() }
                ?: HOME_SN
            log("Machine $model : numéro $found")
            busy = false
            chooseDevice(found)
        }
    }

    /** Associe la machine au compte Cecotec, puis s'y connecte. */
    fun bindDevice(newSn: String) {
        val clean = api.snFromQr(newSn) ?: newSn.trim()
        busy = true; lastError = null
        viewModelScope.launch {
            try {
                val mail = email; val enc = encPassword; var uid = userId
                withContext(Dispatchers.IO) {
                    if (api.token == null) reLogin(mail, enc)?.let { uid = it }
                    api.bind(clean, uid)
                }
                userId = uid
                toast = "Machine associée à ton compte"
                sn = clean; save(); connect()
            } catch (e: Exception) {
                lastError = e.message ?: e.toString()
                log("Association : $lastError")
                busy = false
            }
        }
    }

    fun connect() {
        if (!isConfigured) return
        busy = true; lastError = null
        val curSn = sn; val mail = email; val enc = encPassword; val suffix = clientSuffix
        var uid = userId
        viewModelScope.launch {
            try {
                // une seule connexion à la fois : deux clients avec le même identifiant s'éjectent l'un l'autre
                connectLock.withLock { withContext(Dispatchers.IO) {
                    machine?.close(); machine = null
                    api.deviceSn = curSn
                    if (api.token == null) {
                        // reconnexion avec le mot de passe déjà chiffré
                        reLogin(mail, enc)?.let { uid = it }
                    }
                    val info = api.mqttInfo()
                    log("Serveur MQTT ${info.host}:${info.port}")
                    val cid = if (suffix) "$uid@cafe" else uid
                    val m = MachineClient(info, cid, uid, curSn, ::log,
                        onState = { ok -> viewModelScope.launch(Dispatchers.Main) { connected = ok } },
                        onPacket = { t, b -> onPacket(t, b) })
                    machine = m
                    m.connect()
                } }
                if (uid != userId) { userId = uid; save() }
                connected = machine?.isConnected() == true
                requestStatus()
            } catch (e: Exception) {
                lastError = e.message ?: e.toString()
                log("Erreur : $lastError")
                connected = false
            } finally { busy = false }
        }
    }

    /** À appeler hors du fil principal avec des valeurs déjà lues ; renvoie l'identifiant utilisateur. */
    private fun reLogin(mail: String, enc: String): String? {
        // On ne stocke jamais le mot de passe en clair : on renvoie la version chiffrée.
        val body = okhttp3.FormBody.Builder()
            .add("grant_type", "password").add("username", mail).add("password", enc)
            .add("email", mail).add("nickName", "").add("msgToken", "")
            .add("loginType", "0").add("languageCode", "fr").add("appType", "2").build()
        val req = okhttp3.Request.Builder().url(CecotecApi.BASE + "blade-auth/oauth/token")
            .header("Authorization", "Basic c3dvcmQ6c3dvcmRfc2VjcmV0")
            .header("User-Type", "iOS").header("Cloud-Kit-App-Type", "android")
            .post(body).build()
        return okhttp3.OkHttpClient().newCall(req).execute().use { r ->
            val txt = r.body?.string() ?: ""
            log("HTTP ${r.code} reconnexion compte")
            val j = runCatching { JSONObject(txt) }.getOrNull() ?: throw IllegalStateException("Reconnexion impossible")
            val t = j.optString("access_token")
            if (t.isEmpty()) throw IllegalStateException("Session expirée : reconnecte-toi dans Réglages")
            api.token = t
            j.optString("user_id").takeIf { it.isNotEmpty() }
        }
    }

    private fun onPacket(topic: String, bytes: ByteArray) {
        val d = Packet.decode(bytes)
        log("← $topic fk=${d?.funkey} ${d?.text ?: ""}\n${Packet.hex(bytes).take(600)}")
        val text = d?.text ?: return
        val codes = Regex("A(0[1-9]|1[0-9])").findAll(text).map { it.value }.toSet()
        // trame d'alerte de la machine (commande 0x06) : "A0x" = alerte en cours, "00" = plus aucune alerte
        val allClear = d.command == 0x06 && text.trim() == "00"
        viewModelScope.launch(Dispatchers.Main) {
            val now = System.currentTimeMillis()
            if (allClear) {
                if (alerts.isNotEmpty()) toast = "La machine est de nouveau prête"
                alerts.clear()
                return@launch
            }
            // une nouvelle alerte remplace la précédente (ex. bac plein → bac retiré)
            if (d.command == 0x06 && codes.isNotEmpty()) alerts.clear()
            codes.filter { Alerts.labels.containsKey(it) }.forEach { alerts[it] = now }
            if (codes.contains("A07")) beansLeft = 0
        }
    }

    fun clearAlert(code: String) { alerts.remove(code) }

    // --- Envoi à la machine ---
    private fun sendJson(funkey: Int, json: String, onDone: (Boolean, String?) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            val err = withContext(Dispatchers.IO) {
                runCatching { (machine ?: throw IllegalStateException("Machine non connectée")).send(funkey, json) }
                    .exceptionOrNull()?.message
            }
            if (err != null) log("Envoi impossible : $err")
            onDone(err == null, err)
        }
    }

    fun requestStatus() = sendJson(Packet.FK_ALL_STATUS, "{}")

    fun sendRaw(funkey: Int, json: String) = sendJson(funkey, json)

    private fun cookJson(drinkId: Int) =
        "{\"type\":1,\"subtype\":0,\"recipeType\":\"9\",\"recipeId\":\"$drinkId\",\"op\":0}"

    fun placeOrder(guest: String, drink: Drink, brew: Brew? = null) {
        val o = Order(UUID.randomUUID().toString(), guest.trim().ifEmpty { "Invité" }, drink.id,
            System.currentTimeMillis(), OrderStatus.EN_ATTENTE, brew = brew)
        orders.add(o); saveOrders()
        if (autoSend) sendOrder(o)
    }

    fun sendOrder(o: Order) {
        val drink = Drinks.byId(o.drinkId) ?: return
        sendJson(Packet.FK_COOK, cookJson(drink.id)) { ok, err ->
            if (ok) viewModelScope.launch {
                // la machine ouvre l'écran de la boisson : on applique les réglages puis on appuie sur ▶
                kotlinx.coroutines.delay(1800)
                o.brew?.let { b ->
                    sendJson(Packet.FK_ARG_REGULATE, b.regulateJson())
                    kotlinx.coroutines.delay(900)
                }
                startBrew()
            }
            val i = orders.indexOfFirst { it.id == o.id }
            if (i >= 0) orders[i] = o.copy(status = if (ok) OrderStatus.ENVOYEE else OrderStatus.ERREUR, note = err ?: "")
            if (ok) {
                served[drink.id] = (served[drink.id] ?: 0) + 1
                milkLeft = (milkLeft - drink.milkMl).coerceAtLeast(0)
                beansLeft = (beansLeft - drink.coffeeG).coerceAtLeast(0)
                waterCups += 1
                save()
                toast = "${drink.name} envoyé à la machine"
            }
            saveOrders()
        }
    }

    /** Équivaut au bouton ▶ de la machine. */
    fun startBrew() = sendJson(Packet.FK_CONTROL, "{\"type\":1,\"subtype\":0,\"operate\":0}")
    /** Arrête la préparation en cours. */
    fun stopBrew() = sendJson(Packet.FK_CONTROL, "{\"type\":1,\"subtype\":0,\"operate\":2}")

    fun cancelOrder(o: Order) {
        val i = orders.indexOfFirst { it.id == o.id }
        if (i >= 0) { orders[i] = o.copy(status = OrderStatus.ANNULEE); saveOrders() }
    }

    fun clearOrders() { orders.removeAll { it.status != OrderStatus.EN_ATTENTE }; saveOrders() }
    fun resetRecap() { served.clear(); saveOrders() }
    fun refillMilk() { milkLeft = milkCapacity; save() }
    fun refillBeans() { beansLeft = beansCapacity; alerts.remove("A07"); save() }
    fun refillWater() { waterCups = 0; alerts.remove("A03"); save() }

    /** Une boisson est-elle possible avec le stock estimé ? */
    fun available(d: Drink): Boolean =
        (d.milkMl == 0 || milkLeft >= d.milkMl) && (d.coffeeG == 0 || !alerts.containsKey("A07"))

    fun logout() {
        machine?.close(); machine = null; api.token = null
        email = ""; encPassword = ""; userId = ""; sn = ""; connected = false
        devices.clear(); save()
    }

    fun refreshDevices() {
        viewModelScope.launch {
            val mail = email; val enc = encPassword
            val list = withContext(Dispatchers.IO) {
                runCatching { if (api.token == null) reLogin(mail, enc); api.devices() }
                    .getOrElse { log("Liste des machines : ${it.message}"); emptyList() }
            }
            devices.clear(); devices.addAll(list)
        }
    }

    override fun onCleared() { machine?.close() }
}
