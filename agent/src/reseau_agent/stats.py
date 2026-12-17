"""Availability statistics computed from observation periods, outages and speed samples (semantics: ruling S13).

All intervals are half-open-agnostic (start, end) pairs of aware UTC datetimes.
"""
from collections import defaultdict
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone
from typing import Callable
from zoneinfo import ZoneInfo

from reseau_agent.store import RESTART_GAP, Store
from reseau_agent.timeutil import from_iso, to_iso

Interval = tuple[datetime, datetime]
# VAO-56 (V3.7): "agent" joins the infrastructure rows of /stats/components, so the app can
# show the PC agent's own availability strip like the other components.
STATS_COMPONENTS = ("freebox", "home_assistant", "tapo", "agent")


def _normalize(a: list[Interval]) -> list[Interval]:
    """Sorted, merged, without empty intervals."""
    out: list[Interval] = []
    for s, e in sorted(a):
        if e <= s:
            continue
        if out and s <= out[-1][1]:
            if e > out[-1][1]:
                out[-1] = (out[-1][0], e)
        else:
            out.append((s, e))
    return out


def intersect(a: list[Interval], b: list[Interval]) -> list[Interval]:
    a, b = _normalize(a), _normalize(b)
    out: list[Interval] = []
    i = j = 0
    while i < len(a) and j < len(b):
        s, e = max(a[i][0], b[j][0]), min(a[i][1], b[j][1])
        if s < e:
            out.append((s, e))
        if a[i][1] < b[j][1]:
            i += 1
        else:
            j += 1
    return out


def subtract(a: list[Interval], b: list[Interval]) -> list[Interval]:
    b = _normalize(b)
    out: list[Interval] = []
    for s, e in _normalize(a):
        cur = s
        for bs, be in b:
            if be <= cur:
                continue
            if bs >= e:
                break
            if bs > cur:
                out.append((cur, bs))
            cur = max(cur, be)
        if cur < e:
            out.append((cur, e))
    return out


def _length(a: list[Interval]) -> float:
    return sum((e - s).total_seconds() for s, e in a)


@dataclass(frozen=True)
class Window:
    start: datetime
    end: datetime


@dataclass(frozen=True)
class DayStat:
    date: str  # YYYY-MM-DD, Paris time
    availability_pct: float | None


@dataclass(frozen=True)
class OutageStats:
    availability_pct: float | None  # None when nothing was observed
    observed_pct: float  # share of the window during which the agent ran
    outage_count: int
    total_downtime_s: int
    longest_outage_s: int
    daily: list[DayStat]


def _pct(x: float) -> float:
    return round(x, 3)


def _load_observed(store: Store, now: datetime) -> list[Interval]:
    """Observation periods; the latest one extends to `now` when the agent was seen within RESTART_GAP."""
    rows = store.conn.execute("SELECT started_at, last_seen_at FROM observation_periods ORDER BY id").fetchall()
    periods = [(from_iso(r[0]), from_iso(r[1])) for r in rows]
    if periods and timedelta(0) <= now - periods[-1][1] <= RESTART_GAP:
        periods[-1] = (periods[-1][0], now)
    return periods


def _outage_interval(started: str, ended: str | None, now: datetime) -> Interval:
    return from_iso(started), (from_iso(ended) if ended else now)


def _load_component_outages(store: Store, component: str, now: datetime) -> list[tuple[Interval, bool]]:
    rows = store.conn.execute(
        "SELECT started_at, ended_at FROM component_outages WHERE component = ? ORDER BY started_at, id",
        (component,)).fetchall()
    return [(_outage_interval(r[0], r[1], now), r[1] is None) for r in rows]


def _overlapping(outages: list[tuple[Interval, bool]], window: Window) -> list[tuple[Interval, bool]]:
    """Outages with start < window.end and effective end > window.start (zero-length closed ones excluded)."""
    return [(iv, op) for iv, op in outages
            if iv[0] < window.end and iv[1] > window.start and (iv[1] > iv[0] or op)]


def _availability(observed: list[Interval], outages: list[Interval]) -> float | None:
    total = _length(observed)
    if total <= 0:
        return None
    down = _length(intersect(outages, observed))
    return _pct(100.0 * (1 - down / total))


def _paris_days(window: Window, tz: str) -> list[tuple[str, Interval]]:
    zone = ZoneInfo(tz)

    def midnight(d: date) -> datetime:
        return datetime(d.year, d.month, d.day, tzinfo=zone).astimezone(timezone.utc)

    d = window.start.astimezone(zone).date()
    days = []
    while midnight(d) < window.end:
        days.append((d.isoformat(), (midnight(d), midnight(d + timedelta(days=1)))))
        d += timedelta(days=1)
    return days


def _compute(observed: list[Interval], outages: list[tuple[Interval, bool]], window: Window, tz: str,
             with_daily: bool = True) -> OutageStats:
    w = [(window.start, window.end)]
    obs = intersect(observed, w)
    relevant = _overlapping(outages, window)
    clipped = [intersect([iv], obs) for iv, _ in relevant]
    down_ivs = [iv for c in clipped for iv in c]
    wlen = (window.end - window.start).total_seconds()
    daily = []
    if with_daily:
        for label, day in _paris_days(window, tz):
            day_obs = intersect(obs, [day])
            daily.append(DayStat(label, _availability(day_obs, down_ivs)))
    return OutageStats(
        availability_pct=_availability(obs, down_ivs),
        observed_pct=_pct(100.0 * _length(obs) / wlen) if wlen > 0 else 0.0,
        outage_count=len(relevant),
        total_downtime_s=int(_length(intersect(down_ivs, obs))),
        # V3.2-21 (G10): the length of the outage as listed in the Detail (start to end, or now), clipped to the
        # window only; the availability and total_downtime_s keep to the observed time.
        longest_outage_s=int(max((_length(intersect([iv], w)) for iv, _ in relevant), default=0)),
        daily=daily,
    )


def component_stats(store: Store, component: str, window: Window, now: datetime,
                    tz: str = "Europe/Paris") -> OutageStats:
    return _compute(_load_observed(store, now), _load_component_outages(store, component, now), window, tz)


def _outage_rows(store: Store, component: str, window: Window, now: datetime) -> list[dict]:
    """VAO-90 : coupures chevauchant la fenêtre, triées par date de début, horodatages normalisés."""
    rows = store.conn.execute(
        "SELECT started_at, ended_at, end_reason FROM component_outages WHERE component = ? "
        "ORDER BY started_at, id", (component,)).fetchall()
    shown = []
    for started, ended, reason in rows:
        if _overlapping([(_outage_interval(started, ended, now), ended is None)], window):
            shown.append({
                "started_at": from_iso(started).isoformat(),
                "ended_at": from_iso(ended).isoformat() if ended else None,
                "end_reason": reason,
            })
    return shown


def _entity_observed(observed: list[Interval], first: str, last: str, ha_down: list[Interval],
                     now: datetime) -> list[Interval]:
    last_dt = from_iso(last)
    if timedelta(0) <= now - last_dt <= RESTART_GAP:
        last_dt = now
    return subtract(intersect(observed, [(from_iso(first), last_dt)]), ha_down)


def _entity_context(store: Store, now: datetime) -> tuple[list[Interval], list[Interval]]:
    observed = _load_observed(store, now)
    ha_down = [iv for iv, _ in _load_component_outages(store, "home_assistant", now)]
    return observed, ha_down


def entity_stats(store: Store, entity_id: str, window: Window, now: datetime,
                 tz: str = "Europe/Paris") -> OutageStats:
    row = store.conn.execute(
        "SELECT first_seen_at, last_seen_at FROM entities WHERE entity_id = ?", (entity_id,)).fetchone()
    observed, ha_down = _entity_context(store, now)
    obs = _entity_observed(observed, row[0], row[1], ha_down, now) if row else []
    rows = store.conn.execute(
        "SELECT started_at, ended_at FROM entity_outages WHERE entity_id = ? ORDER BY started_at, id",
        (entity_id,)).fetchall()
    outages = [(_outage_interval(r[0], r[1], now), r[1] is None) for r in rows]
    return _compute(obs, outages, window, tz)


def _component_dict(code: str, label: str, s: OutageStats) -> dict:
    return {
        "id": code, "label": label, "availability_pct": s.availability_pct,
        "outage_count": s.outage_count, "total_downtime_s": s.total_downtime_s,
        "longest_outage_s": s.longest_outage_s,
        "daily": [{"date": d.date, "availability_pct": d.availability_pct} for d in s.daily],
    }


def _agg(values: list[float | None]) -> dict:
    vals = [v for v in values if v is not None]
    if not vals:
        return {"avg": None, "min": None, "max": None}
    return {"avg": round(sum(vals) / len(vals), 2), "min": round(min(vals), 2), "max": round(max(vals), 2)}


_SPEED_FIELDS = ("rate_down_mbps", "rate_up_mbps", "line_down_mbps", "line_up_mbps")


def _max_at(rows: list) -> str | None:
    """Sampled_at of the downstream peak (the first sample on a tie), None without measure (VAO-23)."""
    peak = None
    for r in rows:  # ordered by sampled_at
        if r[1] is not None and (peak is None or r[1] > peak[1]):
            peak = r
    return peak[0] if peak is not None else None


class StatsService:
    """Builds the JSON dictionaries served by the /stats routes."""

    def __init__(self, store: Store, tz: str, keep_days: int, now: Callable[[], datetime]) -> None:
        self._store = store
        self._tz = tz
        self._keep_days = keep_days
        self._now = now

    def _window(self, days: int) -> tuple[int, datetime, Window]:
        days = max(1, min(days, self._keep_days))
        now = self._now()
        return days, now, Window(now - timedelta(days=days), now)

    def _labels(self) -> dict[str, str]:
        return {r[0]: r[1] for r in self._store.conn.execute("SELECT code, label FROM components")}

    def _observed_pct(self, window: Window, now: datetime) -> float:
        wlen = (window.end - window.start).total_seconds()
        obs = intersect(_load_observed(self._store, now), [(window.start, window.end)])
        return _pct(100.0 * _length(obs) / wlen)

    def component_availability(self, component: str, days: int = 60) -> float | None:
        """VAO-51: availability for one component (used by /network), same logic as stats."""
        days, now, window = self._window(days)
        return component_stats(self._store, component, window, now, self._tz).availability_pct

    def component(self, component: str, days: int) -> dict | None:
        """VAO-90 : détail d'un composant (net:<mac>), None quand il n'existe pas."""
        label = self._labels().get(component)
        if label is None:
            return None
        days, now, window = self._window(days)
        s = component_stats(self._store, component, window, now, self._tz)
        return {
            "id": component, "label": label,
            "availability_pct": s.availability_pct,
            "observed_pct": self._observed_pct(window, now),
            "outages": _outage_rows(self._store, component, window, now),
            "daily": [{"date": d.date, "availability_pct": d.availability_pct} for d in s.daily],
        }

    def components(self, days: int) -> dict:
        days, now, window = self._window(days)
        labels = self._labels()
        # include dynamic device/network components (v3.6) after the 3 infra components
        extra = [r[0] for r in self._store.conn.execute(
            "SELECT code FROM components WHERE code NOT IN ('freebox','home_assistant','tapo','agent') ORDER BY code")]
        codes = list(STATS_COMPONENTS) + extra
        return {
            "generated_at": to_iso(now), "days": days,
            "observed_pct": self._observed_pct(window, now),
            "components": [
                _component_dict(c, labels.get(c, c), component_stats(self._store, c, window, now, self._tz))
                for c in codes],
        }

    def box(self, days: int) -> dict:
        days, now, window = self._window(days)
        label = self._labels().get("freebox", "freebox")
        availability = _component_dict(
            "freebox", label, component_stats(self._store, "freebox", window, now, self._tz))
        rows = self._store.conn.execute(
            "SELECT sampled_at, rate_down_mbps, rate_up_mbps, line_down_mbps, line_up_mbps FROM speed_samples "
            "WHERE sampled_at >= ? AND sampled_at <= ? ORDER BY sampled_at",
            (to_iso(window.start), to_iso(window.end))).fetchall()
        zone = ZoneInfo(self._tz)
        by_day: dict[str, list] = defaultdict(list)
        for r in rows:
            by_day[from_iso(r[0]).astimezone(zone).date().isoformat()].append(r)

        def summarize(sub: list) -> dict:
            return {f: _agg([r[i + 1] for r in sub]) for i, f in enumerate(_SPEED_FIELDS)}

        summary = summarize(rows)
        summary["max_at"] = _max_at(rows)  # VAO-23: the instant peak is timestamped too

        return {
            "generated_at": to_iso(now), "days": days, "availability": availability,
            "speeds": {"summary": summary,
                       "daily": [{"date": d, **summarize(by_day[d])} for d in sorted(by_day)]},
        }

    def _entity_rows(self):
        return self._store.conn.execute(
            "SELECT entity_id, friendly_name, domain, first_seen_at, last_seen_at FROM entities").fetchall()

    def entities(self, days: int, limit: int, offset: int) -> dict:
        days, now, window = self._window(days)
        observed, ha_down = _entity_context(self._store, now)
        outages: dict[str, list[tuple[Interval, bool]]] = defaultdict(list)
        for r in self._store.conn.execute(  # one query for all entities
                "SELECT entity_id, started_at, ended_at FROM entity_outages ORDER BY started_at, id"):
            outages[r[0]].append((_outage_interval(r[1], r[2], now), r[2] is None))
        items = []
        for e in self._entity_rows():
            obs = _entity_observed(observed, e["first_seen_at"], e["last_seen_at"], ha_down, now)
            s = _compute(obs, outages[e["entity_id"]], window, self._tz, with_daily=False)
            items.append({
                "entity_id": e["entity_id"], "friendly_name": e["friendly_name"], "domain": e["domain"],
                "availability_pct": s.availability_pct, "outage_count": s.outage_count,
                "longest_outage_s": s.longest_outage_s,
                "currently_down": any(op for _, op in outages[e["entity_id"]]),
            })
        items.sort(key=lambda i: (i["availability_pct"] is None, i["availability_pct"] or 0.0, i["entity_id"]))
        return {"generated_at": to_iso(now), "days": days, "total": len(items),
                "entities": items[offset:offset + limit]}

    def entity(self, entity_id: str, days: int) -> dict | None:
        row = self._store.conn.execute(
            "SELECT friendly_name FROM entities WHERE entity_id = ?", (entity_id,)).fetchone()
        if row is None:
            return None
        days, now, window = self._window(days)
        s = entity_stats(self._store, entity_id, window, now, self._tz)
        observed, ha_down = _entity_context(self._store, now)
        e = next(r for r in self._entity_rows() if r["entity_id"] == entity_id)
        obs = intersect(_entity_observed(observed, e["first_seen_at"], e["last_seen_at"], ha_down, now),
                        [(window.start, window.end)])
        wlen = (window.end - window.start).total_seconds()
        rows = self._store.conn.execute(
            "SELECT started_at, ended_at, end_reason FROM entity_outages WHERE entity_id = ? "
            "ORDER BY started_at, id", (entity_id,)).fetchall()
        shown = [{"started_at": r[0], "ended_at": r[1], "end_reason": r[2]} for r in rows
                 if _overlapping([(_outage_interval(r[0], r[1], now), r[1] is None)], window)]
        return {"entity_id": entity_id, "friendly_name": row[0], "availability_pct": s.availability_pct,
                "observed_pct": _pct(100.0 * _length(obs) / wlen), "outages": shown,
                "daily": [{"date": d.date, "availability_pct": d.availability_pct} for d in s.daily]}
