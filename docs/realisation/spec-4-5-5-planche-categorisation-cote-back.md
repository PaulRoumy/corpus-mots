---
title: 'Story 4.5 partie 5 : Modèle « planche de catégorisation », côté back'
type: 'feature'
created: '2026-12-07'
status: 'done'
baseline_commit: '70ee2be70a2dffeb7566e00178d3de2e77190f4a'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** une Fiche ne montre qu'une Image par Mot, celle que la Préparation a liée. La planche de catégorisation (FR-27) doit réunir plusieurs représentations d'un même Mot, pour le tri en GS : « plusieurs Images par Sens quand il en existe plusieurs de `proposable` ou liées ».

**Approche :** ajouter le Modèle `planche` à l'Aperçu et aux deux exports. Pour ce Modèle, chaque carte porte, en plus de son Image liée, d'autres Images `proposable` du Sens retenu, que `vocabulaire.service` lit en une fois. Le front fera l'objet d'une partie 6.

Décisions de Paul (2026-12-07) :
- **Rangées :** une rangée par Mot, 4 rangées par page. La rangée commence par le Mot dans les Écritures choisies, puis ses Images : la liée d'abord, puis les autres `proposable` du même Sens, dans le classement de la détection (FR-9).
- **Nombre d'Images :** au plus 4 par rangée.
- **Texte :** aucun texte sous les Images.
- **Découpage :** back d'abord, front ensuite.

Décisions de l'agent, dans ce cadre :
- **Sans Image liée :** un Mot sans Image liée prend quand même ses Images `proposable` du Sens retenu.
- **Sans Sens retenu :** un Mot sans Sens retenu garde seulement son Image liée.
- **Aucune Image :** une rangée sans aucune Image montre le cadre vide habituel (« à illustrer » ou « image supprimée »).
- **Retrait :** on retire un Mot entier, pas une Image.
- **Cartes par page :** le réglage est sans effet.

## Boundaries & Constraints

**Toujours :**
- **Visibilité (AD-2) :** seul `VisibiliteImages` décide de ce qui est proposable, et le classement FR-9 est celui de `DetectionMots`. `fiches` ne filtre aucune Image.
- **Échanges entre modules (AD-16) :** uniquement par des `*Vue`. Fichiers lus par `FichiersImages.lire`, crédits par `Images.cartesIdentite` et `CreditsFiche`, pour **toutes** les Images de la planche.
- **Une Image, une fois :** une Image ne figure qu'une fois par rangée. L'Image liée n'est pas répétée parmi les autres.
- **Coût :** les autres Images ne sont lues que pour le Modèle `planche`, avec une seule lecture pour tous les Sens de la Fiche.
- **Contrat :** régénéré, `front/openapi/` versionné.
- **Modèles existants :** `cartes`, `liste` et `activite` ne changent pas.

**Jamais :**
- aucune écriture : pas de lien d'Image, pas de changement d'`etat` ;
- aucun changement du front hors `front/openapi/`.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Rangée complète | Mot avec Image liée, Sens retenu portant 5 autres Images `proposable` | `image` = la liée ; `autresImages` = les 3 premières des autres, dans l'ordre FR-9 |
| Sans Image liée | Mot sans lien, 2 `proposable` dans son Sens | `image` nul, `cadreVide` posé ; `autresImages` = les 2. La rangée montre les 2 Images, sans cadre vide |
| Rien à montrer | Mot sans lien ni `proposable` | `autresImages` vide ; cadre vide « à illustrer » |
| Visibilité | Sens avec une Image privée d'un collègue, une abandonnée, une versée | seule la versée figure |
| Image liée non proposable | Image liée privée d'un collègue (lien qui la rend consultable) | elle reste `image` ; elle n'entre jamais dans `autresImages` |
| Pages | `planche`, 6 Mots | 2 pages : 4 rangées puis 2 |
| Autres Modèles | `cartes`, `liste` et `activite` | `autresImages` vide ; aucune lecture d'autres Images |
| Word | `planche`, 2 pages | par page, un tableau de 4 rangées au plus ; colonne du Mot, puis 4 colonnes d'Image ; aucun texte sous les Images ; crédits de toutes les Images en pied |
| PowerPoint | `planche`, 6 Mots, titre | titre, 2 diapositives de rangées, crédits : 4 diapositives |
| Crédits | `planche` avec des autres Images ARASAAC | la mention ARASAAC figure même si aucune Image liée n'est ARASAAC |
| Cas front | — | Ne s'applique pas : aucun front dans cette partie. |

</frozen-after-approval>

## Code Map

- `back/src/main/java/fr/corpusmots/vocabulaire/service/DetectionMots.java` :
  - nouvelle lecture `Map<UUID, List<ImageVue>> imagesProposablesParSens(Collection<UUID> sensIds, UUID albumId, Section section, int max)` ;
  - elle réutilise `images.deSensAvecSections`, `visibilite.proposable` et `classement(section, lieesHorsAlbum, enseignant)`, comme `detectes` (l. 165-190) ;
  - les vues sont construites par `Images.vue(image, enseignantId, visibilite)` (`Images.java:725`) ;
  - lecture seule ; carte vide sans enseignant.
- `fiches/service/ModeleFiche.java` : ajouter `PLANCHE` (valeur `planche`). `Fiches.LIGNES_PAR_PAGE_PLANCHE = 4`, `IMAGES_PAR_RANGEE_PLANCHE = 4`.
- `fiches/service/CarteFicheVue.java` et `fiches/api/CarteFicheDto.java` : ajouter `List<ImageVue> autresImages` / `List<FicheImageDto> autresImages` (`required`, vide hors planche, au plus 3 avec une Image liée, au plus 4 sans).
- `fiches/service/Fiches.java` :
  - `apercu` (l. 93) : pour `PLANCHE`, appeler la nouvelle lecture avec les `sensId` non nuls des `MotPreparationVue`, et `albumId` et `section` de la `PreparationVue` ;
  - `carte` (l. 272) remplit `autresImages`, sans l'Image liée et en gardant au plus 4 Images en tout ;
  - `composer` (l. 250) compte 4 Mots par page pour `PLANCHE` ;
  - `imagesDesCartes` (l. 215) inclut `autresImages`, ce qui étend les crédits et la lecture des fichiers ;
  - les Javadocs sont mises à jour.
- `fiches/api/ApercuFicheDto.java` et `ExportFicheDto.java` : ajouter `planche` à l'`enumeration` de `modele` ; `cartesParPage` reste sans effet.
- `fiches/service/ExportWord.java` :
  - branche `PLANCHE` : un tableau par page, une rangée par Mot (4 au plus), 5 colonnes : Mot (25 %) puis 4 cellules d'Image carrées ;
  - les Images et le cadre vide réutilisent `image(...)` et `encadrer` ; les lignes d'Écriture reprennent la règle de taille de la liste (`MiseEnFormeFiche.plusLongueLigne`, plancher de 12 pt) ;
  - hauteur des rangées : comme `miseListe`, avec 4 rangées par page.
- `fiches/service/ExportPowerPoint.java` : une diapositive par page, 4 rangées de même hauteur sur `HAUTEUR_UTILE`, la colonne du Mot puis 4 zones d'Image carrées, et une seule taille de texte pour toute la Fiche (`tailleLigne`).
- `fiches/api/FichesResource.java` : description des exports mise à jour.
- Tests :
  - `DetectionMots` n'a pas de test unitaire : il est couvert par des `@QuarkusTest` de ressources (`preparations/api/ChoixImagePreparationResourceTest.java`). La nouvelle lecture se teste à travers `FichesResourceTest` (visibilité, classement, `max`, Sens multiples), avec les données préparées comme dans ces tests ;
  - `fiches/service/FichesTest.java`, `ExportWordTest.java` et `ExportPowerPointTest.java` ;
  - `fiches/api/FichesResourceTest.java` (une ligne de la matrice par test, crédits compris).
- Ne pas changer : `VisibiliteImages`, `Usages`, les liens.

## Tasks & Acceptance

**Execution:**
- [x] `DetectionMots.java` : lecture des Images proposables par Sens.
- [x] `ModeleFiche.java`, `CarteFicheVue.java`, `CarteFicheDto.java`, les DTO et `FichesResource.java` : contrat.
- [x] `Fiches.java` et `FichesTest.java` : composition, autres Images, crédits et fichiers.
- [x] `ExportWord.java` et `ExportWordTest.java` : tableau de planche.
- [x] `ExportPowerPoint.java` et `ExportPowerPointTest.java` : diapositive de planche.
- [x] `FichesResourceTest.java` : matrice ; puis régénérer `front/openapi/`.

**Acceptance Criteria:**
- Given 4 rangées de 4 Images, un titre long, 4 Écritures et 2 crédits, when on exporte en Word, then chaque page reste une page.
- Given les ancres d'une diapositive de planche, when on les mesure, then toutes restent dans la diapositive sans se chevaucher.
- Given `./mvnw verify` (ArchUnit compris), when il tourne, then tout est vert.

## Spec Change Log

- 2026-12-07 : le Code Map (non figé) rendait `autresImages` `required`. Le client généré rend alors le champ obligatoire et casse 4 jeux de données de tests du front, alors que « Jamais » interdit tout changement du front hors `front/openapi/`. Le champ est donc publié sans `required`, toujours présent, liste vide hors planche. La partie 6 le rendra `required` en complétant ces jeux de données. Choix de l'agent d'implémentation, retenu au contrôle.

## Review Triage Log

- 2026-12-07, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - low, patch :
    - rangée sans Image liée mais avec d'autres Images jamais exportée en test ;
    - déduplication de l'Image liée non isolée quand elle sort des 4 premières ;
    - branche « Sans texte » de la planche Word non testée ;
    - forme longue débordant de la colonne du Mot en PowerPoint ;
    - descriptions du contrat (`ApercuFicheResultatDto`, `CarteFicheDto.forme`) restées « cartes » ;
    - résumé de l'export PowerPoint ambigu ;
    - « carte » pour une Map, lignes trop longues ;
    - Javadoc des cellules vides inexacte pour un fichier illisible.
  - reject :
    - Image liée supprimée sans légende quand d'autres Images remplissent la rangée : règle de la matrice (« sans cadre vide ») ; elle reste comptée dans `nombreImagesSupprimees`, que le front annonce ;
    - pas de marque « à illustrer » quand les autres Images prennent la première case : même règle ;
    - `cartesParPage` toujours obligatoire et validé : même convention que la liste, écrite « sans effet » ;
    - coût de lecture (jusqu'à 4 Images par Mot) : borné par le Modèle, lecture en une requête par Sens ;
    - preuve qu'aucune lecture n'a lieu hors planche : vérifiée à la relecture (appel sous `if PLANCHE`) ;
    - rangée Word agrandie par un mot très long au plancher de 12 pt : même limite que la liste, acceptée en partie 1.

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: vert, `front/openapi/` sans écart.
- `cd front && npm test -- --watch=false && npm run build` -- expected: vert (client régénéré).

**Manual checks (if no CLI):**
- Ouvrir un .docx et un .pptx de planche : une rangée par Mot, Images sans texte, crédits complets.
