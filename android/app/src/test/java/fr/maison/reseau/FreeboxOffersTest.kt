package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FreeboxOffersTest {
    private class FakeStore : StringStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
    }

    @Test fun comparisonWithTheAnnouncedRate() {
        assertEquals("Ligne : 1 Gb/s sur 5 Gb/s annoncés", offerComparison(1000.0, FreeboxOffer.Pop))
        assertEquals("Ligne : 940 Mb/s sur 1 Gb/s annoncés", offerComparison(940.0, FreeboxOffer.RevolutionLight))
        assertEquals("Ligne : 8 Gb/s sur 8 Gb/s annoncés", offerComparison(8000.0, FreeboxOffer.Ultra))
    }

    @Test fun noComparisonWithoutOfferOrLineRate() {
        assertNull(offerComparison(1000.0, FreeboxOffer.None))
        assertNull(offerComparison(null, FreeboxOffer.Pop))
    }

    @Test fun verifiedRatesOnly() {
        assertEquals(8000, FreeboxOffer.Ultra.maxDownMbps)
        assertEquals(8000, FreeboxOffer.UltraEssentiel.maxDownMbps)
        assertEquals(5000, FreeboxOffer.Pop.maxDownMbps)
        assertEquals(5000, FreeboxOffer.PopS.maxDownMbps)
        assertEquals(1000, FreeboxOffer.RevolutionLight.maxDownMbps)
        assertEquals(FreeboxOffer.None, FreeboxOffer.entries.first())
    }

    @Test fun defaultIsNone() = assertEquals(FreeboxOffer.None, OfferPrefs(FakeStore()).offer)

    @Test fun writeThenRead() {
        val store = FakeStore()
        OfferPrefs(store).offer = FreeboxOffer.Pop
        assertEquals("pop", store.map["freebox_offer"])
        assertEquals(FreeboxOffer.Pop, OfferPrefs(store).offer)
    }

    @Test fun unknownStoredValueGivesNone() {
        val store = FakeStore().apply { put("freebox_offer", "delta_2019") }
        assertEquals(FreeboxOffer.None, OfferPrefs(store).offer)
    }
}
