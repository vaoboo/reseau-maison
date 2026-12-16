# Gabarit — Commentaire Linear de l'agent KPI (étape 4)

> Commentaire publié **après** celui de Pierre, généré par `kpi_agent.py`
> (`format_linear_comment`). Ne jamais remplacer le commentaire Pierre.
> Valeurs inconnues = « non renseigné », jamais inventées ni à zéro.

## Version sprint (défaut)

```markdown
## [KPI Agent] Sprint {{sprint}} — métriques d'équipe

### ✅ Terminé / couverture des données
- Tickets mesurés : {{ticket_count}}
- Temps passé renseigné : {{hours.filled}}/{{hours.total}} (moyenne {{hours.avg}} h/ticket — source : {{hours.source}})

### ⏱️ Temps de cycle
- Médiane : {{cycle.median}} jours · moyenne : {{cycle.avg}} jours ({{cycle.samples}} échantillons)
- Note : sans dates Linear, cycle git = premier→dernier commit (plancher)

### 🚀 Vélocité
- Tickets distincts : {{velocity.tickets}}
- Rythme approx. : {{velocity.per_week_approx}} tickets/sem. (git: tickets distincts / semaines couvertes)

### 📐 Précision d'estimation
- Écart moyen réel−estimé : {{estimation.mean_variance}} h ({{estimation.samples}} tickets)
  ou, sans export Linear : « Non mesurable : aucune estimation Linear fournie »

### 🪪 Nouveaux développeurs (≤ 30 tickets)
- Avant adaptation : « Phase d'adaptation ({{sprints_observed}}/3 sprints observés) : collecte seule, pas de comparaison nouveau/vétéran »
- Après adaptation : auteurs nouveaux, cycle médian nouveaux vs vétérans,
  « ⚠️ Mentorat recommandé » si nouveaux > 1,5 × vétérans

### 🔢 Tokens
- Moyenne mesurée : {{tokens.avg}} tokens/ticket ({{tokens.samples}} échantillons, total {{tokens.total}})
- Source : `--tokens`, annotation `tok:N`, ou export Linear (pas de capture automatique prétendue)

---
*Généré par l'agent KPI (kpi_agent.py) — commentaire ajouté après celui de Pierre, ne modifie ni statut ni merge.*
```

## Version ticket (`--ticket VAO-xx`)

Même structure, titre `## [KPI Agent] Métriques — {{ticket}}`, et la section
Tokens devient :

```markdown
### 🔢 Tokens
- Ce ticket : {{per_ticket[ticket].tokens}} (ou « non renseigné »)
- Source : `--tokens`, annotation `tok:N`, ou export Linear (pas de capture automatique prétendue)
```

## Règles de publication (session OpenCode)

1. Lancer Pierre d'abord (`/pierre-review VAO-xx`), poster son commentaire.
2. Lancer `python .claude/skills/kpi_agent.py --ticket VAO-xx --tokens N`, poster le Markdown produit **en second commentaire signé `[KPI Agent]`**.
3. Ne jamais modifier statut/assignee/merge à partir de l'agent KPI.
4. Réutiliser le même Markdown pour l'email hebdomadaire et le résumé de PR GitHub (`--output fichier.md`).
