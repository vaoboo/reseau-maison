"""Contrôle du sous-agent de revue UI/UX (.claude/agents/revue-ui.md)."""

from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
AGENT = ROOT / ".claude" / "agents" / "revue-ui.md"


def _split() -> tuple[dict[str, str], str]:
    text = AGENT.read_text(encoding="utf-8")
    _, head, body = text.split("---", 2)
    fields = {}
    for line in head.strip().splitlines():
        key, _, value = line.partition(":")
        fields[key.strip()] = value.strip()
    return fields, body


def test_frontmatter():
    fields, _ = _split()
    assert fields["name"] == "revue-ui"
    assert fields["model"] == "opus"
    assert fields["description"]
    tools = {t.strip() for t in fields["tools"].split(",")}
    assert tools == {"Read", "Glob", "Grep", "WebSearch", "WebFetch", "Write"}


def test_mandatory_rules():
    _, body = _split()
    for needle in ("doc/revues/", "config.toml", "hors périmètre", "m3.material.io",
                   "nngroup.com", "WCAG", "doc/captures/", "doc/superpowers/maquettes/",
                   "/stats", "-2.md", "limite ta lecture"):
        assert needle in body, needle


def test_folders_documented():
    assert (ROOT / "doc" / "captures" / "README.md").is_file()
    assert (ROOT / "doc" / "revues" / "README.md").is_file()
