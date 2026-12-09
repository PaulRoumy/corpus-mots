---
title: 'Story 5.4 partie 2 : valider l''Import, côté front'
type: 'feature'
created: '2026-12-09'
status: 'done'
baseline_commit: '1737b6c05f18c218f876937a19faa8f3dd470d88'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-5-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** le back sait valider une paire (spec 5.4.1), mais l'écran de vérification n'a pas de bouton « Valider » : l'enseignante ne peut pas transformer ses paires en Images (FR-25, UJ-2).

**Approche :** une zone de validation sous la grille. « Valider » envoie `validerPaireImport` pour chaque paire non écartée et sans Image, une à la fois, dans l'ordre de la grille, avec une progression par paire.

- **Bouton « Valider N paires » :**
  - indisponible tant qu'une carte bloque (mot manquant, Mot de plus de 100 caractères, Sens à choisir, Album d'origine requis) ;
  - le motif est écrit à côté : « 3 cartes à compléter avant de valider », avec un bouton « Voir la première » qui y porte le focus.
- **Préparation facultative :** « Lier à une préparation » ouvre `DialogueChoixPreparation`. La Préparation choisie s'affiche, avec « Retirer ». Elle est envoyée avec chaque paire de la validation.
- **Pendant la validation :**
  - barre de progression « 12 paires sur 80 » et annonce polie à intervalles ;
  - sélection, Barre d'actions en lot, corrections et Écarter indisponibles ;
  - chaque carte validée passe en lecture seule avec un repère « Image créée ».
- **Signaux sur la carte validée :** « Mot existant » si `motExistant` ; « Déjà illustré dans la préparation » si `preparation = non_liee`.
- **Fin :** plus aucune paire à valider (`brouillonValide`), un récapitulatif remplace la zone :
  - « 80 images créées dans Mes mots » ;
  - « dont 3 rattachées à un Mot existant » ;
  - « 2 non liées à la préparation » ;
  - bouton « Ouvrir Mes mots » vers la Banque (`/banque`, Mes mots).
  Pas de redirection automatique : les signaux des cartes restent visibles.
- **Échec :**
  - **Erreur passagère** (réseau, 5xx) : la suite s'arrête ; Bandeau d'erreur « Réessayer », qui reprend aux paires restantes ; les Images créées restent.
  - **Paire devenue bloquante** (`409 importation.paire_bloquante`, raison lue dans `raison`) : la carte signale la raison, la suite continue avec les autres, puis le bouton revient pour les paires restantes.
- **Brouillon `valide` au rechargement :** aucune Zone de dépôt, cartes en lecture seule, récapitulatif et « Ouvrir Mes mots ».
- **Brouillon clos :** un 409 `importation.brouillon_clos` pendant un dépôt ou une écriture arrête la file d'envoi et propose « Nouvel import ».
- Codes traduits : `importation.paire_bloquante` (une phrase par raison : `mot_manquant`, `mot_invalide`, `sens_a_choisir`, `album_requis`, `ecartee`), `importation.paire_validee`, `importation.paire_modifiee`.
- Décisions de Paul (2026-12-09) : fin par un récapitulatif sur la page puis « Ouvrir Mes mots » (et non ouverture directe de la Banque) ; spec gardée entière.
- Une paire validée sort de la sélection et ne peut plus être sélectionnée.

## Boundaries & Constraints

**Toujours :**
- Client généré seulement (AD-7) ; `DialogueChoixPreparation`, `BandeauAnnuler` et les composants de sélection réutilisés sans modification.
- Une seule requête de validation à la fois ; aucune requête de carte ni de lot pendant la validation.
- Accessibilité : la progression est annoncée sans répéter chaque paire (au plus une annonce toutes les 10 paires, plus le début et la fin) ; le motif d'indisponibilité est lié au bouton (`aria-describedby`) ; « Image créée » et les signaux ne passent pas par la couleur seule.
- Composants autonomes, `OnPush`, signaux ; tout reste dans le morceau différé `importation`.

**Jamais :**
- pas d'abandon ni de Carte « Import en cours » (5.5) ;
- aucune modification du back ni des composants partagés.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Cartes bloquantes | une carte « mot manquant », une « Album d'origine requis » | « Valider » indisponible, « 2 cartes à compléter avant de valider » ; « Voir la première » porte le focus sur la carte |
| Validation complète | 3 paires dont 1 écartée | 2 `POST …/validation` l'un après l'autre ; progression « 1 paire sur 2 », « 2 paires sur 2 » ; cartes « Image créée » ; récapitulatif « 2 images créées dans Mes mots » |
| Préparation | Préparation « Le loup » choisie | chaque requête porte `preparationId` ; une réponse `non_liee` → carte « Déjà illustré dans la préparation », comptée au récapitulatif |
| Mot existant | réponse `motExistant = true` | carte « Mot existant » ; comptée au récapitulatif |
| Ouvrir Mes mots | « Ouvrir Mes mots » | navigation vers la Banque, Mes mots |
| Échec puis Réessayer | 2e requête → 500 | suite arrêtée ; 1re carte validée ; Bandeau « Réessayer » ; « Réessayer » reprend à la 2e paire, pas à la 1re |
| Paire devenue bloquante | 2e requête → 409 `paire_bloquante`, `raison = sens_a_choisir` | carte « Sens à choisir » signalée ; la 3e paire est validée ; « Valider 1 paire » revient |
| Rechargement en cours de validation | brouillon `en_cours`, 2 paires avec `imageId` sur 5 | 2 cartes en lecture seule « Image créée » ; « Valider 3 paires » |
| Brouillon validé relu | `etat = valide` | pas de Zone de dépôt ; cartes en lecture seule ; récapitulatif et « Ouvrir Mes mots » |
| Brouillon clos ailleurs | 409 `brouillon_clos` sur une correction ou un dépôt | file d'envoi arrêtée ; message traduit et « Nouvel import » |
| Paire validée verrouillée | 409 `paire_validee` | message traduit, la carte relue en lecture seule |
| Page quittée pendant la validation | navigation au milieu de la suite | aucune requête suivante, aucune écriture d'état ni message ; au retour, le rechargement montre les Images créées |
| Geste concurrent | double clic sur « Valider » ; clic sur une carte ou la Barre pendant la suite | une seule suite ; gestes indisponibles pendant la suite |
| Préparation retirée pendant la suite | « Retirer » cliqué | indisponible pendant la suite : la Préparation est fixée au début |

</frozen-after-approval>

## Code Map

- `front/src/app/importation/importation.ts` -- état (`lignes`, `paires` computed, `modifierPaire`), sélection et Barre (`selection`, `lotEnCours`, `commencerLot`/`terminerLot`, `finLot`), écart, Bandeaux d'erreur (page, paire, lot), lecture `lireImport` (ajouter l'`etat` du brouillon), grille. Ajouter la zone de validation, la suite séquentielle (garde `generation`, `destruction`), le récapitulatif.
- `front/src/app/importation/carte-verification.ts` -- états « mot manquant », « Album d'origine requis » (`aria-describedby`), entrée `ecartIndisponible`, case `figee` : ajouter la lecture seule « Image créée » (`imageId`), les signaux « Mot existant », « Déjà illustré dans la préparation » et la raison d'un refus.
- `front/src/app/commun/carte-identite/dialogue-choix-preparation.ts` -- `DialogueChoixPreparation.choisir()` :174-188 (`CartePreparationDto | undefined`, `listerMesPreparations`) ; usage `utiliser-dans-preparation.ts:138`.
- Client : `validerPaireImport` (`ImportValidationPaireDto { preparationId? }`, rend `ImportResultatValidationDto { imageId, motId, sensId, motExistant, preparation, brouillonValide }`) ; `ImportPaireDto.imageId` ; `ImportBrouillonDto.etat`.
- `front/src/app/commun/erreurs/message-erreur.ts` -- `MESSAGES_PAR_CODE`, `erreurPassagere`, `codeErreur` ; la raison se lit dans le corps du problème (`raison`), comme `code`.
- Banque : route `/banque` (`app.routes.ts:40`), Mes mots par défaut (`banque/banque.ts:57-86`).
- Modèle de progression : barre `mat-progress-bar` des fichiers (`importation.ts`, liste des fichiers) et annonce `aria-live` de la page.
- Tests : Vitest, vrai client + `HttpTestingController` ; `importation.spec.ts`, `carte-verification.spec.ts`.

## Tasks & Acceptance

**Execution:**
- [x] `front/src/app/importation/importation.ts` (+ composant `importation/zone-validation.ts` si la page devient trop longue) -- zone de validation, suite séquentielle, récapitulatif, brouillon `valide`, brouillon clos -- page.
- [x] `front/src/app/importation/carte-verification.ts` (+ `.scss`) -- lecture seule « Image créée », signaux, raison du refus -- carte.
- [x] `front/src/app/commun/erreurs/message-erreur.ts` -- trois codes et les raisons -- traduction.
- [x] `front/src/app/importation/*.spec.ts` -- une ligne de test par ligne de la matrice -- couverture.
- [x] `docs/realisation/deferred-work.md` -- `status: fait` sous l'entrée de la partie 2 et sous l'entrée « brouillon clos côté front » ; vérification manuelle renvoyée à la démo -- méthode.
- [x] `docs/realisation/sprint-status.yaml` -- story 5.4 à `done` -- dernière partie.

**Acceptance Criteria:**
- Given la zone de validation, when elle est parcourue au clavier, then « Lier à une préparation », « Valider » et son motif, « Voir la première » et « Ouvrir Mes mots » sont atteignables et nommés.
- Given `npm run build`, when il tourne, then le code reste dans le morceau différé `importation` et les budgets tiennent.

## Spec Change Log

- 2026-12-09 — Fin de la validation par un récapitulatif sur la page (décision de Paul, 1a) ; spec gardée entière (2 450 tokens environ).

## Implementation Notes

- Zone de validation dans `importation.ts` : « Lier à une préparation » (`DialogueChoixPreparation`), « Valider N paires » indisponible tant qu'une carte bloque, motif lié par `aria-describedby`, « Voir la première » (focus, défilement, repère `verification__carte--reperee`).
- Suite : attend d'abord les requêtes de carte (`cartesOccupees`, nettoyé des paires sorties de la grille) et les écarts unitaires en vol (`gestesEnCours`), puis une validation à la fois. Progression en paires faites (« 0 paire sur N »), annonce au début, toutes les 10 paires et à la fin. « Annuler » pendant la suite attend sa fin et ne part pas si la page est passée en lecture seule.
- Réponses : `paire_bloquante` → raison sur la carte, suite continuée, paires relues à la fin ; `paire_validee` → paire relue, suite continuée ; `paire_modifiee` → paire relue puis « Réessayer » ; Préparation supprimée (404) → Préparation retirée ; `brouillon_clos` → page en lecture seule et « Nouvel import » ; `brouillonValide` → fin de la boucle ; autre erreur → Bandeau, « Réessayer » reprend aux paires restantes.
- Relecture : met à jour l'`etat` ; un refus `mot_invalide` reste bloquant jusqu'à la correction du Mot (le front ne recalcule pas la normalisation du back).
- Récapitulatif sans redirection ; les lignes « dont … » et « non liées » sont masquées si une Image précède la visite (DTO de paire sans ces informations).
- Carte : entrées `lectureSeule`, `signaux`, `refus`, sorties `occupee`, `conflit` ; « Image créée », « Mot existant », « Déjà illustré dans la préparation » ; erreur effacée en lecture seule. `occupee(false)` n'est pas émis à la destruction (sortie déjà détruite) : la page nettoie.
- Erreurs : `membreProbleme(erreur, nom)` commun à `codeErreur` et `raisonErreur` ; `RAISONS_PAIRE_BLOQUANTE`.
- Deux tests de la story 5.3 adaptés au nouveau comportement de `brouillon_clos` (page en lecture seule).

## Review Triage Log

Passe 1 (2026-12-09) : Blind Hunter (BH), Edge Case Hunter (ECH), Verification Gap (VG).

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| BH-1, ECH-1, VG-autre | Carte détruite pendant une requête : `cartesOccupees` jamais vidé, validation figée pour toujours | high | `occupee(false)` sauté quand la carte est détruite → patch |
| ECH-2, ECH-6 | Écart ou rétablissement unitaire en vol non attendu par la validation | medium | Contraire à « aucune requête pendant la validation » → patch |
| ECH-3, VG-3 | « Annuler » pendant la suite part sur un brouillon devenu `valide` ; attente non testée | medium | → patch |
| BH-2, BH-3, BH-4, ECH-4, VG-1, VG-2 | Pendant la suite : `paire_validee` bloque, `brouillonValide` n'arrête pas la boucle, `paire_modifiee` sans relecture, Préparation supprimée bloque, `brouillon_clos` non testé | medium | → patch (un test par cas) |
| BH-5, BH-6 | Bouton actif pendant l'attente ; arrêt silencieux | low | → patch |
| BH-8, BH-11 | Relecture : `etat` ignoré, refus gardé, boucle sur `mot_invalide` | medium | → patch |
| BH-9 | Compteur, barre et annonces avec deux sens différents | low | → patch (paires faites) |
| BH-15, ECH-5 | Récapitulatif sous-compté après rechargement ; impasse quand plus rien n'est à valider | low | → patch |
| BH-12 | « Voir la première » sans retour visible à la souris | low | → patch |
| BH-7 | Erreur de carte et « Réessayer » qui survivent à la validation | medium | → patch |
| BH-13 | Lecture du corps de l'erreur recopiée | low | → patch |
| VG-4, BH-10 | `brouillon_clos` et `paire_validee` sur l'écart et le rétablissement non testés | low | → patch |
| BH-14 | Story `done` avant revue et vérification manuelle | false | Méthode de l'Epic 4 : la dernière partie passe la story à `done` à la clôture ; vérification manuelle renvoyée nommément à la démo |

## Verification

**Commands:**
- `cd front && npm test -- --watch=false` -- expected: tests verts.
- `cd front && npm run build` -- expected: build vert, budgets tenus.

**Manual checks:**
- Dans l'application lancée, sur un vrai Import : valider avec une Préparation, voir la progression, couper le réseau puis « Réessayer », ouvrir Mes mots et filtrer les Images importées.

**Résultats (2026-12-09) :**
- `npm test -- --watch=false` : 62 fichiers, 1 523 tests verts.
- `npm run build` : vert, sans alerte de budget ; le code reste dans le morceau différé `importation` (99,82 kB, 20,80 kB compressé).
- À la démo de fin d'epic : la vérification manuelle ci-dessus (entrée de `deferred-work.md`) ; l'agent ne peut pas se connecter à Keycloak.
