---
title: 'Story 4.1 partie 2 : Génération de Fiche et Aperçu, côté front'
type: 'feature'
created: '2026-12-03'
status: 'done'
baseline_commit: '3d702b7e4c5f64fe3fd10cf41a1ac10a5950737d'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** le back calcule l'Aperçu d'une Fiche de cartes (`POST /api/fiches/apercu`, partie 1), mais l'enseignant n'a aucun moyen de l'ouvrir depuis sa Préparation ni de voir ses cartes (FR-26, FR-27, UX-DR-33, UX-DR-34).

**Approche :**
- **Préparation :** bouton plein « Générer une fiche » à droite de l'en-tête, lien vers `/fiches/generer?preparation=<id>`.
- **Route différée** `fiches/generer`, titre « Générer une fiche · corpus-mots », rubrique « Fiches » active dans la barre latérale. En tête : lien « Retour à la préparation » et titre de page « Générer une fiche ».
- **Réglages, à gauche** (`reglages-fiche`, sans appel HTTP) :
  - « Titre » : champ prérempli avec le `titre` reçu (titre de l'Album), modifiable, affiché dans l'Aperçu seulement ;
  - « Tri » : « Ordre de saisie » (défaut), « Ordre alphabétique », « Catégorie grammaticale » ;
  - « Cartes par page » : 1, 2, 4 (défaut), 6, 8 ;
  - Tri et Cartes par page en puces de choix unique de 32 px, au style des puces de filtre de la Banque ;
  - « Mots » : la liste des `mots` reçus, une case à cocher par Mot (`selectionne`).
- **Aperçu, à droite** : pages A4 portrait blanches (`page-export`), ombre légère, une sous l'autre. Le titre est en tête de la première page. Les cartes sont en grille : 1 = 1×1, 2 = 1×2, 4 = 2×2, 6 = 2×3, 8 = 2×4. Chaque carte montre l'Image grande et seule (`ImageSecurisee`, taille `grande`), le Mot dessous, rien d'autre. L'échelle du texte suit la largeur de la page.
- **Cadre vide :** un cadre au trait fin, avec le Mot dessous. `a_illustrer` n'a pas de légende (place pour coller ou dessiner) ; `image_supprimee` est légendé « image supprimée ». Si le fichier ne se charge pas, la carte montre un cadre vide sans légende. Une Image retirée de la Banque s'affiche normalement, sans badge.
- **Retirer un Mot :** chaque carte a un bouton icône discret « Retirer « loup » de la fiche » (visible au survol et au focus). On rétablit le Mot par sa case. Chaque retrait ou rétablissement relance l'Aperçu et annonce « « loup » retiré de la fiche. » ou « « loup » remis dans la fiche. ».
- **Rechargement :** chaque changement de tri, de cartes par page ou de sélection relance `apercuFiche` avec les réglages courants. Pendant la requête, l'Aperçu précédent reste affiché (`aria-busy`). Au premier chargement, un squelette.
- **Sélection vide :** l'État vide « Aucune image » remplace les pages.
- **Police de Fiche** (décision 1b de Paul) : Andika 400 (OFL, `@fontsource/andika`), sous-ensembles latin et latin-ext, `@font-face` global à côté de Playwrite, servie par l'application. Elle passe par les jetons `--cm-police-fiche-script` et `--cm-typo-fiche-*`. Aucune police ni couleur de l'interface dans les pages.
- **Erreurs :** Bandeau d'erreur avec `messageErreur`. Il propose « Réessayer » seulement pour une erreur passagère (`erreurPassagere`). Pour un 404 ou un paramètre `preparation` absent, il n'y a pas de Réessayer, mais un lien « Retour aux préparations ».

## Boundaries & Constraints

**Toujours :**
- Les appels HTTP passent uniquement par le client généré (`apercuFiche`, `fichierImage`), via `Api` (AD-7).
- Aucune Image n'est filtrée dans le front.
- Le compteur `derniereLecture` écarte les réponses périmées.
- Longueurs, tailles, couleurs et polices passent par `_jetons.scss`, que contrôle `npm run jetons`.
- Chaque composant fait moins de 500 lignes, styles de composant compris, et ses styles sont sous le budget de 8 kB.
- Le paquet initial reste sous 600 kB.
- Accessibilité AA :
  - cases et puces sont accessibles au clavier, avec des libellés ;
  - chaque Image a un `alt` égal à son Mot ;
  - l'Aperçu a un titre de région ;
  - les annonces passent par `LiveAnnouncer`.
- Textes en français, au vouvoiement, sans point d'exclamation.

**Jamais :**
- pas d'export ni de bouton d'export, pas de crédits (4.3) ;
- pas d'Écritures ni d'article (4.2) ;
- pas d'historique ni de « derniers réglages » (4.7) ;
- pas de source Module ni de modèle autre que cartes ;
- pas de changement du back ;
- pas de découpage de `barre-filtres.ts` ni de `preparation.ts` au-delà du bouton.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Ouverture | « Générer une fiche » sur « Roule galette », 6 Mots | Route `fiches/generer?preparation=…` ; requête `saisie`, 4, `[]` ; titre « Roule galette » ; 2 pages |
| Réglage | Puce « Ordre alphabétique », puis « 8 » | Deux requêtes avec les réglages courants ; 1 page |
| Retrait | « Retirer « four » de la fiche » | Requête avec `four` dans `motsExclus` ; case décochée ; annonce « « four » retiré de la fiche. » |
| Rétablir | Case « four » recochée | Requête sans `four` ; annonce « « four » remis dans la fiche. » |
| Cadres vides | carte `a_illustrer`, carte `image_supprimee` | cadre sans légende ; cadre « image supprimée » ; Mot dessous dans les deux cas |
| Fichier illisible | `fichierImage` en échec | cadre vide sans légende |
| Sélection vide | toutes les cases décochées | « Aucune image » à la place des pages |
| Titre | titre changé en « Les animaux » | première page titrée « Les animaux » ; aucune requête |
| Introuvable | 404 `ressource.introuvable`, ou `preparation` absent | Bandeau sans Réessayer, lien « Retour aux préparations » |
| Réponses croisées | « Ordre alphabétique » puis « 8 » avant la 1re réponse | seule la réponse de la 2e requête s'affiche |
| Page quittée | navigation pendant la requête | aucune mise à jour ni annonce après destruction |
| Échec puis Réessayer | erreur 503, puis puce « 2 », puis « Réessayer » | la requête rejouée porte 2 cartes par page ; réglages conservés |
| Geste concurrent | double clic sur « Retirer « four » de la fiche » | `four` exclu une seule fois ; aucun autre Mot retiré |

</frozen-after-approval>

## Code Map

- `front/src/app/api/fn/fiches-resource/apercu-fiche.ts` et `models/apercu-fiche-dto.ts`, `apercu-fiche-resultat-dto.ts`, `carte-fiche-dto.ts` (`image` nullable, `cadreVide`), `fiche-image-dto.ts`, `mot-fiche-dto.ts`, `page-fiche-dto.ts` : générés par `npm run api`, ne pas éditer. Fichier d'une Image : `fn/images-resource/fichier-image.ts` (`taille: 'grande'`, `blob`).
- `front/src/app/app.routes.ts` : enfants de `Coquille` en `loadComponent` (`fiches` l. 44-48). Ajouter `fiches/generer` avant `fiches`. `withComponentInputBinding` : le paramètre `preparation` arrive en `input()`. Voir `coquille.ts:172` pour l'état actif du lien « Fiches » (`/fiches`) : vérifier qu'il reste actif sur `/fiches/generer`.
- `front/src/app/preparations/preparation.ts` : `.entete__corps` l. 520 à ~651. Mettre le bouton en frère de `.entete__corps` (DESIGN.md:354), avec `RouterLink` et `queryParams`. Fichier de 2 590 lignes : changement minimal. Tests dans un nouveau `preparation-entete.spec.ts`, monté comme `preparation.spec.ts` (`setInput('id', …)`).
- À réutiliser, dans `front/src/app/` :
  - `commun/image-securisee/image-securisee.ts` (`ChargementImage` d'identité stable, sortie `echec`), sur le modèle de `preparations/carte-mot.ts:~329` ;
  - `commun/bandeau-erreur`, `commun/squelette`, `commun/etat-vide` ;
  - `commun/erreurs/message-erreur.ts` (`messageErreur`, `erreurPassagere`, `codeErreur`) ;
  - le compteur `derniereLecture` de `banque/banque.ts:485,900` ;
  - `LiveAnnouncer` du CDK ;
  - les styles de puces de `banque/barre-filtres.scss:10-90` (les recopier, sans toucher à `barre-filtres.ts`) ;
  - `commun/page-rubrique.scss`.
- Polices : `front/src/styles.scss:5` importe Playwrite. Créer `styles/_police-fiche.scss` sur le modèle de `styles/_police-interface.scss` : faces copiées de `@fontsource/andika/400.css`, latin et latin-ext seulement. Jetons : `front/src/styles/_jetons.scss` (`$police-cursive` l. 12, `--cm-police-*` l. 256-267, `--cm-page-export` l. 103 et 123).
- Tests : Vitest, avec le vrai `Api` et `HttpTestingController` (modèle `preparations/preparations.spec.ts:49-105`, `stabiliser()`, `MATERIAL_ANIMATIONS`). Pour les fichiers : `expectOne('/api/images/<id>/fichier?taille=grande')`.

## Tasks & Acceptance

**Execution:**
- [x] `front/package.json`, `package-lock.json` -- `npm install @fontsource/andika` -- police de Fiche servie par l'application.
- [x] `front/src/styles/_police-fiche.scss`, `front/src/styles.scss`, `front/src/styles/_jetons.scss` -- faces Andika, jetons de page A4 (rapport, marges, ombre), largeur des Réglages, `--cm-police-fiche-script`, `--cm-typo-fiche-titre`, `--cm-typo-fiche-mot`, `--cm-typo-fiche-legende` -- aucune valeur littérale dans `src/app`.
- [x] `front/src/app/fiches/generation/generation-fiche.ts` (+ `.scss`, `.spec.ts`) -- page : `input` `preparation`, réglages en signaux, appel `apercuFiche`, `derniereLecture`, squelette, Bandeau, annonces, retour -- couvre les lignes Ouverture, Réglage, Introuvable, Réponses croisées, Page quittée, Échec puis Réessayer.
- [x] `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.scss`, `.spec.ts`) -- titre, tri, cartes par page, cases des Mots ; entrées et sorties seulement -- couvre Titre et Rétablir.
- [x] `front/src/app/fiches/generation/apercu-fiche.ts` (+ `.scss`, `.spec.ts`) -- pages, grille selon `cartesParPage`, titre, « Aucune image » -- couvre Sélection vide.
- [x] `front/src/app/fiches/generation/carte-fiche.ts` (+ `.scss`, `.spec.ts`) -- Image, Mot, cadres vides, bouton « Retirer », garde contre le double clic -- couvre Retrait, Cadres vides, Fichier illisible, Geste concurrent.
- [x] `front/src/app/app.routes.ts` -- route `fiches/generer`.
- [x] `front/src/app/preparations/preparation.ts`, `preparation.scss`, `preparation-entete.spec.ts` -- bouton « Générer une fiche » et son lien.

**Acceptance Criteria:**
- Given la Génération de Fiche ouverte, when l'Aperçu s'affiche, then chaque page est blanche, au rapport A4 portrait, en Andika, sans jeton de couleur ni police de l'interface.
- Given `npm run build`, when il se termine, then le paquet initial reste sous 600 kB et aucun style de composant ne dépasse 8 kB.
- Given `npm run jetons`, when il tourne, then aucune valeur littérale interdite n'est signalée.

## Implementation Notes

- Police : `@fontsource/andika` 5.3.0 ; `styles/_police-fiche.scss` (latin, latin-ext) chargé dans `styles.scss` après Playwrite ; les fichiers ne se téléchargent qu'à l'affichage d'une Fiche.
- Jetons ajoutés dans `_jetons.scss` : police et typographies de Fiche en `cqi` (calibrées sur 210 mm), rapport A4, marge, écart entre cartes, trait du cadre, ombre, largeur des Réglages, largeur maximale de l'Aperçu (720 px), couleurs de page `--cm-fiche-encre` et `--cm-fiche-trait`.
- Les tailles de la page sont portées par `.page-export__contenu`, à l'intérieur du conteneur, car les unités `cqi` se résolvent sur un ancêtre.
- Paramètre `preparation` absent : message `MESSAGE_PREPARATION_ABSENTE`, « Aucune préparation n'est indiquée. Ouvrez la génération de fiche depuis une préparation. ».
- Annonces faites au geste (passe 1 de revue, BH-2). L'état « introuvable » est un signal séparé, qui ne s'efface pas par « fermer ». Avant le premier Aperçu, « fermer » est sans effet, pour garder « Réessayer » (BH-1, ECH-2).
- `preparation.spec.ts` : `provideRouter([])` ajouté aux deux montages, le bouton de l'En-tête portant un `RouterLink` ; aucune assertion changée.
- Vérification : `npm test` vert (55 fichiers, 1 160 tests), `npm run build` vert (paquet initial 513,42 kB, aucun budget de style dépassé), `npm run jetons` propre. Vérification manuelle dans un vrai navigateur non faite.

## Spec Change Log

## Review Triage Log

Passe 1 (2026-12-03) : Blind Hunter (BH), Edge Case Hunter (ECH), Verification Gap (VG).

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| BH-2 | Annonce gardée dans un seul emplacement, faite au succès seulement : annonce périmée après un échec, premier de deux gestes rapides jamais annoncé | medium | Réel (`annonceEnAttente`, `charger`) → patch : annoncer au geste, la case reflétant déjà le changement ; groupé avec ECH-5, ECH-6 et ECH-c1 |
| ECH-5 | Même cause : deux gestes avant la réponse, le premier n'est pas annoncé | medium | Groupé avec BH-2 |
| ECH-6 | Même cause : retrait dont la requête échoue, jamais annoncé | medium | Groupé avec BH-2 |
| ECH-c1 | Même cause : « chaque retrait est annoncé » n'est pas tenu | medium | Groupé avec BH-2 |
| BH-1 | Échec du premier chargement puis « fermer » : page sans Réglages, sans Aperçu, sans Réessayer | medium | Réel (`apercu()` nul, `(fermer)="erreur.set(null)"`) → patch : « fermer » sans effet tant qu'aucun Aperçu n'est reçu ; groupé avec ECH-2 et ECH-c2 (même état d'erreur effacé) |
| ECH-2 | « fermer » après un 404 retire « Retour aux préparations » et rend « Retour à la préparation » vers une Préparation absente | medium | Groupé avec BH-1 → patch : l'état « introuvable » n'est pas effacé par « fermer » |
| ECH-c2 | Même cause : promesse du lien de retour non tenue après « fermer » | medium | Groupé avec BH-1 |
| ECH-7 | « Retirer » invisible mais touchable sur écran tactile | medium | Réel (`opacity: 0` hors `:hover`/`:focus`) → patch : `@media (hover: none)` |
| BH-5 | Même constat que ECH-7 | medium | Groupé avec ECH-7 |
| BH-4 | `font` en `cqi` déclaré sur `.page-export` lui-même, résolu sur le viewport | low | Réel, masqué aujourd'hui ; correction par suppression → patch |
| VG-1 | La route `fiches/generer` n'est jamais parcourue par le routeur | medium | Lacune vérifiée par VG → patch (cas dans `app.spec.ts` : h1, requête, titre du document, lien « Fiches » actif) ; couvre aussi le lien actif de BH-8 |
| VG-2 | Aucun test ne vérifie que le titre saisi survit à un rechargement | medium | Lacune vérifiée par VG → patch |
| VG-3 | Aucun test ne vérifie que la grille suit l'Aperçu affiché | medium | Lacune vérifiée par VG → patch |
| BH-8 | Lacunes de tests : Image retirée sans badge, lien « Fiches » actif, tri `categorie`, grilles 1×1 et 1×2 rendues | low | Image retirée → patch (test de `carte-fiche`) ; lien actif couvert par VG-1 ; tri `categorie` et grilles rendues : `grilleCartes` et la puce sont déjà testés, rejeté |
| ECH-1 | Changer `preparation` sur le même composant garde l'état de l'ancienne | low | Atteignable seulement en modifiant l'URL à la main (aucun lien ne mène d'une génération à une autre) ; rejeté |
| BH-3 | Même constat que ECH-1 | low | Rejeté avec ECH-1 |
| ECH-3 | `preparation` mal formé : 400, sans lien « Retour aux préparations » | low | URL modifiée à la main ; rejeté |
| ECH-4 | 404 après un Aperçu affiché : réglages encore actifs, requêtes en échec | low | Préparation supprimée dans un autre onglet pendant la génération ; le Bandeau le dit ; rejeté |
| BH-6 | Carte retirée sans état visible pendant la requête | low | La case se décoche aussitôt et le retrait est annoncé au geste (BH-2) ; rejeté |
| BH-7 | Les grandes Images sont rechargées à chaque réglage | false | `GET /images/{id}/fichier` répond `Cache-Control: private, max-age=86400` et `ETag` (`ImagesResource`, `CACHE_FICHIER`) : le cache HTTP du navigateur sert les fichiers |
| BH-9 | `nombreImagesSupprimees` reçu mais ignoré | low | L'intention ne demande pas de résumé ; aucune Image n'est `supprimee` avant l'Epic 6 ; rejeté |
| BH-10 | Suivi : commentaire de `sprint-status.yaml` périmé, notes d'implémentation vides | low | Commentaire mis à jour ; notes tenues à la fin par l'orchestration |
| BH-11 | Andika sans mention de licence visible | false | L'OFL n'exige la notice qu'avec les fichiers de police (présente dans `@fontsource/andika`) ; Q-5 est suivie dans `epic-4-context.md` |

## Design Notes

La Génération de Fiche n'enregistre rien. Les réglages vivent dans des signaux de la page, et le titre modifié ne part pas au back : l'export (4.3) l'ajoutera au contrat. Une seule requête est en vol par changement ; le compteur suffit, sans `debounce`, car les gestes sont des clics et non de la frappe.

Échelle fidèle : la page est un conteneur (`container-type: inline-size`), et ses tailles de texte et ses marges sont des jetons en unités de conteneur (`cqi`) calibrés sur une page de 210 mm. Le rendu reste proportionnel quelle que soit la largeur de la colonne.

## Verification

**Commands:**
- `cd front && npm test -- --watch=false` -- expected: tous les tests verts.
- `cd front && npm run build` -- expected: paquet initial sous 600 kB, styles de composant sous 8 kB.
- `cd front && npm run jetons` -- expected: aucune valeur interdite.

**Manual checks (if no CLI):**
- Avec `podman compose -f compose.dev.yaml up -d`, `./mvnw quarkus:dev` et `npm start` : ouvrir une Préparation, choisir « Générer une fiche », changer le tri et les cartes par page, retirer un Mot puis le rétablir, et vérifier la police Andika dans l'Aperçu.
