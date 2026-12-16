package fr.maison.reseau

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

// security-crypto is deprecated upstream but still the simplest keystore-backed store here.
@Suppress("DEPRECATION")
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "reseau_settings",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    var baseUrl: String
        get() = prefs.getString(KEY_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_URL, value).apply()

    var token: String
        get() = prefs.getString(KEY_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_TOKEN, value).apply()

    private companion object {
        const val KEY_URL = "base_url"
        const val KEY_TOKEN = "token"
    }
}

/** Vrai quand l'adresse ou le jeton saisis diffèrent des valeurs enregistrées (espaces ignorés). */
fun settingsChanged(draftUrl: String, draftToken: String, savedUrl: String, savedToken: String): Boolean =
    draftUrl.trim() != savedUrl.trim() || draftToken.trim() != savedToken.trim()
