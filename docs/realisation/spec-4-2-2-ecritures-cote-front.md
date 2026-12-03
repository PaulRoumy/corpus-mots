---
title: 'Story 4.2 partie 2 : Écritures combinables, côté front'
type: 'feature'
created: '2026-12-03'
status: 'done'
baseline_commit: 'a9ac3a66cc2d1ecb4b5970b0407475cb2d96033f'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** l'Aperçu de Fiche n'affiche le Mot que dans une seule écriture, sans article. L'enseignant ne peut donc pas adapter la Fiche à ses élèves : capitales en PS, script et cursive en GS (FR-28).

**Approche :** des puces d'Écriture et un interrupteur « Afficher l'article » dans les Réglages. Sous chaque Image de l'Aperçu, une ligne par Écriture cochée. L'article vient de `CarteFicheDto.article` (partie 1).

Décisions de Paul, prises le 2026-12-03 avec la partie 1 :
- **Polices (Q-5, choix 1a)** : Script = Andika ; Capitales = Andika en majuscules ; Cursive = Playwrite FR Moderne ; Arial = Arial (police du système, non servie). Aucune police de repli dans les piles de Fiche.
- **Puces** : « Capitales », « Script », « Cursive », « Arial », « Sans texte », à choix multiple. Script et Cursive sont cochées par défaut.
- **« Sans texte »** :
  - le cocher décoche les autres Écritures et les rend indisponibles ;
  - le décocher remet Script et Cursive ;
  - décocher la dernière Écriture revient à « Sans texte ».
- **« Afficher l'article »** : désactivé par défaut, indisponible avec « Sans texte ». Activé, il affiche « le loup », « l'arbre » (sans espace) et « LE LOUP » en capitales. Un Mot sans article s'affiche seul.
- **Lignes** : toujours dans l'ordre capitales, script, cursive, Arial, quel que soit l'ordre des clics. Avec « Sans texte », la carte ne montre que l'Image ou le cadre, et la légende « image supprimée » reste.
- **Aperçu** : les Écritures et l'article ne relancent pas l'Aperçu et ne partent pas au back (4.3 les ajoutera au contrat).

## Boundaries & Constraints

**Toujours :**
- Polices servies par l'application, sauf Arial.
- Valeurs littérales seulement dans `_jetons.scss` (`npm run jetons`).
- Puces au même dessin que celles du tri.
- Textes en français, au vouvoiement.
- Budgets : paquet initial sous 600 kB, style de composant sous 8 kB.

**Jamais :**
- aucun changement du back ni du contrat ;
- pas d'export (4.3, 4.4) ni d'historique des réglages (4.7) ;
- aucune modification de la pile cursive de l'interface (`$police-cursive`, `--cm-police-cursive`).

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Défaut | Aperçu reçu | Script et Cursive pressées ; deux lignes par carte (Andika, Playwrite) ; interrupteur désactivé |
| Ordre | clic Arial, puis Capitales | lignes capitales, script, cursive, Arial |
| Capitales | « Capitales » et article ; « l'arbre » | « L'ARBRE » |
| Sans texte | « Sans texte » pressée | autres puces non pressées et `disabled` ; interrupteur `disabled` ; aucune ligne ; légende « image supprimée » gardée |
| Sortie de Sans texte | « Sans texte » de nouveau | Script et Cursive pressées |
| Dernière décochée | seule Script cochée, clic Script | état « Sans texte » |
| Article | interrupteur activé ; « loup » (`le`), « arbre » (`l'`), « four » (`null`) | « le loup », « l'arbre », « four » |
| Réglage pendant une requête | Écriture changée pendant un rechargement de tri | aucune requête de plus ; les lignes changent sur l'Aperçu affiché |
| Échec puis « Réessayer » | Écritures changées, Aperçu en échec, « Réessayer » | Écritures et article conservés, appliqués au nouvel Aperçu ; la requête ne porte que tri, cartes et exclus |
| Geste concurrent | double clic sur « Capitales » | cochée puis décochée, aucune requête |
| Page quittée pendant la requête | sans objet | aucune requête propre aux Écritures (cas déjà couvert par 4.1) |

</frozen-after-approval>

## Code Map

Tous les fichiers de composant sont dans `front/src/app/fiches/generation/`.
- `reglages-fiche.ts` (+ `.scss`, `.spec.ts`) :
  - les groupes de puces « Tri » et « Cartes par page » (`role="group"`, `aria-pressed`, `.puce--choisie`, `.puce__coche`) sont le modèle à suivre ;
  - ajouter un groupe « Écritures » (choix multiple ; `disabled` sur les puces bloquées) et un `mat-slide-toggle` « Afficher l'article » ;
  - nouveaux `model()` : `ecritures` et `afficherArticle`.
- `generation-fiche.ts` (l. 117-121) : ajouter les signaux `ecritures` (défaut `['script', 'cursive']`) et `afficherArticle` (défaut `false`), liés à `app-reglages-fiche` et passés à `app-apercu-fiche`. Ne pas les lire dans l'`effect` (l. 157-163) ni dans `charger()`.
- `apercu-fiche.ts` : nouvelles entrées `ecritures` et `afficherArticle`, transmises à chaque `app-carte-fiche`.
- `carte-fiche.ts` (+ `.scss`, `.spec.ts`) :
  - le `figcaption` (l. 53) affiche une ligne par Écriture, et disparaît avec « Sans texte » ;
  - `alt` et libellé de « Retirer » : la forme seule, inchangés.
- Nouveau module pur `ecritures-fiche.ts` (+ `.spec.ts`), dans le même dossier :
  - type `EcritureFiche` (`'capitales' | 'script' | 'cursive' | 'arial'`) ;
  - `ORDRE_ECRITURES` et les libellés des puces ;
  - `basculerEcriture(ecritures, ecriture)` (ordre fixe, décocher la dernière donne `[]`) et `basculerSansTexte(ecritures)` (`[]` ↔ défaut) ;
  - `texteEcriture(forme, article, ecriture, afficherArticle)` : article collé après `l'`, suivi d'une espace sinon ; `toLocaleUpperCase('fr-FR')` pour les capitales.
  - `[]` représente « Sans texte ». Ces fonctions seront réutilisées par l'export (4.3).
- `front/src/styles/_jetons.scss` :
  - `$police-fiche-script` (l. 14) vaut `('Andika', sans-serif)` : retirer `sans-serif` ;
  - ajouter `$police-fiche-cursive: ('Playwrite FR Moderne')` et `$police-fiche-arial: (Arial)` ;
  - à côté de `--cm-police-fiche-script` (l. 290), ajouter `--cm-police-fiche-cursive`, `--cm-police-fiche-arial` et les jetons `--cm-typo-fiche-mot-script`, `-capitales`, `-cursive` et `-arial`, de même taille que `--cm-typo-fiche-mot` (3,4 cqi) ;
  - `$police-cursive` (l. 12) est la pile de l'interface : ne pas y toucher.
- Faces de police : Andika dans `front/src/styles/_police-fiche.scss` ; Playwrite FR Moderne 400 est déjà chargée globalement par `front/src/styles.scss:5`. Rien à ajouter.

## Tasks & Acceptance

**Execution:**
- [x] `front/src/app/fiches/generation/ecritures-fiche.ts` (+ `.spec.ts`) : type, ordre, bascules et texte, testés sur chaque ligne de logique de la matrice.
- [x] `front/src/styles/_jetons.scss` : piles de Fiche sans repli, jetons cursive, Arial et tailles par Écriture.
- [x] `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.scss`, `.spec.ts`) : groupe « Écritures », « Sans texte », interrupteur.
- [x] `front/src/app/fiches/generation/carte-fiche.ts` (+ `.scss`, `.spec.ts`) : lignes ordonnées, police par ligne, article.
- [x] `front/src/app/fiches/generation/apercu-fiche.ts`, `generation-fiche.ts` (+ `.spec.ts`) : signaux transmis ; tests « aucune requête », « Réessayer » et double clic.

**Acceptance Criteria:**
- Given l'Aperçu, when il s'affiche, then chaque ligne déclare la famille de son Écriture (Andika, Playwrite FR Moderne ou Arial), et aucune pile de jeton de Fiche ne nomme de police générique ni de police de repli.
- Given les puces d'Écriture et l'interrupteur, when on les parcourt au clavier, then chacun est atteignable, l'état est exposé (`aria-pressed`, rôle `switch`) et une puce bloquée est `disabled`.
- Given `npm test -- --watch=false`, `npm run build` et `npm run jetons`, when ils tournent, then tout est vert et les budgets sont respectés.

## Implementation Notes

## Spec Change Log

## Review Triage Log

- 2026-12-03, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - medium, patch : focus perdu en décochant au clavier la dernière Écriture (le bouton focalisé devient `disabled`) → focus porté sur « Sans texte », testé.
  - medium, patch : débordement du texte sur la carte voisine (8 cartes, 4 Écritures, mot long) → le bloc de texte se coupe dans sa carte (`min-height: 0; overflow: hidden` sur `.carte-fiche__mot`, pas sur la carte, pour garder l'anneau de focus de « Retirer »).
  - medium, patch : aucun contrôle des jetons de police → `verifier-jetons.mjs` refuse un `var(--cm-…)` non déclaré et une famille générique dans `$police-fiche-*` (échec vérifié en plantant chaque erreur).
  - low, patch : puces bloquées peu distinctes (traitement désactivé M3) ; taille du Mot répétée (`--cm-taille-fiche-mot`) ; test « Clavier » trop faible ; article conservé à travers « Sans texte », désormais testé ; helpers de test dépendant de l'ordre des classes ; commentaire de `_police-fiche.scss` ; lignes de JSDoc trop longues.
  - patch hors code : Q-5 encore « ouverte » dans le PRD, `DESIGN.md` et `epic-4-context.md`, critère « article ou genre » aligné sur la décision 2a.
  - medium non vérifié, defer (`deferred-work.md`, à 4.3) : police par défaut affichée pendant le chargement (`font-display: swap`).
  - reject : Arial absente hors Windows et macOS (choix 1a de Paul, police du système) ; doublons ou désordre dans l'entrée `ecritures` de la carte (seules des listes normalisées par `basculerEcriture` y arrivent) ; espaces autour de l'article et branche de l'apostrophe courbe (le CHECK de `mot.article` garantit sept valeurs exactes).

## Design Notes

**Taille des lignes :** toutes les lignes ont la même taille que le Mot de 4.1 (3,4 cqi, soit 20 pt). Avec beaucoup de lignes et 8 cartes par page, l'Image se réduit pour laisser la place au texte. Le texte n'est jamais réduit.

**Lecteur d'écran :** chaque ligne est lue, comme sur la Fiche imprimée.

**Capitales :** elles sont calculées dans `texteEcriture`, et non par `text-transform`, pour que l'export de 4.3 écrive le même texte que l'Aperçu.

## Verification

**Commands:**
- `cd front && npm test -- --watch=false` -- expected: vert.
- `cd front && npm run build && npm run jetons` -- expected: vert, aucun budget dépassé.

**Manual checks (if no CLI):**
- Dans un vrai navigateur, ouvrir « Générer une fiche » depuis une Préparation contenant « le loup », cocher les quatre Écritures et l'article, puis vérifier dans l'inspecteur la police réellement rendue de chaque ligne.
