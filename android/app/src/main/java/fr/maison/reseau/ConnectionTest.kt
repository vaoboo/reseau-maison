package fr.maison.reseau

/** Result of the "Tester la connexion" button of Settings, with its message shown under the field concerned. */
sealed interface ConnectionTestResult {
    val message: String

    data object Ok : ConnectionTestResult { override val message = "Agent joint, jeton accepté" }
    data object Unauthorized : ConnectionTestResult { override val message = "Jeton refusé" }
    data object Unreachable : ConnectionTestResult { override val message = "Agent injoignable à cette adresse" }
    data object BadResponse : ConnectionTestResult { override val message = "Réponse inattendue : est-ce bien l'agent ?" }
}

/** A single GET /status with the address and token being typed: nothing is saved and no command is sent. */
suspend fun testConnection(api: AgentApi): ConnectionTestResult {
    val probe = api.probeStatus() ?: return ConnectionTestResult.Unreachable
    return when {
        probe.code == 401 -> ConnectionTestResult.Unauthorized
        probe.validBody -> ConnectionTestResult.Ok
        else -> ConnectionTestResult.BadResponse
    }
}
