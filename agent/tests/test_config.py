import pytest

from reseau_agent.config import load_config

BASE = """
bind_host = "0.0.0.0"
port = 8765
api_token = "tok"
ha_url = "http://ha:8123"
ha_token = "hat"
tapo_entities = ["switch.a"]
freebox_host = "mafreebox.freebox.fr"
freebox_app_id = "id"
freebox_app_token = "ft"
ntfy_topic = "topic"
"""


def write(tmp_path, text):
    p = tmp_path / "config.toml"
    p.write_text(text, encoding="utf-8")
    return p


def test_defaults_and_db_path_relative_to_config(tmp_path):
    cfg = load_config(write(tmp_path, BASE))
    assert cfg.ntfy_server == "https://ntfy.sh"
    assert cfg.alert_after_minutes == 60 and cfg.keep_days == 60
    assert cfg.db_path == str(tmp_path / "reseau.db")


def test_absolute_db_path_kept(tmp_path):
    db = str(tmp_path / "x" / "a.db")
    cfg = load_config(write(tmp_path, BASE + f'db_path = {db!r}\n'))
    assert cfg.db_path == db


@pytest.mark.parametrize("field", ["api_token", "ntfy_topic"])
def test_rejects_empty_secret(tmp_path, field):
    text = BASE.replace(f'{field} = ', f'{field} = "" #')
    with pytest.raises(ValueError, match=field):
        load_config(write(tmp_path, text))
