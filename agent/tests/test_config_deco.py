import pytest
from reseau_agent.config import load_config

BASE = """
bind_host = "127.0.0.1"
port = 8765
api_token = "tok"
ha_url = "http://ha:8123"
ha_token = "hat"
tapo_entities = ["switch.a"]
freebox_host = "box"
freebox_app_id = "id"
freebox_app_token = "ft"
ntfy_topic = "topic"
"""


def write(tmp_path, text):
    p = tmp_path / "config.toml"
    p.write_text(text, encoding="utf-8")
    return p


def test_deco_is_disabled_by_default(tmp_path):
    cfg = load_config(write(tmp_path, BASE))
    assert (cfg.deco_host, cfg.deco_password) == ("", "")


def test_deco_source_is_read_when_both_values_are_set(tmp_path):
    cfg = load_config(write(tmp_path, BASE + 'deco_host = "http://deco"\ndeco_password = "pw"\n'))
    assert (cfg.deco_host, cfg.deco_password) == ("http://deco", "pw")


@pytest.mark.parametrize("extra", ['deco_host = "http://deco"\n', 'deco_password = "pw"\n'])
def test_deco_refuses_half_a_configuration(tmp_path, extra):
    with pytest.raises(ValueError, match="deco"):
        load_config(write(tmp_path, BASE + extra))


def test_deco_rejects_wrong_types(tmp_path):
    with pytest.raises(ValueError):
        load_config(write(tmp_path, BASE + 'deco_host = 3\ndeco_password = "pw"\n'))
