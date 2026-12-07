---
title: 'Story 4.5 partie 4 : Modèle « fiche d''activité », côté front'
type: 'feature'
created: '2026-12-07'
status: 'done'
baseline_commit: '57bf0e800e2e18c05f7acd6cffc48334ffb52596'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** depuis la partie 3, le back sait composer et exporter une fiche d'activité (`modele: "activite"`, `consigne`). La Génération de Fiche ne permet pas encore de la choisir, de saisir la consigne ni de la voir dans l'Aperçu (FR-27).

**Approche :**
- **Réglages :**
  - une troisième puce « Fiche d'activité » s'ajoute aux puces « Modèle » ;
  - pour ce Modèle seulement, un champ « Consigne (facultatif) » apparaît sous « Titre » (ordre de DESIGN.md), limité à 200 caractères ;
  - « Cartes par page » reste visible, puisque l'activité utilise la grille des cartes.
- **Envoi :** le Modèle part avec l'Aperçu et les exports, et la consigne avec les exports.
- **Aperçu :** chaque page commence, sous le titre de la première, par un bandeau encadré pleine largeur qui contient la consigne en Script ; la grille des cartes de la page Word suit.

Décisions de Paul (2026-12-07, partie 3) reprises :
- la consigne figure sur chaque page ;
- vide, le bandeau reste encadré et vide ;
- l'Aperçu A4 suit la grille de la page Word.

## Boundaries & Constraints

**Toujours :**
- Client généré.
- Comme le titre, la consigne ne relance pas l'Aperçu : elle est affichée côté client.
- La valeur de la consigne est gardée quand on change de Modèle, comme « Cartes par page ».
- La grille et le bandeau suivent le Modèle **de l'Aperçu affiché**, comme pour la liste. La consigne affichée est la valeur courante, comme le titre.
- Textes en français, au vouvoiement. Valeurs littérales seulement dans `_jetons.scss`.
- Budgets : paquet initial sous 600 kB, style de composant sous 8 kB.

**Jamais :**
- aucun changement du back ni du contrat ;
- pas de planche de catégorisation ni d'historique ;
- Modèles « cartes » et « liste » inchangés dans l'Aperçu.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Choisir l'activité | clic « Fiche d'activité » | nouvel Aperçu avec `modele: "activite"` ; champ « Consigne (facultatif) » visible ; « Cartes par page » visible ; chaque page commence par le bandeau, puis la grille des cartes |
| Saisir la consigne | « Colorie les fruits. » | le bandeau de chaque page affiche le texte ; aucune requête d'Aperçu |
| Consigne vide | champ vide | bandeau encadré, vide, sur chaque page |
| Limite | 250 caractères collés | le champ n'en garde que 200 |
| Exports | activité, consigne saisie, Word puis PowerPoint | chaque corps porte `modele: "activite"` et `consigne` |
| Retour aux cartes | consigne saisie, puis « Cartes » | champ masqué, pas de bandeau ; en revenant à l'activité, la consigne est intacte |
| Modèle changé pendant une requête | « Fiche d'activité » pendant un Aperçu des cartes en cours | seul le dernier Aperçu s'affiche, avec les bandeaux |
| Échec puis « Réessayer » | Aperçu d'activité en échec, « Réessayer » | la requête rejouée porte `modele: "activite"` |
| Export pendant une saisie | consigne modifiée pendant un export | le fichier du clic est téléchargé ; l'export suivant porte la nouvelle consigne |
| Geste concurrent | double clic sur « Fiche d'activité » | une seule requête ; la puce reste pressée |

</frozen-after-approval>

## Code Map

- `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.spec.ts`) :
  - `CHOIX_MODELE` (l. 43) reçoit `{ valeur: 'activite', libelle: "Fiche d'activité" }` (le type `ModeleFiche` vient du client généré) ;
  - nouveau `consigne = model('')` ;
  - le `mat-form-field` « Consigne (facultatif) » est recopié de « Titre » (l. 128-137), placé juste après lui, avec `maxlength` = `LONGUEUR_MAX_CONSIGNE = 200` (exporté) ; il est rendu seulement si `modele() === 'activite'` ;
  - la condition `@if (modele() === 'cartes')` (l. 224) passe à `modele() !== 'liste'`.
- `front/src/app/fiches/generation/generation-fiche.ts` (+ `.spec.ts`) :
  - nouveau signal `consigne`, branché en `[(consigne)]` à côté de `[(titre)]` (l. 182) ;
  - envoyé dans le corps d'export (l. 370-374) ;
  - passé à l'Aperçu en `[consigne]`, à côté de `[titre]` (l. 196) ;
  - il n'est pas lu par l'`effect` de l'Aperçu (l. 285).
- `front/src/app/fiches/generation/apercu-fiche.ts` (+ `.scss`, `.spec.ts`) :
  - nouvelle entrée `consigne` ;
  - pour `modele() === 'activite'`, un `<p class="page-export__consigne">` encadré s'insère sur chaque page entre le titre (l. 60-62) et `.page-export__cartes` ;
  - `grilleCartes` (l. 25-34) traite déjà tout autre Modèle que la liste comme des cartes : à garder ;
  - `disposition()` reste `'carte'` pour l'activité ;
  - Javadoc mise à jour.
- `front/src/styles/_jetons.scss` :
  - `--cm-typo-fiche-consigne` : 16 pt sur une page A4 de 595 pt de large, environ 2,7 cqi, en `--cm-police-fiche-script` ;
  - hauteur minimale du bandeau : environ 100 pt, soit 16,8 cqi (2 000 twips) ;
  - marge intérieure, trait (gris `#707070` du .docx) et écart sous le bandeau.
  - Le bandeau prend `min-height` et s'allonge si le texte dépasse ; la grille rapetisse d'autant (`flex: 1`).

## Tasks & Acceptance

**Execution:**
- [x] `front/src/styles/_jetons.scss` : jetons du bandeau.
- [x] `front/src/app/fiches/generation/apercu-fiche.ts` (+ `.scss`, `.spec.ts`) : bandeau de consigne par page.
- [x] `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.spec.ts`) : puce, champ « Consigne », « Cartes par page » pour l'activité.
- [x] `front/src/app/fiches/generation/generation-fiche.ts` (+ `.spec.ts`) : signal, exports, Aperçu ; un test par ligne de la matrice.

**Acceptance Criteria:**
- Given le champ « Consigne (facultatif) », when on le parcourt au clavier, then il est atteignable, nommé par son libellé, et sa limite est exposée (`maxlength`).
- Given `npm test -- --watch=false`, `npm run build` et `npm run jetons`, when ils tournent, then tout est vert et les budgets sont respectés.

## Spec Change Log

## Review Triage Log

- 2026-12-07, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap ; VG sans constat) :
  - low, patch :
    - coupe à 200 qui pouvait séparer une paire de substitution (emoji) ;
    - bandeau annoncé « comme le .docx » mais sans son retrait latéral ni sa marge de 2 pt ;
    - marge sous le bandeau toujours nulle (jeton égal à l'écart des cartes) ;
    - limite de 200 caractères invisible à l'écran : indice « 200 caractères au plus » ;
    - classe du titre réutilisée par la consigne ;
    - test « Modèle changé pendant une requête » sans réponses distinctes ;
    - nom de test incomplet ;
    - Javadoc trop longue.
  - reject :
    - `white-space: pre-wrap` : le back réduit les blancs de la consigne, l'Aperçu fait de même ;
    - hauteur du bandeau estimée en Word et réelle dans l'Aperçu : approximation acceptée, ajoutée à la vérification manuelle ;
    - nettoyage du back non reproduit : sans effet visible ;
    - consigne envoyée avec tout Modèle : `maxlength` la garde sous la limite, et le back l'ignore ;
    - message d'un `400` de la consigne : même message générique que pour le titre ;
    - réglages gardés d'une Fiche à l'autre (FR-29) : non traité pour aucun réglage à ce jour, hors portée de cette partie.

## Verification

**Commands:**
- `cd front && npm test -- --watch=false` -- expected: vert.
- `cd front && npm run build && npm run jetons` -- expected: vert, aucun budget dépassé.

**Manual checks (if no CLI):**
- Dans un vrai navigateur, choisir « Fiche d'activité », saisir une consigne, et comparer l'Aperçu avec l'export Word : bandeau en tête de chaque page, même grille. Refaire avec une consigne de près de 200 caractères : le bandeau peut différer un peu en hauteur (estimation dans Word, retour à la ligne réel dans l'Aperçu).
