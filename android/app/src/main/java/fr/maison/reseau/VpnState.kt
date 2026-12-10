package fr.maison.reseau

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

fun interface VpnProbe {
    fun isActive(): Boolean
}

/** Any probe failure counts as "no VPN". */
class VpnState(private val probe: VpnProbe) {
    val active: Boolean
        get() = try {
            probe.isActive()
        } catch (e: Exception) {
            false
        }
}

class ConnectivityVpnProbe(context: Context) : VpnProbe {
    private val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    override fun isActive(): Boolean =
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
}
