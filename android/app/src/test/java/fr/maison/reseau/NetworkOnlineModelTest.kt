package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** VAO-69: offline devices are neither shown nor counted on the Network screen. */
class NetworkOnlineModelTest {
    private fun device(
        name: String, link: String = "wifi", online: Boolean = true,
        isNew: Boolean = false, unknown: Boolean = false, availability: Int = 100,
    ) = NetworkDevice(
        key = name, name = name, vendor = null, link = link, online = online,
        unknown = unknown, isNew = isNew, availability60 = availability,
    )

    @Test
    fun removesOfflineDevicesFromEveryFilter() {
        val devices = listOf(
            device("FilEnLigne", link = "wired"),
            device("WifiEnLigne"),
            device("NouveauEnLigne", isNew = true),
            device("FilHorsLigne", link = "wired", online = false),
            device("WifiHorsLigne", isNew = true, online = false),
        )
        for (chip in NetworkFilter.values()) {
            val shown = sortNetworkDevices(onlineNetworkDevices(devices), chip)
            assertTrue("puce $chip : ${shown.map { it.name }}", shown.all { it.online })
        }
    }

    @Test
    fun keepsOnlineDevicesInTheExistingOrder() {
        val devices = listOf(
            device("Zebra"),
            device("Alpha", online = false),
            device("Nouveau", isNew = true),
            device("Beta"),
        )
        val expected = sortNetworkDevices(devices.filter { it.online })
        assertEquals(
            expected.map { it.name },
            sortNetworkDevices(onlineNetworkDevices(devices)).map { it.name },
        )
        assertEquals(listOf("Nouveau", "Beta", "Zebra"), sortNetworkDevices(onlineNetworkDevices(devices)).map { it.name })
    }

    @Test
    fun countsOnlyOnlineDevices() {
        val devices = listOf(
            device("A", link = "wired"),
            device("B"),
            device("C", isNew = true, unknown = true),
            device("D", link = "wired", online = false),
            device("E", isNew = true, online = false),
        )
        val counts = onlineNetworkCounts(devices)
        assertEquals(3, counts.total)
        assertEquals(1, counts.wired)
        assertEquals(2, counts.wifi)
        assertEquals(1, counts.new)
        assertEquals(1, counts.unknown)
        assertEquals(0, counts.silent)
    }

    @Test
    fun emptyWhenEverythingIsOffline() {
        val devices = listOf(
            device("A", online = false),
            device("B", link = "wired", isNew = true, online = false),
        )
        assertTrue(onlineNetworkDevices(devices).isEmpty())
        assertEquals(NetworkCounts(), onlineNetworkCounts(devices))
    }
}
