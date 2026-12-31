package kenzo.xbt.masque.core

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Registers a fresh WARP device and enrolls an ECDSA P-256 MASQUE key for Xray Core. */
object XrayWarpRegistrar {
    const val DEFAULT_URI = "masque://162.159.198.1:443?alpn=h3&sni=consumer-masque.cloudflareclient.com&address=172.16.0.2/32,2606:4700:110:8a36::2/128&dns=1.1.1.1,1.0.0.1,2606:4700:4700::1111,2606:4700:4700::1001"
    private const val API = "https://api.cloudflareclient.com/v0a4471"
    private const val CLIENT_VERSION = "a-6.35-4471"

    fun needsRegistration(uri: String): Boolean {
        if (uri.isBlank()) return true
        return runCatching { XrayConfigBuilder.parseMasqueUri(uri).privateKey.isEmpty() }.getOrDefault(false)
    }

    suspend fun register(): String = withContext(Dispatchers.IO) {
        val tos = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.000'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val registration = request(
            "POST", "$API/reg", null,
            JSONObject().put("key", wireGuardPublicKey()).put("tos", tos)
                .put("type", "Android").put("model", "MASQUE").put("name", "MASQUE"),
        )
        val id = registration.optString("id")
        val token = registration.optString("token")
        require(id.isNotBlank() && token.isNotBlank()) { "WARP registration did not return an id/token." }

        val keyPair = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        }.generateKeyPair()
        val enrolled = request(
            "PATCH", "$API/reg/$id", token,
            JSONObject()
                .put("key", Base64.encodeToString(keyPair.public.encoded, Base64.NO_WRAP))
                .put("key_type", "secp256r1")
                .put("tunnel_type", "masque")
                .put("name", "MASQUE"),
        )
        val config = enrolled.optJSONObject("config") ?: error("WARP enrollment returned no config.")
        val addresses = config.optJSONObject("interface")?.optJSONObject("addresses")
        val peer = config.optJSONArray("peers")?.optJSONObject(0) ?: error("WARP enrollment returned no peer.")
        val publicKey = peer.optString("public_key")
        require(publicKey.isNotBlank()) { "WARP enrollment returned no endpoint public key." }
        val endpointV4 = peer.optJSONObject("endpoint")?.optString("v4").orEmpty()
        val host = endpointV4.substringBeforeLast(':').trim('[', ']').ifBlank { "162.159.198.1" }
        val local = listOf(addresses?.optString("v4").orEmpty(), addresses?.optString("v6").orEmpty())
            .filter { it.isNotBlank() }
            .map { if ('/' in it) it else it + if (':' in it) "/128" else "/32" }
            .ifEmpty { listOf("172.16.0.2/32", "2606:4700:110:8a36::2/128") }
        val privateKey = Base64.encodeToString(keyPair.private.encoded, Base64.NO_WRAP)
        val enc = { value: String -> URLEncoder.encode(value, "UTF-8") }
        "masque://${enc(privateKey)}@$host:443?publickey=${enc(publicKey)}&alpn=h3" +
            "&sni=consumer-masque.cloudflareclient.com&address=${enc(local.joinToString(","))}" +
            "&dns=1.1.1.1,1.0.0.1,2606:4700:4700::1111,2606:4700:4700::1001"
    }

    private fun request(method: String, url: String, token: String?, body: JSONObject): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.doOutput = true
            connection.setRequestProperty("CF-Client-Version", CLIENT_VERSION)
            connection.setRequestProperty("User-Agent", "WARP for Android")
            connection.setRequestProperty("Content-Type", "application/json")
            if (!token.isNullOrBlank()) connection.setRequestProperty("Authorization", "Bearer $token")
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            require(code in 200..299) { "WARP API HTTP $code" }
            return JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    /** X25519 public key for the throwaway WireGuard registration key. */
    private fun wireGuardPublicKey(): String {
        val scalar = ByteArray(32).also { SecureRandom().nextBytes(it) }
        scalar[0] = (scalar[0].toInt() and 248).toByte()
        scalar[31] = ((scalar[31].toInt() and 127) or 64).toByte()
        val p = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
        fun decode(bytes: ByteArray): BigInteger =
            BigInteger(1, bytes.reversedArray()).mod(p)
        fun encode(value: BigInteger): ByteArray {
            val raw = value.mod(p).toByteArray()
            val out = ByteArray(32)
            for (i in raw.indices) {
                val source = raw.size - 1 - i
                if (i < 32 && source >= 0) out[i] = raw[source]
            }
            return out
        }
        val k = decode(scalar)
        val x1 = BigInteger.valueOf(9)
        var x2 = BigInteger.ONE
        var z2 = BigInteger.ZERO
        var x3 = x1
        var z3 = BigInteger.ONE
        var swap = 0
        val a24 = BigInteger.valueOf(121665)
        for (t in 254 downTo 0) {
            val bit = if (k.testBit(t)) 1 else 0
            swap = swap xor bit
            if (swap == 1) {
                var tmp = x2; x2 = x3; x3 = tmp
                tmp = z2; z2 = z3; z3 = tmp
            }
            swap = bit
            val a = x2.add(z2).mod(p); val aa = a.multiply(a).mod(p)
            val b = x2.subtract(z2).mod(p); val bb = b.multiply(b).mod(p)
            val e = aa.subtract(bb).mod(p)
            val c = x3.add(z3).mod(p); val d = x3.subtract(z3).mod(p)
            val da = d.multiply(a).mod(p); val cb = c.multiply(b).mod(p)
            x3 = da.add(cb).mod(p).pow(2).mod(p)
            z3 = x1.multiply(da.subtract(cb).mod(p).pow(2)).mod(p)
            x2 = aa.multiply(bb).mod(p)
            z2 = e.multiply(aa.add(a24.multiply(e))).mod(p)
        }
        if (swap == 1) {
            var tmp = x2; x2 = x3; x3 = tmp
            tmp = z2; z2 = z3; z3 = tmp
        }
        val result = x2.multiply(z2.modPow(p.subtract(BigInteger.TWO), p)).mod(p)
        return Base64.encodeToString(encode(result), Base64.NO_WRAP)
    }
}
