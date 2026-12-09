---
title: 'Story 5.4 partie 1 : valider les paires d''un Import, côté back'
type: 'feature'
created: '2026-12-09'
status: 'done'
baseline_commit: 'c3533ca646bec64c05fcffc0765d52881e7672c7'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-5-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** un brouillon vérifié et complété ne devient jamais des Images : il n'existe ni validation, ni état `valide`, ni purge (FR-25, AD-11).

**Approche :** la validation se fait paire par paire, une requête et une transaction par paire (AD-17), pour que le front montre une progression par paire et qu'un échec n'annule pas les paires déjà créées. La paire qui termine le brouillon le passe à `valide` dans sa transaction.

- **`POST /imports/{id}/paires/{paireId}/validation`** (`validerPaireImport`), corps `{ preparationId? }` :
  - **Paire bloquante :** refus `409 importation.paire_bloquante`, avec la raison (`mot_manquant`, `mot_invalide`, `sens_a_choisir`, `album_requis`, `ecartee`). Les règles sont celles de la lecture, recalculées au moment de la validation.
  - **Mot et Sens** (AD-19) : Mot par `lexique.obtenirOuCreerMot(motPropose)`.
    - Sens choisi encore visible (AD-2), sinon nouveau Sens par `obtenirOuCreerSensSaisi` (même libellé = Sens réutilisé).
    - Sinon, Sens unique visible.
    - Sinon, pour un Mot sans Sens visible, Sens par défaut de l'enseignant (`usages.sensParDefaut`, « à compléter » s'il n'en a pas).
  - **Image :** créée par `images.televerser` à l'état `privee`, jamais versée, puis `images.classer` (Sections, Module, Thèmes).
    - Type, licence (imposée pour photo et album, comme `Images.licence`), source et Album viennent de la paire.
    - Album, Module et Thèmes sont relus sous verrou (`referentiels`) : un référentiel supprimé depuis est ignoré. Un Album supprimé sur une image d'album rend la paire bloquante (`album_requis`).
    - Une image d'album est réduite à nouveau (`ReductionImages.reduire(octets, IMAGE_ALBUM)`), hors transaction, avant l'écriture.
  - **Idempotence :** `image.import_paire_id` est unique. Une paire déjà validée rend la même Image sans rien créer, y compris après le passage du brouillon à `valide`. Deux validations simultanées de la même paire n'en créent qu'une.
  - **Réponse :** `{ imageId, motId, sensId, motExistant, preparation: liee | non_liee | aucune, brouillonValide }`. `motExistant` est vrai quand le Mot existait déjà au moment de la validation (créé par un collègue depuis l'extraction compris), pour que la carte le signale.
  - **Préparation facultative :** même `preparationId` pour toutes les paires d'une validation. Le Mot y est ajouté s'il est absent (avec ce Sens retenu), puis l'Image y est liée avec `origine = nouvelle` (service de `preparations`). Si le Mot y est déjà illustré, ou y retient un autre Sens, l'Image est créée dans Mes mots sans être liée : `preparation = non_liee`, la validation continue.
  - **Fin du brouillon :** quand plus aucune paire non écartée n'est sans Image, le brouillon passe à `valide`, avec `clos_le = now()`, dans la même transaction.
- **Purge :** une tâche planifiée quotidienne (`@Scheduled`, `concurrentExecution = SKIP`) supprime les brouillons `valide` ou `abandonne` dont `clos_le` date de plus de 30 jours, avec leurs fichiers et paires (cascade). Elle n'efface aucune Image.
- **Lecture :** chaque paire rend `imageId` (nul tant qu'elle n'est pas validée) ; `lireImport` rend l'`etat` du brouillon.
- Décisions de Paul (2026-12-09) :
  - **découpage** : cette partie 1 (back), puis une partie 2 (front), inscrite dans `deferred-work.md` ;
  - **Mot déjà présent dans la Préparation** (déjà illustré ou autre Sens retenu) : Image créée sans lien, `non_liee` (et non paire refusée) ;
  - spec gardée entière, purge comprise.
- Textes de conservation mis à jour : page Données personnelles, `deploiement/README.md`, `deploiement/RESTAURATION.md` (brouillon effacé 30 jours après la validation ou l'abandon).

## Boundaries & Constraints

**Toujours :**
- `importation` n'appelle que `vocabulaire.service`, `preparations.service` et `referentiels.service` (AD-1), par UUID. L'Image n'est créée que par `vocabulaire.service.Images` (AD-3).
- Ordre des erreurs : 404 (brouillon d'un collègue ou paire d'un autre brouillon), puis 409 `importation.brouillon_clos` (brouillon `abandonne`, ou `valide` pour une paire sans Image), puis 409 `importation.paire_bloquante` et 400.
- Aucun appel HTTP sortant ; réduction d'image hors transaction (AD-15).
- Migrations : `V<…>__vocabulaire_image_import_paire.sql` (colonne `import_paire_id uuid`, index unique partiel, sans clé étrangère) et `V<…>__importation_paire_validation.sql` (`image_id`, `clos_le`).
- Contrat `front/openapi/` régénéré et versionné.

**Jamais :**
- pas de front (partie 2) ; pas d'abandon ni de reprise (5.5) ; pas de versement ;
- pas de purge à la suppression de compte (entrée reportée d'AD-18, inchangée).

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Paire simple | « four », Mot existant à un Sens visible | Image `privee` de Claire sur ce Sens, classement reporté (Sections, Module, Thèmes, source, licence) ; `motExistant = true` ; aucun versement |
| Mot nouveau | « citrouille », inconnu | Mot créé, Sens « à compléter » (ou Sens par défaut), Image créée ; `motExistant = false` |
| Nouveau Sens choisi | `nouveauSens` « animal », nom | Sens créé, ou réutilisé s'il existe déjà avec ce libellé |
| Mot créé par un collègue entre-temps | Mot nouveau à l'extraction, créé par Zoé avant la validation | Image rattachée au Mot de Zoé ; `motExistant = true` ; s'il a maintenant plusieurs Sens visibles et aucun choix → 409 `paire_bloquante` (`sens_a_choisir`) |
| Paire bloquante | mot manquant, Mot de plus de 100 caractères, Sens à choisir, Album requis, paire écartée | 409 `importation.paire_bloquante` avec la raison ; rien n'est créé |
| Image d'album | type `image_album`, Album donné | Image réduite à 400 px, licence imposée, Album d'origine ; Album supprimé depuis → 409 (`album_requis`) |
| Référentiel supprimé | Module ou Thème supprimé après le lot | Image créée sans ce Module ou ce Thème |
| Rejeu | même requête envoyée deux fois, ou deux en parallèle | une seule Image ; la seconde réponse rend la même Image |
| Dernière paire | trois paires, dont une écartée ; la deuxième validée | brouillon `valide`, `clos_le` posé, `brouillonValide = true` dans la même transaction |
| Rejeu après `valide` | paire déjà validée, brouillon `valide` | 200, même Image |
| Paire non validée d'un brouillon clos | brouillon `abandonne`, ou `valide` et paire sans Image | 409 `importation.brouillon_clos` |
| Préparation | `preparationId` de Claire, Mot absent de la Préparation | Mot ajouté avec ce Sens, Image liée `origine = nouvelle` ; `preparation = liee` |
| Préparation d'une collègue ou inconnue | `preparationId` de Zoé | 404 `ressource.introuvable` ; rien n'est créé |
| Mot déjà dans la Préparation | déjà illustré, ou autre Sens retenu | Image créée dans Mes mots, non liée ; `preparation = non_liee` ; le lien existant de la Préparation inchangé |
| Validation partielle | la deuxième paire échoue (500 simulé) | la première Image reste ; la deuxième est sans Image et peut être validée de nouveau |
| Paire d'une collègue | brouillon de Zoé | 404 `ressource.introuvable` |
| Purge | brouillon `valide` clos il y a 31 jours ; un autre il y a 29 jours ; un `en_cours` ancien | le premier supprimé avec ses fichiers et paires, ses Images gardées ; les autres intacts |

</frozen-after-approval>

## Code Map

- `back/src/main/java/fr/corpusmots/vocabulaire/service/Images.java` -- seule porte d'écriture d'`image` (Javadoc :40-43) ; `televerser(TeleverserImageCommande)` :493-519 (fichier déjà réduit, `albumDOrigine` :528, `licence()` :542, `flush`) ; `classer(imageId, ClasserImageCommande)` :174-208 ; `ajouterDansMesMots` :458-475 (modèle Mot → Sens par défaut → Image). Ajouter le passage de `importPaireId` (commande dédiée ou champ facultatif) et une lecture `parImportPaire(id)` pour l'idempotence.
- `back/src/main/java/fr/corpusmots/vocabulaire/service/ReductionImages.java` -- `reduire(octets, type)` :123, `COTE_MAX_ALBUM` :46 ; les octets de la paire sont déjà réduits pour le type `inconnu` (1600 px).
- `back/src/main/java/fr/corpusmots/vocabulaire/service/Lexique.java` -- `obtenirOuCreerMot` :149 (`IllegalArgumentException` hors 1-100 caractères : vérifier avant), `obtenirOuCreerSensSaisi` :217 ; `Usages.sensParDefaut` :93, `Usages.lierImage(LierImageCommande)` :123 (`FOR UPDATE`, `image.sens_different`, `preparation.mot_deja_illustre`) ; `OrigineLien.NOUVELLE`.
- `back/src/main/java/fr/corpusmots/vocabulaire/service/DetectionMots.java` -- `detecterFormes` (règle AD-2 des Sens visibles), déjà utilisé par `VerificationImport.vues` :148-220 (`motManquant`, Sens choisi, `sensAChoisir` :201, `albumRequis` :213) : réutiliser ces règles, ne pas les recopier.
- `back/src/main/java/fr/corpusmots/preparations/service/PreparationsService.java` -- `ajouterMot` :314-362 (verrou, `motSaisi`, `preparation.mot_deja_present`, `usages.retenirSens`), `televerserImage` :629-647 (modèle `images.televerser` puis `usages.lierImage(…, NOUVELLE)`) ; ajouter une méthode de service qui ajoute le Mot s'il est absent et lie une Image existante.
- `back/src/main/java/fr/corpusmots/importation/service/` -- `VerificationImport`, `LotImport` (verrou `brouillons.verrouille`, `DepotsImport.ouvert`, `Imports::introuvable`) ; nouveau `ValidationImport` (réduction hors transaction, puis écriture). `ImportBrouillon.java:18-20` (états), `ImportBrouillonRepository.verrouille` :26.
- `back/src/main/java/fr/corpusmots/referentiels/service/ReferentielsService.java` -- `album(id)`, `moduleVerrouille`, `themesVerrouilles`.
- `back/src/main/java/fr/corpusmots/comptes/service/ReconciliationComptes.java:64` -- modèle `@Scheduled(identity, every, concurrentExecution = SKIP)` ; `%test.quarkus.scheduler.enabled=false` (`application.properties:71`) : tester la purge en appelant la méthode.
- `front/src/app/compte/donnees-personnelles.ts:57-62`, `deploiement/README.md:94`, `deploiement/RESTAURATION.md:3` -- textes de conservation.
- Tests : `back/src/test/java/fr/corpusmots/importation/api/LotImportResourceTest.java` (helpers, Claire et Zoé) -- modèle pour `ValidationImportResourceTest`.

## Tasks & Acceptance

**Execution:**
- [x] `back/src/main/resources/db/migration/` -- deux migrations (vocabulaire, importation) -- idempotence et clôture.
- [x] `back/src/main/java/fr/corpusmots/vocabulaire/service/*` -- création avec `importPaireId`, lecture par paire -- Image.
- [x] `back/src/main/java/fr/corpusmots/preparations/service/*` -- ajout du Mot s'il est absent et lien `nouvelle` -- Préparation.
- [x] `back/src/main/java/fr/corpusmots/importation/service/*` -- `ValidationImport`, purge planifiée, vues avec `imageId` et `etat` -- règles.
- [x] `back/src/main/java/fr/corpusmots/importation/api/*` -- endpoint et DTO -- API.
- [x] `back/src/test/java/fr/corpusmots/importation/api/ValidationImportResourceTest.java` -- une méthode par ligne de la matrice -- couverture.
- [x] `front/src/app/compte/donnees-personnelles.ts`, `deploiement/README.md`, `deploiement/RESTAURATION.md` -- conservation 30 jours -- exploitation (AGENTS.md).
- [x] `front/openapi/` -- régénéré ; jeux de test du front complétés -- contrat.
- [x] `docs/realisation/deferred-work.md` -- partie 2 ; `status: fait` sous les entrées livrées (référentiels relus à la validation, Mot trop long et Sens unique à la validation, texte de conservation) -- méthode.

**Acceptance Criteria:**
- Given un brouillon validé, when l'enseignante lit Mes mots dans la Banque, then ses Images importées y figurent, `privee`, filtrables par Sections, Thèmes et Album.
- Given `./mvnw verify`, when il tourne, then les tests et ArchUnit passent.

## Implementation Notes

- Migrations : `V202612091000__vocabulaire_image_import_paire.sql` (`image.import_paire_id`, index unique partiel, sans clé étrangère) ; `V202612091010__importation_paire_validation.sql` (`import_paire.image_id`, `import_paire.mot_existant`, `import_brouillon.clos_le` et son index).
- vocabulaire : `Images.televerserDepuisImport(paireId, commande)` (même chemin que `televerser`) et `Images.deLaPaireImport(paireId)` (et non `parImportPaire`) ; `Lexique.motExiste`.
- preparations : `verifierPreparation(id)` (404 tôt, rejeu compris) ; `lierImageImportee` ajoute le Mot s'il est absent puis lie `nouvelle`, rend `NON_LIEE` si le Mot est illustré par une autre Image ou retient un autre Sens, `LIEE` s'il est déjà illustré par cette Image (idempotent).
- importation : `ValidationImport` hors transaction (réduction d'image d'album), puis `EcrituresValidationImport.valider`, une transaction par paire sous verrou du brouillon, jusqu'à trois essais (épuisés → 409 `importation.paire_modifiee`). Règles bloquantes recalculées par `VerificationImport.vues`. `motExistant` enregistré à la validation pour un rejeu identique.
- Clôture : `ImportBrouillonRepository.valider` (`clos_le = now()` en SQL) quand plus aucune paire n'est à valider et qu'au moins une est validée, à la validation comme à l'écart unitaire ou en lot. Un brouillon tout écarté sans Image reste `en_cours` (abandon, 5.5).
- Paire validée verrouillée : corriger, choisir le Sens, écarter, rétablir et lot refusés en 409 `importation.paire_validee`.
- Album lu sans verrou : `referentiels` n'offre aucune suppression d'Album ; un Album disparu donne `album_requis`.
- Erreurs : champ facultatif `raison` ajouté à `ErreurMetier` et `ProblemeDto` (omis quand nul), partagé par tous les modules ; `detail` en phrase française par raison.
- `PurgeImports.purger()` : chaque jour à 03:30 (Europe/Paris), `SKIP`.

## Review Triage Log

Passe 1 (2026-12-09) : Blind Hunter (BH), Edge Case Hunter (ECH), Verification Gap (VG).

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| BH-1, ECH-4 | Une paire validée reste modifiable (Mot, Sens, classement, écart) | high | Aucun contrôle d'`image_id` → patch (409 `importation.paire_validee`) |
| BH-2, ECH-1, ECH-2, ECH-8 | Brouillon jamais clos si la dernière paire restante est écartée | high | Contredit la règle figée → patch (clôture aussi à l'écart, s'il existe au moins une Image) ; brouillon tout écarté sans Image : abandon (5.5) |
| BH-4 | Corps exigé par le contrat, accepté absent par le code | low | → patch (`required = false`, tests) |
| BH-5 | `deLaPaireImport` filtre l'Image par propriétaire hors de `VisibiliteImages` | medium | Règle d'AGENTS.md → patch (filtre retiré, Javadoc corrigée) |
| BH-6 | `clos_le` sur l'horloge Java, purge sur celle de PostgreSQL | low | → patch (`now()` SQL) |
| BH-9 | Préparation refusée après création puis annulation | low | → patch (contrôle tôt) |
| BH-10, ECH-3, VG-2 | Rejeu : lien non tenté, `non_liee` trompeur, Préparation d'une collègue non refusée ; champs du rejeu non vérifiés | medium | → patch (contrôle et lien au rejeu, tests) |
| ECH-6 | Essais épuisés : 500 générique | low | → patch (409 `importation.paire_modifiee`) |
| BH-13 | `detail` avec le code brut de la raison | low | → patch |
| BH-8 | Texte de conservation muet sur un brouillon laissé en cours | low | → patch |
| VG-1, VG-3, BH-11 | Tests manquants : Mot présent sans Image → `liee`, Sens invisible de Zoé non repris, licence de photo, purge des tables filles | medium | → patch |
| BH-7, ECH-5 | `abandonne` sans `clos_le` ne serait jamais purgé | low | L'abandon n'existe pas encore → defer (5.5 pose `clos_le`) |
| BH-3 | `raison` absente du contrat généré | low | Usage de la maison (erreurs non décrites) ; la partie 2 lit `raison` comme `code` (ajouté à son entrée) ; rejeté |
| BH-12 | `motExistant` calculé en deux lectures | low | Fenêtre minime, indicateur informatif ; rejeté |
| ECH-7 | Album lu sans verrou | false | `referentiels` n'offre aucune suppression d'Album |
| BH-14 | Code Map et Intent en retard sur l'implémentation | low | Implementation Notes complétées à la clôture |

## Spec Change Log

- 2026-12-09 — Portée et règle de Préparation (décisions de Paul, 1a, 2a) : story 5.4 découpée en back puis front ; un Mot déjà présent dans la Préparation donne une Image non liée ; spec gardée entière (2 700 tokens environ).

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: tests verts, `front/openapi/` régénéré.
- `cd front && npm test -- --watch=false` -- expected: tests verts.

**Résultats (2026-12-09) :**
- `./mvnw -o verify` : 1 248 tests, 0 échec, BUILD SUCCESS, ArchUnit compris ; `front/openapi/` régénéré.
- Front : `npm test -- --watch=false` 1 480 tests verts, `npm run build` vert.
- Aucune vérification manuelle prévue par cette spec.
