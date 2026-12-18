package fr.maison.reseau

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** VAO-92 : canal dédié « Alertes CAIA » (pas de doublon ntfy), framework seul, tap -> MainActivity (détail via VAO-95). */
object NotificationPoster {
    const val CHANNEL_ID = "caia_alerts"
    const val EXTRA_ENTITY_ID = "extra_entity_id"
    const val EXTRA_MAC = "extra_mac"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Alertes CAIA", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    fun post(context: Context, event: AppEvent) {
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            event.entityId?.let { putExtra(EXTRA_ENTITY_ID, it) }
            event.mac?.let { putExtra(EXTRA_MAC, it) }
        }
        val pi = PendingIntent.getActivity(context, event.id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notif = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(event.title).setContentText(event.body)
            .setStyle(Notification.BigTextStyle().bigText(event.body))
            .setContentIntent(pi).setAutoCancel(true).build()
        context.getSystemService(NotificationManager::class.java)?.notify(event.id, notif)
    }
}
