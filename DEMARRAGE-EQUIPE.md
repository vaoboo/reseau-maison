# Mise en place de l'équipe d'agents (Claude Code + Linear)

## 1. Copier dans le dépôt reseau-maison (racine)
- `.claude/agents/` : benoua, dave, testeur, revue-ux-ui, support
- `.claude/commands/equipe.md` : le leader (commande /equipe)
- `doc/equipe/regles-linear.md` : règles, statuts, étiquettes, flux
Puis ajoute à la fin de ton `CLAUDE.md` :

## Équipe d'agents
Le travail est piloté depuis le projet Linear « Réseau Maison » (équipe VAO). Règles dans `doc/equipe/regles-linear.md`. Le leader est la commande `/equipe`. Chaque action est tracée par un commentaire signé dans le ticket et chaque commit commence par l'identifiant du ticket. Plus d'autorisation manuelle : un ticket analysé par Benoua sans question ouverte passe directement en Todo et est développé, et un ticket In Review testé (tests unitaires et compilation verts) est déployé sur les appareils sans attendre d'étiquette `go-déploiement`. Merge et push : toujours après accord explicite.

## 2. Connecter Linear à Claude Code (PowerShell, une fois)
claude mcp add --transport http linear https://mcp.linear.app/mcp
Puis lance `claude`, tape `/mcp`, choisis linear et connecte-toi dans le navigateur.

## 3. Lancer
Dans Claude Code, à la racine du dépôt :
- `/equipe` : un passage du leader (analyse, développement, tests, déploiement autorisé).
- `/equipe VAO-4` : seulement ce ticket.
- `/loop 20m /equipe` : un passage toutes les 20 minutes tant que la session est ouverte.
Dicter un ticket : dans Linear (application mobile ou ordinateur, dictée vocale du clavier), crée-le dans le projet Réseau Maison, statut Backlog.

## 4. Plus d'autorisation manuelle
- Benoua passe lui-même en Todo un ticket analysé sans question ouverte.
- Un ticket In Review testé est déployé sur le téléphone sans étiquette `go-déploiement`.
- Tu gardes l'accord explicite pour le merge et le push.

## Agents existants fusionnés
`dave.md` et `support.md` reprennent vos versions (worktree, fichier d'avancement toutes les 2 minutes, service ReseauAgent, sauvegarde de reseau.db, interdits) avec en plus une section « Linear (obligatoire) » : tickets, étiquettes, autorisations, commentaires signés. Si vous aviez déjà d'autres fichiers dans `.claude/agents/`, remplacez uniquement ces deux-là et gardez les vôtres pour le reste.
