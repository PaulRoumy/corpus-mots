---
title: 'Rétrospective de l''Epic 3, action 20 : remettre le suivi à jour'
type: 'chore'
created: '2026-12-01'
status: 'done'
baseline_commit: 'fc2a30f14ea4ef0fb9aa285ae6325a901571e1de'
route: 'direct'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** constats E-4, E-5 et F-6 de `docs/realisation/epic-3-retro-2026-11-30.md`.
- Le suivi a pris du retard.
- La page Données personnelles ne déclare pas les Albums, Modules et Thèmes créés.
- `AGENTS.md` dit qu'en local, sans socket Podman, seule la CI exécute les `@QuarkusTest`, sans donner la marche à suivre.

**Approche :** quatre mises à jour, sans changement de comportement.
1. **`sprint-status.yaml` :** `epic-2` passe à `done` et `2-11-saisir-des-mots-qui-arrivent-illustrés` à `done`. Les trois parties de la story sont livrées.
2. **`deferred-work.md` :** les cinq entrées livrées reçoivent une ligne `status: fait (<spec>).`, comme les entrées déjà faites. Ce sont la 2.11 partie 2 (`spec-2-11-2-section-heritee.md`), la 2.11 partie 3 (`spec-2-11-3-carte-a-illustrer-sans-doublon.md`), la 3.7 partie 2 (`spec-3-7-2-annuler-en-lot-sans-minuterie.md`), la 3.7 partie 3 (`spec-3-7-3-verser-a-completer-et-finitions.md`) et la 3.5 partie 2 (`spec-3-5-2-notifications.md`).
3. **Page Données personnelles** (`front/src/app/compte/donnees-personnelles.ts`, liste « Votre travail dans l'application »), une puce après les Préparations : « les Albums, Modules et Thèmes que vous créez : ils sont partagés avec l'équipe, et l'application retient que vous en êtes le créateur, pour que vous puissiez les modifier ou les supprimer ; » Ce que deviennent ces éléments après la suppression d'un compte relève de l'Epic 6 (suppression de compte, action 22) et n'est pas écrit ici.
4. **`AGENTS.md`**, dans la puce Back de « Lancer et vérifier » : la marche à suivre des `@QuarkusTest` en local sous Windows.
   - `JAVA_HOME` pointe sur un JDK 25.
   - `DOCKER_HOST=npipe:////./pipe/podman-<machine>`, où `<machine>` vient de `podman machine list`, machine démarrée.
   - Un seul `./mvnw` à la fois : deux suites en parallèle se disputent le port de test 8081.

   La mention « sinon seule la CI les exécute » est retirée.

## Boundaries & Constraints

**Toujours :** garder le format de chaque fichier (YAML de `sprint-status.yaml` validé par `sprint_status.py`, fins de ligne CRLF de `deferred-work.md`, vouvoiement et style de la page) ; les marqueurs `bmad:context` d'`AGENTS.md` restent en place.

**Jamais :** aucun autre changement de code ; ne pas toucher aux entrées de `deferred-work.md` encore ouvertes.

</frozen-after-approval>

## Code Map

- `docs/realisation/sprint-status.yaml` l. 48 et 59.
- `docs/realisation/deferred-work.md` : entrées l. 264, 267, 273, 276 et 282 (lignes `summary` « Story 2.11 partie 2 », « partie 3 », « Story 3.7 partie 2 », « partie 3 », « Story 3.5 partie 2 »).
- `front/src/app/compte/donnees-personnelles.ts` l. 43 à 50 ; sa spec, si elle vérifie la liste.
- `AGENTS.md` l. 18.

## Tasks & Acceptance

**Exécution :**
- [x] Les quatre mises à jour.

**Critères d'acceptation :**
- Étant donné le dépôt mis à jour, quand on lit le suivi, la page Données personnelles et `AGENTS.md`, alors ils décrivent l'état livré, et les tests du front passent.

## Implementation Notes

- `sprint-status.yaml` : `epic-2` et `2-11-…` à `done` ; le fichier se relit par `sprint_status.py detect-epic`.
- `deferred-work.md` : cinq lignes `status: fait (…)` ajoutées, fins de ligne CRLF gardées.
- Page Données personnelles : puce ajoutée après la suppression d'une Préparation ; aucune spec ne vérifie le texte de la liste.
- `AGENTS.md` : marche à suivre locale des `@QuarkusTest`, dans les marqueurs `bmad:context` (un rafraîchissement par `bmad-project-context` devra la garder).

## Spec Change Log

## Review Triage Log

## Verification

- `cd front && npm test -- --watch=false` : tests verts (page Données personnelles).
- `sprint_status.py` valide le fichier après l'écriture.

Vérification à la clôture : front `npm test` 50 fichiers, 1 129 tests verts (une première suite a échoué une fois sur `app.spec.ts` « accueil : la rubrique Préparations », sans lien avec la page : vert seul deux fois, puis vert dans une seconde suite complète). Pas de revue en trois couches : route directe, suivi et texte seuls.
