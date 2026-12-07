---
title: 'Story 4.7 partie 1 : historique des Fiches et « Refaire », côté back'
type: 'feature'
created: '2026-12-07'
status: 'done'
baseline_commit: '3fe7cfa7e64fc6097f411665d2134b803a51508f'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** une Fiche exportée ne laisse aucune trace. L'enseignant ne peut ni retrouver ses Fiches passées ni en refaire une avec les mêmes réglages (FR-29). La Génération de Fiche ne reprend pas non plus les réglages de sa dernière Fiche.

**Approche :**
- **Enregistrement :** chaque export Word ou PowerPoint réussi enregistre dans `fiches` la source et les réglages, jamais le fichier (AD-12).
  - **Source :** Préparation, filtres ou sélection.
  - **Réglages :** Modèle, Écritures, article, tri, cartes par page, titre et consigne.
- **Lecture :** `GET /fiches` rend l'historique de l'enseignant courant, du plus récent au plus ancien. Elle donne de quoi afficher une Ligne d'historique et rouvrir la même Fiche. Le front s'en sert aussi pour reprendre les derniers réglages.
- **Source disponible :** à la suppression d'une Préparation, ses Fiches sont marquées `source_disponible = false`, dans la même transaction (AD-15).
- **Découpage :** le front fera l'objet d'une partie 2.

Décisions de Paul (2026-12-07) :
- **Sources :** seulement les trois qui existent : Préparation, filtres et sélection. Le Module viendra avec sa source.
- **Taille :** les 50 Fiches les plus récentes, sans pagination.
- **Doublons :** un export identique au plus récent de l'enseignant (même source, mêmes réglages) remet seulement sa date à jour.
- **Découpage :** back d'abord, front ensuite.

Décisions de l'agent :
- **Mots retirés :** ils ne sont pas enregistrés. « Refaire » repart de tous les Mots de la source.
- **Format :** ni stocké ni rendu. Un export Word puis PowerPoint identique ne fait donc qu'une ligne.
- **Libellé de la source :** pris à l'export et figé.
  - Préparation : son nom.
  - Filtres : le nom du Thème, s'il y en a un.
  - Sélection : aucun.

  Le front compose la phrase affichée.
- **Thème supprimé :** à la suppression d'un Thème, les Fiches filtrées sur ce Thème sont aussi marquées `source_disponible = false`, par le même mécanisme. Sans cela, « Refaire » mènerait à un `400 Thème inconnu`.
- **Pas de suppression :** une ligne d'historique ne se supprime pas.

## Boundaries & Constraints

**Toujours :**
- **Propriétaire :** chaque Fiche appartient à l'enseignant qui l'a exportée (`enseignant_id`). Un enseignant ne lit jamais l'historique d'un collègue.
- **Enregistrement après génération :** il n'a lieu que si le fichier a été généré, dans une transaction courte. Aucune transaction ne reste ouverte pendant la génération. Un export refusé (`400`, `404`) ou en échec n'enregistre rien.
- **Modules (AD-1, AD-22) :** la Préparation et le Thème sont référencés par UUID, sans clé étrangère.
- **Observateurs (AD-15) :** `@Observes` synchrones, `@Transactional(MANDATORY)`, comme `ThemesDesPreparations`.
- **Migration :** une seule, `V<AAAAMMJJHHMM>__fiches_fiche.sql`, limitée à la table `fiche`.
- **Contrat :** régénéré, `front/openapi/` versionné.
- **Aperçu et exports :** leurs réponses et leurs fichiers ne changent pas.

**Jamais :**
- ni le fichier généré ni les Mots retirés en base ;
- aucun changement du front hors `front/openapi/` ;
- aucune écriture pendant l'Aperçu.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Export d'une Préparation | export Word réussi, Préparation « Loup », Modèle cartes | une Fiche : source `preparation`, `preparationId`, libellé « Loup », réglages complets, `sourceDisponible: true`, date de l'export |
| Export thématique | export PowerPoint, filtres Thème « automne », GS, `tout` | source `filtres` avec ces filtres, libellé « automne » |
| Export d'une sélection | `imageIds` [B, A] | source `selection`, `imageIds` [B, A] dans cet ordre, libellé nul |
| Export refusé | titre de 101 caractères (`400`), ou Préparation d'un collègue (`404`) | aucune Fiche |
| Doublon | même export deux fois de suite, ou Word puis PowerPoint | une seule Fiche ; sa date est celle du dernier export |
| Pas un doublon | même source, Thème ou titre changé ; ou identique à une Fiche plus ancienne que la dernière | une nouvelle Fiche |
| Historique | 55 Fiches | `GET /fiches` en rend 50, les plus récentes d'abord |
| Collègue | un collègue a exporté | ses Fiches ne figurent jamais dans mon historique |
| Vide | aucune Fiche | `[]` |
| Préparation supprimée | suppression d'une Préparation qui a 2 Fiches | les 2 passent à `sourceDisponible: false` dans la transaction de suppression ; si la suppression échoue, rien ne change |
| Thème supprimé | suppression d'un Thème filtré par une Fiche | cette Fiche passe à `sourceDisponible: false` ; les autres restent |
| Aperçu | `POST /fiches/apercu` | aucune Fiche |
| Cas front | — | Ne s'applique pas : aucun front dans cette partie. |

</frozen-after-approval>

## Code Map

- `back/src/main/resources/db/migration/V202612071000__fiches_fiche.sql` (style de `V202611271000__notifications_notification.sql`) : table `fiche`.
  - Identité et propriétaire : `id uuid PK DEFAULT uuidv7()`, `enseignant_id uuid NOT NULL`.
  - Source :
    - `source_type text NOT NULL CHECK IN ('preparation','filtres','selection')` ;
    - `preparation_id uuid`, `provenance text`, `theme_id uuid`, `section text`, `categorie text`, `image_ids uuid[]` ;
    - `source_libelle text`, `source_disponible boolean NOT NULL DEFAULT true`.
  - Réglages : `modele`, `ecritures text[]`, `afficher_article`, `tri`, `cartes_par_page`, `titre`, `consigne` (`NOT NULL`, consigne `''` par défaut).
  - Date : `exportee_le timestamptz NOT NULL DEFAULT now()`.
  - Contrainte de cohérence entre `source_type` et les colonnes de source.
  - Index `(enseignant_id, exportee_le DESC)`, plus des index sur `preparation_id` et `theme_id`.
- `fiches/persistance/` : entité `Fiche` et `FicheRepository`, sur le modèle de `preparations/persistance/` :
  - `recentes(enseignantId, 50)` ;
  - `derniere(enseignantId)` ;
  - `marquerPreparationIndisponible(preparationId)` ;
  - `marquerThemeIndisponible(themeId)`.
- `fiches/service/HistoriqueFiches.java` (nouveau) :
  - `enregistrer(ExportFicheCommande, String titreNettoye, String consigneNettoyee, String libelleSource)`, `@Transactional`. Si la dernière Fiche de l'enseignant a la même source et les mêmes réglages, seule `exportee_le` change ; sinon une nouvelle ligne ;
  - `recentes()` rend des `FicheHistoriqueVue` ;
  - les observateurs de `PreparationSupprimee` et de `ThemeSupprime`.
- `fiches/service/Fiches.java` :
  - `exporterWord` et `exporterPowerPoint` (l. 219, 236) appellent `historique.enregistrer(...)` après la génération des octets ;
  - le libellé de la source se calcule dans `preparerExport` :
    - nom de la `PreparationVue` déjà lue ;
    - nom du Thème déjà lu pour le titre ;
    - nul pour une sélection ;
  - le transporter dans le record `Export`, sans nouvelle lecture.
- `fiches/api/` :
  - `FicheHistoriqueDto` : `id`, `titre`, `modele`, `ecritures`, `afficherArticle`, `tri`, `cartesParPage`, `consigne`, `source` (`SourceFicheDto` : `type`, `preparationId`, `filtres` en `FiltresFicheDto`, `imageIds`, `libelle`), `sourceDisponible`, `exporteeLe` ;
  - `FichesResource` : `@GET` sur `/fiches`, avec la description « 50 plus récentes, de l'enseignant courant ».
- `deploiement/RESTAURATION.md` (l. 3) : ajouter l'historique des fiches à l'énumération de ce que remplace une restauration.
- `deploiement/README.md` : à relire, à changer seulement s'il énumère les données conservées.
- `front/src/app/compte/donnees-personnelles.ts` : à relire. Il déclare déjà « l'historique des Fiches que vous générez » (l. 56).
- Tests :
  - `fiches/api/HistoriqueFichesResourceTest.java` (nouveau) : une ligne de la matrice par test, avec un collègue ;
  - suppression d'une Préparation et d'un Thème par leurs ressources ;
  - rollback démontré comme dans les tests existants des observateurs de `ThemeSupprime`.

## Tasks & Acceptance

**Execution:**
- [x] Migration, entité et Repository.
- [x] `HistoriqueFiches.java` : enregistrement, doublon, lecture, observateurs.
- [x] `Fiches.java` : enregistrement après chaque export réussi, libellé de la source.
- [x] DTO et `FichesResource.java` : `GET /fiches` ; régénérer `front/openapi/`.
- [x] Tests : matrice ; `RESTAURATION.md`.

**Acceptance Criteria:**
- Given un export qui lève une exception pendant la génération, when il échoue, then aucune Fiche n'est enregistrée.
- Given `./mvnw verify` (ArchUnit compris), when il tourne, then tout est vert et `front/openapi/` n'a pas d'écart ; given `npm test` et `npm run build` avec le client régénéré, then vert.

## Spec Change Log

- 2026-12-07 (implémentation) :
  - la ligne « Export refusé » de la matrice cite un titre de 101 caractères, mais la limite du code est `LONGUEUR_MAX_TITRE` = 200 : le test emploie 201 caractères, l'intention (export refusé, aucune Fiche) est inchangée ;
  - une Préparation sans nom prend pour libellé le titre de son Album, comme l'interface ;
  - un export en doublon met aussi à jour le libellé figé ;
  - après revue : pas de test d'échec de génération Word, `ExportWord` rattrapant toute erreur sur les Images ; l'ordre « enregistrer après la génération » est le même code que pour PowerPoint, testé.

## Review Triage Log

- 2026-12-07, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - medium, patch :
    - un échec de l'enregistrement de l'historique transformait un export réussi en `500` : enregistrement désormais au mieux, avec un avertissement journalisé.
  - low, patch :
    - contrôle des doublons sans verrou : verrou consultatif par enseignant ;
    - `exportee_le` pris au début de la transaction : `clock_timestamp()`, et `id` ajouté à l'index ;
    - une valeur stockée illisible cassait tout l'historique : la ligne est écartée ;
    - normalisation de la sélection faite deux fois : la composition transmet la source ;
    - `GET /fiches` sans `@APIResponse` et « 50 » écrit en dur ;
    - disponibilité d'une sélection non décrite ;
    - tests manquants : doublon champ par champ, libellé mis à jour, Fiche d'un collègue marquée, échec de génération Word.
  - defer :
    - Préparation ou Thème supprimé entre la composition et l'enregistrement : Fiche enregistrée « disponible » ;
    - purge de l'historique à la suppression de compte (AD-18), comme pour les Notifications.

    Les deux sont inscrits dans `deferred-work.md`.
  - reject :
    - sélection marquée indisponible quand une Image disparaît : les Images non `proposable` sont écartées à « Refaire », comme décidé en 4.6 ;
    - purge au-delà des 50 lignes : lignes petites, conservées tant que le compte existe ;
    - jeu de données de test irréaliste : les chemins de lecture sont couverts par les tests d'export ;
    - `front/openapi/` et docs hors du diff : exclus exprès, la dérive est vérifiée par `verify`.

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: vert, `front/openapi/` sans écart.
- `cd front && npm test -- --watch=false && npm run build` -- expected: vert.
