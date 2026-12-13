package fr.akif.cafe

import java.io.ByteArrayOutputStream

/**
 * Trame Cecotec "KIBuffer" (reconstituée depuis l'appli officielle) :
 *
 *  0     1    2    3     4  5    6       7      8  9    10..        +4 octets    +1
 *  0x55 0x01 0x01 0x10  LEN(2)  FUNKEY  TYPE   DLEN(2)  DONNEES   HORODATAGE   SOMME
 *
 *  LEN  = (fin des données) - 6, big-endian
 *  TYPE = 0x16 pour du JSON
 *  HORODATAGE = secondes Unix, big-endian
 *  SOMME = somme de tous les octets précédents & 0xFF
 */
object Packet {
    const val TYPE_JSON = 0x16

    // Fonctions café (funkey)
    const val FK_ALL_STATUS = 31
    const val FK_CONTROL = 48
    const val FK_PAGE_ALERT = 50
    const val FK_PARAMS_CHANGE = 52
    const val FK_ARG_REGULATE = 56
    const val FK_COOK = 59
    const val FK_PROCEDURE = 62

    fun encodeJson(funkey: Int, json: String, nowSeconds: Long = System.currentTimeMillis() / 1000): ByteArray {
        val data = json.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        out.write(0x55); out.write(0x01); out.write(0x01); out.write(0x10)
        out.write(0); out.write(0) // longueur, remplie après
        out.write(funkey and 0xFF)
        out.write(TYPE_JSON)
        out.write((data.size shr 8) and 0xFF)
        out.write(data.size and 0xFF)
        out.write(data)
        val bytes = out.toByteArray()
        val len = bytes.size - 6
        bytes[4] = ((len shr 8) and 0xFF).toByte()
        bytes[5] = (len and 0xFF).toByte()

        val ts = nowSeconds.toInt()
        val withTs = bytes + byteArrayOf(
            ((ts ushr 24) and 0xFF).toByte(),
            ((ts ushr 16) and 0xFF).toByte(),
            ((ts ushr 8) and 0xFF).toByte(),
            (ts and 0xFF).toByte(),
        )
        var sum = 0
        for (b in withTs) sum += (b.toInt() and 0xFF)
        return withTs + byteArrayOf((sum and 0xFF).toByte())
    }

    data class Decoded(
        val command: Int,
        val funkey: Int,
        val type: Int,
        val text: String?,
        val raw: ByteArray,
    )

    fun decode(raw: ByteArray): Decoded? {
        if (raw.size < 8) return null
        val cmd = raw[3].toInt() and 0xFF
        val hasFunkey = cmd == 0x10
        val fk = if (hasFunkey) raw[6].toInt() and 0xFF else -1
        val typeIdx = if (hasFunkey) 7 else 6
        val type = raw[typeIdx].toInt() and 0xFF
        var text: String? = null
        val start = typeIdx + 3
        if (raw.size > start + 5) {
            val dlen = ((raw[typeIdx + 1].toInt() and 0xFF) shl 8) or (raw[typeIdx + 2].toInt() and 0xFF)
            val end = minOf(start + dlen, raw.size - 5)
            if (end > start) {
                text = String(raw, start, end - start, Charsets.UTF_8)
            }
        }
        if (text == null || !text.contains('{')) {
            // repli : chercher un objet JSON n'importe où dans la trame
            val s = String(raw, Charsets.ISO_8859_1)
            val a = s.indexOf('{'); val b = s.lastIndexOf('}')
            if (a >= 0 && b > a) text = String(raw, a, b - a + 1, Charsets.UTF_8)
        }
        return Decoded(cmd, fk, type, text, raw)
    }

    fun hex(b: ByteArray): String = b.joinToString(" ") { "%02X".format(it.toInt() and 0xFF) }
}
