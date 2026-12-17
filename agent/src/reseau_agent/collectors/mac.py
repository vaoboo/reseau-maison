"""VAO-51 : utilitaires MAC, sans aucune adresse réelle dans le code.

Les seules adresses mentionnées ici sont les préfixes de documentation (RFC 7042) et
le bit « localement administré », utilisés par les tests et les journaux.
"""
from __future__ import annotations

import re
import unicodedata
from ipaddress import IPv4Address

# Petite table embarquée : pas de dépendance, pas de réseau, aucune adresse de la maison.
_VENDORS = {
    "00:53:00": "Documentation",
}

_HEX = re.compile(r"^[0-9A-F]{12}$")


def normalize_mac(value: object) -> str | None:
    """Normalise les écritures courantes en `AA:BB:CC:DD:EE:FF`, ou None si invalide."""
    if not isinstance(value, str):
        return None
    text = value.strip().upper()
    text = text.replace(":", "").replace("-", "").replace(".", "")
    if not _HEX.fullmatch(text):
        return None
    return ":".join(text[i:i + 2] for i in range(0, 12, 2))


def is_locally_administered(value: object) -> bool:
    """Vrai pour une MAC auto-générée (bit U/L du premier octet à 1)."""
    mac = normalize_mac(value)
    if mac is None:
        return False
    return bool(int(mac[:2], 16) & 0x02)


def vendor_prefix(value: object) -> str | None:
    """Constructeur connu pour le préfixe OUI, ou None."""
    mac = normalize_mac(value)
    if mac is None:
        return None
    return _VENDORS.get(mac[:8])


def normalize_name(value: object) -> str | None:
    """Nom lisible comparable : minuscules, sans accent ni ponctuation, espaces uniques."""
    if not isinstance(value, str) or not value.strip():
        return None
    ascii_text = unicodedata.normalize("NFKD", value).encode("ascii", "ignore").decode("ascii")
    words = re.findall(r"[A-Z0-9]+", ascii_text.upper())
    return " ".join(words).lower() or None


def ipv4(value: object) -> str | None:
    """Adresse IPv4 canonique, ou None : jamais IPv6, jamais autre chose qu'une chaîne valide."""
    if not isinstance(value, str) or not value.strip():
        return None
    try:
        return str(IPv4Address(value.strip()))
    except ValueError:
        return None
