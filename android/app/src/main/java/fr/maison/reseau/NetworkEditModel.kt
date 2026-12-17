package fr.maison.reseau

/**
 * VAO-90 : brouillon de la feuille « Modifier l'appareil ».
 * [name]: nom personnalisé, vide = nom automatique. [link]: null = type automatique (détecté).
 */
data class EditDraft(
    val name: String = "",
    val icon: String = "router",
    val room: String? = null,
    val link: String? = null,
)

/** VAO-90 : brouillon initial d'un appareil, valeurs stockées telles quelles (même inconnues). */
fun draftOf(device: NetworkDevice): EditDraft = EditDraft(
    name = device.customName.orEmpty(),
    icon = device.icon ?: "router",
    room = device.room,
    link = device.customLink,
)

/** VAO-90 : le brouillon diffère-t-il de ce qui est enregistré ? (nom découpé, icône par défaut normalisée) */
fun EditDraft.changedFrom(device: NetworkDevice): Boolean {
    val body = toBody()
    return body.customName != device.customName?.takeIf { it.isNotBlank() } ||
        body.icon != (device.icon ?: "router") ||
        body.room != device.room ||
        body.customLink != device.customLink
}

/** VAO-90 : corps du PUT ; nom découpé et vide ramené à null (« nom automatique »). */
fun EditDraft.toBody(): NetworkProfileBody = NetworkProfileBody(
    customName = name.trim().takeIf { it.isNotEmpty() },
    icon = icon,
    room = room,
    customLink = link,
)

/** VAO-90 : applique un profil enregistré à un appareil de la liste, sans attendre le prochain recensement. */
fun NetworkDevice.withProfile(profile: NetworkProfile?): NetworkDevice =
    if (profile == null) this else copy(
        customName = profile.customName,
        icon = profile.icon,
        room = profile.room,
        customLink = profile.customLink,
    )

/**
 * VAO-91 : applique les profils enregistrés à l'inventaire complet avant comptage, recherche et
 * regroupement par pièce : la liste reflète un enregistrement sans recharger (une pièce effacée
 * passe dans « Sans pièce »).
 */
fun List<NetworkDevice>.withProfiles(profiles: Map<String, NetworkProfile>): List<NetworkDevice> =
    map { d -> d.withProfile(networkMac(d)?.let(profiles::get)) }
