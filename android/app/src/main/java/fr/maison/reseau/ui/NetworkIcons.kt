package fr.maison.reseau.ui

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import fr.maison.reseau.R

/** VAO-90 : une icône d'équipement proposée à la personnalisation (clé stable, libellé français). */
data class NetworkIconChoice(val key: String, @StringRes val label: Int, val icon: ImageVector)

/**
 * VAO-90 : les 16 choix de la v1, routeur en tête (défaut d'un appareil sans personnalisation).
 * La liste est extensible : une clé inconnue retombe sur le routeur sans perdre la valeur stockée.
 */
val NETWORK_ICONS: List<NetworkIconChoice> = listOf(
    NetworkIconChoice("router", R.string.network_icon_router, AppIcons.Router),
    NetworkIconChoice("camera", R.string.network_icon_camera, AppIcons.Camera),
    NetworkIconChoice("computer", R.string.network_icon_computer, AppIcons.Computer),
    NetworkIconChoice("phone", R.string.network_icon_phone, AppIcons.Phone),
    NetworkIconChoice("tv", R.string.network_icon_tv, AppIcons.Tv),
    NetworkIconChoice("speaker", R.string.network_icon_speaker, AppIcons.Speaker),
    NetworkIconChoice("printer", R.string.network_icon_printer, AppIcons.Printer),
    NetworkIconChoice("server", R.string.network_icon_server, AppIcons.Server),
    NetworkIconChoice("wifi", R.string.network_icon_wifi, AppIcons.Wifi),
    NetworkIconChoice("plug", R.string.network_icon_plug, AppIcons.Plug),
    NetworkIconChoice("bulb", R.string.network_icon_bulb, AppIcons.Bulb),
    NetworkIconChoice("devices", R.string.network_icon_devices, AppIcons.Devices),
    NetworkIconChoice("sensor", R.string.network_icon_sensor, AppIcons.Sensor),
    NetworkIconChoice("door", R.string.network_icon_door, AppIcons.Door),
    NetworkIconChoice("lock", R.string.network_icon_lock, AppIcons.Lock),
    NetworkIconChoice("person", R.string.network_icon_person, AppIcons.Person),
)

/** VAO-90 : icône d'une clé stockée, repli routeur (la valeur stockée n'est jamais effacée). */
fun networkIcon(key: String?): ImageVector =
    NETWORK_ICONS.firstOrNull { it.key == key }?.icon ?: AppIcons.Router

/** VAO-90 : libellé d'une clé stockée, repli routeur. */
@StringRes
fun networkIconLabel(key: String?): Int =
    NETWORK_ICONS.firstOrNull { it.key == key }?.label ?: R.string.network_icon_router
