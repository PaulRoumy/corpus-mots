---
title: 'Story 4.5 partie 6 : Modèle « planche de catégorisation », côté front'
type: 'feature'
created: '2026-12-07'
status: 'done'
baseline_commit: 'e0f5c4d45fd0aad8f607793300ed09c2902652e6'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** depuis la partie 5, le back compose et exporte une planche de catégorisation (`modele: "planche"`, `autresImages` sur chaque carte). La Génération de Fiche ne permet pas encore de la choisir ni de la voir dans l'Aperçu (FR-27). La story 4.5 se termine avec cette partie.

**Approche :**
- **Réglages :**
  - une quatrième puce « Planche de catégorisation » ;
  - « Cartes par page » est masqué pour ce Modèle, sans perdre sa valeur.
- **Envoi :** le Modèle part avec l'Aperçu et les exports.
- **Aperçu :** 4 rangées par page. Chaque rangée montre :
  - le Mot dans les Écritures choisies, dans une colonne à gauche de 25 %, aligné à gauche ;
  - puis l'Image liée et les `autresImages`, 4 au plus, dans des cases carrées, sans texte dessous.
- **Cadres vides :**
  - le cadre vide habituel (légende « image supprimée » s'il y a lieu) apparaît seulement quand la rangée n'a aucune Image ;
  - un fichier qui ne se charge pas devient un cadre vide sans légende, dans sa seule case.
- **Contrat :** `autresImages` devient `required` dans `CarteFicheDto`, comme le prévoit le Spec Change Log de la partie 5.

Décisions de Paul (2026-12-07, partie 5) reprises :
- une rangée par Mot, 4 par page ;
- 4 Images au plus ;
- aucun texte sous les Images ;
- retrait par Mot.

## Boundaries & Constraints

**Toujours :**
- Client généré, régénéré après le changement de contrat.
- La grille et la disposition suivent le Modèle **de l'Aperçu affiché**, comme pour la liste.
- Chaque Image a pour `alt` la forme du Mot. Chaque fichier se charge par l'API (`fichierImage`, taille `grande`), sans se recharger tant que l'Image ne change pas.
- Modèles `cartes`, `liste` et `activite` inchangés.
- Textes en français, au vouvoiement. Valeurs littérales seulement dans `_jetons.scss`.
- Budgets : paquet initial sous 600 kB, style de composant sous 8 kB.

**Jamais :**
- aucun changement du back autre que `required = true` sur `CarteFicheDto.autresImages` ;
- pas d'historique (4.7).

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Choisir la planche | clic « Planche de catégorisation » | nouvel Aperçu avec `modele: "planche"` ; « Cartes par page » masqué ; pages d'une colonne de 4 rangées au plus |
| Rangée complète | carte avec `image` et 3 `autresImages` | Mot à gauche, puis 4 Images dans l'ordre (liée d'abord), aucun texte sous les Images |
| Sans Image liée | `image` nul, `cadreVide` posé, 2 `autresImages` | les 2 Images, sans cadre vide |
| Rien à montrer | `image` nul, `autresImages` vide, `cadreVide: "image_supprimee"` | un cadre vide avec la légende « image supprimée » |
| Fichier en échec | la 3e Image ne se charge pas | cadre vide sans légende dans la 3e case seulement ; les autres Images restent |
| Retour aux cartes | 6 cartes par page choisies avant la planche, puis « Cartes » | « Cartes par page » de nouveau visible, à 6 ; Aperçu avec `cartesParPage: 6` |
| Exports | planche, Word puis PowerPoint | chaque corps porte `modele: "planche"` |
| Retrait | « Retirer » sur une rangée | même comportement que sur une carte : annonce, nouvel Aperçu |
| Modèle changé pendant une requête | « Planche » pendant un Aperçu des cartes en cours, réponses distinctes | seul le dernier Aperçu s'affiche, en rangées |
| Échec puis « Réessayer » | Aperçu de planche en échec, « Réessayer » | la requête rejouée porte `modele: "planche"` |
| Geste concurrent | double clic sur « Planche de catégorisation » | une seule requête ; la puce reste pressée |

</frozen-after-approval>

## Code Map

- `back/src/main/java/fr/corpusmots/fiches/api/CarteFicheDto.java` :
  - ajouter `required = true` au `@Schema` d'`autresImages` et retirer la note « deviendra obligatoire » ;
  - puis `./mvnw package -DskipTests` et versionner `front/openapi/`.
- Jeux de données des tests du front qui construisent un `CarteFicheDto` (`carte-fiche.spec.ts`, `apercu-fiche.spec.ts`, `generation-fiche.spec.ts`) : ajouter `autresImages: []`.
- `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.spec.ts`) :
  - `CHOIX_MODELE` reçoit `{ valeur: 'planche', libelle: 'Planche de catégorisation' }` ;
  - la condition de « Cartes par page » (l. 247) devient `modele() !== 'liste' && modele() !== 'planche'`.
- `front/src/app/fiches/generation/apercu-fiche.ts` (+ `.spec.ts`) :
  - `LIGNES_PAR_PAGE_PLANCHE = 4` ;
  - `grilleCartes` (l. 25) rend 1 × 4 pour `planche` ;
  - `disposition` (l. 137) rend `'rangee'` pour `planche` ;
  - Javadoc mise à jour.
- `front/src/app/fiches/generation/carte-fiche.ts` (+ `.scss`, `.spec.ts`) :
  - `DispositionCarte` gagne `'rangee'`. En rangée, la figure place d'abord `figcaption` (colonne du Mot, 25 %, aligné à gauche), puis jusqu'à 4 cases d'Image ;
  - cases : `[image, ...autresImages]`, sans les `null` ; le cadre vide n'apparaît que si la liste est vide ;
  - le chargement d'une Image (`chargerImage`, `echecImage`, l. 123-129) est extrait dans un petit composant `ImageCarteFiche` (entrées `image` et `alt`). La carte et la rangée l'utilisent pour chaque case, chaque Image gardant son propre état d'échec ;
  - la taille du texte suit les classes `carte-fiche--lignes-<n>` de la liste, avec des jetons propres à la hauteur d'une rangée ;
  - en rangée, « Retirer » se place en haut à gauche, sur la colonne du Mot.
- `front/src/styles/_jetons.scss` : colonne du Mot (25 %), écart entre les cases, hauteur de texte d'une rangée (un quart de la hauteur utile), tailles par nombre d'Écritures.
- `front/src/app/fiches/generation/generation-fiche.ts` (+ `.spec.ts`) : rien de nouveau à brancher (le Modèle circule déjà) ; un test par ligne de la matrice.

## Tasks & Acceptance

**Execution:**
- [x] `CarteFicheDto.java` et `front/openapi/` : `autresImages` obligatoire ; jeux de données des tests du front complétés.
- [x] `front/src/styles/_jetons.scss` : jetons de la rangée.
- [x] `carte-fiche.ts` (+ `.scss`, `.spec.ts`) et le nouveau `image-carte-fiche.ts` : disposition en rangée.
- [x] `apercu-fiche.ts` (+ `.spec.ts`) : grille de planche, disposition transmise.
- [x] `reglages-fiche.ts` (+ `.spec.ts`) : puce, « Cartes par page » masqué.
- [x] `generation-fiche.spec.ts` : un test par ligne de la matrice.

**Acceptance Criteria:**
- Given les puces « Modèle », when on les parcourt au clavier, then les quatre sont atteignables et leur état est exposé (`aria-pressed`).
- Given `./mvnw verify`, `npm test -- --watch=false`, `npm run build` et `npm run jetons`, when ils tournent, then tout est vert et les budgets sont respectés.

## Spec Change Log

## Review Triage Log

- 2026-12-07, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - low, patch :
    - retour d'une Image après un échec non testé depuis son déplacement dans `ImageCarteFiche` ;
    - case d'Image plus carrée quand la rangée est basse ;
    - identifiants d'Image répétés non écartés ;
    - « Retirer » posé sur le début du Mot ;
    - nombre de cases écrit en dur ;
    - hauteur de texte d'une rangée sans réserve pour les marges du .docx ;
    - test « Sans texte » qui ne vérifie pas la colonne des cases ;
    - passages de la planche à la liste et à l'activité non testés ;
    - « image supprimée » avec d'autres Images non épinglée ;
    - style du cadre vide en double ;
    - commentaire mal coupé.
  - reject :
    - `alt` répété sur chaque Image de la rangée : décision figée (`alt` = la forme) ;
    - `front/openapi/` et docs hors du diff : exclus exprès, la dérive est vérifiée par `verify`.

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: vert, `front/openapi/` sans écart.
- `cd front && npm test -- --watch=false && npm run build && npm run jetons` -- expected: vert, aucun budget dépassé.

**Manual checks (if no CLI):**
- Dans un vrai navigateur, choisir « Planche de catégorisation » et comparer l'Aperçu avec l'export Word : 4 rangées par page, le Mot à gauche, les Images sans texte.
