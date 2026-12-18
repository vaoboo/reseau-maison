package fr.maison.reseau

import android.content.Context
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

val NOTIFICATION_THRESHOLDS = listOf(5, 15, 60)

enum class NotificationPause { OneHour, UntilTomorrow8 }

/** Règle « jusqu'à demain 8 h » : toujours le lendemain à 8 h fixe (zone locale), jamais aujourd'hui. */
fun pausedUntil(pause: NotificationPause, now: Instant, zone: ZoneId): Long = when (pause) {
    NotificationPause.OneHour -> now.plusSeconds(3600).toEpochMilli()
    NotificationPause.UntilTomorrow8 -> now.atZone(zone).toLocalDate().plusDays(1)
        .atTime(LocalTime.of(8, 0)).atZone(zone).toInstant().toEpochMilli()
}

data class NotificationPrefsState(
    val master: Boolean = false,
    val component: Boolean = true,
    val entity: Boolean = true,
    val network: Boolean = true,
    val thresholdMinutes: Int = 15,
    val pausedUntilEpochMs: Long = 0,
    val optedEntities: Set<String> = emptySet(),
)

/** VAO-124 : décision de l'interrupteur général après demande de permission.
 *  Refus => interrupteur éteint + texte d'explication ; jamais allumé à tort. */
data class MasterSwitchDecision(val master: Boolean, val showPermissionRefused: Boolean)

fun masterSwitchDecision(wanted: Boolean, permissionGranted: Boolean, permissionRequired: Boolean): MasterSwitchDecision {
    if (!wanted) return MasterSwitchDecision(master = false, showPermissionRefused = false)
    if (permissionRequired && !permissionGranted) {
        return MasterSwitchDecision(master = false, showPermissionRefused = true)
    }
    return MasterSwitchDecision(master = true, showPermissionRefused = false)
}

/** VAO-124 : à la reprise de l'écran, la permission réelle prime sur le master sauvegardé. */
fun effectiveMasterOnResume(savedMaster: Boolean, permissionGranted: Boolean, permissionRequired: Boolean): Boolean =
    savedMaster && !(permissionRequired && !permissionGranted)

/** Filtrage local (VAO-92) : maître, pause, type, opt-in par entité. Aucun retour en ligne n'existe côté agent. */
fun shouldNotify(event: AppEvent, prefs: NotificationPrefsState, nowEpochMs: Long): Boolean {
    if (!prefs.master) return false
    if (nowEpochMs < prefs.pausedUntilEpochMs) return false
    return when (event.kind) {
        "component" -> prefs.component
        "network" -> prefs.network
        "entity" -> prefs.entity && (event.entityId != null && event.entityId in prefs.optedEntities)
        else -> false
    }
}

/** Préférences non secrètes en SharedPreferences classique (aucun jeton dedans). */
class NotificationPrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("caia_notifications", Context.MODE_PRIVATE)

    fun load(): NotificationPrefsState = NotificationPrefsState(
        master = prefs.getBoolean("master", false),
        component = prefs.getBoolean("component", true),
        entity = prefs.getBoolean("entity", true),
        network = prefs.getBoolean("network", true),
        thresholdMinutes = prefs.getInt("threshold", 15).takeIf { it in NOTIFICATION_THRESHOLDS } ?: 15,
        pausedUntilEpochMs = prefs.getLong("paused_until", 0),
        optedEntities = prefs.getStringSet("opted", emptySet()).orEmpty(),
    )

    fun save(state: NotificationPrefsState) {
        prefs.edit()
            .putBoolean("master", state.master).putBoolean("component", state.component)
            .putBoolean("entity", state.entity).putBoolean("network", state.network)
            .putInt("threshold", state.thresholdMinutes).putLong("paused_until", state.pausedUntilEpochMs)
            .putStringSet("opted", state.optedEntities).apply()
    }
}
