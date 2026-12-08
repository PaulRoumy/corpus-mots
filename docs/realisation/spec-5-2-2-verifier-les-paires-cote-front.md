---
title: 'Story 5.2 partie 2 : Carte de vérification modifiable, côté front'
type: 'feature'
created: '2026-12-08'
status: 'done'
baseline_commit: 'ad2028f3df919fb524d19c0421b3785d4ee77cbd'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-5-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** la Carte de vérification est en lecture seule. Le back sait corriger un Mot, détecter, choisir un Sens et écarter une paire (spec 5.2.1), mais l'enseignante ne peut rien en faire (FR-24, UX-DR-32).

**Approche :** la Carte de vérification (`importation/carte-verification.ts`) devient modifiable. La page d'Import garde l'état des paires et le met à jour avec chaque réponse.

- **Mot :** un champ « Mot » (`maxlength` de la saisie de Préparation) prérempli avec `motPropose`. Quitter le champ, ou Entrée, envoie `corrigerPaireImport` si la valeur a changé ; la paire renvoyée remplace l'ancienne. Échap rétablit la dernière valeur enregistrée. Pas de détection pendant la frappe : la détection suit l'affichage et chaque correction enregistrée.
- **Détection :** sous le champ, « existe déjà » ou « nouveau mot » (`detection.motId`).
  - **Sens choisi :** « Sens : animal (nom) », ou « Nouveau sens : animal (nom) ».
  - **Mot à plusieurs Sens :** une puce par Sens (`aria-pressed`, libellés comme dans la détection de la Préparation). Un clic envoie `choisirSensPaireImport` (`sensId`).
  - **« Sens à choisir » :** libellé visible tant que `sensAChoisir`.
  - **Création de Sens :** `app-creation-sens` dépliée sur place, pour tout Mot non vide ; `envoyer` appelle `choisirSensPaireImport` (`nouveauSens`).
- **Mot manquant :** carte en `error-container` / `on-error-container`, libellé « mot manquant » ; ni détection ni Sens.
- **Type :** `app-badge-type-image` avec `typeImage` (« inconnu » par défaut).
- **Écarter :** bouton « Écarter » (nom accessible « Écarter la paire « loup » »), sans confirmation. `ecarterPaireImport`, puis la carte disparaît de la grille, et le Bandeau « Annuler » (`BandeauAnnuler`, 8 s) annonce « Paire « loup » écartée. ».
  - « Annuler » appelle `retablirPaireImport`, et la carte revient à sa place.
  - Au rechargement, les paires `ecartee` ne s'affichent pas.
- Codes traduits dans `message-erreur.ts` : `importation.mot_invalide`, `importation.mot_manquant`, `importation.sens_invalide`. `sens.libelle_invalide` est déjà traduit.
- Décisions de Paul (2026-12-08) :
  - « Image manquante » ne s'affiche jamais : aucune paire sans image n'existe (spec 5.1.1, décision 2a).
  - La story 5.2 est découpée : cette partie 2 la termine.

## Boundaries & Constraints

**Toujours :**
- Client généré seulement ; aucun appel HTTP écrit à la main (AD-7). Aucun filtrage de Sens ou de Mot dans le front : la détection rendue par le back fait foi (AD-2).
- Pas de dialogue sur un dialogue : la Création de Sens se déplie dans la carte.
- Accessibilité : chaque champ, puce et bouton a un nom qui cite le Mot ; l'état (« mot manquant », « Sens à choisir ») ne passe pas par la couleur seule ; un enregistrement refusé s'annonce (`role="alert"`).
- Composants autonomes, `OnPush`, signaux ; tout reste dans le morceau différé `importation`.

**Jamais :**
- pas de Case de sélection ni de lot (5.3), pas de validation (5.4), pas de reprise (5.5) ;
- aucune modification du back ni des composants partagés (`creation-sens`, `bandeau-annuler`, `badge-type-image`).

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Correction | « lou » changé en « loup », puis Tab | un `PATCH` ; la carte montre « existe déjà » et les Sens de « loup » |
| Sans changement | champ quitté sans modification | aucun appel |
| Entrée et Échap | Entrée : enregistre ; Échap après frappe | Entrée : un `PATCH` ; Échap : valeur enregistrée rétablie, aucun appel |
| Mot nouveau | `detection.motId` nul | « nouveau mot » ; bouton « Nouveau sens » |
| Sens unique | `sensChoisi.sensId` rendu par le back | « Sens : four (nom) », pas de « Sens à choisir » |
| Sens à choisir | 2 Sens, `sensAChoisir` | libellé « Sens à choisir » et deux puces ; clic → `PUT …/sens` ; le libellé disparaît, la puce choisie est `aria-pressed="true"` |
| Nouveau Sens | Création de Sens « animal », nom | `PUT …/sens` avec `nouveauSens` ; « Nouveau sens : animal (nom) » |
| Libellé refusé | `400 sens.libelle_invalide` | message sous le champ du libellé (comportement de `creation-sens`) |
| Mot manquant | `motManquant` | carte `error-container`, libellé « mot manquant » ; corriger le Mot la rend normale |
| Badge | `typeImage = inconnu` | badge « inconnu » |
| Écarter puis Annuler | « Écarter » ; puis « Annuler » dans le Bandeau | `PUT …/ecart`, carte retirée, Bandeau « Paire « loup » écartée. » ; puis `DELETE …/ecart`, carte revenue à sa place |
| Rechargement | paire `ecartee` dans `lireImport` | non affichée |
| Échec puis Réessayer | `PATCH` → 500 | la valeur saisie reste ; message avec « Réessayer », qui renvoie la même valeur une fois ; une nouvelle frappe remplace la tentative |
| Échec du rétablissement | `DELETE …/ecart` → 500 | Bandeau d'erreur avec « Réessayer » ; la carte ne revient qu'après succès |
| Refus | `400 importation.mot_invalide` ou `409 importation.brouillon_clos` | message traduit, sans « Réessayer » |
| Carte changée pendant la requête | paire écartée pendant qu'une correction est en cours | la réponse de la correction n'est pas affichée ; aucune erreur |
| Page quittée pendant la requête | navigation pendant un `PATCH` | aucune écriture d'état ni message ensuite ; le Bandeau « Annuler » se ferme (comportement du service) |
| Geste concurrent | double clic sur une puce ou sur « Écarter » ; Tab puis Entrée rapides | une seule requête par geste ; la réponse la plus récente fait foi |

</frozen-after-approval>

## Code Map

- `front/src/app/importation/carte-verification.ts` (entrées `brouillonId`, `paire`, `nomFichier` :60-63 ; miniature `ImageSecurisee` + `fichierPaireImport`) et `importation.ts` (lignes, `paires` computed, grille `@for … track element.paire.id`, `generation`, région `aria-live`) -- à étendre.
- `front/src/app/api/fn/imports-resource/` -- `corriger-paire-import` (`body: { motPropose }`), `choisir-sens-paire-import` (`sensId` | `nouveauSens`), `ecarter-paire-import`, `retablir-paire-import` ; modèle `ImportPaireDto` (`detection`, `sensChoisi`, `sensAChoisir`, `motManquant`, `ecartee`, `typeImage`).
- `front/src/app/preparations/panneau-detection.ts` -- `libellePuceSens` :90, `libelleSens` :95 (fonctions pures, réutilisables), puces de Sens :264-305 (modèle de gabarit).
- `front/src/app/commun/creation-sens/creation-sens.ts` -- entrées `envoyer` (requise), `categorieInitiale`, `desactive` ; `NouveauSens { libelle, categorie }` ; `reinitialiser()`.
- `front/src/app/commun/bandeau-annuler/bandeau-annuler.ts` -- service `BandeauAnnuler.afficher(message, annuler, appelant?)` :208 ; modèle d'usage `preparations/preparation.ts:1412-1494` (retrait, rétablissement, compteur `numero`).
- `front/src/app/commun/badge-type-image/` -- `type` requis, « inconnu » pris en charge. `commun/libelles-images.ts` -- `LIBELLES_CATEGORIE`.
- `front/src/app/preparations/longueurs-mot.ts:10` -- `LONGUEUR_MAX_SAISIE`.
- Jetons `carte-verification-import` (problème en `error-container`) : `DESIGN.md:208, 390`.
- Tests : Vitest, vrai client + `HttpTestingController` ; modèles `importation/importation.spec.ts`, `carte-verification.spec.ts`.

## Tasks & Acceptance

**Execution:**
- [x] `front/src/app/importation/carte-verification.ts` (+ `.scss`) -- champ Mot, détection, puces de Sens, Création de Sens, mot manquant, badge, « Écarter » ; sorties vers la page -- cœur de la story.
- [x] `front/src/app/importation/importation.ts` -- remplacement d'une paire par sa réponse, retrait et rétablissement avec `BandeauAnnuler`, paires écartées masquées -- état de la page.
- [x] `front/src/app/commun/erreurs/message-erreur.ts` -- trois codes -- traduction.
- [x] `front/src/app/importation/carte-verification.spec.ts`, `importation.spec.ts` -- une ligne de test par ligne de la matrice -- couverture.
- [x] `docs/realisation/deferred-work.md` -- `status: fait` sous l'entrée de la partie 2 -- méthode de l'Epic 4.
- [x] `docs/realisation/sprint-status.yaml` -- story 5.2 à `done` -- dernière partie de la story.

**Acceptance Criteria:**
- Given une carte, when elle est parcourue au clavier, then le champ, chaque puce, « Nouveau sens » et « Écarter » sont atteignables et nommés.
- Given `npm run build`, when il tourne, then le code reste dans le morceau différé `importation` et les budgets tiennent.

## Implementation Notes

- La carte fait elle-même la correction et le choix de Sens, et transmet chaque réponse à la page ; une seule requête à la fois par carte (une correction demandée pendant un envoi attend, dernière valeur gardée ; « Écarter » attend la fin de l'envoi). Le champ ne prend le Mot renvoyé que s'il contient encore la valeur envoyée.
- La saisie (`linkedSignal`) ne se réinitialise qu'au changement de paire : suivre `motPropose` écrasait la frappe à chaque réponse.
- `libelleSensImport` recopie `libellePuceSens` pour ne pas charger la Préparation dans le morceau `importation`.
- Après un écart, le focus va au bouton « Écarter » de la carte suivante (sinon précédente, sinon titre « Vérification »), seulement s'il était sur la carte retirée, le Bandeau ou nulle part. Toutes écartées : « Toutes les paires sont écartées. ».
- `image.sens_invalide` et `importation.sens_invalide` partagent un même message.
- « Nouveau sens » et « Créer le sens » viennent du composant partagé et ne citent pas le Mot ; ils sont dans un groupe nommé « Sens de « loup » ».

## Review Triage Log

Passe 1 (2026-12-08) : Blind Hunter (BH), Edge Case Hunter (ECH), Verification Gap (VG).

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| BH-1, ECH-1 | La réponse d'une correction écrase la frappe en cours | medium | `saisie.set` sans garde → patch (requêtes sérialisées, champ remplacé seulement s'il contient la valeur envoyée) |
| BH-2 | Deux corrections en vol peuvent s'appliquer dans le désordre côté back | medium | Le compteur ne règle que l'affichage → patch (une requête à la fois par carte) |
| ECH-3, ECH-4, ECH-12 | Correction et Création de Sens en parallèle ; `correctionEnVol` périmé, une correction jamais envoyée | medium | Même cause → patch (sérialisation) |
| BH-5, ECH-5 | Une Création de Sens dépassée se résout comme un succès | medium | `catch` sans relance quand le numéro a changé → patch |
| BH-7, ECH-2 | Échap pendant un envoi renvoie l'ancien Mot | low | → patch (Échap remet la valeur en cours d'envoi, sans appel) |
| BH-3 | Après un échec, chaque sortie du champ renvoie la valeur | low | Contredit « Réessayer renvoie une fois » → patch |
| BH-8, ECH-6, VG-autre | Paire écartée pendant une correction : revient avec l'ancien Mot après « Annuler » | medium | La réponse est perdue avec la carte → patch (« Écarter » attend la fin de la requête de la carte) |
| ECH-7 | Le Bandeau nomme l'ancien Mot | low | → patch (nom pris de l'état courant) |
| BH-10, ECH-8 | Une seule erreur pour toutes les paires : écarter B efface l'erreur de A | medium | `erreurPaire.set(null)` à chaque écart → patch |
| BH-9, ECH-9 | Focus déplacé même si l'enseignante est ailleurs | low | → patch |
| BH-16 | Rétablir deux fois la même paire n'est pas réannoncé | low | → patch (même parade que la Préparation) |
| BH-4, VG-autre | `libelleSensImport` : commentaire faux, catégorie brute | low | → patch (comportement de `libellePuceSens`) |
| VG-2, ECH-10 | Test de la miniature en échec supprimé | medium | Branche toujours dans le gabarit → patch (test rétabli) |
| VG-1 | Repli de la Création de Sens après correction non testé | low | → patch |
| BH-14 | Le test de correction ne distingue pas réponse et saisie | low | → patch (« lunettes ») |
| BH-6 | Message de `mot_invalide` faux pour un Mot vide | false | Le back rend un Mot vide en `motManquant` (200), `mot_invalide` ne vise que plus de 100 caractères (spec 5.2.1) |
| BH-11 | Plus de retour au Sens unique après un nouveau Sens | low | Réel ; la spec figée ne prévoit de puces qu'à plusieurs Sens → defer |
| BH-12 | Story `done` alors que la vérification manuelle est renvoyée | false | Méthode de l'Epic 4 : vérification manuelle renvoyée nommément à la démo |
| BH-13 | Fermeture du Bandeau à la sortie de page à moitié testée | low | Comportement du service, testé dans `bandeau-annuler.spec.ts` ; rejeté |
| BH-15 | `LONGUEUR_MAX_SAISIE` importé de `preparations/` | low | Fichier de constantes sans dépendance ; le build garde le code dans le morceau `importation` ; rejeté |
| ECH-11 | « Nouveau sens », « Créer le sens » ne citent pas le Mot | low | Composant partagé non modifiable (frontière figée) ; groupe nommé « Sens de « loup » » ; rejeté |

## Spec Change Log

## Verification

**Commands:**
- `cd front && npm test -- --watch=false` -- expected: tests verts.
- `cd front && npm run build` -- expected: build vert, budgets tenus.

**Manual checks:**
- Dans l'application lancée, sur un vrai Import : corriger un Mot, choisir un Sens, créer un Sens, écarter puis annuler.

**Résultats (2026-12-08) :**
- `npm test -- --watch=false` : 62 fichiers, 1 442 tests verts.
- `npm run build` : vert, sans alerte de budget ; le code reste dans le morceau différé `importation` (37,41 kB, 9,14 kB compressé).
- Vérification manuelle : à la démo de fin d'epic (entrée de `deferred-work.md`) ; l'agent ne peut pas se connecter à Keycloak.
