# AGENTS.md — Réseau Maison

> Compact instructions for future OpenCode sessions. Every line answers: "Would an agent likely miss this without help?" If not, it's left out.

- **Équipe** : Hugo (leader, signature `[Leader]` inchangée), Benoua (BA), Dave (dev), Ariane (UX design, alias ARC_UI), Léa (revue captures), Théo (tests), Sam (support PC), Pierre (tech lead/revue/merge), Claire (KPI). Signatures Linear des nouveaux rôles : `[Théo]`, `[Léa]`, `[Sam]`, `[Claire]`, `[Pierre]`.

## 🌿 Branch & PR Conventions

- **Branch per task**: `feat/v3.x-xxx-ticket-name` (ex: `feat/v3.6-reseau-appareils`)
- **One task = one commit**: Each commit prefixes with ticket ID (ex: `VAO-54/VAO-55 : release 3.6.3`)
- **Pull request**: Push to `feat/v3.6-reseau-appareils`, then create PR via GitHub
- **Merge**: Requires explicit user consent (`CLAUDE.md` § "Plus de merge, push sans me demander"). Pierre can auto-merge when `PIERRE_AUTONOMOUS_MERGE=true` and all quality criteria pass.
- **Linear tickets**: Every task has a Linear ticket. Commits and PRs reference the ticket ID. Tickets are updated with signed comments after each action.
- **Commit token annotation (mandatory, all devs)**: every development commit message includes the real tokens consumed for the task as `tok:N` (e.g. `VAO-12 : … tok:850`) so Claire (KPI agent) can measure tokens/ticket and velocity. Never invent a number unrelated to the actual session.

## 🛠️ Build & Test Commands (Windows / PowerShell)

| Action | Command (from repo root) |
|--------|-------------------------|
| Assemble debug APK | `.\\gradlew.bat assembleDebug` |
| Install debug APK on device | `.\\gradlew.bat installDebug` |
| Run unit tests | `.\\gradlew.bat testDebugUnitTest` |
| **Verify all tests pass** | `testDebugUnitTest` **must be 25/25 green** |
| Kotlin compilation only | `.\\gradlew.bat compileDebugKotlin` |
| Android lint / detekt | Check project config (no specific gradle task defined — rely on `testDebugUnitTest` green) |

> ⚠️ **Never run `adb shell pm clear fr.maison.reseau`** — it erases the agent address and token you entered. Ask before clearing.

## 📐 TDD Strict Protocol (Hooks-Guaranteed)

These rules are enforced by `.claude/hooks/tdd_guard.py`. Bypassing is blocked automatically.

| Rule | What to Do |
|------|------------|
| **Test first** | For any new feature/bug: create `*Test.kt` or `*_test.py` **before** modifying applicative code. |
| **RED phase** | After writing the test, run it immediately. It **must fail at least once** (assertion failure or missing class/function) to unlock code access. If it passes the first time, rework your assertions — an invalid test that cannot fail blocks implementation. |
| **Test immutability** | Never modify a test file already tracked by Git. Once the initial failure is confirmed, only applicative code may be adjusted to make it pass. |
| **Block on failure** | If a test edit is blocked, stop and explain the situation — wait for explicit validation before proceeding. |

## 📁 Key Directory Ownership

| Directory | Owner / Purpose |
|-----------|-----------------|
| `android/app/` | Android UI (Compose Kotlin). **Critical**: `HomeScreen.kt`, `Components.kt`, `strings.xml`. |
| `agent/src/reseau_agent/` | Python FastAPI agent. **Critical**: `main.py`, `schema.py`, `store.py`, `models.py`. |
| `android/app/build.gradle.kts` | Version (`versionCode=11`, `versionName="3.6.3"`), dependencies, namespace. |
| `.claude/skills/` | Pierre (technical lead agent), KPI agent (`kpi_agent.py`, KPIs temps/tokens/vélocité, adaptation 3 sprints), review scripts, automation. |
| `.claude/hooks/` | `tdd_guard.py` (TDD strict), `tdd_tracker.py`. |
| `doc/superpowers/` | Maquettes, specs, plans — **update in sync with every app evolution**. |

## 🔧 Project-Specific Quirks & Gotchas

| Issue | Guidance |
|-------|----------|
| **No new dependencies** | Verified in every PR diff. `CLAUDE.md` prohibits adding libraries (no navigation, no graphs, no `material-icons-extended`). |
| **No IP/tokens/real device names** | Never commit `config.toml`, private agent address, Freebox token, or real NTFY topic in code/commits/tickets. Ask to configure on phone via Settings screen. |
| **Read-only application** | No command is sent to the agent, except the follow selection (VAO-76): `PUT /followed` writes this device's followed entities. Verify no `pm clear`, no other state-modifying API calls. |
| **String `home_network` dual usage** | Single string `home_network` used twice: cell title + section label above the card (L90 in `strings.xml`). Changing it affects both places. |
| **SQLite migration v4→v5** | `ensure_schema()` in `schema.py` runs `migrate_v4_to_v5()` automatically. New `agent_status` table: `id, last_success, status, last_seen_at, error_count, updated_at`. Migration is idempotent. |
| **Pierre the agent** | Technical lead agent (`/pierre-review <ticket-id>` or `/pierre`). Can auto-merge PRs when `PIERRE_AUTONOMOUS_MERGE=true` and all criteria pass (25/25 tests green, no new deps, no IP/tokens, TDD respected). User retains final approval per `CLAUDE.md`. |
| **Device testing: tablet only** | Build/UI test runs happen **only on the Galaxy Tab A9 (SM-X110)** tablet, never on the Galaxy S25 (user rule, 2026-12-16). `adb devices` must show it as `device`; run it in landscape (force `wm user-rotation lock 1`, restore afterwards). Before the first test, run `adb -s $S shell wm size` and `adb -s $S shell wm density`: landscape width must be ≥840 dp (One UI zoom). |
| **`pm clear` prohibition** | Never clear the app data without explicit user consent — wipes agent address/token. |
| **Git worktrees** | Each task = one commit. Use worktrees for isolation if needed (`using-git-worktrees` skill). |
| **`ui-captures/` and `ui_preview.png`** | Never commit. `.gitignore` must contain these. They may show home addresses or data. |

## 🧪 Testing Quirks

| Quirk | Detail |
|-------|--------|
| `testDebugUnitTest` | 25/25 tests must be green. This is the primary verification gate. |
| **Never modify existing tests** | Test files are immutable once created (TDD strict). Only applicative code may change to make them pass. |
| **New tests must fail first** | RED phase proof required before code implementation. |
| **Python tests** | `pytest` in `agent/tests/`. Run via gradle or directly: `python -m pytest agent/tests/ -v`. |
| **UI captures** | Screenshots in `ui-captures/` — never commit. `.gitignore` must include `ui-captures/` and `ui_preview.png`. |

## 📦 Environment & Setup

| Requirement | Detail |
|------------|--------|
| **Platform** | Windows, PowerShell, from repo root. |
| **Android target** | Galaxy Tab A9 (SM-X110), landscape only, ≥840 dp width. The Galaxy S25 is no longer used for build/UI test runs (user rule, 2026-12-16). |
| **ADB** | Two devices connected: each `adb` command needs `-s <série>`. Read série from `adb devices`. |
| **Package** | `fr.maison.reseau`. Launch activity via `monkey`. |
| **Python env** | `agent/.venv/` is the virtual environment. `pyproject.toml` defines deps (FastAPI, uvicorn, httpx, tzdata). |
| **Config** | `agent/config.toml` — never edit IP, token, or private addresses in code/commits. Ask to configure on phone. |

## 📞 How to Get Help / Escalate

1. **Check `CLAUDE.md`** first — it contains the absolute rules (no merge without consent, no IP/tokens, TDD strict).
2. **Run Pierre** for PR review: `/pierre-review VAO-xxx` or `/pierre`. He checks TDD, style, project rules, and can auto-merge when all criteria pass.
3. **If blocked by TDD guard**: Stop and explain the situation. Create the missing test first, run it to confirm failure, then implement the code fix.
4. **If unsure about a file/path**: Read `CLAUDE.md`, then check `.git/` history, then ask (but try repo sources first — most questions are answered in the docs).

## 🔄 Reference Files (re-read on every PR)

| File | Why it matters |
|------|----------------|
| `CLAUDE.md` | Absolute rules — no merge/push without consent, no IP/tokens, TDD strict, Pierre exemption. |
| `android/app/build.gradle.kts` | Version, namespace, dependencies. |
| `strings.xml` | `home_network` dual usage + 4 agent status strings. |
| `schema.py` | `SCHEMA_VERSION`, migration `v4→v5`, `agent_status` table. |
| `store.py` | `record_agent_status()` method, schema interactions. |
| `HomeScreen.kt` | UI cell — "Scan" label, agent chip display (reverted to stable state during VAO-55 fix). |
| `Components.kt` | TopBar label (`CAIA` after rename). |
| `tdd_guard.py` | Enforces test-first, RED phase, test immutability. |
| `Linear tickets` | VAO-54 (rename to "Scan"), VAO-55 (agent state), VAO-56 (rename app to VaoHome_IA), VAO-72 (rename app to CAIA). |
