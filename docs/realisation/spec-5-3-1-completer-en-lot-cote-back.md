---
title: 'Story 5.3 partie 1 : compléter et écarter les paires en lot, côté back'
type: 'feature'
created: '2026-12-08'
status: 'done'
baseline_commit: '51fc3ab2a2c8938bd73facf203dc5ef2c78a47bb'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-5-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** une paire de brouillon d'Import n'a ni Album, ni Module, ni Thème, ni Section, ni source, ni licence, et son type ne change pas. Ranger 80 paires une à une est impossible (FR-24, UJ-2).

**Approche :** le brouillon garde, par paire, les valeurs de classement d'une Image. Un endpoint de lot les applique à une liste de paires, champ par champ ; un champ absent de la requête n'est touché sur aucune paire. Un second endpoint écarte ou rétablit une liste de paires en une requête.

- **Champs de lot :** `albumId`, `moduleId`, `themeIds`, `retirerThemeIds`, `sections`, `retirerSections`, `typeImage`, `source`, `licence`.
  - **Album, Module, Thèmes :** UUID de `referentiels`, vérifiés par `referentiels.service`, sans clé étrangère (AD-1, AD-22). Le Module est indépendant de l'Album, comme sur une Image (V202611131020).
  - **Thèmes et Sections :** `themeIds` et `sections` s'**ajoutent** à ceux de chaque paire (doublons ignorés) ; `retirerThemeIds` et `retirerSections` les enlèvent. Une même valeur à ajouter et à retirer dans la requête → 400 `requete.invalide`.
  - **Album ou Module retiré :** `retirerAlbum` ou `retirerModule` à vrai les remet à nul.
  - **Source :** 500 caractères au plus, rognée ; vide = retirée.
  - **Licence :** une licence du Sélecteur (`Licence.choisissable()`).
  - **Type :** l'un des 4 types d'AD-8.
- **« Album d'origine requis » :** une paire de type « image d'album » sans Album le signale (`albumRequis`) ; la validation (5.4) la refusera.
- **Image libre sans source ni licence :** elle reste importable, sans signal. La versabilité reste calculée par `Versabilite` après l'import (AD-4).
- **Lecture :** chaque paire de `lireImport` et des réponses rend ses valeurs, avec le nom de l'Album, du Module et des Thèmes.
- **Écart en lot :** idempotent, comme l'écart unitaire.
- Toute la requête réussit ou échoue : aucune paire n'est modifiée si une valeur ou une paire est refusée.
- Décisions de Paul (2026-12-08) :
  - **découpage** : cette partie 1 (back), puis une partie 2 (front), inscrite dans `deferred-work.md` ;
  - **Thèmes et Sections en lot** : ajout, avec une action « Retirer » (et non remplacement).

## Boundaries & Constraints

**Toujours :**
- AD-2 conservé : aucune Image n'est lue ni filtrée ; Album, Module et Thème sont des référentiels de l'école, sans visibilité par enseignant.
- Écriture sous verrou du brouillon, comme `VerificationImport` : 404 (brouillon d'un collègue ou paire d'un autre brouillon), puis 409 `importation.brouillon_clos`, puis 400.
- Aucune requête qui charge les octets des images ; un lot de 200 paires reste une poignée de requêtes SQL.
- Migration `V<AAAAMMJJHHMM>__importation_paire_classement.sql`, limitée aux tables d'`importation`.
- Contrat `front/openapi/` régénéré et versionné.

**Jamais :**
- pas de front (partie 2) ;
- pas de validation ni de création d'Image (5.4) ;
- aucune modification de `vocabulaire` ni de `referentiels` au-delà d'une lecture par leur `service`.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Album en lot | 3 paires, `albumId` | les 3 paires ont l'Album ; leurs autres champs ne changent pas |
| Champ absent | lot avec seulement `sections` | Album, Thèmes, type, source et licence intacts |
| Thèmes et Sections ajoutés | paire A avec « loup » ; lot A+B `themeIds: [automne]`, `sections: [ms]` | A : loup, automne ; B : automne ; ms ajoutée aux Sections de chacune |
| Retirer un Thème | lot `retirerThemeIds: [loup]`, `retirerSections: [ps]` | « loup » et ps retirés là où ils sont, sans effet ailleurs ; même valeur ajoutée et retirée → 400 `requete.invalide` |
| Album requis | type « image d'album » sans Album | `albumRequis = true` ; Album appliqué ensuite → `false` |
| Type changé | « image d'album » puis « image libre » | `albumRequis = false`, l'Album reste enregistré |
| Retirer | `retirerAlbum: true` | Album à nul ; `albumId` et `retirerAlbum` ensemble → 400 `requete.invalide` |
| Source | `"  ARASAAC  "`, puis `""` | « ARASAAC », puis nulle ; plus de 500 caractères → 400 `importation.source_invalide` |
| Licence | licence non choisissable (`usage_pedagogique_album`) | 400 `requete.invalide` |
| Référentiel inconnu | `albumId`, `moduleId` ou un `themeId` inconnu | 400 `importation.album_introuvable`, `.module_introuvable` ou `.theme_introuvable` ; aucune paire modifiée |
| Liste vide ou doublons | `paireIds: []` ; ids répétés | 400 `requete.invalide` ; doublons appliqués une fois |
| Paire étrangère | un id d'un autre brouillon dans la liste | 404 `ressource.introuvable` ; aucune paire modifiée |
| Lot sans champ | seulement `paireIds` | 400 `requete.invalide` |
| Écart en lot | `ecartee: true` puis `false` sur 3 paires | 204 ; paires écartées puis rétablies ; répété → même état |
| Brouillon clos | lot ou écart en lot | 409 `importation.brouillon_clos` |
| Paire écartée | lot qui la contient | valeurs appliquées (elle peut être rétablie) |

</frozen-after-approval>

## Code Map

- `back/src/main/resources/db/migration/V202612081100__importation_paire_verification.sql` -- dernier état d'`import_paire` (`type_image` CHECK 4 valeurs, commentaire « changé en lot par la story 5.3 »). Nouvelles colonnes : `album_id`, `module_id`, `source`, `licence` (CHECK sur les licences choisissables) ; tables filles `import_paire_section` et `import_paire_theme` (clé étrangère vers `import_paire` dans le module, suppression en cascade), sur le modèle de `image_section`, `image_theme` (V2026111310xx).
- `back/src/main/java/fr/corpusmots/importation/persistance/ImportPaire.java` (:22-70), `PaireResume`, `ImportPaireRepository` -- mises à jour JPQL en masse (`corriger`, `ecarter`) : modèle pour les mises à jour de lot ; `resumeDuBrouillon` à étendre (ou requêtes par lot des Sections et Thèmes pour `vues()`).
- `back/src/main/java/fr/corpusmots/importation/service/VerificationImport.java` -- verrou (`brouillons.verrouille`, `DepotsImport.ouvert`, `Imports::introuvable` :164-172), `vues()` (une détection pour toutes les paires). Ajouter `completerEnLot` et `ecarterEnLot` ici ou dans un `LotImport` voisin.
- `back/src/main/java/fr/corpusmots/referentiels/service/ReferentielsService.java` -- `albums(ids)` :436, `modules(ids)` :450, `themes(ids)` :474 (existence et noms en une requête), `album(id)` :430. AD-1 autorise importation → referentiels.
- `back/src/main/java/fr/corpusmots/vocabulaire/service/TypeImage.java`, `Licence.java` (`choisissable()` :27) -- valeurs ; `Images.java` : `LONGUEUR_MAX_TEXTE = 500` :59, `texte()` :556, `albumDOrigine` :527 (règle d'AD-4), `licence()` :541 (licence imposée pour photo et album : la validation 5.4 l'appliquera ; le brouillon garde la licence choisie). `Section` (ps, ms, gs).
- `back/src/main/java/fr/corpusmots/importation/api/ImportsResource.java` -- ajouter `PATCH /imports/{id}/paires` (`completerPairesImport`, rend les paires modifiées) et `PUT /imports/{id}/paires/ecart` (`ecarterPairesImport`, corps `{paireIds, ecartee}`, 204). `ImportPaireDto` gagne `album {id, titre}`, `module {id, nom}`, `themes [{id, nom}]`, `sections`, `source`, `licence`, `albumRequis`.
- Tests : `back/src/test/java/fr/corpusmots/importation/api/VerificationImportResourceTest.java` (helpers `paires(proprietaire, mots…)`, Claire et Zoé) -- modèle pour un `LotImportResourceTest`.

## Tasks & Acceptance

**Execution:**
- [x] `back/src/main/resources/db/migration/V202612081200__importation_paire_classement.sql` -- colonnes et tables filles -- stockage du lot.
- [x] `back/src/main/java/fr/corpusmots/importation/persistance/*` -- champs, mises à jour en masse, lecture des Sections et Thèmes par lot -- persistance.
- [x] `back/src/main/java/fr/corpusmots/importation/service/*` -- `completerEnLot`, `ecarterEnLot`, vue étendue avec `albumRequis` et noms -- règles.
- [x] `back/src/main/java/fr/corpusmots/importation/api/*` -- deux endpoints, DTO étendus -- API.
- [x] `back/src/test/java/fr/corpusmots/importation/api/LotImportResourceTest.java` -- une méthode par ligne de la matrice, et le compte des requêtes SQL d'un lot de 50 paires borné -- couverture.
- [x] `front/openapi/` -- régénéré ; jeux de test du front complétés pour les champs devenus obligatoires -- contrat.
- [x] `docs/realisation/deferred-work.md` -- entrée de la partie 2 -- découpage.

**Acceptance Criteria:**
- Given un lot appliqué, when le brouillon est relu par `lireImport`, then chaque paire rend les valeurs appliquées et les noms d'Album, Module et Thèmes.
- Given `./mvnw verify`, when il tourne, then les tests et ArchUnit passent.

## Implementation Notes

- Migration `V202612081200__importation_paire_classement.sql` : `album_id`, `module_id`, `source` (≤ 500), `licence` (CHECK sur les 6 licences du Sélecteur) ; tables `import_paire_section` et `import_paire_theme` (cascade, index sur `theme_id`).
- `LotImport.completer` et `ecarter` : verrou du brouillon (404), brouillon ouvert (409), puis toute validation (400), y compris la forme de la requête : la ressource transmet les valeurs brutes. Référentiels lus sous verrou (`moduleVerrouille`, `themesVerrouilles`), Album comme `Images.albumDOrigine`. Toutes les valeurs sont vérifiées avant la première écriture ; mises à jour JPQL en masse, sans charger les octets.
- Plafonds : 1000 paires distinctes par requête (doublons acceptés, appliqués une fois), 100 Thèmes par liste. Une liste vide ou un `retirer…: false` ne compte pas comme une valeur.
- Licence modifiable en lot mais non retirable. `albumRequis` faux pour une paire écartée, comme `sensAChoisir`.
- Lecture : noms d'Album, Module et Thèmes lus par lot dans `referentiels` ; un référentiel supprimé est ignoré (Album ou Module nul, `albumRequis` recalculé, Thème omis). Thèmes en ordre français, Sections dans l'ordre PS, MS, GS.
- La 5.4 devra relire les référentiels à la validation (entrée de `deferred-work.md`). Les 4 nouveaux codes seront traduits en partie 2.
- Jeux de test du front complétés pour les champs devenus obligatoires du client régénéré.

## Review Triage Log

Passe 1 (2026-12-08) : Blind Hunter (BH), Edge Case Hunter (ECH), Verification Gap (VG).

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| ECH-5, BH-1 | Les 400 de forme partent avant le verrou : 400 au lieu de 404 ou 409 | medium | Contredit l'ordre figé de la spec → patch (contrôles après le verrou, tests) |
| BH-2 | Javadoc « aucune liste n'est null » fausse pour `paireIds` | low | → patch |
| ECH-1 | Référentiel supprimé entre contrôle et écriture : UUID orphelin accepté | low | Lectures verrouillées existantes (`moduleVerrouille`, `themesVerrouilles`, modèle `Images.classer`) → patch |
| ECH-3, BH-6 | Les doublons comptent dans le plafond de 1000 | low | Contredit le contrat → patch |
| ECH-2, BH-3 | Listes de Thèmes sans limite, une insertion par Thème | low | → patch (100 Thèmes au plus par liste) |
| BH-10 | Pas d'index sur `import_paire_theme.theme_id` | low | Migration non publiée → patch |
| VG-1, BH-4 | Lecture d'un référentiel supprimé non testée | medium | → patch |
| VG-2 | Ordre français des Thèmes non vérifié | low | → patch |
| BH-5, BH-11 | Branches de validation et lecture de 50 paires non testées | low | → patch (null dans les listes, écart sans `paireIds`, requêtes SQL de `lireImport`) |
| ECH-4 | Source mesurée en unités UTF-16 | low | Même mesure que `Images.texte` pour une Image ; rejeté |
| BH-7 | Réponses d'erreur absentes du contrat | low | Usage de la maison (spec 5.2.1, BH-6) ; rejeté |
| BH-8 | Licences listées en quatre endroits | low | Usage de la maison (CHECK de `type_image`) ; rejeté |
| BH-9 | Écart unitaire et en lot, verrou recopiés | low | Deux méthodes courtes dans le même module ; rejeté |
| BH-10 bis | `Collator` partagé ; Sections triées par l'ordre de l'énumération | false | `RuleBasedCollator.compare` est synchronisé ; l'ordre PS, MS, GS est celui de `Section`, testé |
| BH-12 | Données personnelles et exploitation non relues | false | Le brouillon est déjà décrit comme conservé tant que l'Import n'est pas terminé (spec 5.1.1) ; la source n'est pas une donnée personnelle |

## Spec Change Log

- 2026-12-08 — Portée et règle de lot (décisions de Paul) : story 5.3 découpée en back puis front ; Thèmes et Sections ajoutés en lot, avec retrait.

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: tests verts, `front/openapi/` régénéré.
- `cd front && npm test -- --watch=false` -- expected: tests verts (jeux de test touchés).

**Résultats (2026-12-08) :**
- `./mvnw -o verify` : 1 219 tests, 0 échec, BUILD SUCCESS, ArchUnit compris ; `front/openapi/` régénéré.
- Front : `npm test -- --watch=false` 1 442 tests verts, `npm run build` vert.
- Aucune vérification manuelle prévue par cette spec.
