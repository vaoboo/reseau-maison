import logging
import tomllib
from dataclasses import dataclass, field
from pathlib import Path
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError


log = logging.getLogger("reseau_agent.config")

_STR_FIELDS = (
    "bind_host", "api_token", "ha_url", "ha_token", "freebox_host",
    "freebox_app_id", "freebox_app_token", "ntfy_topic", "ntfy_server", "db_path", "timezone",
    "deco_host", "deco_password",
)
_POSITIVE_INT_FIELDS = ("port", "alert_after_minutes", "keep_days")


@dataclass(frozen=True)
class Config:
    bind_host: str
    port: int
    api_token: str
    ha_url: str
    ha_token: str
    tapo_entities: list[str]
    freebox_host: str
    freebox_app_id: str
    freebox_app_token: str
    ntfy_topic: str
    ntfy_server: str = "https://ntfy.sh"
    alert_after_minutes: int = 60
    keep_days: int = 65
    db_path: str = "reseau.db"
    entity_exclude: list[str] = field(default_factory=list)
    timezone: str = "Europe/Paris"
    deco_host: str = ""
    deco_password: str = ""


def _validate_types(path: Path, cfg: Config) -> None:
    for field in _STR_FIELDS:
        if not isinstance(getattr(cfg, field), str):
            raise ValueError(f"{path}: '{field}' doit être une chaîne")
    for field in _POSITIVE_INT_FIELDS:
        value = getattr(cfg, field)
        if isinstance(value, bool) or not isinstance(value, int) or value <= 0:
            raise ValueError(f"{path}: '{field}' doit être un entier strictement positif")
    entities = cfg.tapo_entities
    if (not isinstance(entities, list) or not entities
            or not all(isinstance(e, str) and e.strip() for e in entities)):
        raise ValueError(f"{path}: 'tapo_entities' doit être une liste non vide de chaînes")
    exclude = cfg.entity_exclude
    if not isinstance(exclude, list) or not all(isinstance(e, str) and e.strip() for e in exclude):
        raise ValueError(f"{path}: 'entity_exclude' doit être une liste de chaînes non vides")
    try:
        ZoneInfo(cfg.timezone)
    except (ZoneInfoNotFoundError, ValueError, OSError) as exc:
        raise ValueError(f"{path}: 'timezone' inconnu : {cfg.timezone!r} ({exc})") from exc
    if bool(cfg.deco_host) != bool(cfg.deco_password):
        raise ValueError(f"{path}: 'deco_host' et 'deco_password' doivent être remplis ensemble")


def load_config(path: str | Path) -> Config:
    path = Path(path)
    with path.open("rb") as f:
        data = tomllib.load(f)
    for field in ("api_token", "ntfy_topic"):
        if not str(data.get(field, "")).strip():
            raise ValueError(f"{path}: '{field}' est obligatoire et ne doit pas être vide")
    try:
        cfg = Config(**data)
    except TypeError as exc:
        raise ValueError(f"{path}: configuration invalide ({exc})") from exc
    _validate_types(path, cfg)
    if cfg.bind_host in ("0.0.0.0", "::"):
        log.warning(
            "bind_host = %r : l'API écoute sur toutes les interfaces ; "
            "préférer l'adresse LAN du PC (voir README)", cfg.bind_host)
    db = Path(cfg.db_path)
    if not db.is_absolute():
        db = path.resolve().parent / db
    return Config(**{**data, "db_path": str(db)})
