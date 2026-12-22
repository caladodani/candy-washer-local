package app.maquina.candy

import org.json.JSONObject

/**
 * Protocolo local da maquina (Simply-Fi): HTTP porta 80, http-read.json?encrypted=1 e
 * http-write.json?encrypted=1&data=<hex>. O texto e cifrado com XOR com a chave de 16 caracteres da maquina (repetida)
 * e escrito em hexadecimal maiusculo. A chave NUNCA esta no codigo nem no git: recupera-se do estado da propria maquina.
 */
object Codec {
    fun xorHex(text: String, key: String): String {
        require(key.isNotEmpty()) { "chave vazia" }
        val sb = StringBuilder()
        for (i in text.indices) {
            sb.append(((text[i].code and 0xff) xor key[i % key.length].code).toString(16).uppercase().padStart(2, '0'))
        }
        return sb.toString()
    }

    /** Hex da maquina -> texto; null se nao for hexadecimal de comprimento par. */
    fun unxorHex(hex: String, key: String): String? {
        val h = hex.trim()
        if (key.isEmpty() || h.isEmpty() || h.length % 2 != 0 || !h.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        val sb = StringBuilder()
        for (i in h.indices step 2) {
            sb.append(((h.substring(i, i + 2).toInt(16) xor key[(i / 2) % key.length].code) and 0xff).toChar())
        }
        return sb.toString()
    }

    private const val KEY_LEN = 16

    /** Inicios conhecidos da resposta de estado (texto simples); servem para recuperar a chave (texto conhecido). */
    private val KNOWN_PREFIXES = listOf(
        "{\r\n\t\"statusLavatrice\":{\r\n\t\t\"WiFiStatus\":\"",
        "{\n\t\"statusLavatrice\":{\n\t\t\"WiFiStatus\":\"",
        "{\"statusLavatrice\":{\"WiFiStatus\":\"",
        "{\r\n  \"statusLavatrice\":{\r\n    \"WiFiStatus\":\"",
        "{\n  \"statusLavatrice\":{\n    \"WiFiStatus\":\"",
    )

    /**
     * Recupera a chave a partir da resposta cifrada: cifra XOR texto conhecido = chave. So aceita um candidato se,
     * com ele, TODA a resposta decifra para um JSON com "statusLavatrice". Devolve null se nenhum servir.
     */
    fun recoverKey(hex: String): String? {
        val h = hex.trim()
        if (h.length < 2 * KEY_LEN || h.length % 2 != 0) return null
        for (prefix in KNOWN_PREFIXES) {
            if (prefix.length < KEY_LEN) continue
            val cipher = ByteArray(KEY_LEN) { h.substring(it * 2, it * 2 + 2).toIntOrNull(16)?.toByte() ?: return null }
            val chars = CharArray(KEY_LEN) { ((cipher[it].toInt() and 0xff) xor prefix[it].code).toChar() }
            if (chars.any { it.code !in 0x21..0x7e }) continue
            val key = String(chars)
            if (parseStatus(unxorHex(h, key)) != null) return key
        }
        return null
    }

    /** Texto decifrado -> o objecto statusLavatrice; null se nao for o que se espera. */
    fun parseStatus(plain: String?): JSONObject? {
        if (plain == null) return null
        return try {
            JSONObject(plain).optJSONObject("statusLavatrice")
        } catch (_: Exception) {
            null
        }
    }
}
