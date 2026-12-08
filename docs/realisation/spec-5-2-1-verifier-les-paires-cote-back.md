---
title: 'Story 5.2 partie 1 : corriger, détecter, choisir le Sens et écarter les paires, côté back'
type: 'feature'
created: '2026-12-08'
status: 'done'
baseline_commit: '9fedc01a9fe60e2bd447bf8869dda7a002d3ac74'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-5-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** une paire extraite ne se corrige pas. Rien ne dit si son Mot existe déjà ni quel Sens il prendra, et rien ne permet de l'écarter. La vérification de FR-24 et le Sens explicite d'AD-11 manquent avant la validation (5.4).

**Approche :**
- Migration `V202612081100__importation_paire_verification.sql` : `import_paire` gagne `ecartee` (faux par défaut), `type_image` (`inconnu` par défaut, valeurs d'AD-8), `sens_id` (UUID sans clé étrangère), `nouveau_sens_libelle` et `nouveau_sens_categorie`. Un CHECK interdit à la fois `sens_id` et un nouveau Sens.
- `ImportPaireDto` gagne :
  - `ecartee`, `typeImage`, `motManquant` (Mot vide une fois normalisé) ;
  - `detection` : `forme`, `motId` (nul pour un Mot nouveau), `sens` (`id`, `libelle`, `categorie`, `aCompleter`) ;
  - `sensChoisi` : `sensId`, ou `nouveauSens` (`libelle`, `categorie`), ou nul ;
  - `sensAChoisir` : Mot existant à plusieurs Sens, sans Sens choisi.
- La détection est calculée par `vocabulaire.service.DetectionMots`, qui applique AD-2, sans Album ni Section. Elle est rendue par `lireImport` et par chaque écriture sur la paire.
- `PATCH /imports/{id}/paires/{paireId}` (`corrigerPaireImport`, corps `{ motPropose }`) enregistre la correction. Le Sens choisi est effacé, puis repris par la règle du Sens unique.
- `PUT /imports/{id}/paires/{paireId}/sens` (`choisirSensPaireImport`) reçoit `sensId` **ou** `nouveauSens`.
- `PUT` et `DELETE /imports/{id}/paires/{paireId}/ecart` (`ecarterPaireImport`, `retablirPaireImport`) : idempotents, `204`.
- Règles décidées :
  - Mot existant à **un seul** Sens visible : ce Sens est choisi d'office, à la lecture comme après correction.
  - Mot existant à plusieurs Sens : `sensAChoisir` jusqu'au choix. La validation (5.4) refusera une paire dans cet état.
  - Mot nouveau : aucun Sens à choisir. Sans nouveau Sens, la validation créera le Sens « à compléter ».
  - Aucun Mot ni Sens n'est créé avant la validation (AD-19).
  - « Image manquante » ne peut pas se produire : une image illisible ne donne pas de paire (décision 2a de la spec 5.1.1).
- Décision de Paul (2026-12-08) : **découpage** en cette partie 1 (back), puis une partie 2 (front), inscrite dans `deferred-work.md`.

## Boundaries & Constraints

**Toujours :**
- Ce qu'un enseignant voit d'un Mot ou d'un Sens se décide dans `vocabulaire.service` (`DetectionMots`, `sensVisible`) ; `importation` ne filtre rien (AD-2).
- Toute écriture sur une paire exige un brouillon `en_cours` de l'enseignant (`404 ressource.introuvable`, `409 importation.brouillon_clos`) et une paire de ce brouillon (`404`).
- Mot corrigé : nettoyé comme `TextePropose`, 100 caractères au plus une fois normalisé par `Lexique` (`400 importation.mot_invalide`) ; vide accepté (`motManquant`).
- `sensId` hors des Sens visibles du Mot de la paire : `400 importation.sens_invalide`. Nouveau Sens : libellé validé comme la Création de Sens (`400 sens.libelle_invalide`), catégorie parmi `CategorieGrammaticale` (`400 requete.invalide`). Paire sans Mot : `400 importation.mot_manquant`.
- DTO `Import…Dto` ; régénérer et versionner `front/openapi/`.

**Jamais :**
- pas de front (partie 2) ;
- pas de lot ni de changement de type (5.3), pas de validation (5.4) ;
- aucune création de Mot ou de Sens, aucun appel à `Lexique.obtenirOuCreer…`.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Lecture | paire « loup », Mot existant à 2 Sens visibles | `detection.motId` renseigné, 2 Sens, `sensAChoisir = true`, `typeImage = inconnu` |
| Sens unique | paire « four », Mot à 1 Sens visible | `sensChoisi.sensId` = ce Sens, `sensAChoisir = false` |
| Mot nouveau | paire « gnou », aucun Mot visible | `detection.motId` nul, `sens` vide, `sensAChoisir = false`, `sensChoisi` nul |
| AD-2 | Mot de Zoé illustré seulement par une Image `privee` de Zoé | vu par Claire comme Mot nouveau |
| Correction | `PATCH` « le loup » sur « lou » | `motPropose = « le loup »`, détection de « loup », Sens choisi effacé puis repris si unique |
| Mot vide | `PATCH` « » | `motManquant = true`, `detection` nulle |
| Mot trop long | 101 caractères normalisés | `400 importation.mot_invalide` |
| Choix d'un Sens | `PUT …/sens` `sensId` visible | `sensChoisi.sensId`, `sensAChoisir = false` |
| Sens invisible | `sensId` d'un autre Mot, ou non visible | `400 importation.sens_invalide` |
| Nouveau Sens | `{ libelle: « animal », categorie: « nom » }` | `sensChoisi.nouveauSens`, `sensAChoisir = false` ; aucune ligne `sens` créée |
| Libellé refusé | « à compléter », ou 41 caractères | `400 sens.libelle_invalide` |
| Les deux | `sensId` et `nouveauSens` | `400 requete.invalide` |
| Écarter, rétablir | `PUT …/ecart` deux fois, puis `DELETE` | `204` à chaque fois ; `ecartee` vrai, puis faux |
| Collègue, inconnue | paire du brouillon de Zoé, paire d'un autre brouillon | `404 ressource.introuvable` |
| Brouillon clos | brouillon `valide` | `409 importation.brouillon_clos` sur chaque écriture |

</frozen-after-approval>

## Code Map

- `importation/service/Imports.java` (`lire`, `introuvable`), `DepotsImport.java` (`ouvert`, verrou `brouillons.verrouille`), `ImportPaire.java` (colonnes, `mot_propose` modifiable), `ImportPaireRepository` (`resumes` → `PaireResume`, `fichier` : seule jointure avec contrôle du propriétaire), `TextePropose.nettoyer`, `api/ImportsResource.java`, `ImportPaireDto`, `ImportBrouillonVue` (états).
- `vocabulaire/service/DetectionMots.java` : `detecter(saisie, albumId, section)` :90 → `DetectionVue(forme, mots)` ; `MotDetecteVue(mot, formeSaisie, sens, albums, images)` ; `SensProposeVue(SensVue(id, motId, libelle, categorie), aCompleter)` ; `sensVisible(motId, sensId)` :136. À vérifier : `section` nulle (`image.sections().contains(null)` peut lever une NPE) ; ajouter une surcharge sans Album ni Section si besoin, AD-2 inchangé. Saisie de moins de 2 caractères refusée en `400` : la traiter comme Mot nouveau sans appel.
- `vocabulaire/service/Lexique.java` : `normaliser`, `LONGUEUR_MAX_FORME = 100` :47, `LONGUEUR_MAX_LIBELLE_SENS = 40` :50, `CODE_LIBELLE_SENS_INVALIDE` :52 ; `CategorieGrammaticale.deValeur`. Une validation de libellé sans création est à exposer si elle n'existe pas (aujourd'hui dans `obtenirOuCreerSensSaisi` :218).
- Modèles : `preparations/api/PreparationsResource.java:145` (détection), `:300-318` (écart idempotent `PUT`/`DELETE`), `:410-428` (`NouveauSensMotPreparationDto`, catégorie contrôlée) ; `PreparationsService.ajouterMot` :315-357 (`sensId` XOR `nouveauSens`, `400 preparation.sens_invalide`).
- Tests : `importation/api/ImportsResourceTest` (dépôt par `DocumentsDeTest`, `CLAIRE`/`ZOE`) ; Mots et Images de test par `ImagesDeTest`, `Lexique`.

## Tasks & Acceptance

**Execution:**
- [x] `back/src/main/resources/db/migration/V202612081100__importation_paire_verification.sql` -- colonnes et CHECK -- état de vérification d'AD-11.
- [x] `back/src/main/java/fr/corpusmots/vocabulaire/service/` -- détection sans Album ni Section, et validation d'un libellé de Sens sans création, si absentes -- seuls ajouts dans `vocabulaire`, AD-2 intact.
- [x] `back/src/main/java/fr/corpusmots/importation/persistance/` -- champs de `ImportPaire`, lecture d'une paire sous contrôle du brouillon et du propriétaire -- stockage.
- [x] `back/src/main/java/fr/corpusmots/importation/service/` -- `VerificationImport` (ou dans `Imports`) : `corriger`, `choisirSens`, `ecarter`, `retablir`, détection et Sens unique dans `lire` -- règles.
- [x] `back/src/main/java/fr/corpusmots/importation/api/` -- quatre opérations, DTO étendus -- contrat de la partie 2.
- [x] `back/src/test/java/fr/corpusmots/importation/api/` -- `VerificationImportResourceTest` (matrice) -- couverture.
- [x] `docs/realisation/deferred-work.md` -- entrée de la partie 2 -- découpage.
- [x] `front/openapi/` -- `./mvnw package -DskipTests`, puis versionner.

**Acceptance Criteria:**
- Given une correction, un choix de Sens ou un écart, when on compte les lignes de `mot` et `sens`, then elles sont inchangées.
- Given le module `importation`, when ArchUnit tourne, then aucune règle n'est violée.

## Implementation Notes

- Détection par lot : `DetectionMots.detecterFormes(formes)` (sans Album ni Section) rend, pour chaque forme, le Mot de même `forme_cle` (accents comptés : celui que reprendra `obtenirOuCreerMot`) et ses Sens visibles selon AD-2 (Images proposables et Sens retenus), « à compléter » en dernier. Seules la forme vide et la forme de plus de 100 caractères sont traitées en Mot nouveau sans recherche. `detecter` n'est pas réutilisé : son classement plante avec une Section nulle.
- `Lexique.libelleSensSaisi` valide un libellé de Sens sans rien créer ; `obtenirOuCreerSensSaisi` s'en sert.
- `VerificationImport` : `corriger`, `choisirSens`, `ecarter`, `retablir` sous verrou du brouillon (404, puis 409, puis 400) ; mises à jour JPQL en masse, sans charger les octets. `vues()` construit les paires avec une seule détection, pour `lireImport` et pour la réponse du dépôt.
- Règle du Sens unique calculée à la lecture, non enregistrée ; un `sensId` enregistré devenu invisible est ignoré. Une paire écartée n'est jamais « Sens à choisir ».
- Migration : trois CHECK de plus que la spec (libellé et catégorie du nouveau Sens ensemble, libellé de 1 à 40, catégorie connue).
- Hors de la frontière « pas de front », inévitable : les jeux de test de `carte-verification.spec.ts` et `importation.spec.ts` reçoivent les champs devenus obligatoires du client régénéré.
- La story 5.2 reste `in-progress` : la partie 2 (front) reste à faire.

## Review Triage Log

Passe 1 (2026-12-08) : Blind Hunter (BH), Edge Case Hunter (ECH), Verification Gap (VG).

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| VG-1 | Détection de plusieurs Mots dans un même appel jamais testée : une fuite de Sens entre Mots passerait | medium | Chaque brouillon de test n'a qu'une paire → patch (brouillon « loup », « four », « loup ») |
| VG-2 | Sens visible par un Sens retenu (Préparation) non testé sur le nouveau chemin | medium | Aucun test ne crée de `sens_retenu` → patch |
| VG-3 | Sens enregistré devenu invisible non testé | medium | La branche qui l'ignore peut disparaître sans échec → patch |
| BH-3 | Même cause que VG-3 : un choix devenu invisible est remplacé sans signal | low | Repli voulu (AD-2 : jamais un Sens invisible) ; un indicateur ajouterait un champ ; seul le test est retenu (VG-3) |
| VG-4 | Ordre des Sens détectés faiblement vérifié | low | Sens créés dans l'ordre alphabétique, aucun « à compléter » ; ajout d'assertions → patch |
| BH-1 | `openapi.json` absent du diff relu | false | Exclu volontairement du diff de revue (contrat généré, doublon du `.yaml`) ; régénéré et versionné |
| BH-2 | Un Mot extrait de plus de 100 caractères normalisés passe pour un Mot nouveau valide | low | Réel (extraction jusqu'à 200) ; un drapeau ajouterait un champ public ; la validation (5.4) devra le refuser → defer |
| ECH-1 | `choisirSens` accepte un nouveau Sens sur un Mot trop long | low | Groupé avec BH-2 |
| ECH-2 | Même constat que BH-2 | low | Groupé avec BH-2 |
| BH-4 | Un nouveau Sens de même libellé qu'un Sens existant sera réutilisé à la validation | false | Comportement d'AD-19 : « un Sens dont le libellé normalisé égale celui d'un Sens existant du même Mot est réutilisé en silence » |
| ECH-4 | Même constat que BH-4 (catégorie perdue) | false | Même règle d'AD-19 |
| BH-5 | Lecture en N+1 requêtes (`parCle` par forme) à chaque lecture et écriture | low | Réel ; quelques dizaines de paires au pilote ; une requête `in` changerait un Repository de `vocabulaire` → defer |
| BH-6 | Réponses d'erreur absentes du contrat OpenAPI | low | Usage de la maison (spec 4.1.1, BH-5) ; rejeté |
| BH-7 | Nouveaux codes sans message côté front | low | La partie 2 les traduit (règle d'AGENTS.md : chaque nouveau `code` traduit) ; rejeté |
| BH-8 | Le contrat n'exprime pas « l'un ou l'autre » (`sensId` / `nouveauSens`) | low | Même forme que `NouveauMotPreparationDto` ; refus `400` côté serveur ; rejeté |
| BH-9 | `maxLength: 40` du libellé mesuré avant nettoyage | low | Même règle que la Création de Sens existante ; rejeté |
| BH-10 | Valeurs dupliquées entre CHECK, constante et énumération | low | Usage de la maison (CHECK `<table>_<x>_valide`) ; rejeté |
| BH-11 | Cas non testés : id inconnus, forme de moins de 2 caractères, paire écartée corrigée, nouveau Sens sur Sens unique, même mot deux fois, seul Sens « à compléter » | low | Forme courte : voir ECH-3 (patch) ; même mot deux fois : couvert par VG-1 ; brouillon et paire inconnus déjà couverts (collègue, autre brouillon) ; le reste sans règle à vérifier ; rejeté |
| BH-12 | Preuve ArchUnit et vérification du front absentes | false | ArchUnit relancé et vert ; les tests du front sont relancés à la présentation |
| BH-13 | `DepotsImport.ouvert` partagé avec la vérification | low | Couplage interne au module, sans effet ; rejeté |
| BH-14 | Entité modifiable alors que les écritures passent par des mises à jour en masse | low | Aucun code ne charge puis modifie une paire ; rejeté |
| ECH-3 | Une forme de moins de 2 caractères qui égale un Mot existant visible est montrée en Mot nouveau | low | Réel (`LONGUEUR_MIN_SAISIE`) ; condition directe → patch |
| ECH-5 | Une paire écartée garde `sensAChoisir` | low | Correction directe → patch |
| ECH-6 | Écarter et rétablir ne rendent pas la détection | false | La spec fige `204` pour ces deux opérations |

## Spec Change Log

- 2026-12-08 — Portée (décision de Paul). La story 5.2 est découpée : cette partie 1 (back) et une partie 2 (front), inscrite dans `deferred-work.md`.

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: tests verts, `front/openapi/openapi.json` régénéré.
- `git status front/openapi` -- expected: contrat versionné après le build.

**Résultats (2026-12-08) :**
- `./mvnw -o verify` : 1 199 tests, 0 échec, BUILD SUCCESS, ArchUnit compris ; `front/openapi/` régénéré.
- Front (jeux de test touchés) : `npm test -- --watch=false` 1 405 tests verts, `npm run build` vert.
- Aucune vérification manuelle prévue par cette spec.
