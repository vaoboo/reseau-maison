# Pierre Automation Pipeline — PR Review Setup

## Overview
Pierre is the technical lead agent for automated Pull Request review, code quality checking, TDD compliance verification, and maintenance improvement recommendations.

This document outlines the automation pipeline setup for running Pierre after every PR.

## Pipeline Architecture

### 1. Trigger Points
Pierre is invoked at these points:
- **Post-PR push**: After a developer pushes a feature branch and creates a PR
- **Scheduled runs**: Hourly scan of open PRs (via cron)
- **Manual invocation**: `/pierre-review <ticket-id>` or `/pierre`

### 2. Trigger Implementation

#### A. GitHub Webhook (Production)
```yaml
# .github/workflows/pierre-review.yml
on:
  pull_request:
    types: [opened, synchronize, reopened]

jobs:
  pierre-review:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v3
      - name: Run Pierre review
        run: python .claude/skills/pierre_review.py ${{ github.event.pull_request.head.label }}
      - name: Post comment to Linear
        run: |
          curl -s -X POST \
            -H "Authorization: Bearer $LINEAR_TOKEN" \
            -H "Content-Type: application/json" \
            -d "{\"body\": \"$(python .claude/skills/pierre_review.py ${{ github.event.pull_request.head.label )}\"}" \
            https://api.linear.app/issues/${{ github.event.pull_request.labels.name }}/comments
```

#### B. Manual Invocation (Current Environment)
```bash
# Review a specific ticket
/pierre-review VAO-55

# Review all open tickets
/pierre
```

#### B. Scheduled Automation (This Environment)
```javascript
// Setup hourly Pierre review
await tools.automation.create({
  name: "pierre-hourly-review",
  trigger: "cron",
  cron: "0 * * * *",  # Every hour
  action: "run_pierre_review",
  prompt: "Review recent PRs for TDD compliance and code quality"
})
```

### 3. Pierre's Review Workflow

```mermaid
flowchart TD
    A[PR Pushed/Opened] --> B[Invoke Pierre]
    B --> C{Fetch Ticket from Linear}
    C --> C1{Ticket Found?}
    C1 -->|No| D[Error: Ticket not found]
    C1 -->|Yes| E[Run Checklist]
    E --> F[Python Checks (flake8, black, mypy)]
    E --> G[Kotlin Checks (ktlint, detekt)]
    E --> H[TDD Compliance Check]
    E --> I[Project Rules Check]
    F & G & H & I --> I[Generate Report]
    I --> J{Issues Found?}
    J1[Yes] --> K[Post Comment to Linear Ticket]
    K --> L[Update Ticket Status: Todo if blocking]
    J2[No] --> M[Post ✅ All Clear Comment]
    M --> N[Keep Ticket Status: In Progress/Done]
```

### 4. Pierre's Checklist (Per PR)

| Category | Checks | Priority |
|----------|--------|----------|
| **TDD Compliance** | - Test added before code?<br>- RED phase proven (test fails)?<br>- `testDebugUnitTest` green?<br>- Test immutability respected? | High |
| **Python Style** | - `black` formatted<br>- `flake8`/pylint/pyright 0 errors<br>- Type hints present<br>- No `config.toml`/tokens in code | High |
| **Kotlin Style** | - `ktlint` formatted<br>- `detekt` 0 issues<br>- No `!!` operator<br>- `camelCase`/`PascalCase` correct | High |
| **Project Rules** | - "No new dependencies"<br>- "No IP/tokens/real names"<br>- `testDebugUnitTest` green<br>- UI captures safe<br>- `.gitignore` up to date | High |
| **Functionality** | - Feature works as described<br>- No regressions<br>- API compatibility<br>- Readonly behavior preserved | Medium |
| **Maintenance** | - `TODO`/`FIXME` documented<br>- Code duplication checked<br>- Function length < 20 lines<br>- No bare `except:`<br>- No unused imports | Medium |

### 5. Report Format (Posted to Linear)

```
## [Pierre] Review — PR #VAO-xxx

### ✅ OK
- List of what passes

### ⚠️ Issues Found
- Bullet list of each issue
- File:line number
- Suggested fix

### 📋 Action Required
- Developer to address each issue
- Ticket status update

### 📝 Optional Improvements
- Code cleanup suggestions
- Refactoring opportunities
```

### 6. How to Invoke

```bash
# Review a specific ticket
/pierre-review VAO-123

# Review all recent tickets
/pierre

# Available via the main session
# The agent 'Pierre' can be called from the session
```

### 6. Escalation Path

If Pierre finds blocking issues:
1. Ticket status updated to `Todo`
2. Comment posted detailing all issues
3. Developer assigned to fix
4. Re-run Pierre after fixes
5. Status updated back to `In Progress`/`Done` when clear

If no issues:
1. Comment posted ✅ all clear
2. Ticket stays in current status
3. Metrics logged for quality trends

### 7. Configuration Required

Before Pierre can run fully, configure:
1. `LINEAR_TOKEN` environment variable with Linear API key
2. `GITHUB_TOKEN` for webhook integration
3. Project-specific rule thresholds (complexity, duplication, etc.)
4. Notification channels (Slack, email for critical issues)

### 8. Logging & Metrics

Pierre logs each review to:
- Linear ticket comments (permanent record)
- Optional: Log file `~/.pierre/reviews.log`
- Metrics dashboard (open issues count, common violation types, TDD compliance rate)

### 9. Rollback/Recovery

If Pierre malfunctions:
1. Manual review overrides automatic
2. `PIERRE_SKIP` environment variable skips auto-review
3. `PIERRE_MODE=debug` runs without posting to Linear
4. `PIERRE_RESET` resets ticket status changes

### 9. Pierre Skill File Reference

The complete rules and checklist are in `.claude/skills/pierre-agent.md`

---

## Quick Start — Manual Usage

```bash
# From the project root
cd D:/Outils/Dev/Projet_Monitor/reseau-maison

# Review VAO-55 (agent state on Accueil)
python .claude/skills/pierre_review.py VAO-55

# Or via the session's Pierre agent
# (requires Pierre skill integration)
```

## Next Steps

1. **Configure Linear API token** in environment
2. **Set up GitHub webhook** (production) or use manual `/pierre-review` (development)
3. **Run first review** on a sample ticket
4. **Iterate checklist thresholds** based on project norms
5. **Add automation** to your CI/CD pipeline
6. **Train team** on reviewing Pierre's feedback

---
*Pierre automation pipeline — Technical Lead for PR quality assurance.*