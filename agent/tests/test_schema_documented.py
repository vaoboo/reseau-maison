"""Compares the real schema with the documented data model (46 columns, 10 tables, 3 FKs).
VAO-55 (V3.7) : la table agent_status (v5) fait partie du modèle documenté."""
from reseau_agent.schema import connect, ensure_schema

# (WITHOUT ROWID makes SQLite report its primary key as NOT NULL.)
# table: [(name, type, not_null, pk)]  -- from the data dictionary of
# doc/superpowers/specs/2026-12-10-statistiques-modele-de-donnees.md
EXPECTED_COLUMNS = {
    "components": [("code", "TEXT", 0, 1), ("label", "TEXT", 1, 0)],
    "current_status": [("component", "TEXT", 0, 1), ("ok", "INTEGER", 1, 0), ("detail", "TEXT", 0, 0),
                       ("metrics_json", "TEXT", 1, 0), ("checked_at", "TEXT", 1, 0)],
    "component_outages": [("id", "INTEGER", 0, 1), ("component", "TEXT", 1, 0), ("started_at", "TEXT", 1, 0),
                          ("ended_at", "TEXT", 0, 0), ("end_reason", "TEXT", 0, 0)],
    "entities": [("entity_id", "TEXT", 0, 1), ("friendly_name", "TEXT", 0, 0), ("domain", "TEXT", 1, 0),
                 ("first_seen_at", "TEXT", 1, 0), ("last_seen_at", "TEXT", 1, 0)],
    "entity_outages": [("id", "INTEGER", 0, 1), ("entity_id", "TEXT", 1, 0), ("started_at", "TEXT", 1, 0),
                       ("ended_at", "TEXT", 0, 0), ("end_reason", "TEXT", 0, 0)],
    "observation_periods": [("id", "INTEGER", 0, 1), ("started_at", "TEXT", 1, 0),
                            ("last_seen_at", "TEXT", 1, 0)],
    "speed_samples": [("sampled_at", "TEXT", 1, 1), ("rate_down_mbps", "REAL", 1, 0),
                      ("rate_up_mbps", "REAL", 1, 0), ("line_down_mbps", "REAL", 0, 0),
                      ("line_up_mbps", "REAL", 0, 0)],
    "kv": [("key", "TEXT", 0, 1), ("value", "TEXT", 1, 0)],
    "network_devices": [
        ("mac", "TEXT", 0, 1), ("hostname", "TEXT", 0, 0), ("vendor", "TEXT", 0, 0),
        ("link", "TEXT", 1, 0), ("first_seen_at", "TEXT", 1, 0), ("last_seen_at", "TEXT", 1, 0),
        ("online", "INTEGER", 1, 0), ("ha_device_id", "TEXT", 0, 0),
    ],
    # VAO-55 (v5) : ligne unique de l'état de l'agent.
    "agent_status": [
        ("id", "INTEGER", 0, 1), ("last_success", "INTEGER", 1, 0), ("status", "TEXT", 1, 0),
        ("last_seen_at", "INTEGER", 1, 0), ("error_count", "INTEGER", 1, 0), ("updated_at", "INTEGER", 1, 0),
    ],
}

# (table, from column, referenced table, referenced column)
EXPECTED_FKS = {
    ("current_status", "component", "components", "code"),
    ("component_outages", "component", "components", "code"),
    ("entity_outages", "entity_id", "entities", "entity_id"),
}


def test_schema_matches_documented_model(tmp_path):
    conn = connect(str(tmp_path / "doc.db"))
    ensure_schema(conn)
    assert sum(len(c) for c in EXPECTED_COLUMNS.values()) == 46
    tables = {r[0] for r in conn.execute(
        "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")}
    assert tables == set(EXPECTED_COLUMNS)
    fks = set()
    for table, expected in EXPECTED_COLUMNS.items():
        actual = [(r["name"], r["type"], r["notnull"], r["pk"])
                  for r in conn.execute(f"PRAGMA table_info({table})")]
        assert actual == expected, table
        for r in conn.execute(f"PRAGMA foreign_key_list({table})"):
            fks.add((table, r["from"], r["table"], r["to"]))
            assert r["on_delete"] == "NO ACTION"
    assert fks == EXPECTED_FKS
