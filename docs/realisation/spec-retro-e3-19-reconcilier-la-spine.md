---
title: 'Rétrospective de l''Epic 3, action 19 : réconcilier la spine (AD-14, lien de collègue, codes 404, « à remplacer »)'
type: 'docs'
created: '2026-12-01'
status: 'done'
baseline_commit: 'd2d3c106ab393cc8b1a5ecf1924c84b034f7ff12'
route: 'direct'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** la spine (`docs/architecture/architecture-corpus-mots-2026-10-29/ARCHITECTURE-SPINE.md`) ne décrit plus le code livré par l'Epic 3 sur quatre points. Ce sont les constats C-2, D-4 et E-3 de `docs/realisation/epic-3-retro-2026-11-30.md`.

**Approche :** corriger la spine seule, pour qu'elle décrive le code tel qu'il est. Aucun code ne change.
1. **AD-14 (l. 170).** `lien_image` ne se modifie pas que par `Usages`. `SuppressionsImages.supprimer` supprime les liens du propriétaire. Tout retrait de lien d'`Usages` passe par `SuppressionsImages.supprimerLiens`, qui verrouille les Images concernées dans l'ordre des identifiants (AD-17), supprime les liens, puis efface les Images `abandonnee` restées sans lien. La duplication verrouille aussi les Images avant de copier leurs liens.
2. **AD-3, « lien de collègue » (l. 100).** Une seule règle : un lien dont l'enseignant n'est pas le propriétaire. Comme la suppression retire d'abord les liens du propriétaire, « un lien restant » revient au même qu'« un lien de collègue restant ». Les Notifications vont à chaque collègue distinct lié.
3. **Codes 404 sur une Image invisible (D-4).** Ajouter la règle au tableau des conventions (ligne « Erreurs », l. 247) :
   - `404 image.indisponible` pour un geste qui exige que l'Image soit proposable : verser, « Ne plus verser », lier, remplacer, réutiliser ;
   - `404 ressource.introuvable` pour la Carte d'identité : lecture, modification, suppression.

   Aucun des deux ne révèle si l'Image existe.
4. **« À remplacer » (l. 103, et l. 182 en renvoi).** `retiree` est renvoyé pour une Image `privee` ou `abandonnee` lue par un autre que son propriétaire : une Image supprimée par sa propriétaire s'affiche donc « retirée ». `supprimee` est réservé à la suppression par l'administrateur (Epic 6, FR-31) et n'est pas encore renvoyé.

## Boundaries & Constraints

**Toujours :** garder le style de la spine (règles brèves, noms de méthodes réels) ; vérifier chaque affirmation contre le code avant de l'écrire.

**Jamais :** aucun changement de code, de contrat ou de décision ; ne pas renuméroter les AD.

</frozen-after-approval>

## Code Map

- `back/.../vocabulaire/service/SuppressionsImages.java` (`supprimer`, `supprimerLiens`, `effacerAbandonneesSansLien`), `Usages.java` (`libererPreparationMot`, `copierPreparation` avec verrou), `RetraitsBanque.java`.
- `LienImageRepository` : `existePourImage`, `existeHorsEnseignant`, `enseignantsHorsProprietaire`.
- `VisibiliteImages.aRemplacer` (l. 46 à 48).
- Codes : `Versements.CODE_IMAGE_INDISPONIBLE`, `PreparationsService.CODE_IMAGE_INDISPONIBLE`, `Images.CODE_RESSOURCE_INTROUVABLE` (`imageDuProprietaire`).

## Tasks & Acceptance

**Exécution :**
- [x] Les quatre corrections de la spine, chacune vérifiée contre le code.

**Critères d'acceptation :**
- Étant donné la spine corrigée, quand on la compare au code de `vocabulaire.service`, alors AD-14, la règle du lien de collègue, les codes 404 et les valeurs d'`aRemplacer` correspondent au code.

## Implementation Notes

- AD-3 : règle du lien de collègue complétée (liens du propriétaire supprimés d'abord, donc « un lien restant » = « un lien de collègue restant » ; Notifications `image_retiree` et `image_supprimee` à chaque collègue distinct) ; « à remplacer » décrit d'après `VisibiliteImages.aRemplacer` (`privee` ou `abandonnee` pour un non-propriétaire, `supprimee` réservé à l'Epic 6).
- AD-14 : `SuppressionsImages` ajouté comme second point d'écriture de `lien_image` (`supprimer`, `supprimerLiens` appelé par `retenir`, `libererPreparationMot` et `libererPreparation`), et verrou de `copierPreparation`.
- Conventions, ligne « Erreurs » : `image.indisponible` (Versements, PreparationsService : lier, illustrer, rétablir sans refus) contre `ressource.introuvable` (`Images.imageDuProprietaire`, `carteIdentite`, `SuppressionsImages.supprimer`).
- La ligne d'AD-11 (l. 182) liste déjà `aRemplacer` (`null`, `retiree`, `supprimee`) : inchangée, la précision est dans AD-3.

## Spec Change Log

## Review Triage Log

## Verification

- Relecture de chaque phrase modifiée contre le code cité (pas de commande : documentation seule).

Vérification à la clôture : chaque affirmation vérifiée dans `SuppressionsImages`, `Usages` (l. 318, 379, 392, 425), `VisibiliteImages` l. 48, `Versements` l. 31 et 94, `PreparationsService` l. 459 et 504, `Images` l. 48 et 326. Pas de revue en trois couches : route directe, documentation seule.
