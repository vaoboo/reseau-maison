package fr.maison.reseau

import android.content.Context
import java.util.UUID

/**
 * VAO-76 : identité stable de CET appareil, générée une fois au premier lancement
 * et stockée localement (préférences d'affichage). Jamais partagée entre appareils :
 * l'agent garde une sélection de suivi par identifiant.
 */
class DeviceIdPrefs(private val store: StringStore) {
    fun id(): String = store.get(KEY)?.takeIf { it.isNotBlank() }
        ?: UUID.randomUUID().toString().also { store.put(KEY, it) }

    companion object {
        const val KEY = "device_id"

        fun from(context: Context): DeviceIdPrefs = DeviceIdPrefs(ThemePrefs.sharedStore(context))
    }
}
