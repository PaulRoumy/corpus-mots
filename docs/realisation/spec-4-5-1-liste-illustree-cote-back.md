---
title: 'Story 4.5 partie 1 : Modèle « liste illustrée », côté back'
type: 'feature'
created: '2026-12-04'
status: 'done'
baseline_commit: 'b0bc2d1893d981223beca24693a5395135293b23'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** une Fiche ne connaît qu'un Modèle, « cartes ». L'enseignant ne peut pas produire de support d'atelier pour l'ATSEM, avec plusieurs Mots illustrés par page (FR-27).

**Approche :** les réglages de l'Aperçu et des deux exports reçoivent un `modele` facultatif (`cartes` ou `liste`). En son absence, `modele` vaut `cartes`, pour que le front actuel continue de fonctionner jusqu'à la partie 2. La liste illustrée a sa propre composition, respectée par l'Aperçu, le .docx et le .pptx, avec les mêmes Écritures, le même titre et les mêmes crédits. Le Modèle « cartes » ne change pas.

Décisions de Paul (2026-12-04) :
- découpage de la story 4.5 par Modèle : la fiche d'activité et la planche de catégorisation sont inscrites dans `deferred-work.md` ;
- **mise en page (1a)** : une ligne par Mot, une petite Image à gauche et les Écritures à droite, alignées ;
- **nombre de Mots (2a)** : fixe, 8 lignes par page. `cartesParPage` reste validé mais sans effet sur la liste ;
- **découpage (3a)** : cette partie couvre le back. La partie 2 (front : puces « Modèle », Aperçu de la liste) est inscrite dans `deferred-work.md`.

Contenu d'une liste illustrée :
- **pages** de 8 Mots au plus, dans l'ordre du tri. Les pages de l'Aperçu (`pages`, `numero`, `cartes`) gardent leur forme : une carte par ligne ;
- **.docx** : A4 portrait, titre en tête de la première page, puis pour chaque page un tableau éditable de 8 rangées au plus et 2 colonnes (Image, Écritures). Crédits en pied de page ;
- **.pptx** : une diapositive 16:9 par page, précédée de la diapositive de titre et suivie de la diapositive de crédits (comme en 4.4). Les 8 lignes sont réparties en 2 colonnes de 4 ;
- cadre vide, légende « image supprimée » et « Sans texte » (Image seule) : comme pour les cartes.

## Boundaries & Constraints

**Toujours :**
- Un seul calcul de composition (`Fiches.composer`), de crédits (`CreditsFiche`) et d'Écritures (`EcrituresFiche`), partagé par l'Aperçu et les deux exports.
- Erreurs RFC 9457 : un `modele` inconnu donne `400 requete.invalide`.
- Contrat régénéré et versionné.
- Visibilité des Images inchangée. Octets lus seulement par `FichiersImages.lire(…, GRANDE)`.

**Jamais :**
- pas de front ;
- pas d'autres Modèles, pas d'historique, aucune migration ;
- le .docx, le .pptx et l'Aperçu du Modèle « cartes » ne changent pas.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Défaut | Aperçu ou export sans `modele` | même résultat qu'avec `modele: "cartes"` (tests existants inchangés) |
| Aperçu de liste | 10 Mots, `modele: "liste"`, 4 cartes par page | 2 pages de 8 et 2 cartes, dans l'ordre du tri ; mêmes `credits` que pour les cartes |
| Cartes par page sans effet | liste avec 1, puis 8 cartes par page | mêmes pages |
| Word, liste | 10 Mots illustrés, Script et Cursive, titre | relu par POI : titre ; 2 tableaux de 2 colonnes (8 et 2 rangées) ; 10 images ; Écritures dans la colonne de droite, une ligne par Écriture, dans leur police ; crédits en pied de page |
| PowerPoint, liste | même Fiche | diapositives : titre, 2 pages, crédits ; 8 puis 2 images ; une zone de texte par Écriture et par Mot |
| Sans texte, capitales, article | liste, `[]` ; `["capitales"]` avec article sur « l'arbre » | Images seules ; « L'ARBRE » |
| Cadre vide | liste avec un Mot à illustrer et un fichier illisible | cadre bordé sans image à leur ligne ; export réussi |
| Mot exclu | liste, `motsExclus` | ni sa ligne ni sa mention |
| Invalide | `modele: "planche"` ou inconnu | 400 `requete.invalide` |
| Volume | liste de 30 Mots illustrés, chaque format | réponse en moins de 10 s (test) |

</frozen-after-approval>

## Code Map

- `back/src/main/java/fr/corpusmots/fiches/api/ApercuFicheDto.java` et `ExportFicheDto.java` :
  - ajouter `modele` (`@Schema(enumeration = {"cartes", "liste"})`, facultatif) ;
  - `ExportFicheDto` reprend les champs de l'Aperçu : vérifier comment `FichesResource.commande` les recopie.
- `back/src/main/java/fr/corpusmots/fiches/service/` :
  - nouvelle énumération `ModeleFiche` (`CARTES`, `LISTE`), avec sa conversion depuis le texte du DTO, sur le modèle de `TriFiche` et de sa conversion dans `FichesResource.tri` ;
  - `ApercuFicheCommande` : ajouter `modele`, et mettre à jour ses appelants et ses tests ;
  - `Fiches.composer` : la taille des pages vaut `cartesParPage` pour les cartes, `LIGNES_PAR_PAGE_LISTE = 8` pour la liste ;
  - `Fiches.preparerExport` : transmettre le Modèle aux deux exports.
- `ExportWord.java` :
  - `mise` (l. 169-170) et `grille` restent ceux des cartes ;
  - ajouter une branche liste : tableau de 2 colonnes, hauteur de rangée = hauteur utile ÷ 8 (moins les réserves du titre et du pied), Image à gauche réduite pour tenir dans un carré de cette hauteur ;
  - reprendre `image`, `placerImage`, `lignes` et les réserves existantes, sans les recopier.
- `ExportPowerPoint.java` :
  - `generer` (l. 110) aplatit les pages en cartes, ce qui reste le chemin des cartes ;
  - ajouter une branche liste, une diapositive par page : 2 colonnes de 4 lignes, une petite Image puis les zones de texte à droite ;
  - reprendre `tailleLigne`, `placerImage`, le cadre vide et les polices.
- Tests :
  - `FichesResourceTest` : chaque ligne de la matrice, par relecture POI ;
  - `ExportWordTest` et `ExportPowerPointTest` : la mise en page de la liste ;
  - `FichesTest` : le découpage en pages.
- Front : seules les données de test qui construisent `ApercuFicheDto` ou `ExportFicheDto`, si le contrat régénéré l'exige.

## Tasks & Acceptance

**Execution:**
- [x] `fiches/service/ModeleFiche.java`, `ApercuFicheCommande.java`, `Fiches.java` (+ `FichesTest`) : Modèle, pages de 8 pour la liste.
- [x] `fiches/service/ExportWord.java` (+ test) : tableau de liste.
- [x] `fiches/service/ExportPowerPoint.java` (+ test) : diapositives de liste.
- [x] `fiches/api/ApercuFicheDto.java`, `ExportFicheDto.java`, `FichesResource.java` (+ `FichesResourceTest`) : chaque ligne de la matrice.
- [x] `front/openapi/` : `./mvnw package -DskipTests`, puis versionner ; le front compile toujours (`npm run build`).

**Acceptance Criteria:**
- Given une liste exportée, when elle est ouverte dans Word et dans PowerPoint, then ses tableaux, textes et images sont modifiables. Vérification manuelle.
- Given `./mvnw verify` et `cd front && npm test -- --watch=false && npm run build`, when ils tournent, then tout est vert.

## Implementation Notes

- `ModeleFiche` (`CARTES`, `LISTE`) ; `ApercuFicheCommande` reçoit `modele` (après `tri`), `null` devenant `CARTES` dans son constructeur compact. `FichesResource.modele` : champ absent → `cartes`, toute autre valeur que `cartes` ou `liste` (y compris `""` ou `LISTE`) → `400 requete.invalide`.
- `Fiches.composer` prend le Modèle : pages de `cartesParPage` pour les cartes, de `LIGNES_PAR_PAGE_LISTE = 8` pour la liste. `cartesParPage` reste validé (1, 2, 4, 6 ou 8) pour les deux Modèles.
- `ExportWord` : `image`/`placerImage` prennent désormais une largeur et une hauteur de cellule au lieu de `Mise`, `lignes` un alignement, un alignement vertical et une taille, `preparerTableau` les largeurs de colonnes ; les cartes passent les mêmes valeurs qu'avant. Liste : colonnes à 30 % / 70 % de la largeur des cellules, rangées « au moins » de la hauteur utile ÷ 8 (moins réserves du titre, du pied et de sécurité), Image dans un carré de cette hauteur, lignes de 20 pt réduites (12 pt au moins) pour tenir dans la rangée.
- Sans texte, le tableau de liste garde ses 2 colonnes, celle de droite vide (place pour écrire à la main) : choix d'implémentation, à confirmer en partie 2.
- `ExportPowerPoint` : liste remplie colonne de gauche d'abord (lignes 1 à 4, puis 5 à 8) ; `tailleLigne(cartes, contenu, hauteur, largeur)` généralise la règle des cartes ; légende « image supprimée » à 12 pt dans le carré de liste (24 pt pour les cartes, inchangé).
- Rangées Word « au moins » : une forme très longue qui passe à la ligne agrandit sa rangée et peut pousser la dernière rangée sur une page de plus (même compromis que la rangée de texte des cartes).

## Spec Change Log

- 2026-12-04 — Portée (décisions de Paul). La story 4.5 est découpée par Modèle (liste illustrée d'abord), puis la liste en back et front (3a). Mise en page 1a et 8 lignes fixes (2a) consignées dans l'Intent. `modele` est facultatif dans le contrat, avec `cartes` par défaut, pour que le front actuel compile jusqu'à la partie 2.

## Review Triage Log

- 2026-12-04, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - medium, patch : la taille des lignes de la liste en Word ne suivait que la hauteur de la rangée. Une forme longue passait alors à la ligne, la rangée grandissait, et la 8e ligne pouvait déborder sur une page de plus, ce qui cassait l'égalité des pages avec l'Aperçu. La taille est maintenant aussi plafonnée par la largeur de la colonne, avec la même règle que PowerPoint.
  - low, patch :
    - limite de largeur de la liste PowerPoint non testée ;
    - « cartes inchangées » non épinglé (alignement de la cellule de texte Word, légende de 24 pt en PowerPoint) ;
    - règle de hauteur « au moins » des rangées non testée ;
    - image large non testée ;
    - liste de 8 Mots exactement, ou sans aucun Mot, non testée ;
    - descriptions du contrat qui ne parlent que de cartes ;
    - nombres sans nom dans `miseListe` ;
    - Modèle nul non documenté dans `Fiches.apercu`.
  - reject :
    - débordement d'une ligne de liste PowerPoint au-delà de 36 caractères au plancher de 12 pt : forme irréaliste ;
    - page de plus de 8 cartes : impossible, `composer` découpe par 8 ;
    - Modèle non renvoyé par l'Aperçu : le front garde déjà les réglages de la requête affichée (comme `cartesParPage`) ;
    - `cartesParPage` requis pour la liste : décision 2a, et le front l'envoie toujours ;
    - géométrie codée en dur dans les tests, `Contenu` redondant, énumération écrite deux fois, « carré » de Word pas tout à fait carré : sans défaut constaté.

## Design Notes

**Mise en page de la liste, Word :** colonne Image d'environ 30 % de la largeur utile, Écritures alignées à gauche et centrées verticalement dans leur cellule. Taille des lignes : 20 pt, comme les cartes, réduite pour que toutes les Écritures tiennent dans la hauteur d'une rangée (12 pt au moins). La même taille vaut pour toute la Fiche.

**PowerPoint :** chaque colonne fait la moitié de la largeur. Dans une ligne, l'Image occupe un carré de la hauteur de la ligne, suivi des Écritures. La taille du texte suit la même règle que `tailleLigne`, rapportée à la hauteur d'une ligne.

Décisions pour la partie 2 (front), à reprendre dans sa spec :
- puces « Modèle » (« Cartes », « Liste illustrée ») avant les Écritures, `cartes` par défaut ;
- `modele` lu par l'`effect` de l'Aperçu (qui se recharge) et envoyé aux deux exports ;
- « Cartes par page » masqué pour la liste ;
- Aperçu de la liste : une ligne par Mot, petite Image à gauche, Écritures à droite, 8 par page ;
- matrice front : Modèle changé pendant un Aperçu ou un export, échec puis « Réessayer », double clic.

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: vert, `front/openapi/` régénéré.
- `cd front && npm test -- --watch=false && npm run build` -- expected: vert (contrat compatible).

**Manual checks (if no CLI):**
- Ouvrir une liste exportée dans Word et dans PowerPoint : 8 lignes par page, Image à gauche, Écritures à droite, crédits.
