package fr.akif.cafe

import android.util.Base64
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher

/** Accès au serveur Cecotec / KitchenIdea (plateforme BladeX). */
class CecotecApi(private val log: (String) -> Unit) {

    companion object {
        const val BASE = "https://product.kitchenidea.org/api/"
        private const val BASIC = "Basic c3dvcmQ6c3dvcmRfc2VjcmV0"
        private const val PUBLIC_KEY =
            "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDLO8Q53Z2dlSse9AC/EQSDvihR" +
            "Gl7t3B4XVVymgY5quz+zIKibzm0P7xBVSose8trkou3rybMND2m3P2AueqH6oWTC" +
            "TC9aJNIkKjDQ8HHAQk9fnU7ZHpoJv5QD8k3gaqEJrTnYkPVZKDW2u66yN6ftNHTc" +
            "abZCqviBYwECcCamzwIDAQAB"
    }

    data class Session(val token: String, val userId: String, val raw: String)
    data class MqttInfo(val host: String, val port: Int, val user: String, val pass: String, val raw: String)
    data class Device(val sn: String, val name: String, val model: String, val online: Boolean?)

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    var token: String? = null
    var deviceSn: String = ""

    private fun headers(b: Request.Builder): Request.Builder {
        b.header("Authorization", BASIC)
        b.header("User-Type", "iOS")
        b.header("Cloud-Kit-App-Language", "fr")
        b.header("Cloud-Kit-App-Type", "android")
        b.header("Cloud-Kit-Cur-App-Version", "1.1.1")
        b.header("Cloud-Kit-Cur-Device-Sn", deviceSn)
        token?.let { b.header("blade-auth", "bearer $it") }
        return b
    }

    /** Chiffre le mot de passe comme l'appli officielle : RSA PKCS#1, blocs de 117 octets, Base64. */
    fun encryptPassword(password: String): String {
        val key = KeyFactory.getInstance("RSA")
            .generatePublic(X509EncodedKeySpec(Base64.decode(PUBLIC_KEY, Base64.DEFAULT)))
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        val input = password.toByteArray(Charsets.UTF_8)
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < input.size) {
            val n = minOf(117, input.size - i)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            out.write(cipher.doFinal(input, i, n))
            i += n
        }
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    /** Appelé quand le serveur signale que le compte s'est connecté ailleurs (code 402). Doit renouveler [token]. */
    var onKicked: (() -> Unit)? = null

    private fun exec(req: Request, retried: Boolean = false): Pair<Int, String> {
        val res = execOnce(req)
        if (!retried && res.second.contains("\"code\":402") && onKicked != null &&
            !req.url.encodedPath.contains("oauth/token")) {
            log("Session remplacée par une autre appli : reconnexion automatique")
            runCatching { onKicked?.invoke() }.onFailure { log("Reconnexion impossible : ${it.message}") }
            // on rejoue la requête avec le nouveau jeton
            val b = req.newBuilder()
            token?.let { b.header("blade-auth", "bearer $it") }
            return exec(b.build(), true)
        }
        return res
    }

    private fun execOnce(req: Request): Pair<Int, String> {
        http.newCall(req).execute().use { r ->
            val body = r.body?.string() ?: ""
            val safe = body.replace(Regex("\"(access_token|refresh_token|snail|waiting)\"\\s*:\\s*\"[^\"]*\""), "\"$1\":\"***\"")
            log("HTTP ${r.code} ${req.method} ${req.url.encodedPath}?${req.url.encodedQuery ?: ""}\n${safe.take(1500)}")
            return r.code to body
        }
    }

    fun login(email: String, password: String): Session {
        val enc = encryptPassword(password)
        val params = linkedMapOf(
            "grant_type" to "password",
            "username" to email,
            "password" to enc,
            "email" to email,
            "nickName" to "",
            "msgToken" to "",
            "loginType" to "0",
            "languageCode" to "fr",
            "appType" to "2",
        )
        // 1er essai : formulaire
        val form = FormBody.Builder().apply { params.forEach { (k, v) -> add(k, v) } }.build()
        var (code, body) = exec(headers(Request.Builder().url(BASE + "blade-auth/oauth/token")).post(form).build())
        var s = parseSession(body)
        if (s == null) {
            // 2e essai : paramètres dans l'URL (variante BladeX)
            val url = (BASE + "blade-auth/oauth/token").toHttpUrl().newBuilder().apply {
                params.forEach { (k, v) -> addQueryParameter(k, v) }
            }.build()
            val r2 = exec(headers(Request.Builder().url(url)).post(FormBody.Builder().build()).build())
            code = r2.first; body = r2.second
            s = parseSession(body)
        }
        if (s == null) {
            val msg = runCatching {
                val j = JSONObject(body)
                j.optString("error_description").ifEmpty { j.optString("msg") }
            }.getOrNull()
            throw IllegalStateException("Connexion refusée ($code) ${msg ?: ""}".trim())
        }
        token = s.token
        return s
    }

    private fun parseSession(body: String): Session? = runCatching {
        var j = JSONObject(body)
        if (j.has("data") && j.opt("data") is JSONObject) j = j.getJSONObject("data")
        val t = j.optString("access_token").ifEmpty { j.optString("accessToken") }
        if (t.isEmpty()) return null
        val uid = j.optString("user_id").ifEmpty { j.optString("userId") }.ifEmpty { j.optString("id") }
        Session(t, uid, body)
    }.getOrNull()

    fun mqttInfo(): MqttInfo {
        val url = (BASE + "blade-baseservice/serviceConfig/snailWaiting").toHttpUrl().newBuilder()
            .addQueryParameter("protocol", "0")
            .addQueryParameter("serviceType", "0")
            .build()
        val (httpCode, body) = exec(headers(Request.Builder().url(url)).get().build())
        val root = runCatching { JSONObject(body) }.getOrElse { JSONObject() }
        var dataAny: Any? = root.opt("data")
        if (dataAny is String) {
            dataAny = runCatching { JSONObject(dataAny as String) }.getOrNull()
                ?: runCatching { JSONArray(dataAny as String) }.getOrNull()
        }
        if (dataAny == null && root.has("serviceList")) dataAny = root
        val d: JSONObject = when (dataAny) {
            is JSONObject -> dataAny
            is JSONArray -> if (dataAny.length() > 0) dataAny.getJSONObject(0) else
                throw IllegalStateException("Aucun serveur MQTT renvoyé (HTTP $httpCode) : ${body.take(200)}")
            else -> throw IllegalStateException(
                "Réponse MQTT inattendue (HTTP $httpCode, code ${root.optString("code")}) ${root.optString("msg")} : ${
                    body.replace(Regex("\"(snail|waiting)\"\\s*:\\s*\"[^\"]*\""), "\"$1\":\"***\"").take(250)
                }")
        }
        val hostAny = d.opt("serviceList")
        val host = when (hostAny) {
            is JSONArray -> hostAny.optString(0)
            else -> d.optString("serviceList")
        }.removePrefix("tcp://").removePrefix("ssl://").removePrefix("mqtt://")
        fun b64(s: String) = runCatching { String(Base64.decode(s, Base64.DEFAULT), Charsets.UTF_8) }.getOrDefault(s)
        return MqttInfo(
            host = host.substringBefore(':'),
            port = d.optString("servicePort").toIntOrNull() ?: host.substringAfter(':', "1883").toIntOrNull() ?: 1883,
            user = b64(d.optString("snail")),
            pass = b64(d.optString("waiting")),
            raw = body,
        )
    }

    /** Associe la machine au compte (comme l'étape 2 du QR code de l'appli officielle). */
    fun bind(sn: String, userId: String, modelCode: String = "C01"): String {
        val params = linkedMapOf("modelCode" to modelCode, "deviceSn" to sn, "userId" to userId, "source" to "17")
        // le serveur exige du JSON pour cet appel
        val json = JSONObject().apply { params.forEach { (k, v) -> put(k, v) } }.toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        var (code, body) = exec(headers(Request.Builder().url(BASE + "blade-device/deviceAndUser/binding")).post(json).build())
        val ok = { b: String -> runCatching { JSONObject(b).let { it.optInt("code") == 200 || it.optBoolean("success") } }.getOrDefault(false) }
        if (!ok(body)) {
            val url = (BASE + "blade-device/deviceAndUser/binding").toHttpUrl().newBuilder().apply {
                params.forEach { (k, v) -> addQueryParameter(k, v) }
            }.build()
            val r = exec(headers(Request.Builder().url(url)).post("{}".toRequestBody("application/json; charset=utf-8".toMediaType())).build())
            code = r.first; body = r.second
        }
        val msg = runCatching { JSONObject(body).optString("msg") }.getOrDefault("")
        if (!ok(body)) throw IllegalStateException("Association refusée ($code) $msg".trim())
        return msg
    }

    /** Lit le contenu du QR code « Connecter l'application » : C01&<sn en base64>…&uuid=… */
    fun snFromQr(text: String): String? {
        val t = text.trim()
        if (!t.contains('&')) return null
        val part = t.substringAfter('&').substringBefore('\n').substringBefore('&')
        return runCatching { String(Base64.decode(part, Base64.DEFAULT), Charsets.UTF_8) }.getOrNull()
            ?.takeIf { it.matches(Regex("[0-9A-Za-z]{10,}")) }
    }

    fun devices(): List<Device> {
        val result = mutableListOf<Device>()
        // la langue attendue n'est pas certaine : on essaie plusieurs variantes
        for (code in listOf("fr", "fr_FR", "en", "es", "")) {
            val ub = (BASE + "blade-device/device/deviceBaseInfo").toHttpUrl().newBuilder()
                .addQueryParameter("sourceType", "1")
            if (code.isNotEmpty()) ub.addQueryParameter("code", code)
            val body = runCatching { exec(headers(Request.Builder().url(ub.build())).get().build()).second }.getOrDefault("")
            parseDevices(body, result)
            if (result.isNotEmpty()) break
        }
        return result.distinctBy { it.sn }
    }

    private fun parseDevices(body: String, result: MutableList<Device>) {
        fun walk(any: Any?) {
            when (any) {
                is JSONArray -> for (i in 0 until any.length()) walk(any.opt(i))
                is JSONObject -> {
                    val sn = any.optString("sn").ifEmpty { any.optString("deviceSn") }
                    if (sn.isNotEmpty() && sn != "null") {
                        result += Device(
                            sn = sn,
                            name = any.optString("nickName").ifEmpty { any.optString("modleName") },
                            model = any.optString("modleCode").ifEmpty { any.optString("productType") },
                            online = if (any.has("isOnline")) any.optString("isOnline").let { it == "1" || it == "true" } else null,
                        )
                    } else {
                        any.keys().forEach { k -> walk(any.opt(k)) }
                    }
                }
            }
        }
        walk(runCatching { JSONObject(body) }.getOrNull())
    }
}
