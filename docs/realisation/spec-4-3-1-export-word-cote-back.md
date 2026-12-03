---
title: 'Story 4.3 partie 1 : crédits et export Word, côté back'
type: 'feature'
created: '2026-12-03'
status: 'done'
baseline_commit: 'ba3acb85c1d189677f24210026c67f8018c62b1d'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** une Fiche ne peut être ni imprimée ni retouchée dans Word, et aucune mention de licence n'accompagne ses Images (FR-29, AD-12, AD-20).

**Approche :**
- **Composant de crédits unique** dans `fiches.service`. Il part des Cartes d'identité des Images des cartes retenues, lues par lot dans `vocabulaire` et soumises à `VisibiliteImages`, et produit des mentions ordonnées. L'Aperçu les renvoie (`credits`), et l'export les écrit en pied de page.
- **Route d'export :** `POST /api/fiches/export-word` reçoit les réglages de l'Aperçu, ainsi que `titre`, `ecritures` et `afficherArticle`. Elle renvoie un .docx éditable, généré par Apache POI 5.5.1 (version fixée par la spine) en une requête synchrone et jamais stocké.
- **Décision de Paul (2026-12-03, choix 1a), textes provisoires des crédits, en attendant Q-2 :**
  - ils sont regroupés par licence, dans un seul fichier de textes ;
  - une mention par groupe présent, dans l'ordre de la liste ci-dessous ;
  - les auteurs sont dédoublonnés et triés ;
  - un groupe absent ne produit rien.
  - Mentions par licence :
    - **ARASAAC :** « Pictogrammes : Sergio Palao. Origine : ARASAAC (https://arasaac.org). Propriété : Gobierno de Aragón (Espagne). Licence : CC BY-NC-SA 4.0. » ;
    - **Mulberry :** « Symboles Mulberry (mulberrysymbols.org) : {auteurs}. Licence : CC BY-SA 4.0. » ;
    - **Sclera :** « Pictogrammes Sclera (sclera.be) : {auteurs}. Licence : CC BY-NC 4.0. » ;
    - **Photos personnelles (droits de l'enseignant) :** « Photos : {auteurs}. » ;
    - **Pixabay :** « Images Pixabay : {auteurs}. » ;
    - **Licence autre ou inconnue :** « Autres images : {auteur} ({source}) ; … » ;
    - **Image d'album, une mention par Album :** « Illustrations extraites de « {titre} », {auteur}, {éditeur}. Usage pédagogique. » (éditeur omis s'il est vide) ;
    - **CC0 :** aucune mention.
  - Clause SA : si une Image ARASAAC ou Mulberry est présente, la dernière mention est « Cette fiche est partagée sous la même licence (CC BY-SA ou CC BY-NC-SA). ».
  - Toujours le champ `auteur`, jamais le nom du propriétaire.
- **Décision de Paul (2026-12-03, choix 2a), polices intégrées :** Andika et Playwrite FR Moderne (OFL) sont intégrées au .docx sous forme de polices TrueType masquées (Office Open XML). Arial est nommée, sans être intégrée.
- **Contenu du .docx :**
  - A4 portrait ;
  - le titre en tête de la première page ;
  - pour chaque page de l'Aperçu, une grille de cartes (un tableau éditable) sous un saut de page ;
  - chaque carte contient l'Image (fichier `GRANDE`, réduit pour tenir dans la cellule, proportions gardées), puis une ligne par Écriture, dans la police et au texte de l'Aperçu ;
  - le cadre vide est une cellule bordée, avec la légende « image supprimée » pour une Image supprimée ;
  - les crédits vont en pied de page.
- Découpage décidé par Paul : la partie 2 (front) est inscrite dans `deferred-work.md`.

## Boundaries & Constraints

**Toujours :**
- Modules : `fiches` n'appelle `vocabulaire`, `preparations` et `referentiels` que par leur couche `service`, et par UUID (AD-1).
- Images : aucune Image n'est filtrée dans `fiches` (AD-2). Les octets ne sont lus que par `FichiersImages.lire(…, GRANDE)`.
- Tri, découpage en pages et exclusions sont ceux de `Fiches.composer`, c'est-à-dire de l'Aperçu.
- Erreurs : RFC 9457 avec un `code` stable.
- Contrat : régénérer et versionner `front/openapi/`.
- Écritures : le texte des lignes suit exactement `texteEcriture` du front (`front/src/app/fiches/generation/ecritures-fiche.ts`). La version Java reprend ses cas de test.

**Jamais :**
- pas de front ;
- pas de PowerPoint (4.4) ni d'historique (4.7) ;
- aucun fichier stocké, aucune police ni ressource chargée depuis le réseau à l'exécution ;
- aucune migration.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Export nominal | Préparation de 3 Mots illustrés (ARASAAC, photo, album), 4 cartes par page, Script et Cursive | 200, type `application/vnd.openxmlformats-officedocument.wordprocessingml.document`, `Content-Disposition: attachment` avec le nom du titre ; le .docx se relit par POI : titre, un tableau, 3 images, 6 lignes, pied de page des 3 mentions |
| Polices | export | `word/fonts/` contient Andika et Playwrite FR Moderne ; `fontTable.xml` les déclare intégrées ; `settings.xml` porte `embedTrueTypeFonts` |
| Sans texte, capitales, article | `ecritures: []` ; puis `["capitales"]` avec l'article, sur « l'arbre » | aucune ligne ; « L'ARBRE » |
| Cadre vide | Mot à illustrer ; Image `supprimee` | cellule bordée sans image ; légende « image supprimée » ; aucune mention pour elles |
| Mot exclu | `motsExclus` contient un Mot illustré | ni sa carte ni sa mention |
| Crédits dans l'Aperçu | `POST /apercu` | `credits` donne les mêmes mentions que le pied de page |
| Dédoublonnage, SA | 2 pictogrammes ARASAAC et 1 Mulberry | une mention ARASAAC, une Mulberry, la phrase SA en dernier |
| Propriétaire ≠ auteur | photo d'un collègue dont l'`auteur` vaut « Claire M. » | « Photos : Claire M. », jamais le nom du compte |
| Titre | titre vide, ou caractères interdits dans un nom de fichier | `fiche.docx`, ou nom nettoyé (`filename*` en UTF-8) |
| Invalide | tri, cartes par page ou Écriture inconnus ; titre de plus de 200 caractères | 400 `requete.invalide` |
| Préparation absente ou d'un autre | id inconnu ou d'un collègue | 404, comme l'Aperçu |
| Fichier illisible | `FichiersImages.lire` vide | cadre vide sans légende, export réussi |
| Volume | 30 Mots illustrés | réponse en moins de 10 s (test) |

</frozen-after-approval>

## Code Map

- `back/pom.xml` : ajouter `org.apache.poi:poi-ooxml` 5.5.1 (ARCHITECTURE-SPINE.md l. 268). Vérifier que la construction native ou JVM de Quarkus l'accepte, et noter dans Implementation Notes tout réglage nécessaire.
- Polices, dans `back/src/main/resources/polices/` :
  - les TTF officiels d'Andika (Regular, publication SIL) et de Playwrite FR Moderne (Regular, dépôt google/fonts, `ofl/playwritefrmoderne`), avec leur `OFL.txt` ;
  - noter dans Implementation Notes la version et la source exactes. Ne jamais reprendre une version de mémoire.
  - L'intégration masquée suit ECMA-376 : partie `word/fonts/fontN.odttf`, clé GUID XOR sur les 32 premiers octets, `w:embedRegular` avec `w:fontKey` dans `fontTable.xml`, `w:embedTrueTypeFonts` dans `settings.xml`.
- `back/src/main/java/fr/corpusmots/vocabulaire/service/Images.java` :
  - `carteIdentite(UUID)` (l. 96) traite une seule Image, et `carteIdentite(Image, UUID)` (l. 358) la construit ;
  - ajouter `cartesIdentite(Collection<UUID>)`, qui renvoie une `Map<UUID, CarteIdentiteImageVue>` limitée aux Images `consultable` par l'enseignant courant (`VisibiliteImages`), sans N+1.
  - `CarteIdentiteImageVue` (l. 32) fournit `licence` (énumération `Licence`, l. 12), `auteur`, `source` et `albumOrigine`.
- `back/src/main/java/fr/corpusmots/vocabulaire/service/FichiersImages.java:37` : `lire(imageId, enseignantId, UsageFichierImage.GRANDE)` renvoie `FichierImageVue(octets, typeMime JPEG/PNG, version)`.
- `back/src/main/java/fr/corpusmots/referentiels/service/ReferentielsService.java:436` : `albums(Collection<UUID>)` renvoie `AlbumVue(titre, auteur, editeur…)`, au cas où `albumOrigine` ne suffit pas.
- `back/src/main/java/fr/corpusmots/fiches/service/` :
  - `Fiches.apercu` (l. 51) et `composer` (l. 80), à réutiliser pour l'export ;
  - ajouter les crédits à `ApercuFicheVue` ;
  - nouveaux `CreditsFiche` (calcul pur, testable), `TextesCredits` (les textes provisoires, seul endroit à corriger pour Q-2), `ExportWord` (POI), `EcrituresFiche` (version Java de `texteEcriture`) et `ExportFicheCommande`.
- `back/src/main/java/fr/corpusmots/fiches/api/FichesResource.java` :
  - modèle de réponse binaire dans `vocabulaire/api/ImagesResource.java` (l. 405-424) ;
  - nouveau `ExportFicheDto` (nom unique, ArchUnit `nomsDeDtoUniques`) ;
  - `ApercuFicheResultatDto` reçoit `credits` (`string[]`, requis).
- ArchUnit : les règles sont dans `back/src/test/java/fr/corpusmots/architecture/ReglesArchitecture.java` (l. 75 graphe, l. 107, 126, 151).

## Tasks & Acceptance

**Execution:**
- [x] `back/pom.xml`, `back/src/main/resources/polices/` : POI et polices OFL.
- [x] `vocabulaire/service/Images.java` (+ test) : Cartes d'identité par lot, visibles seulement.
- [x] `fiches/service/TextesCredits.java`, `CreditsFiche.java` (+ test unitaire) : mentions, ordre, dédoublonnage, clause SA.
- [x] `fiches/service/EcrituresFiche.java` (+ test unitaire) : mêmes cas que `ecritures-fiche.spec.ts`.
- [x] `fiches/service/ExportWord.java`, `Fiches.java` : .docx, polices intégrées, pied de page ; crédits dans l'Aperçu.
- [x] `fiches/api/FichesResource.java`, `ExportFicheDto.java`, `ApercuFicheResultatDto.java` (+ `FichesResourceTest`) : chaque ligne de la matrice, avec relecture du .docx par POI.
- [x] `front/openapi/` : `./mvnw package -DskipTests`, puis versionner.

**Acceptance Criteria:**
- Given le .docx exporté, when il est ouvert dans Word, then ses textes, son tableau et ses images sont modifiables, et Andika et la cursive s'affichent sur un poste où elles ne sont pas installées. Vérification manuelle.
- Given `./mvnw verify`, when il tourne, then tout est vert, ArchUnit compris.

## Implementation Notes

- **POI** : `org.apache.poi:poi-ooxml` 5.5.1 (propriété `poi.version`), avec `org.jboss.logmanager:log4j2-jboss-logmanager` (version du BOM Quarkus) pour que les journaux log4j-api de POI passent par JBoss Log Manager. Le back est construit et exécuté en JVM (`back/Containerfile`, `eclipse-temurin:25-jre`) : aucun réglage natif nécessaire. `poi-ooxml-lite` suffit (CTTcBorders, CTSettings, CTTblWidth… y sont) ; `fontTable.xml` est écrit en XML brut, CTFontsList n'étant pas dans le jar lite.
- **Polices** (`back/src/main/resources/polices/`, `*.ttf binary` ajouté à `.gitattributes`) :
  - `andika/Andika-Regular.ttf` et `andika/OFL.txt` : Andika 7.000 (« Version 7.000 » dans la table `name`), archive `Andika-7.000.zip` de la publication `v7.000` de github.com/silnrsi/font-andika (SIL, 2025-06-02). SHA-256 du TTF : `27484fdc98d0d63f90407f8266e28295f6fb16d2b13c5024df0214f17152919a`.
  - `playwrite-fr-moderne/PlaywriteFRModerne-wght.ttf` et `playwrite-fr-moderne/OFL.txt` : `ofl/playwritefrmoderne/PlaywriteFRModerne[wght].ttf` du dépôt google/fonts, commit `e732ff56788d62010c153bf07a209792ef4c4756` (« Version 1.003 », amont TypeTogether/Playwrite v1.003). Le dépôt ne publie qu'une police variable (axe `wght` 100 à 400, instance par défaut « Regular », 400) : c'est elle qui est intégrée. SHA-256 : `8ac2813db7de12935b95e7127c85a92e694b03083be379db7ceb3ac202b0d500`.
  - Les deux ont `fsType = 0` (intégration installable permise). Crochets retirés du nom de fichier.
- **Masquage** : clé = les 16 octets du GUID lus du dernier au premier, XOR sur les 32 premiers octets (comme LibreOffice et docx4j) ; le test démasque avec une implémentation indépendante et compare au TTF d'origine.
- **Grille** : une rangée d'Images (hauteur exacte) puis une rangée de texte (hauteur « au moins », une forme longue qui passe à la ligne n'est pas coupée) par rangée de cartes, `w:tblCellSpacing` pour séparer les cartes et les cadres bordés. Les hauteurs réservent la place du titre (lignes estimées d'après sa longueur), du pied de page (estimé d'après la longueur des crédits) et d'une marge de sécurité. Interligne exact de 1,2 pour le titre et les lignes (comme les jetons de l'Aperçu). Une Image est réduite pour tenir, jamais agrandie au-delà de sa taille native (pixels à 96 ppp) ; un fichier que POI refuse donne un cadre vide sans légende. Les caractères de contrôle interdits en XML sont retirés des textes écrits.
- **Polices intégrées** : Andika toujours (titre, crédits) ; Playwrite FR Moderne seulement si la Cursive fait partie des Écritures.
- **Export** : `exporterWord` n'a pas de transaction propre (l'Aperçu et chaque lecture de fichier ont la leur ; la génération ne tient aucune connexion). Titre limité à 200 caractères (points de code). `afficherArticle` est obligatoire (`400 requete.invalide` s'il manque). Nom du fichier : caractères interdits, de contrôle et de format (U+202E) retirés, ni point ni espace aux bords, 150 caractères au plus, nom réservé de Windows (CON, NUL, COM1…) préfixé de « fiche ».
- **Écart avec la matrice, ligne « Export nominal »** : avec un pictogramme ARASAAC, la clause SA de l'Intent s'ajoute aux 3 mentions ; le pied de page en compte donc 4 (ARASAAC, photos, Album, SA), ce que le test vérifie.
- **Textes des crédits** : un point final n'est jamais doublé (« Photos : Claire M. », pas « M.. ») ; « Autres images : … » finit par un point comme les autres mentions ; un auteur non renseigné devient « auteur non renseigné » ; une image d'album sans Album connu est créditée dans « Autres images » (jamais sans référence). Tout est dans `TextesCredits`, à revoir avec Q-2.
- **Légende « image supprimée »** : `vocabulaire` ne renvoie pas encore `supprimee` (Epic 6) ; la légende est testée sans base (`ExportWordTest`), le cadre vide d'un Mot à illustrer et d'un fichier illisible par l'API.
- **Front** : aucun écran modifié ; seules deux données de test (`app.spec.ts`, `generation-fiche.spec.ts`) reçoivent `credits: []`, devenu requis dans le contrat de l'Aperçu.
- **Vérification manuelle restante** : ouvrir un .docx dans Word sur un poste sans Andika ni Playwrite (critère d'acceptation 1) ; aucun Word ni LibreOffice n'était disponible pendant la réalisation.

## Spec Change Log

- 2026-12-03 — Portée (décision de Paul). La story 4.3 est découpée : cette partie (back : crédits, export Word, polices intégrées) et la partie 2 (front), inscrite dans `deferred-work.md`. Décisions 1a (textes provisoires des crédits, Q-2 toujours ouverte) et 2a (polices intégrées) consignées dans l'Intent. Le contrat de l'Aperçu gagne `credits`.

## Review Triage Log

- 2026-12-03, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - medium, patch : génération du .docx dans la transaction (`exporterWord` n'est plus `@Transactional`) ; image refusée par POI qui fait échouer l'export (repli sur le cadre vide) ; lignes de texte à hauteur exacte qui coupent un mot long (hauteur minimale) ; réserve fixe du titre sur plusieurs lignes ; caractères de contrôle interdits en XML.
  - low, patch : petites images agrandies ; Playwrite intégrée sans ligne cursive ; noms de fichier réservés sous Windows, points ou espaces en tête, caractères de format Unicode, longueur ; limite du titre en unités UTF-16 ; `afficherArticle` requis mais primitif ; `TYPE_DOCX` en double ; tests ajoutés (Écritures désordonnées et en double, polices des quatre Écritures, Fiche sans carte, proportions et bornes des images, lot de Cartes d'identité sur des Sens distincts, titre finissant par un point).
  - medium non vérifié, defer (`deferred-work.md`) : affichage dans Word de Playwrite intégrée en police variable ; débordement d'une grille sur une page de plus avec des crédits très longs. À trancher en ouvrant un export dans Word.
  - reject :
    - Image sans crédit : même visibilité `consultable` pour l'Aperçu, les fichiers et les Cartes d'identité (AD-2).
    - Dépendances de POI face au BOM Quarkus : les tests génèrent et relisent des .docx à l'exécution.
    - Aperçu en 500 sur une Image incohérente : clés étrangères et énumération de licence.
    - Chargement statique des polices : ressources du jar, couvertes par les tests.
    - Auteurs différant par la casse : saisie rare.
    - Plafond de mémoire : 30 fichiers `GRANDE` réduits.
    - Coût du lot par Aperçu : nombre de requêtes constant.
    - Titre avec saut de ligne : il est maintenant nettoyé.
    - Nom de repli `_.docx` : il est doublé par `filename*`.
    - Diff de revue sans `front/openapi` ni TTF : exclus exprès.
    - Écart entre la matrice figée (3 mentions) et l'Intent (clause SA) : correction de la spec, réservée à Paul.

## Design Notes

Les Écritures et l'article partent au back à l'export seulement. L'Aperçu reste calculé sans eux (4.2), ses lignes étant composées par le front avec la même règle que `EcrituresFiche`.

Tailles du .docx, reprises des jetons de l'Aperçu : marges de 12 mm, titre de 24 pt, lignes de 20 pt, légende de 10 pt, crédits de 8 pt en Andika.

Décisions pour la partie 2 (front), à reprendre dans sa spec :
- bouton « Exporter en Word » dans les Réglages, désactivé sans carte (« Aucune image ») ou pendant un export ;
- barre de progression indéterminée et `aria-busy` pendant l'export ;
- téléchargement par `createObjectURL` et `<a download>`, avec le nom du `Content-Disposition` ;
- lecture du `code` RFC 9457 d'un corps `Blob` avant `messageErreur` ;
- Bandeau d'erreur avec « Réessayer », réglages conservés ;
- crédits sous la dernière page de l'Aperçu, en lecture seule ;
- matrice front : page quittée pendant l'export, échec puis « Réessayer », double clic.

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: vert, `front/openapi/` régénéré.

**Manual checks (if no CLI):**
- Ouvrir un .docx exporté dans Word, sur un poste sans Andika : polices affichées, cartes et texte modifiables, crédits en pied de page.
