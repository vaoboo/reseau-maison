#!/usr/bin/env python3
"""KPI Agent - Reseau Maison team metrics.

Collects ticket metrics from two sources (Linear export JSON takes
precedence for hours/estimates, git history is the fallback), tracks
token usage from explicit annotations, and adapts to the team after
3 observed sprints (see kpi_state.json).

Usage (from the repo root):
    python .claude/skills/kpi_agent.py --mode collect --sprint 1
    python .claude/skills/kpi_agent.py --ticket VAO-55 --tokens 850
    python .claude/skills/kpi_agent.py --mode collect \
        --linear-export linear-export.json
    python .claude/skills/kpi_agent.py --advance-sprint

Stdlib only: no Linear/GitHub/email API call happens here. The script
prints the Markdown comment; the session publishes it (Linear ticket,
weekly email, GitHub PR) per .claude/skills/kpi-agent.md.
"""

from __future__ import annotations

import argparse
import json
import re
import statistics
import subprocess
import sys
from collections import defaultdict
from datetime import date
from pathlib import Path

SKILLS_DIR = Path(__file__).resolve().parent
DEFAULT_STATE = SKILLS_DIR / "kpi_state.json"
ADAPTATION_SPRINTS = 3
NEW_DEV_TICKET_THRESHOLD = 30  # first 30 tickets = new developer
MENTORSHIP_FACTOR = 1.5

TICKET_RE = re.compile(r"VAO-\d+")
HOURS_RE = re.compile(r"(?:\(\#|\[)\s*(\d+(?:[.,]\d+)?)\s*h(?:\)|\])", re.I)
TOKENS_RE = re.compile(r"tok(?:ens)?\s*[:=]\s*(\d+)", re.I)


# ---------------------------------------------------------------- git data

def _run_git_log(limit: int) -> str:
    """Recent commit subjects as `author<US>date<US>subject` lines."""
    fmt = "%aN%x1f%cs%x1f%s"
    proc = subprocess.run(
        ["git", "log", f"--max-count={limit}", f"--pretty=format:{fmt}"],
        capture_output=True, text=True, check=False,
    )
    return proc.stdout


def parse_git_history(limit: int = 500) -> dict:
    """Group commits by VAO ticket: authors, dates, annotated hours/tokens."""
    tickets: dict[str, dict] = {}
    for line in _run_git_log(limit).splitlines():
        parts = line.split("\x1f")
        if len(parts) != 3:
            continue
        author, day, subject = parts
        ids = sorted({m.group(0) for m in TICKET_RE.finditer(subject)})
        if not ids:
            continue
        hours_m = HOURS_RE.search(subject)
        tokens_m = TOKENS_RE.search(subject)
        hours = float(hours_m.group(1).replace(",", ".")) if hours_m else None
        tokens = int(tokens_m.group(1)) if tokens_m else None
        for tid in ids:
            t = tickets.setdefault(tid, {
                "id": tid, "authors": set(), "first": day, "last": day,
                "hours": None, "tokens": None,
            })
            t["authors"].add(author)
            t["first"] = min(t["first"], day)
            t["last"] = max(t["last"], day)
            if hours is not None:
                t["hours"] = (t["hours"] or 0.0) + hours
            if tokens is not None:
                t["tokens"] = (t["tokens"] or 0) + tokens
    for t in tickets.values():
        t["authors"] = sorted(t["authors"])
    return tickets


# ------------------------------------------------------------ linear export

def load_linear_export(path: str) -> dict[str, dict]:
    """Optional Linear JSON export; returns {ticket_id: normalized fields}."""
    try:
        raw = json.loads(Path(path).read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        print(f"Warning: cannot read Linear export ({exc})", file=sys.stderr)
        return {}
    rows = raw if isinstance(raw, list) else raw.get("issues", raw.get("tickets", []))
    out: dict[str, dict] = {}
    for row in rows if isinstance(rows, list) else []:
        tid = (row.get("id") or row.get("identifier") or "").upper()
        if not TICKET_RE.fullmatch(tid or ""):
            continue
        out[tid] = {
            "hours": row.get("time_spent_hours", row.get("hours")),
            "estimate": row.get("estimate_hours", row.get("estimate")),
            "tokens": row.get("tokens"),
            "started": row.get("started_at"),
            "completed": row.get("completed_at") or row.get("closed_at"),
            "status": row.get("status"),
            "assignee": row.get("assignee"),
        }
    return out


# ------------------------------------------------------------------- state

def default_state() -> dict:
    return {
        "current_sprint": 1,
        "sprints_observed": [],
        "adaptation_threshold_sprints": ADAPTATION_SPRINTS,
        "baseline": None,
    }


def load_state(path: Path) -> dict:
    if path.exists():
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
            return {**default_state(), **data}
        except (OSError, json.JSONDecodeError):
            return default_state()
    return default_state()


def save_state(path: Path, state: dict) -> None:
    path.write_text(json.dumps(state, indent=2, ensure_ascii=False) + "\n",
                    encoding="utf-8")


def is_adapted(state: dict) -> bool:
    """Comparisons only after ADAPTATION_SPRINTS full sprints observed."""
    return len(state.get("sprints_observed", [])) >= ADAPTATION_SPRINTS


# ----------------------------------------------------------------- metrics

def _days(start: str | None, end: str | None) -> int | None:
    if not start or not end:
        return None
    try:
        return (date.fromisoformat(end[:10]) - date.fromisoformat(start[:10])).days
    except ValueError:
        return None


def _mean(values: list[float]) -> float | None:
    return round(statistics.mean(values), 2) if values else None


def _median(values: list[float]) -> float | None:
    return round(statistics.median(values), 2) if values else None


def is_new_dev(ticket_count: int) -> bool:
    return ticket_count <= NEW_DEV_TICKET_THRESHOLD


def build_metrics(git_tickets: dict, linear: dict, tokens_override: int | None,
                    focus_ticket: str | None = None) -> dict:
    """Merge sources. Linear wins for hours/estimates; git is the fallback."""
    # Full-team metrics are always computed; focus_ticket only scopes the
    # displayed token line in format_linear_comment.
    ids = sorted(set(git_tickets) | set(linear))

    per_ticket: dict[str, dict] = {}
    author_tickets: dict[str, set[str]] = defaultdict(set)
    for tid in ids:
        g, lin = git_tickets.get(tid, {}), linear.get(tid, {})
        hours = lin.get("hours") or g.get("hours")
        tokens = lin.get("tokens") or g.get("tokens") or tokens_override
        cycle = _days(lin.get("started"), lin.get("completed"))
        if cycle is None:
            cycle = _days(g.get("first"), g.get("last"))
        authors = list(g.get("authors", []))
        if lin.get("assignee"):
            authors.append(lin["assignee"])
        rows = {
            "id": tid, "authors": sorted(set(authors)), "hours": hours,
            "estimate": lin.get("estimate"), "tokens": tokens,
            "cycle_days": cycle, "status": lin.get("status"),
        }
        per_ticket[tid] = rows
        for a in rows["authors"]:
            author_tickets[a].add(tid)

    hours_vals = [t["hours"] for t in per_ticket.values() if t["hours"] is not None]
    cycles = [t["cycle_days"] for t in per_ticket.values() if t["cycle_days"] is not None]
    tokens_vals = [t["tokens"] for t in per_ticket.values() if t["tokens"] is not None]
    variances = [round(t["hours"] - t["estimate"], 2)
                 for t in per_ticket.values()
                 if t["hours"] is not None and t["estimate"] is not None]

    all_dates = [d for t in git_tickets.values() for d in (t["first"], t["last"])]
    span_days = _days(min(all_dates), max(all_dates)) if all_dates else None
    weeks = (span_days / 7) if span_days else None

    return {
        "ticket_count": len(per_ticket),
        "per_ticket": per_ticket,
        "hours": {
            "filled": len(hours_vals), "total": len(ids),
            "avg": _mean(hours_vals),
            "source": "Linear prioritaire, git en secours" if linear
                      else "annotations git uniquement (couverture partielle)",
        },
        "cycle": {"avg": _mean(cycles), "median": _median(cycles),
                  "samples": len(cycles)},
        "velocity": {
            "tickets": len(ids),
            "per_week_approx": round(len(ids) / weeks, 2) if weeks else None,
            "note": "git: tickets distincts / semaines couvertes (approx.)",
        },
        "estimation": {"mean_variance": _mean(variances), "samples": len(variances)},
        "tokens": {"avg": _mean(tokens_vals), "samples": len(tokens_vals),
                   "total": sum(tokens_vals) if tokens_vals else None},
        "authors": {
            a: {"tickets": len(ts), "new_dev": is_new_dev(len(ts))}
            for a, ts in sorted(author_tickets.items())
        },
    }


def dev_comparison(metrics: dict) -> dict:
    """New-vs-veteran cycle medians; only meaningful once adapted."""
    groups: dict[bool, list[float]] = {True: [], False: []}
    for t in metrics["per_ticket"].values():
        for a in t["authors"]:
            info = metrics["authors"].get(a, {})
            if t["cycle_days"] is not None and info:
                groups[bool(info["new_dev"])].append(t["cycle_days"])
    new_m, vet_m = _median(groups[True]), _median(groups[False])
    flag = bool(new_m and vet_m and new_m > MENTORSHIP_FACTOR * vet_m)
    return {"new_median": new_m, "veteran_median": vet_m,
            "samples_new": len(groups[True]), "samples_veteran": len(groups[False]),
            "mentorship_recommended": flag}


def freeze_baseline(metrics: dict) -> dict:
    return {
        "cycle_median_days": metrics["cycle"]["median"],
        "hours_per_ticket_avg": metrics["hours"]["avg"],
        "tokens_per_ticket_avg": metrics["tokens"]["avg"],
        "tickets_observed": metrics["ticket_count"],
    }


# -------------------------------------------------------------- formatting

def _fmt(value, suffix: str = "") -> str:
    return "non renseigné" if value is None else f"{value}{suffix}"


def format_linear_comment(metrics: dict, state: dict, sprint: int,
                          focus_ticket: str | None = None) -> str:
    """Step 4 format: comment appended AFTER Pierre's review on Linear."""
    adapted = is_adapted(state)
    title = (f"## [Claire] Métriques — {focus_ticket}" if focus_ticket
             else f"## [Claire] Sprint {sprint} — métriques d'équipe")
    h, c, v = metrics["hours"], metrics["cycle"], metrics["velocity"]
    e, tok = metrics["estimation"], metrics["tokens"]
    lines = [
        title, "",
        "### ✅ Terminé / couverture des données",
        f"- Tickets mesurés : {metrics['ticket_count']}",
        f"- Temps passé renseigné : {h['filled']}/{h['total']} "
        f"(moyenne {_fmt(h['avg'], ' h')}/ticket — source : {h['source']})",
        "",
        "### ⏱️ Temps de cycle",
        f"- Médiane : {_fmt(c['median'], ' jours')} · moyenne : "
        f"{_fmt(c['avg'], ' jours')} ({c['samples']} échantillons)",
        "- Note : sans dates Linear, cycle git = premier→dernier commit (plancher)",
        "",
        "### 🚀 Vélocité",
        f"- Tickets distincts : {v['tickets']}",
        f"- Rythme approx. : {_fmt(v['per_week_approx'], ' tickets/sem.')}"
        f" ({v['note']})",
        "",
        "### 📐 Précision d'estimation",
    ]
    if e["samples"]:
        lines.append(f"- Écart moyen réel−estimé : {_fmt(e['mean_variance'], ' h')}"
                     f" ({e['samples']} tickets avec estimation Linear)")
    else:
        lines.append("- Non mesurable : aucune estimation Linear fournie "
                     "(export `--linear-export` requis)")
    lines += ["", "### 🪪 Nouveaux développeurs (≤ 30 tickets)"]
    authors = metrics["authors"]
    new_devs = [a for a, i in authors.items() if i["new_dev"]]
    if not adapted:
        lines.append(f"- Phase d'adaptation ({len(state['sprints_observed'])}/"
                     f"{ADAPTATION_SPRINTS} sprints observés) : collecte seule, "
                     "pas de comparaison nouveau/vétéran")
    elif authors:
        comp = dev_comparison(metrics)
        lines.append(f"- Auteurs détectés nouveaux : "
                     f"{', '.join(new_devs) if new_devs else 'aucun'}")
        lines.append(f"- Cycle médian nouveaux : {_fmt(comp['new_median'], ' j')}"
                     f" · vétérans : {_fmt(comp['veteran_median'], ' j')}")
        if comp["mentorship_recommended"]:
            lines.append(f"- ⚠️ Mentorat recommandé (nouveaux > "
                         f"{MENTORSHIP_FACTOR}× la baseline vétérans)")
    else:
        lines.append("- Aucun auteur détecté dans les commits analysés")
    focus = metrics["per_ticket"].get(focus_ticket or "", {})
    lines += [
        "",
        "### 🔢 Tokens",
        f"- Ce ticket : {_fmt(focus.get('tokens'))}" if focus_ticket
        else f"- Moyenne mesurée : {_fmt(tok['avg'])} tokens/ticket "
             f"({tok['samples']} échantillons, total {_fmt(tok['total'])})",
        "- Source : `--tokens`, annotation `tok:N`, ou export Linear "
        "(pas de capture automatique prétendue)",
        "",
        "---",
        "*Généré par Claire, l'agent KPI (kpi_agent.py) — commentaire ajouté après "
        "celui de Pierre, ne modifie ni statut ni merge.*",
    ]
    return "\n".join(lines)


# --------------------------------------------------------------------- cli

def main(argv: list[str] | None = None) -> int:
    """Collect metrics, optionally advance the sprint, print the comment."""
    try:  # Windows consoles default to cp1252; the report is UTF-8 Markdown.
        sys.stdout.reconfigure(encoding="utf-8")
    except (AttributeError, ValueError):
        pass
    parser = argparse.ArgumentParser(description="KPI Agent — Réseau Maison")
    parser.add_argument("--mode", choices=["collect", "ticket"],
                        default="collect",
                        help="collect = sprint report; ticket = focus --ticket")
    parser.add_argument("--ticket", help="Focus ticket, e.g. VAO-55")
    parser.add_argument("--sprint", type=int, help="Sprint number to display")
    parser.add_argument("--tokens", type=int, help="Tokens for --ticket")
    parser.add_argument("--linear-export", help="Path to a Linear JSON export")
    parser.add_argument("--state", default=str(DEFAULT_STATE))
    parser.add_argument("--init-state", action="store_true",
                        help="Create the state file with defaults if missing")
    parser.add_argument("--advance-sprint", action="store_true",
                        help="Close current sprint; freeze baseline at 3")
    parser.add_argument("--limit", type=int, default=500,
                        help="Commits parsed from git history")
    parser.add_argument("--format", choices=["markdown", "json"],
                        default="markdown")
    parser.add_argument("--output", help="Also write the comment to this file")
    args = parser.parse_args(argv)

    state_path = Path(args.state)
    state = load_state(state_path)
    if args.init_state and not state_path.exists():
        save_state(state_path, state)

    focus = args.ticket.upper() if args.ticket else None
    git_tickets = parse_git_history(args.limit)
    linear = load_linear_export(args.linear_export) if args.linear_export else {}
    metrics = build_metrics(git_tickets, linear, args.tokens, focus)

    if args.advance_sprint:
        current = int(state.get("current_sprint", 1))
        observed = state.setdefault("sprints_observed", [])
        if current not in observed:
            observed.append(current)
        state["current_sprint"] = current + 1
        if is_adapted(state) and state.get("baseline") is None:
            state["baseline"] = freeze_baseline(metrics)
        save_state(state_path, state)
        print(f"[KPI] Sprint {current} closed. "
              f"Adapted: {is_adapted(state)}", file=sys.stderr)

    sprint = args.sprint or int(state.get("current_sprint", 1))
    if args.format == "json":
        payload = json.dumps({"state": state, "metrics": metrics},
                             indent=2, ensure_ascii=False, default=str)
        print(payload)
        comment = payload
    else:
        comment = format_linear_comment(metrics, state, sprint, focus)
        print(comment)
    if args.output:
        Path(args.output).write_text(comment + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
