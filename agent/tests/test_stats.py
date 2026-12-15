from datetime import timedelta

from conftest import seeded_store
from reseau_agent.stats import StatsService, Window, component_stats, entity_stats, intersect, subtract
from reseau_agent.timeutil import from_iso as t

A, B = "2026-12-09T00:00:00Z", "2026-12-11T00:00:00Z"


def w(a=A, b=B):
    return Window(t(a), t(b))


def test_intersect_and_subtract():
    a = [(t("2026-12-09T00:00:00Z"), t("2026-12-09T10:00:00Z"))]
    b = [(t("2026-12-09T08:00:00Z"), t("2026-12-09T12:00:00Z")), (t("2026-12-09T01:00:00Z"), t("2026-12-09T02:00:00Z"))]
    assert intersect(a, b) == [(t("2026-12-09T01:00:00Z"), t("2026-12-09T02:00:00Z")),
                               (t("2026-12-09T08:00:00Z"), t("2026-12-09T10:00:00Z"))]
    assert subtract(a, b) == [(t("2026-12-09T00:00:00Z"), t("2026-12-09T01:00:00Z")),
                              (t("2026-12-09T02:00:00Z"), t("2026-12-09T08:00:00Z"))]


def test_availability_is_100_without_outage(tmp_path):
    store, now = seeded_store(tmp_path, (A, B))
    s = component_stats(store, "freebox", w(), now)
    assert (s.availability_pct, s.observed_pct, s.outage_count, s.total_downtime_s) == (100.0, 100.0, 0, 0)


def test_outage_straddling_window_start_is_truncated(tmp_path):
    store, now = seeded_store(tmp_path, ("2026-12-08T00:00:00Z", B),
                              outages=[("freebox", "2026-12-08T23:00:00Z", "2026-12-09T01:00:00Z")])
    s = component_stats(store, "freebox", w(), now)
    assert (s.outage_count, s.total_downtime_s, s.longest_outage_s) == (1, 3600, 3600)
    assert s.availability_pct == round(100 * (1 - 3600 / 172800), 3)


def test_open_outage_counts_until_now(tmp_path):
    store, now = seeded_store(tmp_path, (A, B), outages=[("freebox", "2026-12-10T22:00:00Z", None)])
    s = component_stats(store, "freebox", w(), now)
    assert (s.outage_count, s.total_downtime_s) == (1, 7200)


def test_unobserved_gap_is_neither_up_nor_down(tmp_path):
    store, now = seeded_store(tmp_path, [(A, "2026-12-09T12:00:00Z"), ("2026-12-10T12:00:00Z", B)],
                              outages=[("freebox", "2026-12-09T13:00:00Z", "2026-12-10T11:00:00Z")])
    s = component_stats(store, "freebox", w(), now)
    assert s.observed_pct == 50.0
    assert s.availability_pct == 100.0 and s.outage_count == 1 and s.total_downtime_s == 0


def test_window_without_observed_time_gives_none_not_an_error(tmp_path):
    store, now = seeded_store(tmp_path, (A, "2026-12-09T12:00:00Z"), now=t(B))
    s = component_stats(store, "freebox", w("2026-12-10T00:00:00Z", B), now)
    assert s.availability_pct is None and s.observed_pct == 0.0
    assert all(d.availability_pct is None for d in s.daily)


def test_entity_stats_remove_home_assistant_outage_from_observed_time(tmp_path):
    store, now = seeded_store(
        tmp_path, (A, B), outages=[("home_assistant", "2026-12-09T00:00:00Z", "2026-12-09T12:00:00Z")],
        entities=[("light.a", "A", A, B)], entity_outages=[("light.a", "2026-12-10T00:00:00Z", "2026-12-10T12:00:00Z")])
    s = entity_stats(store, "light.a", w(), now)
    assert s.observed_pct == 75.0           # 36 h of 48 h
    assert s.availability_pct == round(100 * (1 - 12 / 36), 3)


def test_entity_observed_time_starts_at_first_seen_and_extends_to_now(tmp_path):
    store, _ = seeded_store(tmp_path, (A, "2026-12-10T12:00:00Z"), entities=[("light.a", "A", "2026-12-10T00:00:00Z", "2026-12-10T12:00:00Z")])
    now = t("2026-12-10T12:01:00Z")  # within RESTART_GAP: latest period and entity extend to now
    s = entity_stats(store, "light.a", w(A, "2026-12-10T12:01:00Z"), now)
    assert s.observed_pct == round(100 * (12 * 3600 + 60) / (36 * 3600 + 60), 3)
    assert entity_stats(store, "light.a", w(A, "2026-12-10T12:01:00Z"), now + timedelta(minutes=10)).observed_pct < s.observed_pct


def test_daily_series_uses_paris_days(tmp_path):
    store, now = seeded_store(tmp_path, observed=(A, B),
                              outages=[("freebox", "2026-12-09T23:30:00Z", "2026-12-10T00:10:00Z")])
    day = {d.date: d.availability_pct for d in component_stats(store, "freebox", w(), now).daily}
    assert day["2026-12-09"] == 100.0      # 23:30 UTC = 00:30 le 10 à Paris
    assert day["2026-12-10"] < 100.0


def test_dst_days_have_23_and_25_hours(tmp_path):
    store, now = seeded_store(tmp_path, ("2026-03-28T00:00:00Z", "2026-10-26T00:00:00Z"), outages=[
        ("freebox", "2026-03-29T10:00:00Z", "2026-03-29T11:00:00Z"),
        ("freebox", "2026-10-25T10:00:00Z", "2026-10-25T11:00:00Z")])
    s = component_stats(store, "freebox", w("2026-03-28T00:00:00Z", "2026-10-26T00:00:00Z"), now)
    day = {d.date: d.availability_pct for d in s.daily}
    assert day["2026-03-29"] == round(100 * (1 - 1 / 23), 3)
    assert day["2026-10-25"] == round(100 * (1 - 1 / 25), 3)


def test_box_speed_daily_avg_min_max(tmp_path):
    store, now = seeded_store(tmp_path, (A, B), speeds=[
        ("2026-12-09T10:00:00Z", 100.0, 10.0, 1000.0, 500.0), ("2026-12-09T11:00:00Z", 300.0, 30.0, None, None),
        ("2026-12-10T10:00:00Z", 50.0, 5.0, None, None)])
    box = StatsService(store, "Europe/Paris", 60, lambda: now).box(2)
    assert box["availability"]["id"] == "freebox" and box["availability"]["label"] == "Freebox"
    assert box["speeds"]["summary"]["rate_down_mbps"] == {"avg": 150.0, "min": 50.0, "max": 300.0}
    assert box["speeds"]["summary"]["line_up_mbps"] == {"avg": 500.0, "min": 500.0, "max": 500.0}
    d9, d10 = box["speeds"]["daily"]
    assert d9["date"] == "2026-12-09" and d9["rate_down_mbps"] == {"avg": 200.0, "min": 100.0, "max": 300.0}
    assert d10["line_down_mbps"] == {"avg": None, "min": None, "max": None}


def test_service_components_entities_and_clamp(tmp_path):
    store, now = seeded_store(
        tmp_path, (A, B), outages=[("tapo", "2026-12-10T00:00:00Z", None)],
        entities=[("light.b", "B", A, B), ("light.a", "A", A, B), ("light.c", "C", B, B)],
        entity_outages=[("light.b", "2026-12-10T00:00:00Z", None)])
    svc = StatsService(store, "Europe/Paris", 1, lambda: now)
    comps = svc.components(30)
    # VAO-56 (V3.7): l'agent est la 4e rangée d'infrastructure.
    assert comps["days"] == 1 and [c["id"] for c in comps["components"]] == ["freebox", "home_assistant", "tapo", "agent"]
    assert comps["components"][2]["label"] == "Appareils Tapo" and comps["observed_pct"] == 100.0
    ents = svc.entities(1, 10, 0)
    assert [e["entity_id"] for e in ents["entities"]] == ["light.b", "light.a", "light.c"]  # None last
    assert ents["entities"][0]["currently_down"] and not ents["entities"][1]["currently_down"]
    one = svc.entity("light.b", 1)
    assert one["outages"] == [{"started_at": "2026-12-10T00:00:00Z", "ended_at": None, "end_reason": None}]
    assert svc.entity("light.zzz", 1) is None


def test_longest_outage_is_its_length_in_the_window_unobserved_time_included(tmp_path):
    # V3.2-21 (G10): the longest outage is the length shown by the Detail (start to end, clipped to the window
    # only), while total_downtime_s and the availability keep to the observed time.
    store, now = seeded_store(tmp_path, [(A, "2026-12-09T12:00:00Z"), ("2026-12-10T12:00:00Z", B)],
                              outages=[("freebox", "2026-12-09T11:00:00Z", "2026-12-10T13:00:00Z")])
    s = component_stats(store, "freebox", w(), now)
    assert (s.outage_count, s.total_downtime_s, s.longest_outage_s) == (1, 7200, 26 * 3600)


def test_entity_longest_outage_includes_home_assistant_downtime(tmp_path):
    store, now = seeded_store(
        tmp_path, (A, B), outages=[("home_assistant", "2026-12-10T02:00:00Z", "2026-12-10T02:38:00Z")],
        entities=[("light.a", "A", A, B)], entity_outages=[("light.a", "2026-12-10T00:00:00Z", "2026-12-10T07:44:00Z")])
    s = entity_stats(store, "light.a", w(), now)
    assert s.longest_outage_s == 7 * 3600 + 44 * 60
    assert s.total_downtime_s == 7 * 3600 + 6 * 60
    listed = StatsService(store, "Europe/Paris", 65, lambda: now).entities(2, 10, 0)["entities"][0]
    assert listed["longest_outage_s"] == 7 * 3600 + 44 * 60
