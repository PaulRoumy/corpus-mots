---
title: 'Story 5.1 partie 1 : dépôt de fichiers et extraction des paires, côté back'
type: 'feature'
created: '2026-12-08'
status: 'done'
baseline_commit: '4c266bf3f1226520a4a0bdf0f6da79532abd6329'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-5-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** le module `importation` est vide. Rien ne reçoit un ancien imagier .docx ou .pptx, ni n'en extrait les images et les mots, alors que la vérification (5.2), le lot (5.3), la validation (5.4) et la reprise (5.5) partent toutes d'un `ImportBrouillon` persistant (FR-23, AD-11).

**Approche :**
- `POST /api/imports` crée un brouillon `en_cours` vide pour l'enseignant courant.
- `POST /api/imports/{id}/fichiers` reçoit **un** fichier en multipart. Le front envoie les fichiers l'un après l'autre, ce qui donne la progression par fichier (partie 2). Le fichier est extrait par Apache POI, hors transaction. Chaque image est réduite par `ReductionImages.reduire(octets, INCONNU)`, puis le fichier et ses paires sont écrits dans une transaction courte. La réponse renvoie le fichier, avec son `statut` (`extrait` | `probleme`), son `codeProbleme`, ses `imagesIgnorees` et ses paires (`id`, `motPropose`, `ordre`, `largeur`, `hauteur`).
- `GET /api/imports/{id}` renvoie le brouillon : `etat`, fichiers dans l'ordre de dépôt, paires de chaque fichier.
- `GET /api/imports/{id}/paires/{paireId}/fichier?taille=miniature|grande` sert les octets d'une paire, pour `ImageSecurisee`.
- Aucune Image, aucun Mot, aucun Sens n'est créé dans `vocabulaire` (AD-11, AD-19).
- Décisions de Paul (2026-12-08) :
  - **Découpage :** cette partie 1 (back), puis une partie 2 (front : entrée « Importer des fichiers » du menu « + », Zone de dépôt, progression par fichier, cartes de problème, écran de vérification en lecture), inscrite dans `deferred-work.md`.
  - **Format d'image refusé** par `ReductionImages` (EMF, WMF, TIFF, SVG…) : l'image est ignorée et comptée dans `imagesIgnorees` du fichier ; aucune paire.
  - **Image répétée :** une image aux octets d'origine identiques (empreinte SHA-256) n'est gardée qu'une fois par brouillon, à sa première occurrence ; les suivantes ne donnent pas de paire.

## Boundaries & Constraints

**Toujours :**
- `importation` n'appelle que `vocabulaire.service` (`ReductionImages`) et `commun.service.EnseignantCourant` (AD-1) ; aucune clé étrangère vers une autre table de module.
- Tables `import_brouillon`, `import_fichier`, `import_paire`, migration `V202612081000__importation_import_brouillon.sql` ; octets en `bytea` (AD-8).
- Un brouillon d'un collègue ou inconnu répond `404 ressource.introuvable` ; un brouillon qui n'est plus `en_cours` répond `409 importation.brouillon_clos` au dépôt.
- DTO préfixés `Import…Dto` ; régénérer et versionner `front/openapi/`.
- `quarkus.http.body.uploads-directory` pointe vers `${java.io.tmpdir}`, inscriptible par l'utilisateur 1001 du conteneur (report de `deferred-work.md`).

**Jamais :**
- pas de front (partie 2) ;
- pas de correction, de détection ni de Sens (5.2), pas de lot (5.3), pas de validation ni de purge planifiée (5.4), pas de reprise ni d'abandon (5.5) ;
- aucune modification de `ReductionImages` ni de `Lexique`.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Imagier Word en tableau | .docx, tableau 2×3 : ligne d'images, ligne de mots | 3 paires, chacune avec le mot de la cellule du dessous |
| Word en paragraphes | image seule, puis paragraphe « le loup » | 1 paire, `motPropose` = « le loup » (texte brut, rogné, espaces réduites) |
| Image et texte dans la même cellule | cellule « 🖼 chat » | `motPropose` = « chat » |
| Imagier PowerPoint | diapositive, 4 images, 4 zones de texte sous chacune | 4 paires, chaque image avec la zone la plus proche |
| Image sans texte voisin | diapositive : 2 images, 1 zone de texte | 1 paire avec le texte, 1 paire avec `motPropose` vide |
| Image EMF | .docx avec 2 PNG et 1 EMF | 2 paires, `imagesIgnorees = 1` |
| Image répétée | même logo sur 3 diapositives ; puis même logo dans un 2ᵉ fichier | 1 seule paire pour le logo, dans le premier fichier |
| Format ancien | « vieux.doc », « vieux.ppt » | `201`, `statut = probleme`, `codeProbleme = importation.format_ancien`, aucune paire |
| Fichier illisible | .docx corrompu, ou extension autre | `201`, `statut = probleme`, `codeProbleme = importation.fichier_illisible` |
| Fichier trop lourd | 21 Mo | `413 requete.trop_volumineuse` |
| Lecture | `GET` après 2 dépôts | 2 fichiers dans l'ordre de dépôt, paires dans l'ordre du document |
| Octets | `GET …/fichier?taille=miniature` | octets de la miniature, `Content-Type` de la paire |
| Collègue, inconnu | brouillon de Zoé, id inconnu | `404 ressource.introuvable` |
| Fichier absent | multipart sans `fichier` | `400 requete.invalide` |

</frozen-after-approval>

## Code Map

- `back/src/main/java/fr/corpusmots/importation/{api,service,persistance}/` : trois `package-info.java` seulement. Graphe d'AD-1 déjà déclaré dans `back/src/test/java/fr/corpusmots/architecture/ReglesArchitecture.java:68-78`. Les règles `nomsDeDtoUniques` et `servicesSansTypeDePersistance` s'appliquent aussi.
- `vocabulaire/service/ReductionImages.java` : `reduire(byte[], TypeImage)` → `ImageReduiteVue(octets, miniature, typeMime, largeur, hauteur)`, `415 format.non_supporte` si l'image est illisible ; `verifierTaille(long)` → `413`. Modèle multipart : `vocabulaire/api/ImagesResource.java:122-142` et `AjoutImageMesMotsDto` (`@RestForm FileUpload fichier`, réduction hors transaction, puis service transactionnel).
- Apache POI : `poi-ooxml` 5.5.1 (`back/pom.xml:89-93`), déjà utilisé par `fiches/service/ExportWord` et `ExportPowerPoint`.
- Modèle d'entité et de Repository : `fiches/persistance/Fiche.java` (`nouveau(...)`) et `FicheRepository` (`PanacheRepositoryBase`, `nouvelIdentifiant()` → `uuidv7()`). Octets : `vocabulaire/persistance/ImageFichier.java` (`byte[]` sans `@Lob`). Migration modèle : `V202612071000__fiches_fiche.sql` (en-tête commenté, CHECK `<table>_<x>_valide`).
- `commun/api/ErreurMetier` et `ErreursMappers` (413 et 415 déjà traduits) ; `commun/service/EnseignantCourant.id()`.
- Tests : `fiches/api/HistoriqueFichesResourceTest` (`@TestSecurity` + `@OidcSecurity`, `CLAIRE` et `ZOE`) ; multipart dans `vocabulaire/api/MesMotsImagesResourceTest.java:228-305`.
- `application.properties:8-9` : `max-body-size=100M`, `taille-fichier=20M` ; `Caddyfile:8-10` : 100 MiB. Inchangés.

## Tasks & Acceptance

**Execution:**
- [x] `back/src/main/resources/db/migration/V202612081000__importation_import_brouillon.sql` -- les trois tables (`proprietaire_id`, `etat` `en_cours|valide|abandonne`, `cree_le`, `modifie_le` ; fichier : `nom`, `ordre`, `statut`, `code_probleme`, `images_ignorees` ; paire : `fichier_id`, `ordre`, `mot_propose`, `octets`, `miniature`, `type_mime`, `largeur`, `hauteur`, `empreinte`), clés étrangères internes au module, index par `proprietaire_id` -- schéma d'AD-11.
- [x] `back/src/main/java/fr/corpusmots/importation/persistance/` -- entités `ImportBrouillon`, `ImportFichier`, `ImportPaire` et leurs Repositories -- stockage.
- [x] `back/src/main/java/fr/corpusmots/importation/service/` -- `ExtractionDocx` et `ExtractionPptx` (règles des Design Notes, paires brutes `octets + texte`), `Imports` (`creer`, `deposer`, `lire`, `fichierPaire` ; extraction et réduction hors transaction, écriture dans une transaction courte), records `…Vue` -- cœur de la story.
- [x] `back/src/main/java/fr/corpusmots/importation/api/` -- `ImportsResource` (`@Path("/imports")`, quatre opérations avec `operationId`) et DTO `Import…Dto` -- contrat de la partie 2.
- [x] `back/src/main/resources/application.properties` -- `quarkus.http.body.uploads-directory` -- report à solder.
- [x] `back/src/test/java/fr/corpusmots/importation/` -- `ImportsResourceTest` (`@QuarkusTest`, matrice) et `ExtractionDocxTest` et `ExtractionPptxTest` (unitaires, documents fabriqués par POI dans le test) -- couvre la matrice.
- [x] `docs/realisation/deferred-work.md` -- `status: fait` sous l'entrée `uploads-directory`, et entrée de la partie 2 -- méthode de l'Epic 4.
- [x] `front/src/app/compte/donnees-personnelles.ts`, `deploiement/README.md`, `deploiement/RESTAURATION.md` -- déclarer le brouillon d'Import (fichiers déposés, octets réduits) comme donnée conservée jusqu'à sa validation ou son abandon -- règle d'exploitation d'AGENTS.md.
- [x] `front/openapi/` -- `./mvnw package -DskipTests`, puis versionner.

**Acceptance Criteria:**
- Given un dépôt réussi, when on compte les lignes de `image`, `mot` et `sens`, then elles sont inchangées.
- Given le module `importation`, when ArchUnit tourne, then aucune règle n'est violée.
- Given un dépôt, when la transaction d'écriture s'ouvre, then l'extraction et la réduction sont déjà terminées.

## Implementation Notes

- Dépôt en trois temps dans `Imports.deposer` : transaction courte de contrôle (404, 409, empreintes déjà gardées), puis extraction POI, empreinte et réduction hors transaction, puis `DepotsImport.enregistrer` sous verrou du brouillon, qui revérifie l'état et les empreintes.
- Un .doc ou un .ppt renommé en .docx ou .pptx (en-tête OLE2) donne aussi `importation.format_ancien`. Une image liée mais absente du fichier est comptée dans `imagesIgnorees`, comme une image refusée. L'empreinte n'est retenue qu'après une réduction réussie : chaque occurrence d'une image refusée est comptée.
- `.pptx` : les formes groupées sont ramenées aux coordonnées de la diapositive (`chOff`/`chExt`) ; les espaces réservés pied de page, date et numéro de diapositive sont ignorés ; les tableaux ne sont pas lus (entrée « Couverture de l'extraction » de `deferred-work.md`).
- `.docx` : paragraphes vides sautés ; une image ou un tableau arrête la recherche d'un voisin ; une cellule du dessous qui porte une image ne donne pas son texte.
- Nom du fichier : chemin, caractères de contrôle et de format retirés ; l'extension est lue avant la troncature à 255 caractères. Mot proposé : caractères de format retirés.
- Constantes d'état du brouillon dans `ImportBrouillonVue` (le DTO ne dépend pas de `persistance`).
- `uploads-directory=${java.io.tmpdir}` et `delete-uploaded-files-on-end=true`.
- Brouillon déclaré dans Données personnelles, `deploiement/README.md` et `RESTAURATION.md` : conservé tant que l'Import n'est pas terminé.
- La story 5.1 reste `in-progress` dans `sprint-status.yaml` : la partie 2 (front) reste à faire.

## Spec Change Log

- 2026-12-08 — Portée (décision de Paul). La story 5.1 est découpée : cette partie 1 (back) et une partie 2 (front), inscrite dans `deferred-work.md`. Les images d'un format refusé sont ignorées et comptées ; une image répétée n'est gardée qu'une fois par brouillon.

## Review Triage Log

Passe 1 (2026-12-08) : Blind Hunter (BH), Edge Case Hunter (ECH), Verification Gap (VG).

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| VG-1 | La revérification des empreintes sous verrou dans `DepotsImport.enregistrer` n'est exercée par aucun test | medium | Les doublons sont filtrés avant, dans `Imports.deposer` ; supprimer le contrôle ne casse rien → patch (test direct de `enregistrer`) |
| VG-2 | `Imports.nom` (chemin, contrôle, 255, défaut) non testé | medium | Aucun test ne le touche ; groupé avec ECH-1 et ECH-7 → patch |
| ECH-1 | Un nom de plus de 255 caractères perd son extension avant sa lecture : un vrai .docx devient `fichier_illisible` | low | Réel : `nom()` tronque, puis `lireFichier(nom, …)` lit l'extension → patch (extension lue avant la troncature) |
| ECH-7 | Caractères de format (U+202E) gardés dans le nom affiché | low | Réel, seul `\p{Cntrl}` est retiré ; correction d'une expression → patch |
| VG-3 | `Cache-Control` des octets d'une paire non vérifié | low | Les autres ressources d'images le vérifient (`ImagesResourceTest:68`) → patch |
| VG-4 | La relecture (`GET`) ne vérifie ni `codeProbleme`, ni `imagesIgnorees`, ni `largeur`/`hauteur` | medium | Ces champs ne sont vérifiés que sur la réponse du dépôt, construite en mémoire → patch |
| VG-5 | Mise à l'échelle des groupes .pptx testée à l'échelle 1 seulement | medium | Inverser le rapport ne casse aucun test → patch |
| VG-6 | `uploads-directory` non vérifié dans le conteneur | medium | Exige l'image construite ; déjà renvoyé nommément à la démo (`deferred-work.md`, entrée soldée avec cette réserve) → defer |
| VG-o1 | Textes de tableau .pptx ignorés | medium | Groupé avec BH-5 → defer |
| VG-o2 | `catch (OLE2NotOfficeXmlFileException)` injoignable | low | Le test `FileMagic.OLE2` le précède ; suppression directe → patch |
| BH-1 | « conservé jusqu'à la validation ou l'abandon » promet un effacement que rien ne fait | medium | Ni validation, ni abandon, ni purge n'existent ; l'epic prévoit 30 jours après → patch (texte exact aujourd'hui) et defer (texte à compléter avec 5.4) |
| ECH-16 | Même constat que BH-1 | medium | Groupé avec BH-1 |
| BH-2 | Les brouillons `en_cours` vides s'accumulent ; rien n'impose un brouillon ouvert par enseignant | medium | Réel ; la reprise et l'abandon sont exclus par l'intention (5.5) → defer |
| ECH-15 | Même constat que BH-2 | medium | Groupé avec BH-2 |
| BH-3 | La limite de 100 Mo par Import n'est plus tenue par le serveur, un fichier par requête | low | AD : « 100 Mo par requête d'import », tenu par `max-body-size` ; un cumul par brouillon ajouterait une colonne et un garde, pour une dizaine d'enseignants authentifiés ; rejeté |
| BH-4 | Nombre d'images par fichier et mémoire sans limite | medium | Réel (toutes les `ImageReduiteVue` en mémoire jusqu'à l'écriture) ; prolonge le report du sémaphore de `ReductionImages` → defer (entrée « Borner un dépôt d'Import » de `deferred-work.md`) |
| ECH-4 | .docx ou .pptx très compressé : POI charge tout, `OutOfMemoryError` | medium | Plausible (ratio de POI 0,01) ; durcissement → defer (entrée « Borner un dépôt d'Import » de `deferred-work.md`) |
| ECH-5 | Même constat que BH-4 | medium | Groupé avec BH-4 |
| BH-5 | Images jamais atteintes ni comptées (contrôles de contenu, zones de texte, VML, en-têtes ; .pptx : tableaux, remplissages) | medium | Réel par lecture de POI ; fréquence à mesurer sur de vrais imagiers → defer (entrée « Couverture de l'extraction » de `deferred-work.md`) |
| ECH-11 | Même cause que BH-5 côté .docx | medium | Groupé avec BH-5 |
| ECH-13 | Même cause que BH-5 côté .pptx | medium | Groupé avec BH-5 |
| BH-6 | Cellules fusionnées : la cellule du dessous est prise par rang, pas par colonne de grille | medium | Réel (`getCell(colonne)`) → defer (entrée « Couverture de l'extraction » de `deferred-work.md`) |
| ECH-10 | Même constat que BH-6 | medium | Groupé avec BH-6 |
| BH-7 | Zone de texte Word non lue ; plusieurs images d'un paragraphe reçoivent la même ligne ; ordre d'empilement au lieu de l'ordre de lecture ; titre de diapositive pris comme mot | low | Réel ; corrigé en 5.2 par l'enseignante ; à confronter aux vrais imagiers → defer (entrée « Couverture de l'extraction » de `deferred-work.md`) |
| BH-8 | `imagesIgnorees` dépend de la place d'une image refusée répétée ; doublons non comptés | medium | Réel : l'empreinte est ajoutée avant `reduire` → patch (empreinte ajoutée après réduction réussie). Le compte des doublons ajouterait un champ public : rejeté |
| ECH-2 | Même constat que BH-8 | medium | Groupé avec BH-8 |
| ECH-17 | Même constat que BH-8 (promesse de la spec) | medium | Groupé avec BH-8 |
| BH-9 | Tests manquants : dépôts simultanés, `nom`, échelle, image liée vide, image d'en-tête | low | Les trois premiers sont VG-1, VG-2, VG-5 ; les deux derniers, sans effet visible probable, rejetés |
| BH-10 | Vérification manuelle `curl` ni faite ni renvoyée ; `uploads-directory` marqué fait sans preuve | false | L'entrée de `deferred-work.md` dit « vérification sur l'image construite renvoyée à la démo » ; la vérification manuelle est tranchée à l'étape de présentation |
| BH-11 | Le contrat OpenAPI ne déclare que les réponses de succès | low | Usage de la maison (spec 4.1.1, BH-5) ; le client généré n'en dépend pas ; rejeté |
| BH-12 | AD-11 (spine) et le contexte d'epic décrivent deux tables ; `import_fichier` et l'empreinte n'y sont pas | low | Réel ; réconciliation de la spine par Paul → defer (entrée « Réconcilier AD-11 » de `deferred-work.md`) |
| BH-13 | États `valide` et `abandonne` écrits en dur dans le DTO | low | Correction directe (deux constantes) → patch |
| ECH-3 | Une `RuntimeException` de `reduire` hors `ErreurMetier` fait échouer tout le dépôt | low | `decoder` convertit déjà `IOException` et `RuntimeException` en 415 ; restent l'encodage en mémoire et l'absence d'encodeur PNG, hors de l'usage courant ; rejeté |
| ECH-6 | Fichier temporaire illisible → 500 sans code | low | Le serveur vient de l'écrire ; rejeté |
| ECH-8 | Caractères de format dans le Mot proposé | low | Correction d'une expression dans `TextePropose` → patch |
| ECH-9 | Cellule image vide : le texte de la cellule du dessous est pris même si elle porte une image | medium | Réel (grille de deux rangées d'images) → patch (cellule du dessous sans image seulement) |
| ECH-12 | Pied de page, date, numéro de diapositive pris comme mot | medium | Réel (`XSLFTextShape` sans filtre) → patch (espaces réservés ignorés) |
| ECH-14 | Plusieurs parties `fichier` : les suivantes ignorées | low | Le front n'en envoie qu'une ; rejeté |

## Design Notes

Règles d'association (texte brut proposé, espaces réduites, rogné, 200 caractères au plus ; vide si aucun texte) :
- **.docx**, parcours du corps dans l'ordre. Image dans une cellule de tableau : texte de la même cellule s'il existe, sinon celui de la cellule du dessous (même colonne), sinon vide. Image dans un paragraphe : texte de ce paragraphe, sinon celui du paragraphe suivant sans image, sinon celui du précédent sans image.
- **.pptx**, par diapositive (formes groupées comprises). On calcule la distance entre le centre de chaque image et le centre de chaque zone de texte non vide. Les couples les plus proches sont associés en premier, une zone de texte au plus par image. Une image restée seule a un `motPropose` vide.
- La réduction en `INCONNU` (1600 px) garde assez de détail : la validation (5.4) re-réduira une `image_album` à 400 px.

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: tests verts, `front/openapi/openapi.json` régénéré.
- `cd back && ./mvnw test -Dtest='fr.corpusmots.architecture.**'` -- expected: ArchUnit vert.
- `git status front/openapi` -- expected: contrat versionné, aucun écart après le build.

**Manual checks:**
- Déposer un vrai imagier .docx et un vrai .pptx (par `curl` sur l'application lancée) et relire les paires renvoyées.
- `uploads-directory` vérifié sur l'image construite : à la démo de fin d'epic, sauf si fait pendant l'implémentation.

**Résultats (2026-12-08) :**
- `./mvnw -o verify` : 1 173 tests, 0 échec, BUILD SUCCESS ; ArchUnit vert ; `front/openapi/` régénéré (ajouts seulement), à versionner avec ce commit.
- Front : `donnees-personnelles.spec.ts` vert (8 tests), `npm run build` vert avec le client régénéré.
- À la démo de fin d'epic : déposer un vrai imagier .docx et un vrai .pptx et relire les paires. Non fait ici : le realm n'accorde pas de jeton direct (`directAccessGrantsEnabled: false`), donc pas de `curl` authentifié ; l'écran de la partie 2 le permettra, et la démo confrontera aussi les cas de l'entrée « Couverture de l'extraction » (zones de texte, cellules fusionnées, tableaux .pptx).
- À la démo de fin d'epic : vérifier `uploads-directory` sur l'image construite (`podman run`, utilisateur 1001).
