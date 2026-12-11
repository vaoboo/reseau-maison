package fr.maison.reseau.ui

/**
 * VPN pill inside the Home banner: "VPN actif" (Ok) with a VPN; without one, "Réseau local" (neutral) when the
 * agent answers anyway (phone on the home wifi), "VPN inactif" (Error) only when the agent is unreachable too.
 */
fun vpnPill(vpn: Boolean, agentReachable: Boolean): Pair<StatusLevel, String> = when {
    vpn -> StatusLevel.Ok to "VPN actif"
    agentReachable -> StatusLevel.Unknown to "Réseau local"
    else -> StatusLevel.Error to "VPN inactif"
}
