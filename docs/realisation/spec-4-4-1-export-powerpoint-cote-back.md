---
title: 'Story 4.4 partie 1 : export PowerPoint, côté back'
type: 'feature'
created: '2026-12-04'
status: 'done'
baseline_commit: '16e83fb6a2edf55836cda2999d6af1322c47abe4'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** une Fiche ne s'exporte qu'en Word. Pour la projeter en classe, l'enseignant doit tout remonter dans PowerPoint (FR-29, NFR-2).

**Approche :**
- **Route :** `POST /api/fiches/export-powerpoint` reçoit le même `ExportFicheDto` que l'export Word.
- **Fichier :** un .pptx éditable, généré par Apache POI (XSLF) en une requête synchrone et jamais stocké.

Décisions de Paul (2026-12-04) :
- **Format (1a) :** diapositives 16:9 (33,867 × 19,05 cm).
- **Titre (2a) :** une diapositive de titre en tête, avec le titre seul ; aucune si le titre est vide.
- **Découpage (3a) :** cette partie couvre le back ; la partie 2 (front : bouton, vignette des crédits) est inscrite dans `deferred-work.md`.

Contenu du .pptx, modèle « cartes » :
- une diapositive par carte retenue, dans l'ordre de l'Aperçu ; `cartesParPage` est sans effet ;
- sur chaque diapositive, l'Image (fichier `GRANDE`, proportions gardées, jamais agrandie au-delà de sa taille native), puis une zone de texte par Écriture, avec la police et le texte de l'Aperçu ;
- « Sans texte » : l'Image seule ;
- cadre vide et légende « image supprimée » : comme en Word ;
- une diapositive finale « Crédits », avec les mentions de `CreditsFiche`, sans recalcul. Elle est toujours présente, avec « Aucune mention. » si la liste est vide.

Polices : Andika et Playwrite FR Moderne (OFL) sont intégrées au .pptx comme au .docx, puisque l'epic exige qu'une police s'affiche sur un autre poste. Arial est nommée sans être intégrée.

## Boundaries & Constraints

**Toujours :**
- La composition (tri, exclusions, cartes), les crédits et le texte des Écritures viennent de `Fiches.composer`, `CreditsFiche` et `EcrituresFiche`, partagés avec Word et jamais recopiés.
- Mêmes validations et erreurs que l'export Word : RFC 9457 avec un `code` stable ; 404 pour la Préparation d'un collègue.
- Octets lus seulement par `FichiersImages.lire(…, GRANDE)`. Aucune Image filtrée dans `fiches`.
- Aucune ressource réseau à l'exécution. Contrat régénéré et versionné (`front/openapi/`).

**Jamais :**
- pas de front ;
- pas d'autres Modèles (4.5), pas d'historique (4.7), aucune migration ;
- aucun changement du .docx produit ni des crédits.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Export nominal | Préparation de 3 Mots illustrés (ARASAAC, photo, album), titre « Le loup », Script et Cursive, 4 cartes par page | 200, type `application/vnd.openxmlformats-officedocument.presentationml.presentation`, `Content-Disposition` `Le loup.pptx` ; relu par POI : diapositives 16:9, titre, 3 cartes, crédits (5 diapositives) ; 3 images ; 2 zones de texte par carte ; mentions identiques à `credits` de l'Aperçu |
| Cartes par page sans effet | même Fiche, 1 puis 8 cartes par page | même nombre de diapositives |
| Titre vide | `titre` vide ou nul | pas de diapositive de titre ; fichier `fiche.pptx` |
| Polices | export avec Cursive ; sans Cursive | Andika et Playwrite FR Moderne intégrées et relues par `XSLFFontInfo.getFonts` ; Playwrite absente sans Cursive ; Arial jamais intégrée |
| Sans texte, capitales, article | `[]` ; `["capitales"]` avec article, « l'arbre » | aucune zone de texte de Mot ; « L'ARBRE » |
| Cadre vide | Mot à illustrer ; fichier illisible ; Image `supprimee` (test sans base) | cadre bordé sans image ; légende « image supprimée » pour la seule Image supprimée ; export réussi |
| Mot exclu | `motsExclus` contient un Mot illustré | ni sa diapositive ni sa mention |
| Aucune carte | tous les Mots exclus | 200 ; titre et crédits « Aucune mention. » seulement |
| Invalide | tri, cartes par page ou Écriture inconnus ; titre de plus de 200 caractères ; `afficherArticle` absent | 400 `requete.invalide` |
| Préparation absente ou d'un autre | id inconnu ou d'un collègue | 404 |
| Volume | 30 Mots illustrés | réponse en moins de 10 s (test) |

</frozen-after-approval>

## Code Map

- `back/src/main/java/fr/corpusmots/fiches/service/Fiches.java` :
  - `exporterWord` (l. 100-127) contient les validations, `apercu`, la lecture des fichiers et le nom de fichier. Les mettre en commun avec `exporterPowerPoint`, sans changer le comportement Word ;
  - `nomFichier` est inchangé : l'extension `.pptx` est ajoutée par l'appelant.
- `back/src/main/java/fr/corpusmots/fiches/service/ExportWord.java` : les constantes de polices et de légende (l. 75-80), `police(EcritureFiche)` (l. 410), `nettoyer` (l. 427) et `dimensions` (l. 432) passent dans une classe commune du paquetage (par exemple `MiseEnFormeFiche`). `ExportWordTest` doit rester vert sans modification d'attente.
- Nouveau `ExportPowerPoint.java` (+ `ExportPowerPointTest`), avec `generer(Contenu)` sur le modèle d'`ExportWord` :
  - API XSLF de POI 5.5.1 (`XMLSlideShow`, `setPageSize`, `XSLFPictureShape`, `XSLFTextBox`, `XSLFAutoShape` pour le cadre) ;
  - le jar est poi-ooxml-lite : vérifier que chaque classe CT utilisée y figure.
  - Polices : `XSLFFontInfo.addFontToSlideShow(XMLSlideShow, InputStream)` attend une police au format EOT (`fntdata`), alors que les ressources sont des TTF (`back/src/main/resources/polices/`). Construire un en-tête EOT sans compression devant le TTF (spécification W3C EOT), ou trouver mieux, et noter le choix dans Implementation Notes.
  - **Si POI ne permet pas d'obtenir une police intégrée que PowerPoint lit, s'arrêter et le signaler**, plutôt que de livrer sans police.
- `FichierFicheVue.java` : ajouter `TYPE_PPTX`.
- `back/src/main/java/fr/corpusmots/fiches/api/FichesResource.java` : `exporterWord` (l. 57-90) sert de modèle pour `exporterPowerPoint`, `@Path("/export-powerpoint")`, `operationId` `exporterFichePowerPoint`. `contentDisposition` (l. 93) est partagé.
- `back/src/test/java/fr/corpusmots/fiches/api/FichesResourceTest.java` : réutiliser les données de test de l'export Word et relire le .pptx par POI.

## Tasks & Acceptance

**Execution:**
- [x] `fiches/service/MiseEnFormeFiche.java` (ou nom équivalent), `ExportWord.java` : partage des constantes et fonctions, sans changement de rendu.
- [x] `fiches/service/ExportPowerPoint.java` (+ test unitaire) : diapositives 16:9, titre, cartes, textes, polices intégrées, cadre vide, légende, crédits.
- [x] `Fiches.java`, `FichierFicheVue.java`, `FichesResource.java` (+ `FichesResourceTest`) : route et chaque ligne de la matrice, avec relecture du .pptx par POI.
- [x] `front/openapi/` : `./mvnw package -DskipTests`, puis versionner.

**Acceptance Criteria:**
- Given le .pptx exporté, when il est ouvert dans PowerPoint sur un poste sans Andika ni Playwrite, then textes et images sont modifiables et les polices s'affichent. Vérification manuelle.
- Given `./mvnw verify`, when il tourne, then tout est vert, ArchUnit compris.

## Implementation Notes

- **Polices (EOT).** `ExportPowerPoint.eot` met devant chaque TTF un en-tête EOT version 0x00020002 sans compression MTX, sans XOR ni sous-ensemble (`Flags` = 0). Les champs viennent des tables `OS/2`, `head` et `name` de la police. Les champs de la version 2.2 reprennent ce qu'écrit PowerPoint (relevé sur un .pptx enregistré par PowerPoint 16.0.20625) : racine vide, somme de contrôle `0x50475342`, page de code 1252, ni signature ni EUDC. L'octet `Charset` vaut 0 : c'est la valeur lue à l'octet 0x1A du `font1.fntdata` d'Andika qu'a enregistré PowerPoint (`ref-andika.pptx`), et non le DEFAULT_CHARSET (1) suggéré par la soumission W3C. `XSLFFontInfo.addFontToSlideShow` écrit `ppt/fonts/fontN.fntdata` et la liste `p:embeddedFontLst`. `saveSubsetFonts` est remis à `false` : sinon, un enregistrement dans PowerPoint ne garderait que les caractères déjà utilisés.
- **Vérification dans PowerPoint (ce poste, sans Andika ni Playwrite installées).** PowerPoint ouvre le fichier sans réparation et compte les deux polices comme intégrées (`Fonts(i).Embedded`). En export PDF, PowerPoint embarque la police Andika lue dans le .pptx : Andika est donc chargée depuis notre EOT. Playwrite FR Moderne reste à confirmer à l'œil : c'est une police variable (`wght`), et l'export PDF de PowerPoint la remplace par Calibri même quand elle est installée. L'export PNG n'utilise jamais une police intégrée, même dans un fichier enregistré par PowerPoint : il ne prouve rien.
- **Taille des lignes.** min(60 pt, 30 % de la hauteur ÷ (n Écritures × 1,2)), arrondi au point inférieur, puis réduite au besoin pour que la ligne la plus longue de la Fiche tienne sur la largeur (estimation à 0,6 em par caractère, 0,75 em pour les capitales et la cursive), 12 pt au moins. Le titre est en `normAutofit` : PowerPoint réduit un titre trop long. Résultat : 60 pt pour 1 ou 2 Écritures, 45 pt pour 3, 33 pt pour 4.
- **Cadre vide.** Rectangle 4:3 bordé de 0,75 pt gris `707070`, sans fond, centré dans la zone de l'Image. La légende « image supprimée » est le texte de la forme (Andika 24 pt). Un fichier illisible ou refusé (ni PNG ni JPEG) donne le cadre sans légende, comme en Word.
- **Partage avec Word.** `MiseEnFormeFiche` reprend les polices, la liste des polices OFL intégrées (et leurs octets), `police`, `nettoyer` et `dimensions`. `Fiches.preparerExport` regroupe validations, Aperçu et lecture des fichiers. `FichesResource.commande` et `fichier` sont partagés par les deux routes. Le .docx produit est inchangé (`ExportWordTest` et les tests Word de `FichesResourceTest` sont passés sans modification).

## Spec Change Log

- 2026-12-04 — Portée (décision de Paul, 3a). La story 4.4 est découpée : cette partie (back) et la partie 2 (front), inscrite dans `deferred-work.md`. Les décisions 1a (16:9) et 2a (diapositive de titre) sont consignées dans l'Intent.

## Review Triage Log

- 2026-12-04, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - medium, patch :
    - largeur estimée à 0,6 em, trop étroite pour les Capitales et la Cursive : un mot long passait à la ligne dans une zone d'une ligne et chevauchait l'Écriture suivante. Facteur plus large pour ces Écritures, et tests de la réduction en largeur et du plancher de 12 pt (VG).
    - test des 30 Mots avec 30 images identiques, que POI stocke une seule fois : il ne mesurait pas le coût réel. Images distinctes.
  - low, patch :
    - titre long sans réduction automatique, qui pouvait sortir de la diapositive ;
    - octet `Charset` de l'en-tête EOT aligné sur la valeur écrite par PowerPoint, avec l'en-tête d'Andika testé ;
    - `saveSubsetFonts` non vérifié (VG) ;
    - test « image refusée par POI » renommé : il ne couvre que le format ni PNG ni JPEG ;
    - type `.pptx` recopié dans un test ;
    - Javadoc mal coupée.
  - medium non vérifié, defer (`deferred-work.md`) : affichage dans PowerPoint de Playwrite FR Moderne, police variable intégrée en EOT.
  - reject :
    - Image jamais agrandie au-delà de sa taille native, donc petite à la projection : règle de l'Intent figée ; point soumis à Paul.
    - Titre fait seulement de caractères de contrôle : saisie absurde.
    - Partie d'image orpheline si `createPicture` échoue après `addPicture` : improbable et sans effet visible.
    - `typeMime` nul : `FichierImageVue` en porte toujours un.
    - Critère « autre Modèle, une page par diapositive » : l'epic le confie à 4.5, qui étend les Modèles aux deux formats.
    - Texte alternatif et noms des formes, polices du thème restées en Calibri, tests de la mise en page vierge et de `fr-FR` : améliorations sans défaut constaté.
    - Réponses 400 et 404 absentes du contrat : même forme que la route Word ; le front lit le `code` du corps.
    - Diff de revue sans `front/openapi` : exclu exprès, vérifié à part.

## Design Notes

**Carte :** l'Image occupe le haut de la diapositive, centrée, dans les marges de 0,6 cm. Les lignes d'Écriture sont centrées dessous et prennent au plus 30 % de la hauteur. Leur taille est de 60 pt au plus, réduite pour que quatre Écritures tiennent, et la même pour toutes les lignes de la Fiche. La légende « image supprimée » est en 24 pt. Tout reste ajustable dans PowerPoint.

**Titre et crédits :** le titre est centré, en Andika 54 pt. La diapositive de crédits porte le titre « Crédits » en Andika 32 pt, puis les mentions à la suite en 18 pt (réduites si elles débordent).

Décisions pour la partie 2 (front), à reprendre dans sa spec :
- bouton tonal « Exporter en PowerPoint » à côté d'« Exporter en Word » (bouton plein), en tête des Réglages ;
- `exporter()` généralisé par format : un seul export à la fois, tous formats confondus ; « Réessayer » relance le format qui a échoué ; nom par défaut `fiche.pptx` ; annonce « Fiche PowerPoint téléchargée. » ;
- vignette 16:9 de la diapositive de crédits sous les pages de l'Aperçu, nommée « Diapositive de crédits (PowerPoint) » ;
- matrice front : page quittée ou Préparation changée, échec puis « Réessayer », clic Word puis PowerPoint et double clic.

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: vert, `front/openapi/` régénéré.

**Manual checks (if no CLI):**
- Ouvrir un .pptx exporté dans PowerPoint, sur un poste sans les polices : diapositive de titre, une carte par diapositive, polices affichées, diapositive de crédits finale.
