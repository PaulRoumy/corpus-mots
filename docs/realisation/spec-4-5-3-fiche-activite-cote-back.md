---
title: 'Story 4.5 partie 3 : Modèle « fiche d''activité », côté back'
type: 'feature'
created: '2026-12-07'
status: 'done'
baseline_commit: 'b392b4dc91e3a5897effc88fc10c63db7c1d297d'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** l'API ne connaît que les Modèles `cartes` et `liste`. La fiche d'activité (FR-27) n'existe pas encore : une page qui place les Images et les Mots à côté d'une zone de consigne libre, modifiable dans Word.

**Approche :** ajouter le Modèle `activite` à l'Aperçu et aux deux exports, et un champ facultatif `consigne` aux exports. Le front fera l'objet d'une partie 4.

Décisions de Paul (2026-12-07) :
- **Page :** sous le titre (première page) ou le séparateur (pages suivantes), un bandeau encadré pleine largeur contient la consigne. Les cartes sont dessous, en grille, selon « Cartes par page » (1, 2, 4, 6, 8). La composition des pages est donc celle des cartes.
- **Répétition :** la consigne figure sur chaque page.
- **Consigne vide ou absente :** le bandeau reste, encadré et vide.
- **Découpage :** back d'abord, front ensuite.
- **PowerPoint :** une diapositive par page de l'Aperçu, la consigne en haut et les cartes de la page en grille dessous. La diapositive de titre et celle des crédits restent.

## Boundaries & Constraints

**Toujours :**
- `consigne` : 200 caractères au plus après `strip()`, sinon `400 requete.invalide`.
- Sauts de ligne et tabulations de la consigne remplacés par des espaces, comme pour le titre.
- La consigne est ignorée par les Modèles `cartes` et `liste`.
- Contrat régénéré (`./mvnw package -DskipTests`, `front/openapi/` versionné).
- Les Modèles `cartes` et `liste` ne changent pas, dans l'Aperçu comme dans les exports.

**Jamais :**
- aucun stockage ;
- pas de planche de catégorisation ;
- aucun changement du front hors `front/openapi/`.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Aperçu | `modele: "activite"`, 4 cartes par page, 6 Mots | mêmes pages qu'en `cartes` : 4 puis 2 |
| Word nominal | `activite`, consigne « Colorie les fruits. », 2 pages | chaque page commence par un tableau d'une cellule encadrée, pleine largeur, qui contient la consigne en Script ; la grille de la page suit ; 2 pages, pas de troisième |
| Consigne vide | `consigne` absente, `""` ou blancs | même bandeau encadré, sans texte |
| Consigne trop longue | 201 caractères | `400 requete.invalide`, aucun fichier |
| Consigne hors activité | `cartes` ou `liste` avec une consigne | fichier identique à celui produit sans consigne |
| PowerPoint nominal | `activite`, 6 cartes par page, 7 Mots, titre | titre, 2 diapositives de page (consigne en haut, puis 6 et 1 cartes en grille), crédits : 4 diapositives |
| PowerPoint sans titre ni Mot | tous les Mots exclus, sans titre | une seule diapositive, les crédits |
| Modèle inconnu | `modele: "activité"` (accentué) | `400 requete.invalide` |
| Cas front | — | Ne s'applique pas : aucun front dans cette partie. |

</frozen-after-approval>

## Code Map

- `back/src/main/java/fr/corpusmots/fiches/service/ModeleFiche.java` : ajouter `ACTIVITE` (valeur `activite`) et compléter la Javadoc.
- `service/Fiches.java` :
  - `composer` (l. 220-239) : `parPage` vaut `LIGNES_PAR_PAGE_LISTE` pour `LISTE`, `cartesParPage` sinon, donc `ACTIVITE` n'a rien à changer ;
  - `preparerExport` (l. 140-158) : valider et nettoyer `consigne` comme `titre`, la porter dans le record `Export` ;
  - `exporterWord` et `exporterPowerPoint` passent la consigne aux `Contenu` ;
  - la Javadoc mentionne l'activité.
- `service/ExportFicheCommande.java` : ajouter `String consigne`.
- `api/ExportFicheDto.java` :
  - ajouter `consigne` (`nullable`, `maxLength = 200`, description) ;
  - ajouter `activite` à l'`enumeration` de `modele`, ici et dans `ApercuFicheDto` ;
  - « sans effet sur la liste illustrée » reste juste pour `cartesParPage`.
- `api/FichesResource.java` : passer `export.consigne()` (l. 96-99). `modele()` (l. 114) s'appuie sur `deValeur`, `activite` y est donc accepté sans rien changer. Mettre à jour la description de l'export PowerPoint (l. 77).
- `service/ExportWord.java` :
  - `Contenu` (l. 143) reçoit `consigne` ;
  - `generer` (l. 149-184) : pour `ACTIVITE`, chaque page commence par un `bandeau(document, contenu)` puis la `grille` ;
  - bandeau :
    - tableau 1 × 1 de largeur `LARGEUR_UTILE`, bordures `TRAIT`, préparé avec `preparerTableau` ;
    - rangée de hauteur `HAUTEUR_BANDEAU` (environ 2 000 twips) en règle `AT_LEAST`, pour que Word l'agrandisse si l'enseignant écrit plus ;
    - texte en `POLICE_SCRIPT`, `TAILLE_CONSIGNE = 16`, aligné à gauche, en haut ;
  - `mise` (l. 191-202) déduit `HAUTEUR_BANDEAU` et son espacement de `disponible` pour l'activité, afin que la grille garde une page.
- `service/ExportPowerPoint.java` :
  - `Contenu` (l. 112) reçoit `consigne` ;
  - `generer` (l. 117-143) : une branche `ACTIVITE` appelle `diapositiveActivite(page)` pour chaque page ;
  - `diapositiveActivite` :
    - boîte de consigne pleine largeur en haut, bordée `TRAIT`, de hauteur `HAUTEUR_CONSIGNE` (environ 20 % de `HAUTEUR_UTILE`), texte `POLICE_SCRIPT` à 20 pt aligné à gauche ;
    - dessous, grille par nombre de cartes par page : 1 → 1×1, 2 → 2×1, 4 → 2×2, 6 → 3×2, 8 → 4×2 ;
    - chaque cellule reçoit une zone d'Image carrée et des lignes centrées dessous, en réutilisant `image(...)` (légende à `TAILLE_LEGENDE_LISTE`) et `tailleLigne(cartes, contenu, hauteur, largeur)` : une seule taille pour toute la Fiche.
- Tests :
  - `back/src/test/java/fr/corpusmots/fiches/service/ExportWordTest.java` et `ExportPowerPointTest.java` (géométrie, texte, bordures, Modèles existants inchangés) ;
  - `FichesTest.java` (composition) ;
  - `api/FichesResourceTest.java` (contrat, `400`, nombre de pages, tableaux et diapositives).

## Tasks & Acceptance

**Execution:**
- [x] `ModeleFiche.java`, `ExportFicheCommande.java`, `ExportFicheDto.java`, `ApercuFicheDto.java` et `FichesResource.java` : Modèle et consigne au contrat.
- [x] `Fiches.java` : validation et transmission de la consigne.
- [x] `ExportWord.java` et `ExportWordTest.java` : bandeau et grille réduite.
- [x] `ExportPowerPoint.java` et `ExportPowerPointTest.java` : diapositive d'activité.
- [x] `FichesTest.java` et `FichesResourceTest.java` : une vérification par ligne de la matrice.
- [x] Régénérer `front/openapi/`.

**Acceptance Criteria:**
- Given une consigne de 200 caractères, 8 cartes par page et un titre long, when on exporte en Word, then chaque page reste une page : bandeau et grille tiennent sous les réserves du titre et du pied.
- Given toutes les cellules d'une diapositive d'activité, when on mesure leurs ancres, then elles restent dans la diapositive, sous la boîte de consigne, sans se chevaucher.
- Given `./mvnw verify`, when il tourne, then tout est vert.

## Spec Change Log

## Review Triage Log

- 2026-12-07, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - medium, patch :
    - en PowerPoint, une consigne de 200 caractères (capitales) débordait de sa boîte de hauteur fixe sur la grille : taille de la consigne réduite pour tenir, 20 pt au plus ;
    - en Word, le bandeau réservé à 2 000 twips grandissait avec une consigne longue et poussait la grille sur une page de plus : réserve calculée d'après la longueur de la consigne.
  - low, patch :
    - taille de 20 pt des cartes Word plus vérifiée depuis que la grille lit `mise.tailleLigne()` ;
    - nettoyage de la consigne limité à `\r\n\t` ;
    - longueur validée pour tout Modèle (règle de la spec), désormais écrite et testée ;
    - repli silencieux de `GrilleActivite` ;
    - pas de cas avec 4 Écritures ni de mot long pour la géométrie PowerPoint ;
    - constantes recopiées en dur dans les tests ;
    - Javadoc trop longue ou ambiguë ;
    - grilles Word et PowerPoint différentes, non écrites (l'Aperçu A4 suit Word).
  - reject :
    - `front/openapi/` et docs hors du diff : exclus exprès, la dérive est vérifiée par `verify` ;
    - `maxLength` compté après `strip()` : même convention que le titre ;
    - code d'erreur distinct pour la consigne : le champ du front limitera la saisie (partie 4) ;
    - bandeau agrandi après coup dans Word : choix d'`AT_LEAST`, voulu ;
    - plancher d'Image à 400 twips avec des crédits très longs : déjà inscrit dans `deferred-work.md` (revue 4.3 partie 1).

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: vert, `front/openapi/` sans écart.
- `cd front && npm test -- --watch=false && npm run build` -- expected: vert (le client généré change).

**Manual checks (if no CLI):**
- Ouvrir un .docx d'activité dans Word : le bandeau est modifiable et chaque page reste sur une page. Ouvrir le .pptx : la consigne est en haut de chaque diapositive de page.
