package fr.akif.cafe

import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence

/** Connexion MQTT au serveur Cecotec, pour une machine donnée. */
class MachineClient(
    private val info: CecotecApi.MqttInfo,
    private val clientId: String,
    private val userId: String,
    private val sn: String,
    private val log: (String) -> Unit,
    private val onState: (Boolean) -> Unit,
    private val onPacket: (String, ByteArray) -> Unit,
) {
    private var client: MqttClient? = null

    val publishTopic get() = "kitchenidea/U/D/$sn"

    private fun subscribeTopics(): List<String> = listOf(
        "kitchenidea/$sn/+/U/$userId",
        "kitchenidea/+/U/$userId",
        "kitchenidea/C01/+/U/$userId",
        "kitchenidea/D/P/$sn",
        "kitchenidea/D/U/$sn",
    ).distinct()

    fun connect() {
        val scheme = if (info.port == 8883 || info.port == 443) "ssl" else "tcp"
        val uri = "$scheme://${info.host}:${info.port}"
        log("MQTT connexion à $uri (clientId=$clientId)")
        val c = MqttClient(uri, clientId, MemoryPersistence())
        c.setCallback(object : MqttCallbackExtended {
            override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                log(if (reconnect) "MQTT reconnecté" else "MQTT connecté")
                onState(true)
                // pas d'appel bloquant dans le fil des callbacks Paho
                Thread { subscribeAll(c) }.start()
            }
            override fun connectionLost(cause: Throwable?) {
                log("MQTT connexion perdue : ${cause?.message} (code ${(cause as? org.eclipse.paho.client.mqttv3.MqttException)?.reasonCode}) ${cause?.cause?.message ?: ""}")
                onState(false)
            }
            override fun messageArrived(topic: String, message: MqttMessage) {
                onPacket(topic, message.payload)
            }
            override fun deliveryComplete(token: IMqttDeliveryToken?) {}
        })
        val opts = MqttConnectOptions().apply {
            userName = info.user
            password = info.pass.toCharArray()
            isCleanSession = true
            keepAliveInterval = 30
            connectionTimeout = 15
            isAutomaticReconnect = true
            mqttVersion = MqttConnectOptions.MQTT_VERSION_3_1_1
        }
        c.connect(opts)
        client = c
    }

    private fun subscribeAll(c: MqttClient) {
        for (t in subscribeTopics()) {
            try {
                c.subscribe(t, 1)
                log("Abonné à $t")
            } catch (e: Exception) {
                log("Abonnement refusé $t : ${e.message}")
            }
        }
    }

    fun send(funkey: Int, json: String) {
        val c = client ?: throw IllegalStateException("Machine non connectée")
        val bytes = Packet.encodeJson(funkey, json)
        log("→ $publishTopic fk=$funkey $json\n${Packet.hex(bytes)}")
        c.publish(publishTopic, MqttMessage(bytes).apply { qos = 1 })
    }

    fun isConnected() = client?.isConnected == true

    fun close() {
        runCatching { client?.disconnect(2000) }
        runCatching { client?.close() }
        client = null
    }
}
