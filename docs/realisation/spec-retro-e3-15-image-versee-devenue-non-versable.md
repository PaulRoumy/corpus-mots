---
title: 'Rétrospective de l''Epic 3, action 15 : une Image versée devenue non versable quitte la Banque'
type: 'bugfix'
created: '2026-11-30'
status: 'done'
baseline_commit: 'f469efdf408b156066bb56625d20f897d6a70352'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-3-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** `Images.modifierDescription` ignore l'`etat`. Une Image `versee` passée en `image_album`, en type inconnu, sous une licence non partageable ou sans source reste dans la Banque, et toute l'école peut la voir et la lier, contre la règle de versement (AD-4). Constat A-1 de `docs/realisation/epic-3-retro-2026-11-30.md`.

**Approche (décision de Paul, 2026-11-30) :**
- La modification est toujours enregistrée, sans confirmation ni blocage. Si l'Image était `versee` et que sa nouvelle description n'est plus versable (même règle que `Verser` : `Images.versabilite`), elle passe à `privee` dans la même transaction, par `vocabulaire.service`, comme « Ne plus verser » confirmé : verrou `SELECT … FOR UPDATE`, puis une Notification `image_retiree` par collègue distinct lié.
- La Carte d'identité renvoyée a déjà `etat = privee` et la raison dans `versabilite`. Le front l'applique comme toute Carte enregistrée et annonce (polie) « L'image n'est plus dans la banque : <raison>. », par exemple « L'image n'est plus dans la banque : licence non partageable. » Pas de Bandeau « Annuler ».

## Boundaries & Constraints

**Toujours :** seul `vocabulaire.service` change l'`etat` (AD-3), dans la transaction de la modification (AD-17). Une Image `privee` ou `versee` restée versable ne change pas d'état. Le Sens « à compléter » ne compte pas (il ne bloque pas le versement). Le retrait par l'administrateur (`retrait_admin_motif`) est hors sujet : il ne peut pas apparaître par une modification de la propriétaire.

**Jamais :** pas de nouveau code d'erreur ni de refus ; pas de Notification à la propriétaire ni sans lien de collègue ; aucun cycle d'injection CDI entre `Images` et `Versements` (extraire au besoin la transition partagée dans une classe du même paquetage) ; pas de changement de contrat OpenAPI.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Album | Versée, liée par Zoé et Marc ; type → `image_album` | `200`, `etat = privee`, `versabilite = image_album` ; 1 Notification `image_retiree` chacun ; absente de la Banque de Zoé |
| Licence | Versée ; image libre, licence → Pixabay | `privee`, `licence_non_versable` |
| Source vidée | Versée ; image libre, source vidée | `privee`, `source_manquante` |
| Sans collègue | Versée, aucun lien de collègue ; devient non versable | `privee`, aucune Notification |
| Reste versable | Versée ; licence ARASAAC → CC0, ou auteur modifié | reste `versee`, aucune Notification |
| Privée | Privée ; devient non versable | reste `privee`, aucune Notification |
| Front | Carte d'une Image versée ; enregistrement qui la rend `privee` | annonce « L'image n'est plus dans la banque : <raison>. », badge « versée » retiré, raison sous « Verser » |
| Front, autre changement | Enregistrement sans changement d'état | aucune annonce de retrait |

</frozen-after-approval>

## Code Map

- `back/.../vocabulaire/service/Images.java` `modifierDescription` (l. 118 à 142) : verrouiller l'Image avant la lecture de l'état (`imageDuProprietaire(id, ens, true)`, l. 309 à 321), puis après `decrire`, si `etat` vaut `versee` et `Images.versabilite(image)` (l. 674) n'est pas `versable`, déléguer la transition. Mettre à jour la Javadoc.
- `back/.../vocabulaire/service/Versements.java` : `nePlusVerser` (l. 102 à 122) et `notifierRetrait` (l. 128 à 137) font déjà `changerEtat(PRIVEE)`, `flush` et la Notification. `Versements` injecte `Images` (`cartes`) : pour éviter le cycle, extraire cette transition dans une classe package-private du paquetage (par exemple `RetraitsBanque.retirer(Image)`) utilisée par `nePlusVerser` et par `modifierDescription`.
- `back/.../vocabulaire/api/ImagesResource.java` : Javadoc de `PUT /images/{id}/description` et de la classe (l. 55 à 80), sans changement de contrat.
- Tests : `back/src/test/java/fr/corpusmots/vocabulaire/api/DescriptionImageResourceTest.java` (une méthode par ligne back de la matrice) ; aides `ImagesDeTest.lien`, `NotificationsDeTest.de` et `versee` comme dans `VersementImagesResourceTest` (l. 681).
- Front :
  - `front/src/app/commun/carte-identite/carte-identite.ts` : la modification de description passe par `modificationDescription` (l. 1939 à 1950) et le flux commun d'enregistrement (`transmettre`, l. 1849). Comparer l'`etat` avant et après la Carte reçue ; annonce par `annonceur` (`LiveAnnouncer`, l. 893), raison par `raisonVersement` de `commun/versement/raisons-versement.ts` (l. 69).
  - Spec : `carte-identite.spec.ts`.

## Tasks & Acceptance

**Exécution :**
- [x] Back : transition partagée, `modifierDescription` sous verrou, Javadoc ; tests de la matrice dans `DescriptionImageResourceTest`.
- [x] Front : annonce du retrait dans `carte-identite.ts` et sa spec.

**Critères d'acceptation :**
- Étant donné mon Image versée que Zoé utilise, quand je la passe en image d'album, alors elle quitte la Banque, Zoé reçoit une Notification et voit « image retirée de la banque » dans sa Préparation.

## Implementation Notes

- Transition partagée extraite dans `vocabulaire/service/RetraitsBanque.java` (package-private, `retirer(Image)`), utilisée par `Versements.nePlusVerser` et `Images.modifierDescription` ; pas de cycle `Images` ↔ `Versements`.
- Front : `phraseRetireeDeLaBanque` dans `commun/versement/raisons-versement.ts` ; annonce dans `CarteIdentite.envoyer` ; paquet initial inchangé (599,96 kB).

## Spec Change Log

## Review Triage Log

Revue 1 (Blind Hunter BH, Edge Case Hunter ECH, Verification Gap VG).

- ECH-3 / VG-1 / BH-5 (low, patch) : l'annonce du retrait part aussi quand le panneau a été fermé ou a changé d'Image pendant l'envoi, sans test ni mention. Gardé à dessein (c'est le seul signal du retrait, comme `appliquer` reçoit la Carte) : test qui le fixe et Javadoc.
- BH-2 (low, patch) : le commentaire du test d'album affirme que l'Image est absente de la Banque de Zoé, alors qu'il interroge celle de Claire (identique pour tout non-propriétaire). Commentaire corrigé.
- BH-9 (low, patch) : `EXPERIENCE.md` ne dit pas qu'une modification peut sortir une Image versée de la Banque. Une phrase ajoutée au Panneau Carte d'identité.
- ECH-1 / ECH-2 (false) : un réenregistrement identique d'une Image versée non versable n'arrive pas, le front n'envoie rien quand la description est identique (`modificationDescription`) ; et si une Image versée non versable existait (données antérieures au correctif), la retirer est le comportement voulu. Une Image versée ne porte pas de `retrait_admin_motif` : le retrait par l'administrateur n'existe pas encore (Epic 6) et rendra l'Image privée.
- ECH-4 (low, rejeté) : après « Ne plus verser » dans un autre onglet, un enregistrement de classement annoncerait le retrait ; l'annonce reste vraie (l'Image n'est plus dans la banque). Cas rare ; la correction ajoute une condition.
- BH-1 (low, rejeté) : la lecture `aRemplacer = retiree` d'une Image privée liée par un collègue est déjà testée (story 3.5, partie 1, `VisibiliteImagesTest`).
- BH-3 (low, rejeté) : le résumé `@Operation` n'est pas changé, la spec exclut tout changement de contrat ; la Javadoc porte la règle.
- BH-4 (low, rejeté) : pas de test de concurrence ni de retour arrière pour le verrou ; `@Transactional` REQUIRED et le motif `imageDuProprietaire(..., true)` sont ceux des autres transitions.
- BH-6 (low, rejeté) : la vignette d'une Image devenue privée reste dans la Banque filtrée jusqu'au rechargement, comportement accepté par la story 3.5 (« Le total ne change pas »).
- BH-7 (low, rejeté) : `phraseRetireeDeLaBanque` répète le début de `MESSAGE_NE_PLUS_VERSEE` ; cosmétique.
- BH-8 (false) : les notes et la vérification de la spec se remplissent à la clôture.
- BH-10 (false) : la Notification `image_retiree` sans motif est la décision de Paul (rétrospective de l'Epic 3).
- BH-11 (low, rejeté) : la Javadoc dit déjà « sans refus ni nouveau code » ; nuance de formulation.

## Verification

**Commandes :**
- `cd back && ./mvnw verify` (`JAVA_HOME` sur un JDK 25, `DOCKER_HOST=npipe:////./pipe/podman-corpus-mots-machine`) : tests verts, `front/openapi/` inchangé.
- `cd front && npm test -- --watch=false && npm run build` : tests verts, paquet initial ≤ 600 kB.

Vérification à la clôture : back `./mvnw verify` 882 tests, 0 échec, `front/openapi/` inchangé ; front `npm test` 1 122 tests verts (un échec de délai de `banque.spec.ts` pendant le `verify` concurrent, vert seul puis dans une relance complète), `npm run build` 599,96 kB.
