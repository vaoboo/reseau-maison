import tomllib
from dataclasses import dataclass
from pathlib import Path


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
    keep_days: int = 60
    db_path: str = "reseau.db"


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
    db = Path(cfg.db_path)
    if not db.is_absolute():
        db = path.resolve().parent / db
    return Config(**{**data, "db_path": str(db)})
