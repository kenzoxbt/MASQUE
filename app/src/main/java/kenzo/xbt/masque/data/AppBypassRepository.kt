package kenzo.xbt.masque.data

import android.content.Context

/** Persists packages that must bypass the MASQUE VPN tunnel. */
object AppBypassRepository {
    private const val PREFS = "masque_app_bypass"
    private const val KEY_EXCLUDED = "excluded_packages"

    fun excludedPackages(context: Context): Set<String> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getStringSet(KEY_EXCLUDED, emptySet())?.toSet().orEmpty()
    }

    fun setExcluded(context: Context, packageName: String, excluded: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val packages = excludedPackages(context).toMutableSet()
        if (excluded) packages.add(packageName) else packages.remove(packageName)
        prefs.edit().putStringSet(KEY_EXCLUDED, packages).apply()
    }
}
