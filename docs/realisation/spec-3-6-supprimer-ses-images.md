---
title: 'Story 3.6 : Supprimer ses Images sans casser le travail des autres'
type: 'feature'
created: '2026-11-30'
status: 'done'
baseline_commit: 'aec16941507e2037f533fc73a8918de604516bc5'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-3-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** un enseignant ne peut pas supprimer une de ses Images : Mes mots s'encombre, et rien ne garantit qu'un ménage ne priverait pas les collègues des Images qu'ils utilisent (FR-20, AD-3).

**Approche :**
- **Back :** `DELETE /images/{id}` (propriétaire seul), sous `SELECT … FOR UPDATE` de l'Image (AD-17), dans une seule transaction :
  - sans lien de collègue (`lien_image.enseignant_id <> image.proprietaire_id`) : mes liens vers elle sont supprimés, puis la ligne `image` (fichiers, Sections et Thèmes partent en cascade). Mes Mots concernés redeviennent « à illustrer » ;
  - avec un lien de collègue : mes liens sont supprimés, l'Image passe à `abandonnee` (hors de Mes mots et de la Banque), chaque collègue distinct lié reçoit une Notification, même s'il a déjà été prévenu par « Ne plus verser » ;
  - quand le dernier lien d'une Image `abandonnee` est supprimé (retrait du Mot, changement d'Image ou de Sens, suppression de la Préparation), l'Image est effacée dans la même transaction.
- **Notification `image_supprimee`** (décision de Paul, nouveau type) : « L'image de « chat » (animal) a été supprimée de la banque. Vos préparations la gardent, marquée « image retirée de la banque ». », date dessous, Sens omis s'il vaut « à compléter », comme `image_retiree`.
- Chez le collègue, une Image `abandonnee` liée s'affiche comme une Image retirée : `aRemplacer = retiree`, badge « image retirée de la banque », `reutilisable = false`.
- **Front :** bouton « Supprimer l'image » dans la Carte d'identité, pour le propriétaire seul. Dialogue de confirmation (titre « Supprimer cette image ? », phrase « Elle sera effacée de vos préparations, où ses mots redeviendront « à illustrer ». Les collègues qui l'utilisent la garderont, marquée « image retirée de la banque ». », bouton « Supprimer l'image », « Annuler » par défaut). Après succès, le panneau se ferme. Dans la Banque, l'Image quitte la grille et le total baisse. Dans la Préparation, les Mots qui la montraient deviennent « à illustrer » et « Image supprimée. » est annoncé. Pas de Bandeau « Annuler ».

## Boundaries & Constraints

**Toujours :** seul `vocabulaire.service` change `etat` et efface une Image (AD-3). Toute suppression de lien verrouille d'abord, dans l'ordre des identifiants (`verrouillees`), les Images dont des liens vont être supprimés : ni un retrait de lien simultané à la suppression par le propriétaire, ni deux retraits simultanés de liens ne laissent une Image `abandonnee` sans lien. Une Image d'un collègue que je peux voir répond `403 image.reservee_au_proprietaire` ; une Image que je ne peux pas consulter (privée d'un collègue, `abandonnee` à moi) répond `404 ressource.introuvable`. Régénérer et versionner `front/openapi/`. Textes en français, au vouvoiement.

**Jamais :** pas de suppression en lot ni depuis la grille (la Carte d'identité seulement) ; pas d'état `supprimee` ni de pierre tombale (Epic 6, administrateur) ; pas de Bandeau « Annuler » ni de restauration ; aucune Notification au propriétaire ni sans lien de collègue ; les Notifications existantes ne sont pas supprimées. Pas de `@ObservesAsync`, `REQUIRES_NEW` ni `AFTER_*`.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Sans collègue | Mon Image, liée par moi dans 2 Préparations | `204` ; Image, fichiers et mes 2 liens effacés ; mes 2 Mots « à illustrer » ; aucune Notification |
| Avec collègues | Versée, liée par moi, Zoé (2 liens) et Marc | `204` ; `abandonnee` ; mes liens supprimés, ceux de Zoé et Marc intacts ; 1 Notification `image_supprimee` chacun ; absente de Mes mots et de la Banque |
| Privée encore liée | Privée après « Ne plus verser », Zoé liée | `abandonnee`, Zoé notifiée |
| Lecture collègue | Zoé lit sa Préparation | Image présente, `aRemplacer = retiree`, `reutilisable = false` |
| Dernier lien | `abandonnee`, Zoé retire le Mot (ou change d'Image, de Sens, supprime la Préparation) | Image effacée avec ses fichiers |
| Pas le dernier | `abandonnee`, Zoé et Marc liés ; Zoé retire le sien | Image gardée |
| Concurrence | Zoé lie l'Image pendant que je la supprime | soit lien refusé (`404 image.indisponible`), soit `abandonnee` avec le lien de Zoé ; jamais effacée avec un lien |
| Collègue | Image versée de Zoé | `403 image.reservee_au_proprietaire` |
| Introuvable | Id inconnu, ou mon Image déjà `abandonnee` | `404 ressource.introuvable` |
| Front, refus | Annuler dans le Dialogue | Aucune requête |

</frozen-after-approval>

## Code Map

- Notifications :
  - nouvelle migration `V202611301000__notifications_notification_type.sql`, qui remplace le `CHECK notification_type_valide` par `IN ('image_retiree', 'image_supprimee')` ; ne pas modifier `V202611271000` (AD-22) ;
  - `notifications/service/TypeNotification.java` : `IMAGE_SUPPRIMEE("image_supprimee")` ;
  - énumération `type` de `NotificationDto` (`@Schema`) ;
  - `front/src/app/coquille/notifications.ts` : texte par type, et sa spec.
- `back/.../vocabulaire/service/` : nouvelle classe `SuppressionsImages` (`@ApplicationScoped`, `@Transactional`), `supprimer(UUID imageId, Acteur.Proprietaire acteur)`. Modèle : `Versements.nePlusVerser` (l. 102 à 122) et `notifierRetrait` (l. 128 à 137), ici avec `IMAGE_SUPPRIMEE`. Lecture : `Images.imageDuProprietaire(id, ens, true)` (l. 309 à 321) donne verrou, `404 ressource.introuvable` et `403`.
- `back/.../vocabulaire/persistance/LienImageRepository.java` : ajouter `supprimerDeLEnseignant(imageId, enseignantId)` et `imageIdsDe(preparationMotId | preparationId)` si besoin ; `existeHorsEnseignant` (l. 43), `existePourImage` (l. 38) et `enseignantsHorsProprietaire` (l. 49) existent. `ImageRepository.verrouillees` (l. 31) pour le verrou ordonné ; effacer la ligne `image` par le repository (cascade SQL vers `image_fichier`, `image_section`, `image_theme` ; `lien_image` n'a pas de cascade : supprimer les liens d'abord).
- `back/.../vocabulaire/service/Usages.java` : les 4 suppressions de liens, `remplacerImage` (l. 224, ancienne Image), `retenir` (l. 296), `libererPreparationMot` (l. 353), `libererPreparation` (l. 364), passent par un utilitaire commun : verrouiller les Images liées, supprimer, puis effacer celles qui sont `abandonnee` sans lien restant.
- `back/.../vocabulaire/service/VisibiliteImages.java` `aRemplacer` (l. 46 à 49) : `retiree` aussi pour `ABANDONNEE` lue par un autre que le propriétaire ; Javadoc. `proposable` exclut déjà `abandonnee`.
- `back/.../vocabulaire/api/ImagesResource.java` : `@DELETE @Path("/{id}")`, `operationId = "supprimerImage"`, `204`. Javadoc de classe (l. 55 à 80) à compléter.
- Front :
  - `commun/carte-identite/carte-identite.ts` : bouton sous la section de versement (l. 738 à 748), si `modifiable()` ; flux sur le modèle de `nePlusVerser` (l. 1510 à 1590 : `fileEnregistrements`, `confirmation.confirmer`, `afficherErreur`) ; nouvelle sortie `supprimee` (à côté de `fermer`, l. 855). Constante de confirmation près de `CONFIRMATION_NE_PLUS_VERSER` dans `commun/versement/raisons-versement.ts` (l. 31) ou dans le composant.
  - `banque/banque.ts` (l. 349 à 356, `fermerCarteIdentite` l. 657) : `(supprimee)` retire l'Image de `images()`, décrémente `total`, ferme, focus sur `titre()`.
  - `preparations/preparation.ts` (l. 760 à 765, `appliquerCarteIdentite` l. 2094) : `(supprimee)` met `image: null` sur chaque Mot qui la montre par `grille.remplacer`, ferme le panneau, annonce « Image supprimée. ».
  - `DialogueConfirmation` : bouton déjà rouge, rien à ajouter.
- `front/src/app/compte/donnees-personnelles.ts` (l. 34 à 37) : ajouter que supprimer une Image l'efface, ou la garde chez les collègues qui l'utilisent jusqu'à leur dernier usage. `deploiement/README.md` et `RESTAURATION.md` : relire, a priori inchangés.

## Tasks & Acceptance

**Exécution :**
- [x] Back : `SuppressionsImages`, repository, utilitaire de `Usages`, `VisibiliteImages`, ressource ; tests `SuppressionImagesResourceTest` (une méthode par ligne back de la matrice, concurrence sur le modèle de `SensImageResourceTest` l. 242), `VisibiliteImagesTest`.
- [x] `front/openapi/` : régénérer et versionner.
- [x] Front : Carte d'identité, Banque, Préparation et leurs specs ; page Données personnelles.

**Critères d'acceptation :**
- Étant donné mon Image que Zoé utilise, quand je la supprime et confirme, alors elle disparaît de ma Banque, Zoé la voit encore dans sa Préparation avec « image retirée de la banque », et quand Zoé la remplace, l'Image est effacée.

## Implementation Notes

- `SuppressionsImages` porte aussi `supprimerLiens` et `effacerAbandonneesSansLien` (verrou ordonné, état relu en base) ; `remplacerImage` verrouille ancienne et nouvelle Image ensemble ; `copierPreparation` verrouille les Images liées avant de relire les liens (ajout hors spec : une duplication simultanée à l'effacement d'un dernier lien recréerait un lien vers une Image effacée).
- `ImageRepository.effacer` : flush, detach, puis `delete` natif. Pas d'icône sur « Supprimer l'image » (paquet initial à 599,96 kB).

## Spec Change Log

## Review Triage Log

Revue 1 (Blind Hunter BH, Edge Case Hunter ECH, Verification Gap VG).

- ECH-1 / VG-O1 (low, patch) : `lire()` ne remet pas `suppressionEnCours` à faux ; changer d'Image pendant une suppression laisse « Supprimer l'image » désactivé sur la suivante.
- BH-7 (low, patch) : « Supprimer l'image » reste actif pendant un versement, et « Verser » / « Ne plus verser » pendant une suppression. Chaque geste désactive l'autre.
- BH-2 / BH-3 (low, patch) : la Banque n'annonce rien après une suppression (la Préparation annonce « Image supprimée. », `fermerPanneauSansImage` annonce aussi), et `imageSupprimee` recopie `focusTitre()` sans la garde de dialogue ouvert.
- BH-4 / BH-5 (low, patch) : Javadoc de `Usages` (« seul point d'écriture de `lien_image` ») et de `PreparationsService.retirerMot` / `supprimer` (« l'Image n'est pas supprimée ») devenues fausses.
- VG-1 (patch) : l'émission de `supprimee` après un changement d'Image du panneau n'a pas de test, ni le retrait de la grille avec un autre panneau ouvert.
- VG-2 / BH-12 (patch) : le retrait de l'Image supprimée de la sélection de la Banque n'a pas de test.
- BH-1 (low, defer) : « Afficher plus » demande la page suivante par numéro ; une Image retirée de la grille décale la suite et la première Image de la page suivante n'est pas montrée avant rechargement. La pagination par numéro ne gérait déjà pas les retraits faits ailleurs entre deux pages ; reporté dans `deferred-work.md`.
- ECH-2 / BH-8 (low, rejeté) : un `404` sur une Image déjà supprimée ailleurs affiche une erreur au lieu d'un succès. Cas rare (autre onglet), le double envoi est déjà bloqué ; la correction ajoute une branche.
- ECH-3 (low, rejeté) : l'échec d'une suppression après changement d'Image du panneau n'est pas affiché. Fenêtre de quelques millisecondes ; la correction ajoute une branche.
- VG-O2 (low, rejeté) : fermer le panneau pendant la requête perd le succès (la grille garde l'Image jusqu'au rechargement). Même fenêtre, et un `output` détruit ne peut plus émettre ; la correction demanderait un rappel de plus.
- ECH-4 (false) : `DialogueConfirmation.confirmer` ne rejette jamais, il résout `false` à la fermeture.
- ECH-5 (low, rejeté) : le Bandeau « Annuler » d'un « Ne plus verser » encore visible pendant 8 s peut reverser une Image supprimée entre-temps (`404` affiché). Enchaînement improbable ; la correction ajoute une branche.
- ECH-6 (false) : l'état `supprimee` n'est posé par aucun code (Epic 6) ; rien à purger.
- BH-6 (low, rejeté) : pas de règle ArchUnit pour réserver `ImageRepository.effacer` à `SuppressionsImages` ; `Image.changerEtat` suit la même convention documentée.
- BH-9 (low, rejeté) : le test de concurrence repose sur `Thread.sleep`, motif existant de `SensImageResourceTest` ; l'autre ordre (lien refusé après suppression) est couvert par `lierUneImageAbandonneeEstRefuse`.
- BH-10 (low, rejeté) : verrou de `copierPreparation`, `retablirMot` après effacement et `reprendre` sans test dédié ; ce sont des chemins existants dont le comportement ne change que par `proposable`, déjà testé.
- BH-11 (false) : `rendreFocusVignette` retombe sur le Champ de saisie rapide quand la vignette n'existe plus.
- BH-13 (false) : `deploiement/README.md` et `RESTAURATION.md` ont été relus ; une sauvegarde restaurée ramène toute donnée effacée depuis, Images comme Préparations, ce que ces documents décrivent déjà.
- BH-14 (low, rejeté) : quelques hunks de specs ne font que reformater (Prettier) ; cosmétique.

## Verification

**Commandes :**
- `cd back && ./mvnw verify` : tests verts, `front/openapi/` à jour.
- `cd front && npm test -- --watch=false && npm run build` : tests verts, paquet initial ≤ 600 kB (marge d'environ 40 octets : le code ajouté doit rester dans les paquets différés).

Vérification à la clôture : back `./mvnw verify` 876 tests, 0 échec ; front `npm test` 1 117 tests verts, `npm run build` 599,96 kB. `front/openapi/` régénéré (`supprimerImage`, `image_supprimee`).
