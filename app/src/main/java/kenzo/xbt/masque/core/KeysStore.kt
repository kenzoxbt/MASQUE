package kenzo.xbt.masque.core

import android.content.Context
import kenzo.xbt.masque.data.Fingerprint
import org.json.JSONException
import org.json.JSONObject

/** Keeps the settings of the keys page between runs of the app. */
object KeysStore {
    private const val PREFS = "masque_keys"
    private const val KEY = "settings"

    fun load(context: Context): KeysSettings {
        val text = SecureStore.decrypt(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return KeysSettings())
        return try {
            val json = JSONObject(text)
            KeysSettings(
                kind = KeyKind.entries.firstOrNull { it.name == json.optString("kind") } ?: KeyKind.ALL,
                enrollAddress = json.optString("enrollAddress"),
                apiSni = json.optString("apiSni"),
                apiHost = json.optString("apiHost"),
                fragment = json.optBoolean("fragment", false),
                fragmentSize = json.optString("fragmentSize"),
                fragmentDelay = json.optString("fragmentDelay"),
                ech = json.optBoolean("ech", false),
                echDns = json.optString("echDns"),
                echDomain = json.optString("echDomain"),
                registerVia = json.optString("registerVia"),
                team = json.optString("team"),
                accessId = json.optString("accessId"),
                accessSecret = json.optString("accessSecret"),
                accessEmail = json.optString("accessEmail"),
                accessToken = json.optString("accessToken"),
                echKey = json.optString("echKey"),
                gateway = json.optBoolean("gateway", false),
                tlsVerify = json.optBoolean("tlsVerify", false),
                insecure = json.optBoolean("insecure", false),
                fingerprint = Fingerprint.entries.firstOrNull { it.name == json.optString("fingerprint") } ?: Fingerprint.CHROME,
            )
        } catch (ignored: JSONException) {
            KeysSettings()
        }
    }

    fun save(context: Context, settings: KeysSettings) {
        val json = JSONObject()
            .put("kind", settings.kind.name)
            .put("enrollAddress", settings.enrollAddress)
            .put("apiSni", settings.apiSni)
            .put("apiHost", settings.apiHost)
            .put("fragment", settings.fragment)
            .put("fragmentSize", settings.fragmentSize)
            .put("fragmentDelay", settings.fragmentDelay)
            .put("ech", settings.ech)
            .put("echDns", settings.echDns)
            .put("echDomain", settings.echDomain)
            .put("registerVia", settings.registerVia)
            .put("team", settings.team)
            .put("accessId", settings.accessId)
            .put("accessSecret", settings.accessSecret)
            .put("accessEmail", settings.accessEmail)
            .put("accessToken", settings.accessToken)
            .put("echKey", settings.echKey)
            .put("gateway", settings.gateway)
            .put("tlsVerify", settings.tlsVerify)
            .put("insecure", settings.insecure)
            .put("fingerprint", settings.fingerprint.name)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, SecureStore.encrypt(json.toString())).apply()
    }
}
