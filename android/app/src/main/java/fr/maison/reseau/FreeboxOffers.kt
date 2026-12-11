package fr.maison.reseau

import fr.maison.reseau.ui.formatLineRate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Freebox fibre offers on sale and their announced maximum download rate, as checked on free.fr on 2026-12-11
 * ("Fiche pédagogique des débits", see the spec). [None]: not chosen, no comparison shown.
 */
enum class FreeboxOffer(val value: String, val label: String, val maxDownMbps: Int) {
    None("none", "Non précisée", 0),
    Ultra("ultra", "Freebox Ultra", 8000),
    UltraEssentiel("ultra_essentiel", "Freebox Ultra Essentiel", 8000),
    Pop("pop", "Freebox Pop", 5000),
    PopS("pop_s", "Freebox Pop S", 5000),
    RevolutionLight("revolution_light", "Freebox Révolution Light", 1000);

    companion object {
        // Unknown or missing values fall back to None: no rate is ever invented.
        fun parse(raw: String?): FreeboxOffer = entries.firstOrNull { it.value == raw } ?: None
    }
}

/** "Ligne : 1 Gb/s sur 5 Gb/s annoncés"; null without a line rate or without a chosen offer. */
fun offerComparison(lineDownMbps: Double?, offer: FreeboxOffer): String? {
    if (offer == FreeboxOffer.None) return null
    val line = formatLineRate(lineDownMbps) ?: return null
    return "Ligne : $line sur ${formatLineRate(offer.maxDownMbps.toDouble())} annoncés"
}

/** Chosen Freebox offer, stored next to the theme (key `freebox_offer`); not a secret. */
class OfferPrefs(private val store: StringStore) {
    private val _offer = MutableStateFlow(read())
    val flow: StateFlow<FreeboxOffer> = _offer

    var offer: FreeboxOffer
        get() = read()
        set(value) {
            store.put(KEY, value.value)
            _offer.value = value
        }

    private fun read(): FreeboxOffer = FreeboxOffer.parse(store.get(KEY))

    companion object {
        const val KEY = "freebox_offer"

        fun from(context: android.content.Context) = OfferPrefs(ThemePrefs.sharedStore(context))
    }
}
