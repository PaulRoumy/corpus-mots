---
title: 'Rétrospective de l''Epic 3, action 18 : « Annuler » et duplication face aux Images retirées ou abandonnées, documentés et testés'
type: 'chore'
created: '2026-12-01'
status: 'done'
baseline_commit: '29392e0828d28d4c34d1d6ed4cba6ad80dca51a5'
route: 'dispatch'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** constats A-2 et A-3 de `docs/realisation/epic-3-retro-2026-11-30.md`.
- **A-2.** Quand on retire un Mot puis qu'on clique « Annuler », le Mot revient sans son Image si elle a été retirée de la banque ou abandonnée. Le comportement est accepté (décision de Paul, rétrospective de l'Epic 3), mais `EXPERIENCE.md` ne le dit pas. Le seul test (`ImagesMotsPreparationResourceTest` l. 345) n'est pas parti d'un vrai lien.
- **A-3.** La duplication d'une Préparation lie l'Image telle quelle, sous verrou depuis la story 3.6. Seul l'état `supprimee`, forcé en SQL, est testé ; une Image abandonnée ou retirée par une collègue ne l'est pas.

**Approche :** des tests et une phrase de documentation, sans changer de code de production.
- **Tests back** partant de vrais liens : Zoé lie l'Image versée de Paul par réutilisation.
  - Après « Ne plus verser » confirmé, Zoé retire le Mot puis le rétablit avec l'ancien `imageId` : `201`, Mot « à illustrer », aucun lien.
  - Paul supprime l'Image, qui devient `abandonnee`. Zoé retire le Mot qui portait le dernier lien : l'Image est effacée. Le rétablissement donne le Mot sans image, sans erreur.
  - L'Image est abandonnée et un autre lien la garde : le rétablissement ne la relie pas non plus, l'Image reste `abandonnee` et l'autre lien est intact.
  - Duplication par Zoé d'une Préparation qui lie une Image `abandonnee`, puis une Image retirée (privée de Paul) : le lien est copié tel quel, et l'Image abandonnée a maintenant deux liens.
- **`EXPERIENCE.md`**, sous « Annuler plutôt que confirmer » des Interaction Primitives (environ l. 200) : « Annuler » rétablit le Mot à sa place, avec son Sens et son Thème. Si son Image n'est plus disponible (retirée de la banque, ou supprimée par sa propriétaire et effacée), il revient « à illustrer » et l'annonce le dit. Une phrase sur la duplication (ligne Carte de Préparation, environ l. 162) : les Images sont liées telles quelles, même retirées.

## Boundaries & Constraints

**Toujours :** les tests passent par l'API comme un vrai parcours (réutilisation, `DELETE /api/images/{id}/versement?confirme=true`, `DELETE /api/images/{id}`, `DELETE` puis `POST .../mots/retablissement`, `POST .../duplication`). Ils réutilisent les aides existantes (`SuppressionImagesResourceTest`, `GestionPreparationsResourceTest`, `ImagesDeTest`) et se placent dans les classes de test existantes.

**Jamais :** aucun changement de code de production, de contrat ou de migration. L'annonce du rétablissement d'un lot (« N mots rétablis. ») ne mentionne pas les Images perdues ; ce manque est noté dans `deferred-work.md` et non corrigé ici.

</frozen-after-approval>

## Code Map

- Rétablissement : `PreparationsResource` l. 210 à 225, `PreparationsService.retablirMot` l. 408 à 435, `Usages.lierImageSiPossible` l. 146 à 154 (`proposable`), `Usages.libererPreparationMot` l. 375 à 382, `SuppressionsImages.supprimerLiens` l. 81 à 100.
- Duplication : `Usages.copierPreparation` l. 397 à 432 (verrou l. 425).
- Tests :
  - `back/src/test/java/fr/corpusmots/preparations/api/ImagesMotsPreparationResourceTest.java` : l. 345 (test actuel), aide `retablir` l. 459.
  - `back/src/test/java/fr/corpusmots/vocabulaire/api/SuppressionImagesResourceTest.java` : `photo` l. 391, `preparation` l. 396, `reutiliser` l. 406, `supprimer` l. 412, `effacee` l. 421 ; test proche l. 202.
  - `back/src/test/java/fr/corpusmots/preparations/api/GestionPreparationsResourceTest.java` : l. 217, aides `dupliquer` l. 356, `reutiliser` l. 376.
  - Placer les tests dans la classe qui a déjà les aides utiles ; au besoin, ajouter une aide privée plutôt qu'une nouvelle classe.
- `docs/ux-designs/ux-corpus-mots-2026-10-28/EXPERIENCE.md` l. 162 et l. 200.
- `docs/realisation/deferred-work.md` : nouvelle entrée sur l'annonce du lot (`front/src/app/preparations/preparation.ts` `retablirLot`, l. 1628 à 1632).

## Tasks & Acceptance

**Exécution :**
- [x] Trois tests de rétablissement depuis un vrai lien (retirée, abandonnée effacée, abandonnée gardée par un autre lien).
- [x] Deux tests de duplication (abandonnée, retirée).
- [x] `EXPERIENCE.md` et l'entrée de `deferred-work.md`.

**Critères d'acceptation :**
- Étant donné le Mot de Zoé illustré par l'Image versée de Paul, quand Paul retire l'Image de la banque (ou la supprime) et que Zoé retire puis rétablit le Mot, alors le Mot revient « à illustrer » sans erreur, et `EXPERIENCE.md` décrit ce cas.

## Implementation Notes

- Les cinq tests sont dans `SuppressionImagesResourceTest`, qui a déjà les aides `photo`, `preparation`, `reutiliser`, `effacee` et Zoé, Paul, Marc : `retablirAvecLImageRetireeDeLaBanqueRetablitLeMotSansImage`, `retablirApresLEffacementDeLImageAbandonneeRetablitLeMotSansImage`, `retablirSansRelierUneImageAbandonneeGardeeParUnAutreLien`, `dupliquerCopieLeLienVersUneImageAbandonnee`, `dupliquerCopieLeLienVersUneImageRetireeDeLaBanque`. Aides privées ajoutées : `retirer` (le `DELETE` du Mot, qui doit encore renvoyer `image.id`), `retablir` (`POST .../mots/retablissement` avec le Mot, le Sens, la place, le Thème et l'Image renvoyés par le retrait, comme le front après « Annuler »), `retirerPuisRetablir` ; le test de l'Image abandonnée vérifie l'effacement entre le retrait et le rétablissement, `dupliquer`, `lienCopie`.
- Les tests s'exécutent comme Zoé (`@TestSecurity`, une seule identité par test). Les gestes de Paul passent donc par le service, comme les tests voisins de la classe : `SuppressionsImages.supprimer` et `Versements.nePlusVerser(image, true, …)`, que `DELETE /api/images/{id}` et `DELETE /api/images/{id}/versement?confirme=true` appellent directement. Les gestes de Zoé (réutilisation, retrait, rétablissement, duplication) passent par l'API.
- Le troisième lien qui garde l'Image abandonnée est un lien de Marc posé par `ImagesDeTest.lien`, comme `retirerUnLienQuiNEstPasLeDernierGardeLImage`.
- Aucun écart avec le comportement décrit : aucun code de production modifié.

## Spec Change Log

## Review Triage Log

Revue 1 (Blind Hunter BH, Verification Gap VG ; pas d'Edge Case Hunter, aucun code de production ne change).

- VG-2 (medium, patch) : l'aide `retirerPuisRetablir` envoyait l'`imageId` du test, sans prouver que la réponse du retrait porte encore `image.id` pour une Image privée ou abandonnée (le front l'utilise pour son annonce), et omettait `themeId`. L'aide reprend maintenant `image.id` et `themeId` de la réponse du retrait, comme le front.
- BH-5 (low, patch) : l'effacement n'était vérifié qu'après le rétablissement. Il est vérifié aussi entre le retrait et le rétablissement.
- BH-1 / VG-4 (low, patch) : `EXPERIENCE.md` disait « supprimée par sa propriétaire et effacée », alors qu'une Image abandonnée gardée par un autre lien n'est pas reliée non plus. Formulation corrigée.
- BH-2 / VG-1 (low, patch) : « l'annonce le dit » n'est vrai que pour un Mot retiré seul. Phrase restreinte, le lot renvoie à `deferred-work.md`.
- VG-7 / BH-10 (low, patch) : l'entrée de `deferred-work.md` citait `retablir` et des numéros de ligne fragiles. Elle cite maintenant `retablirMot` et `retablirLot`.
- VG-6 (low, accepté) : les gestes de Paul passent par les services (`Versements.nePlusVerser`, `SuppressionsImages.supprimer`) et non par l'API, contre la limite « Toujours ». `@TestSecurity` ne donne qu'une identité par test ; les ressources ne font que déléguer à ces méthodes et sont testées par l'API ailleurs dans la classe. Écart signalé à Paul.
- BH-3 / BH-4 / BH-9 (false) : la place, le Sens, le Thème et le cas témoin d'une Image disponible reliée sont déjà testés (`ImagesMotsPreparationResourceTest`, `retirerPuisAnnulerRetablitLaMemeImage` l. 316, et tests voisins).
- BH-6 / VG-5 (defer, rejeté) : le retrait par l'administrateur (`supprimee`) n'existe pas avant l'Epic 6 ; il passe par la même règle `proposable`.
- BH-7 (low, rejeté) : la duplication est vérifiée en base ; l'affichage d'une Image retirée dans une Préparation est testé par la story 3.5.
- BH-8 (false) : `SuppressionsImages.supprimer` et `ImagesDeTest.lien` sont transactionnels ; même motif que les tests voisins.
- VG-3 (patch, avec VG-2), VG-8 (false) : `verify` complet lancé à la clôture.

## Verification

**Commandes :**
- `cd back && ./mvnw verify` (`JAVA_HOME` sur un JDK 25, `DOCKER_HOST=npipe:////./pipe/podman-corpus-mots-machine`) : tests verts, `front/openapi/` inchangé.

**Résultats :**
- 2026-12-01 : `./mvnw -q test -Dtest='SuppressionImagesResourceTest'` : 21 tests, 0 échec (dont les 5 nouveaux), relancé après la revue. `./mvnw verify` complet non relancé ici ; aucun changement de production ni de contrat, donc `front/openapi/` inchangé.

Vérification à la clôture : back `./mvnw verify` 887 tests, une erreur hors périmètre : `BanqueImagesResourceTest.laPremierePageFiltreeDeCinqCentsImagesRepondEnMoinsDeDeuxSecondes` dépasse le délai de lecture (30 s) sur la recherche par mot (l. 549) dans la suite complète, et passe seul. Elle se reproduit à l'identique sans les tests de cette action (882 tests, même erreur), donc antérieure ; à examiner à part. `SuppressionImagesResourceTest` 21 tests verts ; `front/openapi/` inchangé. Front non touché.
