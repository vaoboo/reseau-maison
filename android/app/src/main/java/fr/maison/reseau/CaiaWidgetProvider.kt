package fr.maison.reseau

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import fr.maison.reseau.ui.healthScoreFromStatus
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * VAO-93 : widgets RemoteViews sans dÃ©pendance. 2Ã—1 = rÃ©sumÃ© seul, 4Ã—2 = noms (max 3) + score.
 * Tap global v1 -> Accueil (le tap par ligne est branchÃ© en VAO-95) ; Actualiser + refresh systÃ¨me 50 min.
 * Aucun jeton/adresse affichÃ©s ; Ã©chec de lecture = Â« Ã‰tat inconnu Â», jamais le vert OK.
 */
open class CaiaWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(context, manager, ids.toList()) { id ->
                    val opts: Bundle? = manager.getAppWidgetOptions(id)
                    val minWidth = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
                    this@CaiaWidgetProvider is CaiaWidget2x1 || isCompactWidget(minWidth)
                }
            } catch (e: Exception) {
                // Jamais de crash du provider : on laisse le dernier état affiché.
            } finally {
                pending.finish()
            }
        }
    }

    /** Relecture unique puis mise à jour de chaque id (compacité par id pour le refresh mixte). */
    private suspend fun updateWidgets(
        context: Context,
        manager: AppWidgetManager,
        ids: List<Int>,
        compactFor: (Int) -> Boolean,
    ) {
        if (ids.isEmpty()) return
        val text = fetchText(context)
        val downIds = fetchDownIds(context)
        for (id in ids) {
            manager.updateAppWidget(id, buildViews(context, text, compactFor(id), downIds))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // VAO-123 : « Actualiser » visait la classe de base (non déclarée) et
        // cherchait les ids de la base : rien ne se mettait à jour, heure figée.
        // goAsync reste sur l'instance qui reçoit le broadcast ; on relit les
        // ids des deux providers enregistrés (fetchText ré-étampille « lu à »).
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context)
            val idsByClass = widgetRefreshTargetClassNames().mapNotNull { className ->
                val cls = runCatching { Class.forName(className) }.getOrNull() ?: return@mapNotNull null
                className to mgr.getAppWidgetIds(ComponentName(context, cls)).toList()
            }
            val compactIds = idsByClass.firstOrNull { it.first.endsWith("CaiaWidget2x1") }?.second.orEmpty().toSet()
            val allIds = idsByClass.flatMap { it.second }
            if (allIds.isNotEmpty()) {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        updateWidgets(context, mgr, allIds) { it in compactIds }
                    } catch (e: Exception) {
                        // Jamais de crash du provider.
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "fr.maison.reseau.WIDGET_REFRESH"
    }

    private fun timeNow(): String =
        DateTimeFormatter.ofPattern("HH:mm").format(Instant.now().atZone(ZoneId.systemDefault()))

    private suspend fun fetchText(context: Context): WidgetText {
        val store = SettingsStore(context.applicationContext)
        val url = store.baseUrl; val token = store.token
        if (url.isBlank() || token.isBlank()) {
            return widgetText(null, emptyList(), reachable = false, configured = false, timeNow(), compact = true)
        }
        val api = AgentApi(url, token)
        val statusR = api.status()
        if (statusR !is ApiResult.Ok) {
            return widgetText(null, emptyList(), reachable = false, configured = true, timeNow(), compact = true)
        }
        val downNames = when (val e = api.entities()) {
            is ApiResult.Ok -> e.value.entities.filter { it.state == "unavailable" }
                .map { displayName(it) }.sorted()
            else -> emptyList()
        }
        val unavailableUnlessKnown = if (downNames.isEmpty()) null else downNames.size
        val boxAvail = (api.statsBox(30) as? ApiResult.Ok)?.value?.availability?.availabilityPct
        val health = healthScoreFromStatus(statusR.value, configured = true, reachable = true, Instant.now(), unavailableUnlessKnown, boxAvail)
        return widgetText(health, downNames, reachable = true, configured = true, timeNow(), compact = false)
            .let { if (health == null) it.copy(kind = WidgetKind.Unknown, title = "Ã‰tat inconnu", scoreText = "â€”") else it }
    }

    /** Ids des entitÃ©s en coupure affichÃ©es (tap par ligne VAO-95), dans le mÃªme ordre que les noms. */
    private suspend fun fetchDownIds(context: Context): List<String> {
        val store = SettingsStore(context.applicationContext)
        if (store.baseUrl.isBlank() || store.token.isBlank()) return emptyList()
        val r = AgentApi(store.baseUrl, store.token).entities()
        return if (r is ApiResult.Ok) r.value.entities.filter { it.state == "unavailable" }
            .sortedBy { displayName(it) }.map { it.entityId } else emptyList()
    }

    private fun buildViews(context: Context, text: WidgetText, compact: Boolean, downIds: List<String>): RemoteViews {
        val layoutRes = if (compact) R.layout.widget_2x1 else R.layout.widget_4x2
        val views = RemoteViews(context.packageName, layoutRes)
        views.setTextViewText(R.id.widget_title, text.title)
        views.setTextViewText(R.id.widget_score, text.scoreText)
        views.setTextViewText(R.id.widget_time, text.timeText)
        val bg = when (text.kind) {
            WidgetKind.Ok -> R.drawable.widget_bg_ok
            WidgetKind.Down -> R.drawable.widget_bg_down
            WidgetKind.Unknown -> R.drawable.widget_bg_neutral
        }
        views.setInt(R.id.widget_root, "setBackgroundResource", bg)
        // VAO-95 : tap par ligne (4Ã—2) -> dÃ©tail ; 2Ã—1 et hors lignes -> Accueil.
        val homeIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val homePi = PendingIntent.getActivity(context, 0, homeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        views.setOnClickPendingIntent(R.id.widget_root, homePi)
        if (!compact) {
            views.setTextViewText(R.id.widget_line1, text.lines.getOrElse(0) { "" })
            views.setTextViewText(R.id.widget_line2, text.lines.getOrElse(1) { "" })
            views.setTextViewText(R.id.widget_line3, text.lines.getOrElse(2) { "" })
            views.setTextViewText(R.id.widget_more, text.moreText ?: "")
            val lineIds = listOf(R.id.widget_line1, R.id.widget_line2, R.id.widget_line3)
            lineIds.forEachIndexed { idx, viewId ->
                val entityId = downIds.getOrNull(idx)
                if (entityId != null) {
                    val intent = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        data = android.net.Uri.parse("caia://entity/$entityId")
                        putExtra(NotificationPoster.EXTRA_ENTITY_ID, entityId)
                    }
                    val pi = PendingIntent.getActivity(context, 100 + idx, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    views.setOnClickPendingIntent(viewId, pi)
                }
            }
            // VAO-123 : viser le provider enregistré (sous-classe), pas la base non déclarée.
            val refreshIntent = Intent(context, javaClass).apply { action = ACTION_REFRESH }
            val refreshPi = PendingIntent.getBroadcast(context, 200, refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            views.setOnClickPendingIntent(R.id.widget_refresh, refreshPi)
        }
        return views
    }
}

/** Tailles du lanceur (VAO-93) : une classe par métadonnée appwidget. */
class CaiaWidget2x1 : CaiaWidgetProvider()
class CaiaWidget4x2 : CaiaWidgetProvider()


/** Tailles du lanceur (VAO-93) : une classe par metadonnee appwidget. */
