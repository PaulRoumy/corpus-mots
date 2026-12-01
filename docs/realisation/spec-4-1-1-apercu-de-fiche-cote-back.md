---
title: 'Story 4.1 partie 1 : Aperçu d''une Fiche de cartes, côté back'
type: 'feature'
created: '2026-12-01'
status: 'done'
baseline_commit: 'a736c64abdaadaf4fb1ff3508f210e4b9e68cd6f'
route: 'dispatch'
review_loop_iteration: 1
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** le module `fiches` est vide. Rien ne calcule une Fiche de cartes à partir d'une Préparation, alors que l'Aperçu (4.1 partie 2) et les exports Word et PowerPoint (4.3, 4.4) doivent montrer exactement les mêmes cartes, dans le même ordre et sur les mêmes pages (FR-26, FR-27, AD-12).

**Approche :**
- `POST /api/fiches/apercu` ne stocke rien (AD-12). Il reçoit `preparationId`, `tri` (`saisie` | `alphabetique` | `categorie`), `cartesParPage` (1, 2, 4, 6 ou 8) et `motsExclus` (ids de Mots de Préparation, éventuellement vide).
- Il renvoie :
  - `titre` : le titre de l'Album, prérempli ;
  - `mots` : tous les Mots, avec `selectionne` ;
  - `pages` : chaque page numérotée liste ses cartes. Une carte porte `motPreparationId`, `forme`, et soit `image`, la représentation d'Image d'AD-16 (`FicheImageDto` : `id`, `proprietaireId`, `etat`, `aRemplacer`, `reutilisable`, repris tels que `vocabulaire` les a calculés), soit un `cadreVide` avec `image` nul ;
  - `nombreImagesSupprimees`.
- `fiches.service.Fiches` lit la Préparation par `PreparationsService.lire` et `motsDe`. Le 404 d'une Préparation de collègue vient de `preparations`. Le service exclut ensuite les Mots, trie et découpe en pages. Les exports réutiliseront ce calcul tel quel.
- Décisions de Paul (2026-12-01) :
  - **Source :** la Préparation entière seulement. Le Module comme source attend une story qui ajoutera le Module par Mot dans `preparations`, inscrite dans `deferred-work.md`.
  - **Mot « à illustrer » :** il est retenu par défaut. Sa carte a `cadreVide = a_illustrer`, et le Mot reste affiché dessous.
  - **Représentation de l'Image (revue, BH-2) :** la carte se conforme à AD-16 et porte l'objet `image` complet plutôt que `imageId` et `aRemplacer` seuls.
- Une Image `supprimee` (`aRemplacer = supprimee`, renvoyé à partir de l'Epic 6) donne une carte avec `cadreVide = image_supprimee` et `image` nul, comptée dans `nombreImagesSupprimees`. Une Image retirée de la Banque (`aRemplacer = retiree`) figure normalement.
- **Tri :**
  - `saisie` suit l'ordre de saisie ;
  - `alphabetique` utilise un `Collator` français, puis l'ordre de saisie ;
  - `categorie` range par catégorie dans cet ordre : nom, verbe, adjectif, adverbe, autre, puis sans catégorie. À l'intérieur d'une catégorie, l'ordre est alphabétique.

## Boundaries & Constraints

**Toujours :**
- Aucune Image n'est filtrée dans `fiches` : il reprend l'`ImageVue` que `Usages.imagesLiees` a calculée par `VisibiliteImages` (AD-2).
- `fiches` n'appelle `preparations` que par son paquetage `service`. Seuls des records `…Vue` et `…Commande` et des UUID franchissent la frontière (AD-1, AD-16).
- Les DTO ont des noms uniques, préfixés par `Fiche` ou `Apercu`.
- Une valeur hors liste ou un corps nul répond `400 requete.invalide`. Un id de `motsExclus` inconnu est ignoré.
- Régénérer et versionner `front/openapi/`.

**Jamais :**
- pas de front (partie 2) ;
- pas d'export, de crédits ni d'Apache POI (4.3) ;
- pas d'Écritures (4.2) ;
- pas de table, d'historique ni de migration (4.7) ;
- pas de source Module ;
- aucune modification de `PreparationsService` ni de `vocabulaire`.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Ouverture | Préparation « Roule galette », 6 Mots illustrés, `saisie`, 4 par page | `titre` « Roule galette » ; 2 pages (4 + 2) dans l'ordre de saisie |
| Tri alphabétique | « loup », « âne », « four », 8 par page | 1 page : « âne », « four », « loup » |
| Tri par catégorie | verbe « rouler », nom « four », Sens « à compléter » | « four », « rouler », puis le Mot sans catégorie |
| Grilles | 1, 2, 6 ou 8 par page, 7 Mots | 7, 4, 2 et 1 pages |
| Mot exclu | « four » dans `motsExclus` | absent des pages ; présent dans `mots` avec `selectionne = false` |
| À illustrer | Mot sans Image | carte `cadreVide = a_illustrer`, `image` nul |
| Image retirée | lien vers une Image `privee` d'un collègue | carte avec `image` : `id`, `proprietaireId` de Zoé, `etat = privee`, `aRemplacer = retiree`, `reutilisable = false` |
| Image supprimée | `ImageVue.aRemplacer = supprimee` (test unitaire) | `cadreVide = image_supprimee`, `image` nul, `nombreImagesSupprimees = 1` |
| Sélection vide | tous les Mots exclus, ou Préparation sans Mot | `pages` vide ; `mots` complet |
| Collègue, inconnu | Préparation de Zoé, id inconnu | `404 ressource.introuvable` |
| Invalide | `cartesParPage = 3`, `tri = "x"`, `preparationId` nul, corps nul | `400 requete.invalide` |

</frozen-after-approval>

## Code Map

- `back/src/main/java/fr/corpusmots/fiches/` : seulement trois `package-info.java` (`api`, `service`, `persistance`). Graphe AD-1 dans `back/src/test/java/fr/corpusmots/architecture/ReglesArchitecture.java:67-77` (`fiches → preparations, vocabulaire, referentiels`, déjà déclaré). Ne pas toucher aux fixtures `fixtures/fiches/…`.
- `preparations/service/PreparationsService.java`, à réutiliser sans modification :
  - `lire(UUID)` (l. 198-208) renvoie `PreparationVue` (`titreAlbum`, `nom`…) ;
  - `motsDe(UUID)` (l. 804-816) renvoie `List<MotPreparationVue>(id, motId, forme, ordre, sensId, libelleSens, categorieSens, themeId, ImageVue image)`, dans l'ordre de saisie ;
  - `mienne` lève `404 ressource.introuvable` (l. 843-847, 876).
- Côté `vocabulaire` :
  - `vocabulaire/service/ImageVue.java` (`id`, `aRemplacer`) ;
  - `VisibiliteImages.aRemplacer` (l. 41-44) ne renvoie aujourd'hui que `retiree` ou `null` ;
  - `CategorieGrammaticale` (`nom`, `verbe`, `adjectif`, `adverbe`, `autre`, `deValeur`) donne l'ordre du tri par catégorie.
- Modèle de Resource : `preparations/api/PreparationsResource.java`, avec `@Operation(operationId)`, `@Schema(required, nullable, enumeration)`, des DTO `de(Vue)` et `enCommande()`, et `commun/api/ErreurMetier`.
- Modèle de tests : `preparations/api/ImagesMotsPreparationResourceTest`.
  - Authentification par `@TestSecurity` + `@OidcSecurity`, avec les UUID `CLAIRE` et `ZOE`.
  - Données par `ImagesDeTest` (`image`, `lien`, `sensRetenu`), `ReferentielsDeTest` et `EnseignantsDeTest`.
  - Mots ajoutés par `POST /api/preparations/{id}/mots`.
  - Nettoyage dans `@BeforeEach` par `QuarkusTransaction.requiringNew()`.

## Tasks & Acceptance

**Execution:**
- [x] `back/src/main/java/fr/corpusmots/fiches/service/` -- `Fiches` (`@ApplicationScoped`, `apercu(ApercuFicheCommande)` → `ApercuFicheVue`), records `ApercuFicheCommande`, `ApercuFicheVue`, `PageFicheVue`, `CarteFicheVue`, `MotFicheVue`, enums `TriFiche` et `CadreVideFiche` (`a_illustrer`, `image_supprimee`) -- le calcul unique que reprendront l'Aperçu et les exports.
- [x] `back/src/main/java/fr/corpusmots/fiches/api/` -- `FichesResource` (`@Path("/fiches")`, `POST /apercu`, `operationId=apercuFiche`) et DTO (`ApercuFicheDto` en entrée, `ApercuFicheResultatDto`, `PageFicheDto`, `CarteFicheDto` avec `image` nullable, `FicheImageDto` construit depuis `ImageVue`, `MotFicheDto`), avec la validation 400 -- le contrat que le front de la partie 2 générera.
- [x] `back/src/test/java/fr/corpusmots/fiches/` -- `FichesResourceTest` (`@QuarkusTest` : ouverture, tri alphabétique, exclusion, à illustrer, Image retirée d'un collègue, sélection vide, 404 collègue et inconnu, 400) et `FichesTest` (unitaire : tri par catégorie, les cinq grilles, `supprimee` → cadre vide) -- couvre la matrice.
- [x] `front/openapi/` -- `./mvnw package -DskipTests`, puis versionner -- la CI vérifie la dérive.

**Acceptance Criteria:**
- Given le module `fiches`, when `./mvnw test -Dtest='fr.corpusmots.architecture.**'` tourne, then aucune règle ArchUnit n'est violée.
- Given un appel à l'Aperçu, when il réussit, then aucune ligne n'est écrite en base.

## Implementation Notes

- Code refait après la boucle BH-2 (passe 1) : la carte porte `ImageVue` côté service et `FicheImageDto` côté REST.
- Validation : la Resource refuse un corps nul et un tri inconnu (conversion en `TriFiche`) ; le service refuse une Préparation absente, un tri absent et une grille hors liste, pour les exports qui l'appelleront sans passer par la Resource.
- `motsExclus` : `null` ou vide vaut aucun ; un id inconnu ou nul est ignoré (passe 2, ECH2-1).
- `"supprimee"` reste un littéral dans `Fiches` jusqu'à l'Epic 6 (report VG-1 dans `deferred-work.md`).
- Tests : `FichesResourceTest` (10, dont `lApercuNEcritRien` pour le second critère) et `FichesTest` (6). Les données de test passent par l'API des Préparations, `Lexique` et `ImagesDeTest` ; l'Image retirée est simulée par une mise à jour SQL de son seul `etat`.
- Suivi : la story 4-1 reste `in-progress` dans `sprint-status.yaml` (et non `review`), la partie 2 (front) restant à faire.
- Vérification : `./mvnw verify` vert (903 tests, 0 échec), ArchUnit vert, `front/openapi/` régénéré.

## Spec Change Log

- 2026-12-01 — Portée (décision de Paul). La story 4.1 est découpée en deux parties : celle-ci (back) et 4.1 partie 2 (front), inscrite dans `deferred-work.md`. Le critère « choisir un Module comme source » est reporté, faute de Module par Mot (spec 2.3.3). Un Mot « à illustrer » est retenu avec un cadre vide. Les critères « export désactivé » et « crédits dans l'Aperçu » arrivent avec 4.3.
- 2026-12-01 — Revue, passe 1, constat BH-2 (intent_gap, décision (a) de Paul). La carte portait `imageId` et `aRemplacer` seuls, contre la règle d'AD-16 (« toute représentation REST d'une Image contient `id`, `proprietaireId`, `etat`, `aRemplacer`, `reutilisable` »). Amendé : la carte porte `image` (`FicheImageDto`, nul pour un cadre vide) ; Intent, matrice et tâches mis à jour. État évité : un contrat d'Image incomplet que l'Epic 6 aurait dû casser pour ajouter `etat`. KEEP : `Fiches.composer` statique et package-private (exclusion, tri par `Collator` français puis ordre de saisie, rang de catégorie par `CategorieGrammaticale`, découpage en pages, comptage des cadres `image_supprimee` sur les seules cartes retenues) ; validation 400 dans la Resource et dans le service ; `motsExclus` facultatif, ids inconnus ignorés ; `cartesParPage` sans énumération OpenAPI (valeurs dans la description) ; les 9 tests `FichesResourceTest` (dont la comparaison des comptes de lignes) et les 6 tests `FichesTest`, adaptés à `image`.

## Review Triage Log

Passe 1 (2026-12-01) : Blind Hunter (BH), Edge Case Hunter (ECH), Verification Gap (VG).

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| VG-1 | Le cadre `image_supprimee` dépend du littéral `"supprimee"`, que rien ne produit encore ; aucun test de bout en bout | medium | Lacune vérifiée par VG : `VisibiliteImages.aRemplacer` ne renvoie que `retiree` ou `null`. Injoignable avant l'Epic 6 → defer (test `FichesResourceTest` et constante partagée quand `supprimee` arrivera) |
| BH-1 | Même cause que VG-1 : littéral dupliqué ; conseil de tester `etat == SUPPRIMEE` | medium | Groupé avec VG-1. Tester `etat` dans `fiches` déciderait de l'affichage hors de `VisibiliteImages` (AD-2) : le signal reste `aRemplacer` |
| ECH-1 | `etat = SUPPRIMEE` avec `aRemplacer` nul garderait l'`imageId` | medium | Groupé avec VG-1 : aucun code n'écrit `SUPPRIMEE` aujourd'hui ; l'Epic 6 fixera le couple `etat`/`aRemplacer` |
| ECH-2 | `aRemplacer` hors de `retiree`/`supprimee` sortirait de l'énumération du DTO | false | `VisibiliteImages.aRemplacer` (l. 41-44) ne renvoie que `retiree` ou `null` ; `supprimee` devient un cadre vide avec `aRemplacer` nul |
| ECH-3 | `MotFicheDto`, `PageFicheDto`, `CarteFicheDto` ne commencent pas par `Fiche` | false | Convention de la maison : nom du module en second (`MotPreparationDto`, `CartePreparationVue`) ; unicité vérifiée par `nomsDeDtoUniques`, vert |
| BH-2 | `CarteFicheDto` ne porte pas la représentation d'Image d'AD-16 (`id`, `proprietaireId`, `etat`, `aRemplacer`, `reutilisable`) | medium | AD-16 l'exige pour « toute représentation REST d'une Image » ; la forme de la carte est fixée dans le bloc figé (Intent) → intent_gap, soumis à Paul |
| BH-3 | Validation écrite deux fois, avec trois messages | low | Réel mais sans effet pour l'utilisateur (même `code`) ; rejeté |
| BH-4 | `PreparationsService.lire` est lourd pour un titre, appelé à chaque réglage | low | Quelques requêtes par appel, pour un pilote d'environ 10 enseignants ; le corriger toucherait `PreparationsService`, exclu ; rejeté |
| BH-5 | Le contrat ne documente pas les réponses 404 et 400 | low | Le client généré n'en dépend pas ; rejeté |
| BH-6 | `cartesParPage` sans énumération, défaut 4 non documenté | low | L'énumération typerait l'entier en chaîne dans le client généré ; le défaut appartient au front (partie 2) ; rejeté |
| BH-7 | « Aucune écriture » vérifié par des comptes de lignes seulement | low | VG a vérifié que `lire`, `motsDe` et `imagesLiees` ne font que lire ; renforcer ajouterait de la complexité ; rejeté |
| BH-8 | Tri par catégorie testé sans base seulement | false | `MotsPreparationResourceTest:168` et `SensPreparationResourceTest:97` vérifient les vraies valeurs de `categorieSens` |
| BH-9 | Entrée mal formée non testée (chaîne au lieu d'UUID ou d'entier) | false | `ErreursMappers.jsonIllisible` et `jsonDeMauvaisType` (l. 65-74) répondent `400 requete.invalide` pour tout le back |
| BH-10 | « Export désactivé » sur sélection vide reporté sans entrée de suivi | low | Les crédits sont dans les critères de 4.3 et les derniers réglages dans FR-29 (4.7), mais « export désactivé » n'a de trace que dans le journal de la spec → defer |
| BH-11 | `sprint-status.yaml` n'a qu'une clé pour 4.1 : la story pourrait passer à `done` après la partie 1 | medium | Réel → patch : commentaire sur la ligne 4-1, et la story reste `in-progress` à la fin de cette partie |
| BH-12 | Q-2 (attribution ARASAAC) non mentionnée | false | La partie 1 n'a pas de crédits ; la corriger reviendrait à modifier cette spec ; rejeté |
| BH-13 | `MotFicheDto` trop mince pour la liste de la partie 2 | low | Aucun besoin établi ; la partie 2 pourra l'étendre ; rejeté |
| VG-o1 | Même constat que BH-7 | low | Rejeté avec BH-7 |
| VG-o2 | Une Image supprimée par sa propriétaire apparaît chez un collègue comme retirée, pas comme cadre vide | false | Comportement accepté jusqu'à l'Epic 6 (spec 3.6, rétrospective de l'Epic 3, E-3) |

Passe 2 (2026-12-01), sur le code refait après BH-2 : VG2, ECH2, BH2. Les constats de la passe 1 déjà tranchés et inchangés ne sont pas repris.

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| VG2-1 | `image.id` des cartes n'est vérifié par aucun test HTTP ; `illustrer` jette l'id de l'Image | medium | Lacune vérifiée par VG : un mauvais UUID dans `FicheImageDto.de` passerait toute la suite → patch (assertion dans les deux tests concernés) |
| ECH2-1 | `motsExclus: [null]` : `Set.copyOf` lève une NPE, réponse 500 | low | Réel (`Fiches.composer`, l. 356) ; correction directe (ignorer les éléments nuls, comme un id inconnu) → patch, groupé avec ECH2-3 et BH2-1 |
| ECH2-3 | Même cause : promesse de 400 non tenue pour un élément nul | low | Groupé avec ECH2-1 |
| BH2-1 | Même cause | low | Groupé avec ECH2-1 |
| ECH2-2 | `cartesParPage = 4.7` tronqué à 4 par Jackson, réponse 200 | low | Réel (`ACCEPT_FLOAT_AS_INT` par défaut, pour tout le back) ; le front n'envoie que des entiers ; le corriger change la configuration globale ; rejeté |
| BH2-2 | Pas de test 401 ni 403 `compte.inconnu_ou_inactif` | low | Protection globale (`default-roles-allowed=**`, `FiltreCompteActif`), déjà testée ailleurs ; rejeté |
| BH2-3 | Le titre ignore le `nom` de la Préparation | false | Le critère de la story dit « titre prérempli avec celui de l'Album » (`epics.md`, story 4.1) |
| BH2-4 | « Les exports réutiliseront ce calcul tel quel » : pas de titre en entrée | low | La composition (cartes, ordre, pages) est réutilisée ; le titre modifié arrivera avec la partie 2 et 4.3 ; rejeté |
| BH2-5 | `epic-4-context.md` ne dit pas la décision provisoire 1b sur Q-5 | low | Réel ; correction directe d'une phrase → patch (fait dans `epic-4-context.md`) |
| BH2-6 | Le départage par ordre de saisie n'est pas documenté partout | low | Cosmétique ; rejeté |
| BH2-7 | Le tri par catégorie dépend de l'ordre de déclaration de `CategorieGrammaticale` | low | L'ordre déclaré est celui de la spec ; une liste explicite ajouterait du code ; rejeté |
| BH2-8 | Le contrat liste `supprimee` dans `FicheImageDto` alors qu'elle devient un cadre vide | low | Énumérations reprises de la représentation d'Image d'AD-16 ; rejeté |
| BH2-9 | Champs du schéma sans description | low | Cosmétique ; rejeté |
| BH2-10 | `motsExclus` sans taille maximale | low | Appelant authentifié, Préparations de quelques dizaines de Mots ; rejeté |
| BH2-11 | `update image set etat = 'privee'` sans `WHERE` | low | Réel et fragile ; même site que VG2-1 → patch (mise à jour par id) |
| BH2-12 | Tenue de la spec : notes d'implémentation vides, passe 2 absente, tâche sans `lApercuNEcritRien` | false | Les notes et la passe 2 sont tenues par l'orchestration ; `review_loop_iteration` compte les boucles, pas les passes ; la tâche corrigerait cette spec ; rejeté |

## Design Notes

L'Aperçu est calculé côté back, pas dans le front. Le tri et le découpage en pages doivent être identiques dans l'Aperçu et dans les fichiers .docx et .pptx (UX-DR-34, AD-12), et le composant de crédits de 4.3 s'ajoutera à cette réponse. Il en coûte une requête par changement de réglage, que le front absorbe par son compteur contre les réponses périmées.

Grilles, en colonnes × lignes sur une page A4 portrait : 1 = 1×1, 2 = 1×2, 4 = 2×2, 6 = 2×3, 8 = 2×4. Le back ne renvoie que la composition des pages. La géométrie revient au front et aux exports.

Décisions prises pour la partie 2 (front), à reprendre dans sa spec :
- bouton plein « Générer une fiche » à droite de l'en-tête de la Préparation, vers la route différée `/fiches/generer?preparation=<id>` ;
- Réglages à gauche (titre modifiable, tri, cartes par page en puces de choix unique, liste des Mots avec cases à cocher), Aperçu à droite ;
- pages blanches `page-export`, titre en tête de la première page, Image grande (`ImageSecurisee`, taille `grande`), Mot dessous ;
- bouton « Retirer de la fiche » sur chaque carte. Une Image retirée de la Banque s'affiche sans badge ;
- police : décision 1b de Paul. Une police script provisoire sous licence OFL (Andika), servie par l'application, derrière un jeton `--cm-police-fiche-script`, à remplacer quand Q-5 sera tranchée ;
- les lignes de la matrice front : réponses croisées, page quittée, échec puis Réessayer, double clic sur « Retirer ».

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: tests verts, `front/openapi/openapi.json` régénéré.
- `cd back && ./mvnw test -Dtest='fr.corpusmots.architecture.**'` -- expected: ArchUnit vert.
- `git status front/openapi` -- expected: contrat versionné, aucun écart après le build.
