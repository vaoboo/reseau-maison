package fr.maison.reseau

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRulesTest {
    private val ev = AppEvent(id=1, kind="entity", title="Cam", body="indisponible", entityId="camera.cam", mac=null)
    private val prefs = NotificationPrefsState(master=true, component=true, entity=true, network=true, thresholdMinutes=15, pausedUntilEpochMs=0, optedEntities=setOf("camera.cam"))

    @Test fun masterOff_blocksAll() { assertFalse(shouldNotify(ev, prefs.copy(master=false), 1000)) }
    @Test fun typeOff_blocksThatType() { assertFalse(shouldNotify(ev, prefs.copy(entity=false), 1000)) }
    @Test fun entityNotOpted_blocked() { assertFalse(shouldNotify(ev, prefs.copy(optedEntities=emptySet()), 1000)) }
    @Test fun paused_blocks_then_resumes() {
        val p = prefs.copy(pausedUntilEpochMs=5000)
        assertFalse(shouldNotify(ev, p, 4999)); assertTrue(shouldNotify(ev, p, 5000))
    }
    @Test fun componentAndNetwork_notSubjectToOptIn() {
        assertTrue(shouldNotify(ev.copy(kind="component", entityId=null), prefs.copy(optedEntities=emptySet()), 1000))
        assertTrue(shouldNotify(ev.copy(kind="network", entityId=null, mac="AA:BB:CC:DD:EE:01"), prefs.copy(optedEntities=emptySet()), 1000))
    }
    @Test fun pauseOneHour() {
        val now = Instant.parse("2026-12-18T10:00:00Z")
        assertEquals(now.plusSeconds(3600).toEpochMilli(), pausedUntil(NotificationPause.OneHour, now, ZoneId.of("Europe/Paris")))
    }
    @Test fun pauseUntilTomorrow8Fixed() {
        val z = ZoneId.of("Europe/Paris")
        // 18/12 10:00 Paris -> 19/12 08:00 Paris
        assertEquals(ZonedDateTime.of(2026,12,19,8,0,0,0,z).toInstant(),
            Instant.ofEpochMilli(pausedUntil(NotificationPause.UntilTomorrow8, Instant.parse("2026-12-18T09:00:00Z"), z)))
        // 18/12 03:00 Paris (encore « aujourd'hui » le 18 avant 8h) -> demain 19/12 08:00 aussi (fixe : pas aujourd'hui 8h déjà visé? règle: prochain 8h strictement après maintenant si maintenant<8h? ) 
        // Choix maquette « jusqu'à demain 8 h » : toujours le lendemain 8h, même tôt le matin.
        assertEquals(ZonedDateTime.of(2026,12,19,8,0,0,0,z).toInstant(),
            Instant.ofEpochMilli(pausedUntil(NotificationPause.UntilTomorrow8, Instant.parse("2026-12-18T02:00:00Z"), z)))
    }
    @Test fun thresholds_allowed() {
        assertEquals(listOf(5,15,60), NOTIFICATION_THRESHOLDS)
        assertEquals(15, NotificationPrefsState().thresholdMinutes)
    }
}
