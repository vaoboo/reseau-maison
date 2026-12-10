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
    assert cfg.alert_after_minutes == 60 and cfg.keep_days == 65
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


@pytest.mark.parametrize("old,new", [
    ('tapo_entities = ["switch.a"]', "tapo_entities = []"),
    ('tapo_entities = ["switch.a"]', 'tapo_entities = "switch.a"'),
    ('tapo_entities = ["switch.a"]', "tapo_entities = [1]"),
    ("port = 8765", 'port = "8765"'),
    ('ha_url = "http://ha:8123"', "ha_url = 3"),
    ('api_token = "tok"', "api_token = 12"),
])
def test_rejects_wrong_types(tmp_path, old, new):
    with pytest.raises(ValueError):
        load_config(write(tmp_path, BASE.replace(old, new)))


@pytest.mark.parametrize("extra", [
    "alert_after_minutes = 0", "alert_after_minutes = -5", 'keep_days = "60"', "keep_days = 0",
    "keep_days = true",
])
def test_rejects_bad_numbers(tmp_path, extra):
    with pytest.raises(ValueError):
        load_config(write(tmp_path, BASE + extra + "\n"))


def test_warns_on_wildcard_bind_host(tmp_path, caplog):
    import logging
    caplog.set_level(logging.WARNING)
    load_config(write(tmp_path, BASE))  # BASE uses 0.0.0.0
    assert "bind_host" in caplog.text
    caplog.clear()
    load_config(write(tmp_path, BASE.replace("0.0.0.0", "192.168.1.10")))
    assert "bind_host" not in caplog.text
