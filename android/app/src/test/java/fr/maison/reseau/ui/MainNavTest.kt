package fr.maison.reseau.ui

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class MainNavTest {
    @Test fun detailBackGoesToEntities() = assertEquals(Screen.Entities, back(Screen.Detail, Screen.Home))

    @Test fun settingsBackGoesToOrigin() {
        assertEquals(Screen.Stats, back(Screen.Settings, Screen.Stats))
        assertEquals(Screen.Entities, back(Screen.Settings, Screen.Entities))
    }

    @Test fun otherTabsGoToHome() {
        assertEquals(Screen.Home, back(Screen.Stats, Screen.Home))
        assertEquals(Screen.Home, back(Screen.Entities, Screen.Home))
    }

    @Test fun detailBackGoesWhereTheDetailWasOpenedFrom() {
        assertEquals(Screen.Stats, back(Screen.Detail, settingsFrom = Screen.Home, detailFrom = Screen.Stats))
        assertEquals(Screen.Entities, back(Screen.Detail, settingsFrom = Screen.Home, detailFrom = Screen.Entities))
    }

    @Test fun homeBackLeavesApp() = assertNull(back(Screen.Home, Screen.Home))

    @Test fun secondaryScreensGoBackToHome() {
        assertEquals(Screen.Home, back(Screen.Devices, Screen.Home))
        assertEquals(Screen.Home, back(Screen.Network, Screen.Home))
    }
}
