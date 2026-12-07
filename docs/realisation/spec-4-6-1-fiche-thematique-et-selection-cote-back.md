---
title: 'Story 4.6 partie 1 : Fiche thématique par filtre et depuis une sélection de la Banque, côté back'
type: 'feature'
created: '2026-12-07'
status: 'done'
baseline_commit: '4b8a1862a95a47a744311ccbae09136f848bc4f1'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** une Fiche ne part que d'une Préparation (`preparationId`). FR-26 et UJ-4 demandent aussi :
- une Fiche à partir de filtres de Banque, tous Albums confondus (la « Fiche thématique ») ;
- une Fiche à partir d'une sélection d'Images faite dans la Banque.

**Approche :** l'Aperçu et les deux exports acceptent trois sources exclusives : `preparationId`, `filtres` ou `imageIds`. Pour les deux nouvelles, les Images sont lues par `vocabulaire.service`, et seules les `proposable` figurent (AD-12). Le front fera l'objet d'une partie 2.

Décisions de Paul (2026-12-07) :
- **Une carte par Image :** un Mot qui a trois Images donne trois cartes, et on retire une Image à la fois. La planche regroupe sur une rangée les Images d'un même Sens, 4 au plus, prises dans la source sans autre lecture.
- **Limite :** une Fiche thématique compte au plus 100 Images, dans l'ordre de la Banque. Au-delà, le résultat signale que la liste est tronquée.
- **Découpage :** back d'abord, front ensuite.

Décisions de l'agent, dans ce cadre :
- **Titre prérempli :** le nom du Thème filtré, sinon vide. Vide aussi pour une sélection.
- **Ordre de saisie :** pour ces sources, le tri `saisie` suit l'ordre de la Banque (filtres) ou l'ordre reçu (sélection).
- **Sélection :** une Image de la sélection qui n'est pas ou plus `proposable` est écartée sans erreur.
- **Retrait :** il se fait par identifiant d'Image. Pour une rangée de planche, le front enverra tous les identifiants de la rangée.

## Boundaries & Constraints

**Toujours :**
- **Visibilité (AD-2) :** seul `vocabulaire.service` décide, par `VisibiliteImages` ; `fiches` ne filtre aucune Image. Filtres : `Images.banque` avec la provenance demandée (déjà `proposable` en SQL).
- **Source unique :** exactement une source, sinon `400 requete.invalide`. Au plus 100 `imageIds`, sinon `400`. Provenance, Thème, Section et catégorie inconnus : `400`.
- **Socle commun :** crédits, fichiers, Modèles, Écritures, export Word et PowerPoint inchangés.
- **Préparation :** le chemin `preparationId` garde exactement son comportement.
- **Contrat :** régénéré, `front/openapi/` versionné. `preparationId` passe facultatif.

**Jamais :**
- aucune écriture ;
- aucun changement du front hors `front/openapi/` (le client garde la compilation : le front continue d'envoyer `preparationId`).

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Thématique nominale | `filtres` : Thème « automne », GS, provenance `tout` | une carte par Image `proposable` correspondante, de tous les Albums ; titre « automne » ; `tronquee: false` |
| Jamais celle d'un collègue | même filtre ; un collègue a une Image privée « automne » GS, et une versée | la versée figure, la privée jamais (test dédié) |
| Provenance « mes-mots » | `filtres.provenance: "mes-mots"` | seulement les Images de l'enseignant (privées et versées) |
| Sans résultat | filtre qui ne trouve rien | aucune page, `credits` vide ; l'export Word ne contient que le titre |
| Plus de 100 | 130 Images correspondent | 100 cartes, les premières dans l'ordre de la Banque ; `tronquee: true` |
| Sélection | `imageIds` [B, A] (ordre reçu), tri `saisie` | cartes B puis A ; titre vide |
| Sélection non proposable | `imageIds` avec une Image privée d'un collègue et une abandonnée | toutes deux écartées sans erreur |
| Retrait | `motsExclus` contient l'identifiant d'une Image de la source | cette carte disparaît |
| Planche thématique | 5 Images d'un même Sens, `modele: "planche"` | une rangée : la 1re en `image`, les 3 suivantes en `autresImages` ; la 5e ouvre une rangée suivante |
| Deux sources | `preparationId` et `filtres` | `400 requete.invalide` |
| Aucune source | ni l'un ni l'autre | `400 requete.invalide` |
| Trop d'Images | 101 `imageIds` | `400 requete.invalide` |
| Préparation inchangée | requête actuelle avec `preparationId` | réponse identique à aujourd'hui |
| Cas front | — | Ne s'applique pas : aucun front dans cette partie. |

</frozen-after-approval>

## Code Map

- `back/src/main/java/fr/corpusmots/vocabulaire/service/Images.java` :
  - filtres : réutiliser `banque(provenance, filtres, Pagination.de(0, 100))` (l. 577). `TAILLE_MAX` vaut 100, et le `total` renvoyé donne `tronquee` ;
  - sélection : nouvelle lecture `List<ImageBanqueVue> proposablesParIds(List<UUID> ids)`, dans l'ordre reçu, limitée aux Images `proposable` pour l'enseignant courant, via `visibilite.proposable`. Lecture seule ; les vues sont construites comme `banque` (l. 707-718).
- `vocabulaire/service/FiltresBanqueCommande.java` et `ProvenanceImages.java` : à réutiliser tels quels.
- `fiches/api/ApercuFicheDto.java` et `ExportFicheDto.java` :
  - `preparationId` devient facultatif ;
  - nouveaux champs `filtres` (`FiltresFicheDto` : `provenance`, requis dans l'objet, valeurs `mes-mots`/`banque`/`tout` ; `themeId`, `section`, `categorie` facultatifs, mêmes valeurs que `GET /images`) et `imageIds` (au plus 100) ;
  - les descriptions de `motsExclus` et de `CarteFicheDto.motPreparationId` disent : identifiant de l'Image pour ces sources.
- `fiches/api/ApercuFicheResultatDto.java` : `tronquee` (booléen, `required`, faux hors filtres).
- `fiches/service/ApercuFicheCommande.java` : la source devient un type scellé ou trois champs exclusifs (`preparationId`, `FiltresFiche`, `imageIds`) ; validation dans `Fiches.valider` (l. 265).
- `fiches/service/Fiches.java` :
  - introduire un élément interne commun (`id`, `forme`, `article`, `ordre`, `sensId`, `categorie`, `image`) ;
  - `MotPreparationVue` y est converti, et `ImageBanqueVue` aussi (`id` = celui de l'Image, `ordre` = rang dans la source, Sens et catégorie de `sens`) ;
  - `composer` (l. 297-323) et `comparateur` (l. 347-360) travaillent sur cet élément ;
  - la planche d'une source d'Images regroupe par `sensId` après exclusion et tri. La première Image va dans `image`, au plus 3 suivantes dans `autresImages`. `imagesProposablesParSens` n'est pas appelé ;
  - titre : le nom du Thème via `ReferentielsService.theme(UUID)` (l. 468) ; un Thème inconnu donne `400` (le graphe AD-1 autorise `fiches` → `referentiels`) ;
  - l'export (`preparerExport`, l. 173) passe par le même Aperçu.
- `fiches/api/FichesResource.java` : convertir les DTO en commande (valeurs inconnues → `400`), mettre à jour les descriptions.
- Tests :
  - `fiches/api/FichesResourceTest.java` : une ligne de la matrice par test, avec un collègue et des Images de chaque `etat`, préparées comme dans `vocabulaire/api/BanqueImagesResourceTest.java` ;
  - `fiches/service/FichesTest.java` : composition et regroupement de la planche.

## Tasks & Acceptance

**Execution:**
- [x] `Images.java` : `proposablesParIds`.
- [x] DTO, `ApercuFicheCommande`, `FichesResource.java` : sources au contrat, validation.
- [x] `Fiches.java` et `FichesTest.java` : élément commun, sources, titre, `tronquee`, planche par Sens.
- [x] `FichesResourceTest.java` : matrice, dont le test « jamais une Image non versée d'un collègue » ; régénérer `front/openapi/`.

**Acceptance Criteria:**
- Given une Fiche thématique exportée en Word et en PowerPoint, when on l'ouvre, then elle respecte le Modèle, les Écritures et le titre, et ses crédits couvrent toutes ses Images.
- Given `./mvnw verify` (ArchUnit compris), when il tourne, then tout est vert ; given `npm test` et `npm run build` avec le client régénéré, then vert.

## Spec Change Log

- 2026-12-07 (implémentation) : `tronquee` étant `required`, le client régénéré rend obligatoire ce champ dans `ApercuFicheResultatDto` ; la fixture typée de `front/src/app/fiches/generation/generation-fiche.spec.ts` reçoit `tronquee: false` pour que `npm test` compile. Seul écart au « aucun changement du front hors `front/openapi/` », limité à un test.

## Review Triage Log

- 2026-12-07, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - low, patch :
    - filtre `categorie` jamais vérifié en positif ;
    - retrait d'une rangée de planche par tous ses identifiants non testé ;
    - limite de 100 comptée avec doublons et nuls ;
    - `imageIds: []` compté comme une source : désormais tenu pour absent ;
    - `tronquee` exposé à un écart entre le comptage et la lecture ;
    - ordre de la troncature (fin de l'alphabet perdue) non écrit ;
    - cas non testés : Image supprimée dans une sélection, planche d'une sélection, tri par catégorie d'une sélection, Section en « mes-mots » ;
    - double contrôle de `proposablesParIds` non documenté ;
    - Javadoc et descriptions restées « Préparation », lignes trop longues.
  - reject :
    - `front/openapi/` et docs hors du diff : exclus exprès, la dérive est vérifiée par `verify` ;
    - export sans signal de troncature : l'export suit l'Aperçu, où la partie 2 affichera l'avertissement ;
    - noms `motPreparationId`, `motsExclus` pour des identifiants d'Image : choix d'éviter de casser le contrat, écrit dans les descriptions ;
    - identifiant de rangée de planche instable et retrait de la rangée par sa seule tête : la décision figée fait envoyer tous les identifiants de la rangée par le front ;
    - homonymes indiscernables : comme pour une Préparation, les Fiches ne montrent pas le libellé du Sens (DESIGN.md, « peu de texte »).

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: vert, `front/openapi/` sans écart.
- `cd front && npm test -- --watch=false && npm run build` -- expected: vert.
