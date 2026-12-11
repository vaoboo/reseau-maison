package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class VpnPillModelTest {
    @Test fun vpnOn_isOk_whateverTheAgent() {
        assertEquals(StatusLevel.Ok to "VPN actif", vpnPill(vpn = true, agentReachable = true))
        assertEquals(StatusLevel.Ok to "VPN actif", vpnPill(vpn = true, agentReachable = false))
    }

    @Test fun vpnOff_agentReachable_isTheHomeNetwork_notAnAlert() =
        assertEquals(StatusLevel.Unknown to "Réseau local", vpnPill(vpn = false, agentReachable = true))

    @Test fun vpnOff_agentUnreachable_isAnError() =
        assertEquals(StatusLevel.Error to "VPN inactif", vpnPill(vpn = false, agentReachable = false))
}
