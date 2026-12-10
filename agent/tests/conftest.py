from datetime import datetime

from reseau_agent.models import CheckResult


def check(component: str, at: datetime, ok: bool = True, metrics: dict | None = None) -> CheckResult:
    return CheckResult(component=component, ok=ok, detail=None, metrics=metrics or {}, checked_at=at)


def seeded_store(tmp_path, observed, outages=(), speeds=(), entities=(), entity_outages=(), now=None):
    """Store in tmp_path filled by direct SQL (ISO 'Z' strings), returns (store, now).

    observed: one (start, last_seen) pair or a list of pairs (observation periods).
    outages: (component, started_at, ended_at | None); ended ones are 'recovered'.
    speeds: (sampled_at, down, up, line_down, line_up).
    entities: (entity_id, friendly_name, first_seen_at, last_seen_at); entity_outages: (entity_id, start, end | None).
    now defaults to the end of the last observation period (nothing is extended).
    """
    from reseau_agent.store import Store
    from reseau_agent.timeutil import from_iso

    store = Store(str(tmp_path / "stats.db"))
    periods = [observed] if isinstance(observed[0], str) else list(observed)
    with store.conn:
        store.conn.executemany("INSERT INTO observation_periods (started_at, last_seen_at) VALUES (?, ?)", periods)
        store.conn.executemany(
            "INSERT INTO component_outages (component, started_at, ended_at, end_reason) VALUES (?,?,?,?)",
            [(c, s, e, "recovered" if e else None) for c, s, e in outages])
        store.conn.executemany("INSERT INTO speed_samples VALUES (?,?,?,?,?)", list(speeds))
        store.conn.executemany(
            "INSERT INTO entities (entity_id, friendly_name, domain, first_seen_at, last_seen_at) "
            "VALUES (?,?,?,?,?)", [(i, n, i.split(".")[0], f, l) for i, n, f, l in entities])
        store.conn.executemany(
            "INSERT INTO entity_outages (entity_id, started_at, ended_at, end_reason) VALUES (?,?,?,?)",
            [(i, s, e, "recovered" if e else None) for i, s, e in entity_outages])
    return store, now or from_iso(periods[-1][1])
