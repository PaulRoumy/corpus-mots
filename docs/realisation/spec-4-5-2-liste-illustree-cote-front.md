---
title: 'Story 4.5 partie 2 : Modèle « liste illustrée », côté front'
type: 'feature'
created: '2026-12-04'
status: 'done'
baseline_commit: 'e6ea80694aad6cf7edb98513314b5731ff49d8c7'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** depuis la partie 1, le back sait composer et exporter une liste illustrée (`modele: "liste"`). La Génération de Fiche, elle, ne permet pas encore de choisir le Modèle ni de voir la liste dans l'Aperçu (FR-27).

**Approche :**
- **Réglages :** des puces « Modèle » (« Cartes », « Liste illustrée ») s'ajoutent, en choix unique, avant les Écritures. `cartes` est le Modèle par défaut.
- **Envoi :** le Modèle part avec l'Aperçu, qui se recharge quand il change, et avec les deux exports.
- **Liste illustrée :**
  - le réglage « Cartes par page » est masqué, sans perdre sa valeur ;
  - l'Aperçu montre une ligne par Mot, 8 par page : une petite Image à gauche, les Écritures à droite, alignées à gauche ;
  - avec « Sans texte », la colonne de droite reste vide, comme dans le .docx.

Ces décisions viennent des Design Notes de la partie 1, prises avec Paul le 2026-12-04.

## Boundaries & Constraints

**Toujours :**
- Client généré.
- La grille des pages suit le Modèle et le nombre de cartes par page **de l'Aperçu affiché**, c'est-à-dire ceux de la requête qui l'a calculé, comme `cartesParPage` aujourd'hui.
- Écritures, article, crédits, vignette PowerPoint, retrait d'un Mot et exports : mêmes comportements pour les deux Modèles.
- Textes en français, au vouvoiement. Valeurs littérales seulement dans `_jetons.scss`.
- Budgets : paquet initial sous 600 kB, style de composant sous 8 kB.

**Jamais :**
- aucun changement du back ni du contrat ;
- pas de fiche d'activité ni de planche de catégorisation ;
- pas d'historique ;
- l'Aperçu du Modèle « cartes » ne change pas.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Défaut | page ouverte | « Cartes » pressée ; l'Aperçu demande `modele: "cartes"` ; « Cartes par page » visible |
| Choisir la liste | clic « Liste illustrée » | un nouvel Aperçu avec `modele: "liste"` ; « Cartes par page » masqué ; pages en lignes : Image à gauche, Écritures à droite, 8 lignes par page au plus |
| Retour aux cartes | « Cartes » après la liste, avec 6 cartes par page choisies avant | Aperçu `modele: "cartes"`, `cartesParPage: 6` ; « Cartes par page » de nouveau visible, à 6 |
| Exports | liste choisie, « Exporter en Word » puis « Exporter en PowerPoint » | chaque requête porte `modele: "liste"` |
| Sans texte, liste | « Sans texte » | Images seules, colonne de droite vide |
| Retrait | « Retirer » sur une ligne de la liste | même comportement que sur une carte : annonce, nouvel Aperçu |
| Modèle changé pendant une requête | clic « Liste illustrée » pendant un Aperçu des cartes en cours | seul le dernier Aperçu s'affiche, en lignes ; la réponse périmée n'écrit rien |
| Échec puis « Réessayer » | Aperçu de liste en échec, « Réessayer » | la requête rejouée porte `modele: "liste"` (le Modèle du moment) |
| Geste concurrent | double clic sur « Liste illustrée » | la puce reste pressée ; aucune requête de plus que pour un clic simple |
| Export pendant un changement de Modèle | export demandé, puis Modèle changé avant la réponse | le fichier du clic est téléchargé (Modèle du clic) ; l'Aperçu se recharge normalement |

</frozen-after-approval>

## Code Map

- `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.scss`, `.spec.ts`) :
  - nouveau `model()` `modele` (type `ApercuFicheDto['modele']` sans `undefined`) ;
  - groupe de puces « Modèle » recopié de « Tri » (`role="group"`, `aria-pressed`, `.puce--choisie`), placé avant « Écritures » ;
  - le groupe « Cartes par page » est rendu seulement pour `cartes`.
- `front/src/app/fiches/generation/generation-fiche.ts` (+ `.spec.ts`) :
  - signal `modele` (`'cartes'`), lu par le premier `effect` (l. 271-277) comme `tri`, et envoyé dans `charger()` (l. 299-317) et dans le corps d'`exporter` (l. 355) ;
  - `ApercuAffiche` (l. 105-109) garde aussi le `modele` de la requête, transmis à `app-apercu-fiche`.
- `front/src/app/fiches/generation/apercu-fiche.ts` (+ `.scss`, `.spec.ts`) :
  - nouvelle entrée `modele` ;
  - pour `liste`, la grille d'une page compte 1 colonne et 8 rangées (`grilleCartes` étendue, ou une fonction voisine) ;
  - transmet la disposition à `app-carte-fiche`.
- `front/src/app/fiches/generation/carte-fiche.ts` (+ `.scss`, `.spec.ts`) :
  - nouvelle entrée `disposition` (`'carte'` par défaut, ou `'ligne'`) ;
  - en ligne, la carte passe en rangée : zone de l'Image carrée, de la hauteur de la ligne, à gauche ; `figcaption` à droite, aligné à gauche ;
  - « Retirer », le cadre vide, la légende « image supprimée » et l'`alt` restent les mêmes.
- `front/src/styles/_jetons.scss` : jetons de la ligne (largeur de la zone d'Image, écart).
- Taille du texte en ligne : reprendre `--cm-taille-fiche-mot` (3,4 cqi, soit 20 pt), comme le .docx avant réduction. La réduction fine des exports n'est pas reproduite. Le texte reste coupé dans sa ligne (`overflow: hidden`, comme `.carte-fiche__mot`).

## Tasks & Acceptance

**Execution:**
- [x] `front/src/styles/_jetons.scss` : jetons de la ligne.
- [x] `front/src/app/fiches/generation/carte-fiche.ts` (+ `.scss`, `.spec.ts`) : disposition en ligne.
- [x] `front/src/app/fiches/generation/apercu-fiche.ts` (+ `.scss`, `.spec.ts`) : grille de liste, Modèle transmis.
- [x] `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.scss`, `.spec.ts`) : puces Modèle, « Cartes par page » masqué.
- [x] `front/src/app/fiches/generation/generation-fiche.ts` (+ `.spec.ts`) : signal, Aperçu, exports ; un test par ligne de la matrice.

**Acceptance Criteria:**
- Given les puces « Modèle », when on les parcourt au clavier, then chacune est atteignable et son état est exposé (`aria-pressed`).
- Given `npm test -- --watch=false`, `npm run build` et `npm run jetons`, when ils tournent, then tout est vert et les budgets sont respectés.

## Implementation Notes

- `ModeleFiche` est dans `reglages-fiche.ts` (à côté de `TriFiche`) ; `LIGNES_PAR_PAGE_LISTE = 8` dans `apercu-fiche.ts`, où `grilleCartes(cartesParPage, modele = 'cartes')` rend 1 × 8 pour la liste.
- La ligne : `.carte-fiche--ligne` passe la figure en rangée ; colonne Image fixe de 30 % (comme le .docx), l'Image ou le cadre vide carré de la hauteur de la ligne, calé à gauche ; « Retirer » en haut à gauche, sur l'Image ; Écritures centrées verticalement, alignées à gauche.
- Taille des Écritures en ligne : classe `carte-fiche--lignes-<n>` et jetons `--cm-taille-fiche-mot-ligne-1..4` = min(20 pt, `--cm-hauteur-texte-ligne-fiche` (12 cqi) / (n × `--cm-interligne-fiche`)), pour que toutes les Écritures tiennent, comme la réduction du .docx (approchée : la hauteur de ligne est une constante, pas recalculée selon le titre et les crédits).
- Double clic sur une puce Modèle : le signal reçoit deux fois la même valeur, l'`effect` ne se relance pas (aucune garde ajoutée).

## Spec Change Log

- 2026-12-04 — Code Map amendé à la revue (non figé). La note « taille du texte en ligne : 20 pt, réduction des exports non reproduite, texte coupé » contredisait l'exigence de l'epic, qui veut un Aperçu fidèle à l'export : avec 3 ou 4 Écritures, l'Aperçu coupait des mots que le .docx réduit. En ligne, la taille du texte se réduit maintenant pour que toutes les Écritures tiennent dans la hauteur de la ligne. Décidé au tri de la revue (agent), dans le cadre de l'Intent.

## Review Triage Log

- 2026-12-04, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap ; VG sans constat) :
  - medium, patch :
    - texte coupé dans une ligne avec 3 ou 4 Écritures, alors que les exports le réduisent : taille réduite selon le nombre d'Écritures (journal ci-dessus) ;
    - colonne d'Image de l'Aperçu (carré d'environ 19 %) décalée par rapport à la colonne de 30 % du .docx, et cadre vide plus carré quand le plafond s'appliquait : colonne fixe de 30 %, Image carrée à l'intérieur.
  - low, patch :
    - « Retirer » posé sur les Écritures en ligne ;
    - jeton d'écart recopié au lieu de réutiliser `--cm-ecart-cartes-fiche` ;
    - `ModeleFiche` défini dans le composant d'Aperçu ;
    - liste de plus d'une page non testée ;
    - ligne de commentaire trop longue.
  - reject :
    - export avec le Modèle du moment pendant un Aperçu périmé : choix de 4.3, déjà en vigueur pour le tri et les cartes par page (ligne « Export pendant un changement de Modèle » de la matrice) ;
    - géométrie non mesurée par jsdom : vérification manuelle ;
    - aucune indication « 8 Mots par page » : hors portée ;
    - disposition PowerPoint en 2 colonnes de 4 : décision de la partie 1, pour le format 16:9.

## Verification

**Commands:**
- `cd front && npm test -- --watch=false` -- expected: vert.
- `cd front && npm run build && npm run jetons` -- expected: vert, aucun budget dépassé.

**Manual checks (if no CLI):**
- Dans un vrai navigateur, choisir « Liste illustrée » : 8 lignes par page, Image à gauche, Écritures à droite ; exporter en Word et PowerPoint et comparer avec l'Aperçu.
