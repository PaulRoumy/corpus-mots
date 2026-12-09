---
title: 'Story 5.3 partie 2 : sélection, Barre d''actions en lot et Écarter en lot, côté front'
type: 'feature'
created: '2026-12-09'
status: 'done'
baseline_commit: 'ff305a6f7398e76f000d21266f2a9b1c6dbdd78e'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-5-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** le back sait compléter et écarter des paires en lot (spec 5.3.1), mais l'écran de vérification n'offre ni sélection ni actions en lot. Ranger 80 paires reste impossible (FR-24, UJ-2).

**Approche :** même sélection et même Barre d'actions en lot que la Préparation et la Banque, branchées sur `completerPairesImport` et `ecarterPairesImport`.

- **Sélection :**
  - une Case de sélection par Carte de vérification (nom « Sélectionner la paire « loup » ») ;
  - Maj+clic pour une plage, dans l'ordre de la grille ;
  - « Tout sélectionner » et « Désélectionner » dans la Barre, Échap désélectionne ;
  - une paire écartée sort de la sélection.
- **Barre d'actions en lot** (dès qu'une paire est sélectionnée) : un bouton par action, qui déplie sous la Barre un panneau avec le champ et « Appliquer à N paires ». Un seul panneau ouvert à la fois. Après succès, les paires renvoyées remplacent les anciennes, le panneau se replie, la sélection reste (pour appliquer un autre champ), et la région `aria-live` annonce « Album appliqué à 12 paires. ».
  - **Album et Module :** recherche d'Album (`rechercherAlbums`, comme la Carte d'identité), puis Module facultatif parmi ceux de cet Album. « Retirer l'album » et « Retirer le module » (`retirerAlbum`, `retirerModule`).
  - **Album absent :** « Créer l'album » dans le panneau, comme le Dialogue « Nouvelle préparation » : titres proches signalés (`listerTitresProches`), puis `creerAlbum` ; l'Album créé est choisi dans le panneau, sans quitter l'Import.
  - **Thème :** Champ à étiquettes (`app-champ-themes`, création de Thème comprise). « Ajouter » (`themeIds`) et « Retirer » (`retirerThemeIds`).
  - **Sections :** puces PS, MS, GS. « Ajouter » ou « Retirer ».
  - **Type d'image :** les 4 types.
  - **Source :** champ texte de 500 caractères au plus, vide = retirée.
  - **Licence :** Sélecteur de licence (`LICENCES_CHOISIES`).
- **Carte :** sous le Mot, une ligne de classement lisible : Album · Module, Thèmes, Sections (Repère de Section), source, licence ; rien quand c'est vide.
  - **« Album d'origine requis » :** une paire `albumRequis` passe en `error-container` avec ce libellé et une icône (pas la couleur seule), comme « mot manquant ».
- **Écarter en lot :** bouton « Écarter » de la Barre, sans confirmation. Il appelle `ecarterPairesImport`, puis retire les cartes, vide la sélection et affiche le Bandeau « Annuler » sans minuterie (`{ lot: true }`, UX-DR-13) : « 12 paires écartées. ». « Annuler » rétablit les mêmes paires en une requête.
- Décisions de Paul (2026-12-09) : « Créer l'album » dans le panneau (et non recherche seule) ; spec gardée entière.
- Codes traduits dans `message-erreur.ts` : `importation.source_invalide`, `.album_introuvable`, `.module_introuvable`, `.theme_introuvable`.

## Boundaries & Constraints

**Toujours :**
- Client généré seulement (AD-7) ; `Selection`, `app-case-selection`, `app-barre-actions-lot`, `app-champ-themes`, `BandeauAnnuler` réutilisés sans modification.
- Accessibilité : chaque case, bouton et champ a un nom ; le panneau ouvert reçoit le focus et Échap le replie en rendant le focus au bouton ; un refus s'annonce (`role="alert"`).
- Composants autonomes, `OnPush`, signaux ; tout reste dans le morceau différé `importation`.

**Jamais :**
- pas de validation (5.4) ni de reprise (5.5) ;
- aucune modification du back ni des composants partagés ;
- pas d'édition du classement carte par carte (une sélection d'une seule carte en tient lieu).

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Plage | case de la carte 2, Maj+clic sur la carte 5 | cartes 2 à 5 sélectionnées ; Barre « 4 paires sélectionnées » |
| Tout sélectionner | « Tout sélectionner », puis Échap | toutes les paires non écartées, puis aucune |
| Album | Album « C'est moi le plus fort » et Module « Partie 1 » appliqués à 4 paires | un `PATCH` avec les 4 ids, `albumId`, `moduleId` ; cartes à jour ; annonce ; sélection gardée |
| Album requis | type « image d'album » appliqué sans Album | cartes `error-container` « Album d'origine requis » ; Album appliqué ensuite → cartes normales |
| Thème ajouté et retiré | « automne » ajouté, puis « loup » retiré | `themeIds: [automne]`, puis `retirerThemeIds: [loup]` ; les autres Thèmes des cartes restent |
| Album créé | titre absent saisi, « Créer l'album » ; titre proche existant | `creerAlbum`, Album choisi dans le panneau ; titre proche : signalé comme dans « Nouvelle préparation », l'enseignante choisit l'existant ou crée quand même |
| Thème créé | nouveau Thème saisi dans le Champ à étiquettes | `creerTheme`, puis Thème proposé à « Ajouter » |
| Sections, type, source, licence | chacun appliqué | un `PATCH` qui ne contient que ce champ |
| Retirer l'album | « Retirer l'album » | `retirerAlbum: true` ; lignes de classement sans Album |
| Refus | `400 importation.album_introuvable` ; `409 importation.brouillon_clos` | message traduit dans le panneau, sans « Réessayer » ; aucune carte modifiée |
| Échec puis Réessayer | `PATCH` → 500 | message avec « Réessayer », qui renvoie la même requête une fois ; une valeur changée dans le panneau remplace la tentative |
| Écarter en lot puis Annuler | 3 paires, « Écarter », puis « Annuler » | `PUT …/paires/ecart` `ecartee: true` ; cartes retirées, Bandeau « 3 paires écartées. » sans minuterie ; puis `ecartee: false` et cartes revenues à leur place |
| Bandeau en lot fermé par un autre geste | une écriture (correction d'un Mot) après l'écart en lot | Bandeau fermé sans annuler (intercepteur existant) |
| Échec du rétablissement en lot | `ecartee: false` → 500 | Bandeau d'erreur avec « Réessayer » ; cartes revenues seulement après succès |
| Sélection et changement de paires | une paire sélectionnée est écartée seule, ou corrigée | elle sort de la sélection si écartée ; reste sélectionnée si corrigée |
| Page quittée pendant la requête | navigation pendant un `PATCH` de lot | aucune écriture d'état ni message ensuite |
| Geste concurrent | double clic sur « Appliquer » ou « Écarter » ; clic sur une case pendant un lot | une seule requête ; sélection figée (`figer`) pendant la requête |
| Requête de carte en cours | une carte a une correction en cours quand le lot part | le lot part ; la réponse de la carte puis celle du lot s'appliquent dans leur ordre d'arrivée, chacune sur ses champs (Mot et Sens pour la carte, classement pour le lot) |

</frozen-after-approval>

## Code Map

- `front/src/app/importation/importation.ts` -- état des paires (`lignes`, `paires` computed, `modifierPaire`, `remplacerPaire`), écart unitaire (`ecarter`, `retablir`, `erreurPaire` par paire, `focaliserApresEcart`, annonce `aria-live`), grille `<li [attr.data-paire]>`. Ajouter `Selection` (ordre = `paires()`), Barre, panneaux, écart en lot. Si la page devient trop longue, panneaux dans un composant `importation/panneau-lot.ts`.
- `front/src/app/importation/carte-verification.ts` -- carte (requêtes sérialisées, sortie `modifiee`) : ajouter la Case de sélection (entrée `cochee`, `figee`, sortie `basculer`), la ligne de classement et l'état « Album d'origine requis » (même style que « mot manquant »).
- `front/src/app/commun/selection/selection.ts` (`basculer` :47, `selectionnerPlage` :59, `toutSelectionner` :81, `retirer` :109, `figer` :43), `case-selection.ts` (`nom`, `cochee`, `figee`, `basculer{plage}`), `echap.ts` (`echapDeSaisieOuMenu`) -- modèle d'usage : `preparations/preparation.ts:689-731` (Barre), `:1665-1671` (`basculerSelection`), `:421` et `:1717` (Échap), `:1556-1603` (retrait en lot avec `{ lot: … }`) ; `banque/banque.ts:231-278`.
- `front/src/app/commun/barre-actions-lot/barre-actions-lot.ts` -- `nombre`, `libelleNombre`, `ouverte`, `figee`, `annoncer`, sorties `toutSelectionner`, `deselectionner` ; actions en `<ng-content>`, panneau en `[barreActionsLotSuite]`.
- `front/src/app/commun/carte-identite/carte-identite.ts` -- recherche d'Album (`RechercheAlbums` :171-227, validateur `albumChoisi` :231, gabarit :515-556), Modules (`listerModulesDeLAlbum`, `modulesAlbum` :912, gabarit :585-625), Sections (mat-chip-listbox :487-510), Sélecteur de licence (:672-700). Classe privée : recopier le nécessaire, ne pas modifier la Carte d'identité. `preparations/recherche-albums.ts` (délai, longueur min, `MESSAGE_AUCUN_ALBUM`).
- `front/src/app/preparations/nouvelle-preparation-dialogue.ts` -- création d'Album : bouton :231, titres proches :763 (`listerTitresProches`), `creerAlbum()` :794-817 (erreur, « Réessayer », Album déjà existant) ; recopier le comportement sans modifier le Dialogue.
- `front/src/app/commun/champ-themes/champ-themes.ts` -- `themes`, `choisis`, `gerable`, `enCours`, `erreur` ; sorties `choisisChange`, `creer` ; `listerThemes`, `creerTheme`.
- `front/src/app/commun/libelles-images.ts` -- `TYPES_IMAGE`, `LIBELLES_TYPE_IMAGE`, `LIBELLES_LICENCE`, `LICENCES_CHOISIES` ; `commun/repere-section/repere-section.ts` -- `SECTIONS`, `LIBELLES_SECTION`.
- `front/src/app/commun/bandeau-annuler/bandeau-annuler.ts:208` -- `afficher(message, annuler, destroyRef, { lot: true })` ; fermeture par `bandeau-lot-interceptor.ts`.
- Client : `completerPairesImport` (`ImportCompletionPairesDto`, rend les paires), `ecarterPairesImport` (`{paireIds, ecartee}`, 204) ; `ImportPaireDto` : `album`, `module`, `themes`, `sections`, `source`, `licence`, `albumRequis`.
- Jetons : `barre-actions-lot` (DESIGN.md:209), `carte-verification-import` (:208, :390).
- Tests : Vitest, vrai client + `HttpTestingController` ; modèles `importation.spec.ts`, `carte-verification.spec.ts`, `preparations/preparation.spec.ts` (sélection et lot).

## Tasks & Acceptance

**Execution:**
- [x] `front/src/app/importation/carte-verification.ts` (+ `.scss`) -- Case de sélection, ligne de classement, « Album d'origine requis » -- carte.
- [x] `front/src/app/importation/importation.ts` (+ `panneau-lot.ts` si besoin) -- sélection, Barre, panneaux d'action, écart en lot et Bandeau sans minuterie -- page.
- [x] `front/src/app/commun/erreurs/message-erreur.ts` -- quatre codes -- traduction.
- [x] `front/src/app/importation/*.spec.ts` -- une ligne de test par ligne de la matrice -- couverture.
- [x] `docs/realisation/deferred-work.md` -- `status: fait` sous l'entrée de la partie 2 ; vérification manuelle renvoyée à la démo -- méthode.
- [x] `docs/realisation/sprint-status.yaml` -- story 5.3 à `done` -- dernière partie.

**Acceptance Criteria:**
- Given la grille, when elle est parcourue au clavier, then chaque case, chaque action de la Barre et chaque champ de panneau est atteignable et nommé, et Échap replie le panneau puis désélectionne.
- Given `npm run build`, when il tourne, then le code reste dans le morceau différé `importation` et les budgets tiennent.

## Spec Change Log

- 2026-12-09 — Création d'Album dans le panneau de lot (décision de Paul, 1b) ; spec gardée entière (2 600 tokens environ).

## Implementation Notes

- Nouveau composant `importation/panneau-lot.ts` : un panneau par action, recréé à chaque changement d'action ; création d'Album sur place (titres proches, « Choisir cet album ») recopiée du Dialogue « Nouvelle préparation » sans le modifier.
- Page : `Selection` dans l'ordre de la grille ; un seul lot à la fois, sélection figée pendant la requête ; une sélection changée efface la tentative en échec. Pendant un lot, l'écart unitaire est indisponible. « Annuler » cliqué pendant un autre lot attend sa fin. Après un rétablissement en lot réussi, la page relit le brouillon et remplace les paires rétablies.
- Réponses de carte et de lot appliquées dans leur ordre d'arrivée, chacune sur ses champs (Mot et Sens pour la carte, classement pour le lot).
- Carte : le champ Mot suit désormais le Mot venu du back tant qu'il n'a pas été modifié (nécessaire pour la relecture après « Annuler ») ; une saisie en cours n'est jamais écrasée. « mot manquant » et « Album d'origine requis » sont reliés à l'`article` par `aria-describedby`.
- Annonces : nombre de paires renvoyées ; « N paires demandent leur album d'origine. » quand le lot en crée.
- Libellés choisis : boutons « Album et module », « Thèmes », « Sections », « Type d'image », « Source », « Licence » ; Source vide : « Retirer la source de N paires ».

## Review Triage Log

Passe 1 (2026-12-09) : Blind Hunter (BH), Edge Case Hunter (ECH), Verification Gap (VG).

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| ECH-1, ECH-2, ECH-8, ECH-9 | Passer d'une action à l'autre réutilise le panneau : Thèmes non chargés, pas de focus, erreur héritée avec un « Réessayer » d'une autre action | high | Même instance, `ngOnInit` une seule fois → patch (panneau recréé par action, test) |
| ECH-3, BH-2, VG-5, VG-autre | « Réessayer » d'un écart en lot relit la sélection courante | medium | Contraire à la doc d'`ErreurLot` → patch |
| BH-1, ECH-7 | « Réessayer » d'un lot renvoie l'ancienne liste, nombre affiché différent | medium | → patch (sélection changée = tentative effacée) |
| ECH-5, BH-11 | « Écarter » d'une carte actif pendant un lot | medium | → patch |
| ECH-4 | Paire écartée en lot pendant une correction : ancien Mot après « Annuler » | medium | Réponse perdue avec la carte → patch (relecture du brouillon après rétablissement) |
| BH-10 | « Annuler » perdu pendant un autre lot | low | → patch (attente de la fin du lot) |
| BH-9, ECH-6, BH-7 | Annonce comptée sur la requête ; aucune annonce des paires « Album d'origine requis » | low | → patch |
| BH-8 | « Album d'origine requis » non relié à la carte | low | → patch (`aria-describedby`) |
| BH-3 | Source vide : Entrée retire la source de toute la sélection, sans retour | medium | → patch (bouton « Retirer la source de N paires », Entrée inactive à vide) |
| BH-12 | « Appliquer » actif pendant le chargement des Modules | low | → patch |
| BH-13, VG-6 | Chemins d'erreur du panneau sans test | low | `album.deja_existant` et Modules → patch ; recherche, titres proches, Thèmes : mêmes branches que `carte-identite` et `nouvelle-preparation-dialogue`, testées là-bas → defer non retenu, rejeté |
| BH-4 | Le test du retrait de Module répond le mauvais champ | low | → patch |
| VG-1 à VG-4, VG-autre | Classe de sélection active, Barre muette après l'écart, focus au titre, panneau fermé quand la sélection se vide, test « Page quittée » trop faible | low | → patch (tests) |
| BH-5 | Story `done` avant vérification manuelle | false | Méthode de l'Epic 4 : vérification renvoyée nommément à la démo |
| BH-6 | La réponse d'une carte ignore le classement renvoyé, et l'inverse | low | Voulu par la matrice (« chacune sur ses champs ») ; le back ne recalcule pas le classement sur une correction ; rejeté |
| BH-14 | Test qui fige le texte masqué de la ligne de classement | low | Cosmétique ; rejeté |

## Verification

**Commands:**
- `cd front && npm test -- --watch=false` -- expected: tests verts.
- `cd front && npm run build` -- expected: build vert, budgets tenus.

**Manual checks:**
- Dans l'application lancée, sur un vrai Import : plage par Maj+clic, Album et Module, Thème, type « image d'album » sans Album, Écarter en lot puis Annuler.

**Résultats (2026-12-09) :**
- `npm test -- --watch=false` : 62 fichiers, 1 480 tests verts.
- `npm run build` : vert, sans alerte de budget ; le code reste dans le morceau différé `importation` (79,55 kB, 16,98 kB compressé).
- À la démo de fin d'epic : la vérification manuelle ci-dessus (entrée de `deferred-work.md`) ; l'agent ne peut pas se connecter à Keycloak.
