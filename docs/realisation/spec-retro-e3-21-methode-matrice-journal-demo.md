---
title: 'Rétrospective de l''Epic 3, action 21 : méthode (matrice front, journal des changements de spec, démo de fin d''epic)'
type: 'chore'
created: '2026-12-01'
status: 'done'
baseline_commit: 'f1ce623def53e4ee6a24712e99f8af441d049b20'
route: 'direct'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** constats F-1, F-5 et F-7 de `docs/realisation/epic-3-retro-2026-11-30.md`.
- **F-1.** Le test manquant est le défaut le plus fréquent en revue : 14 specs sur 15. Il porte surtout sur le panneau fermé ou changé pendant la requête, l'échec suivi de « Réessayer » et le geste concurrent.
- **F-7.** Le journal des changements de spec est vide dans les 15 specs, alors que le contrat a changé dans 9 d'entre elles.
- **F-5.** La démo du 25 novembre a été la plus grosse source de travail de l'epic, et rien ne la prévoit.

Les actions 7 et 8 de l'Epic 2, de même nature, n'avaient pas été retenues. Écrites dans un document, ces règles ne seraient pas lues au bon moment.

**Approche :** les écrire là où les workflows les chargent d'office, c'est-à-dire dans les personnalisations d'équipe BMAD (`_bmad/custom/<skill>.toml`, `persistent_facts`, ajoutées aux valeurs par défaut sans les remplacer).
1. **`_bmad/custom/bmad-build.toml`**, deux faits :
   - Une spec qui touche le front a, dans sa matrice, une ligne pour chaque cas qui s'applique : panneau ou page fermé, ou changé d'objet, pendant la requête ; échec puis « Réessayer », qui ne rejoue pas une action devenue périmée ; geste concurrent (double clic, deuxième geste pendant le premier, autre onglet). Chaque ligne a son test. Un cas qui ne s'applique pas est écarté en une phrase dans la matrice. La revue (Verification Gap) vérifie ces lignes.
   - Quand le contrat change en cours de route (API, texte affiché, comportement décidé, portée), le `## Spec Change Log` de la spec reçoit une entrée datée : ce qui change, pourquoi, et qui l'a décidé. Il ne sert donc pas qu'aux boucles `bad_spec`.
2. **`_bmad/custom/bmad-retrospective.toml`**, un fait : une démo de l'epic à Paul, dans l'application lancée, précède la rétrospective. Si elle n'a pas eu lieu, la rétrospective le dit dans son inventaire comme preuve manquante et propose de la faire avant de rendre le verdict.

## Boundaries & Constraints

**Toujours :** fichiers TOML valides, relus par `_bmad/scripts/resolve_customization.py` (la clé `workflow.persistent_facts` doit contenir les nouveaux faits ajoutés aux défauts) ; faits courts, en français, autonomes.

**Jamais :** ne pas modifier les fichiers des skills (`.claude/skills/*`, écrasés à chaque mise à jour) ni `customize.toml` ; pas de changement de code.

</frozen-after-approval>

## Code Map

- `.claude/skills/bmad-build/customize.toml` et `.claude/skills/bmad-retrospective/customize.toml` : défauts (`persistent_facts = []`), à ne pas toucher.
- `_bmad/custom/` : personnalisations d'équipe existantes (`bmad-prd.toml`…), même format `[workflow]`.
- `.claude/skills/bmad-build/spec-template.md` l. 82 (`## Spec Change Log`).

## Tasks & Acceptance

**Exécution :**
- [x] Les deux fichiers de personnalisation, vérifiés par `resolve_customization.py`.

**Critères d'acceptation :**
- Étant donné les deux personnalisations, quand on résout `workflow` pour `bmad-build` et pour `bmad-retrospective`, alors `persistent_facts` contient les trois règles.

## Implementation Notes

- `_bmad/custom/bmad-build.toml` : deux faits (matrice front, journal des changements de spec).
- `_bmad/custom/bmad-retrospective.toml` : un fait (démo de fin d'epic).

## Spec Change Log

## Review Triage Log

## Verification

- `uv run --no-cache _bmad/scripts/resolve_customization.py --skill .claude/skills/bmad-build --project-root . --key workflow` (et de même pour `bmad-retrospective`) : les faits apparaissent.

Vérification à la clôture : `resolve_customization.py --key workflow` renvoie 2 faits pour `bmad-build` et 1 pour `bmad-retrospective`. Pas de revue en trois couches : route directe, configuration seule.
