---
title: 'Rétrospective de l''Epic 3, action 16 : regagner de la marge sous le budget du paquet initial'
type: 'refactor'
created: '2026-11-30'
status: 'done'
baseline_commit: '8f3342ffd3f649a9f9e8c9e8dfe2d3a6e50b9267'
route: 'dispatch'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** le paquet initial fait 599,96 kB pour un budget de 600 kB (`front/angular.json`, `maximumWarning`). Chaque story récente a dû contourner le budget (cloche chargée par `import()`, bouton sans icône), et l'Epic 4 n'a plus de place. Constat C-1 de `docs/realisation/epic-3-retro-2026-11-30.md`.

**Approche (décisions de Paul, 2026-11-30) :** garder le budget de 600 kB et regagner environ 100 kB, sans changer ce que l'enseignant voit, hors du court délai d'apparition des menus :
- **Menus « + » et profil chargés à part**, comme la cloche (`import()` puis `createComponent`, dès que le compte est chargé). `mat-menu`, l'overlay et le portail CDK quittent le paquet initial (environ 90 kB). Le « + » garde son rôle de retour du focus à la fermeture des dialogues « Nouvelle préparation » et « Ajouter une image ».
- **Table des messages d'erreur hors du démarrage** : la coquille n'importe plus `MESSAGES_PAR_CODE`, seulement les deux constantes de texte dont elle a besoin (environ 5 kB).
- **Fiches chargée à part** (`loadComponent`), comme les autres pages (environ 2,4 kB).
- **Police Nunito limitée au latin** (sous-ensembles `latin` et `latin-ext`) ; les accents du français restent rendus (environ 1 kB de CSS, et moins de fichiers de police).
- Le thème sombre (`.theme-sombre`), défini mais jamais appliqué, **est gardé**.

## Boundaries & Constraints

**Toujours :** les menus ont les mêmes entrées, libellés, icônes, `aria-label` et positions qu'aujourd'hui ; l'entrée « Administration » reste réservée aux administrateurs ; « Se déconnecter » marche. Le focus revient au « + » à la fermeture des deux dialogues. Mesurer le paquet initial avant et après, et noter la marge obtenue. Textes inchangés.

**Jamais :** ne pas relever le budget ; ne pas toucher au thème sombre ; pas de `@defer` ni de `NgComponentOutlet` s'ils ramènent du code dans le paquet initial (constaté en 3.5.2) ; ne pas remplacer `mat-sidenav` ni charger `keycloak-js` à part (hors portée) ; pas de nouvelle dépendance.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Build | `npm run build` | paquet initial ≤ 510 kB environ, aucun avertissement de budget ; `mat-menu` et l'overlay absents des fragments initiaux |
| Menu « + » | compte chargé, clic sur « + » | menu « Nouvelle préparation », « Ajouter une image » ; chacun ouvre son dialogue ; à la fermeture, focus sur « + » |
| Menu profil | clic sur l'avatar | nom affiché, « Mon compte », « Mes données », « Se déconnecter » ; « Administration » pour un administrateur seulement |
| Compte non chargé ou inactif | erreur de chargement du compte | messages « compte non chargé » et « compte inconnu ou inactif » inchangés |
| Fiches | navigation vers `/fiches` | page affichée comme avant |
| Échec du chargement d'un menu | `import()` rejeté | pas de menu, erreur au journal du navigateur, comme la cloche |

</frozen-after-approval>

## Code Map

- `front/src/app/coquille/coquille.ts` : les deux menus (gabarit l. 96 à 135 environ, `[matMenuTriggerFor]`, `#plus`), `boutonPlus` (`viewChild('plus')`), `ouvrirNouvellePreparation` / `ouvrirAjouterImage` (focus de retour sur le « + »), `deconnecter`, et le modèle de chargement de la cloche (`emplacementNotifications`, `effect` + `import('./notifications')`, l. 232 à 239). Imports `MatMenu`, `MatMenuTrigger`, `MatMenuItem` (l. 14 à 17, 35 à 43) à retirer de la coquille. `MESSAGES_PAR_CODE['compte.inconnu_ou_inactif']` (l. 22, 199) à remplacer par une constante exportée à côté de `MESSAGE_COMPTE_NON_CHARGE` (`commun/erreurs/message-erreur.ts:19`), en vérifiant que la table quitte bien `main`.
- Nouveaux composants chargés à part dans `coquille/` (par exemple `menu-ajouter.ts` et `menu-profil.ts`, ou un seul), styles repris de `coquille.scss` ; `NouvellePreparation`, `AjouterImage`, `Authentification`, `CompteCourant` injectés là où ils servent.
- `front/src/app/app.routes.ts` l. 6 et 46 : `Fiches` en `loadComponent`.
- `front/src/styles.scss` l. 4 : `@fontsource-variable/nunito/wght` remplacé par les entrées de sous-ensembles latin et latin-ext du même paquet (vérifier les chemins exportés par `@fontsource-variable/nunito` 5.3.0 dans `node_modules`).
- Specs : `coquille/coquille.spec.ts` (attendre le chargement des menus comme pour la cloche), nouvelles specs des menus, `app.routes` si une spec couvre Fiches.
- Mesure : `npm run build -- --stats-json` (métafichier `dist/front/browser-stats.json`) pour confirmer ce qui quitte les fragments initiaux.

## Tasks & Acceptance

**Exécution :**
- [x] Menus « + » et profil chargés à part, focus de retour, specs.
- [x] Constante du message « compte inconnu ou inactif » ; Fiches en `loadComponent` ; police latin.
- [x] Mesure avant / après notée dans Implementation Notes.

**Critères d'acceptation :**
- Étant donné l'application construite, quand on compare au build de base, alors le paquet initial a perdu au moins 80 kB, et un enseignant ouvre « + » puis « Nouvelle préparation » et retrouve le focus sur « + » à la fermeture.

## Implementation Notes

**Mesure (`npm run build`, « Initial total », brut / transfert estimé) :**

| Étape | Paquet initial | Écart |
|---|---|---|
| Base (`8f3342f`) | 599,96 kB / 146,45 kB | — |
| Menus, Fiches, police | 515,70 kB / 128,60 kB | −84,26 kB |
| + table des messages hors de `main` | **510,90 kB / 127,08 kB** | **−89,06 kB** |

Marge sous le budget de 600 kB : environ 89 kB. Aucun avertissement de budget. Le métafichier (`--stats-json`) ne montre plus dans les fragments initiaux ni `@angular/material/menu`, ni `@angular/cdk/overlay`, ni `@angular/cdk/portal`, ni `message-erreur.ts` ; nouveaux fragments différés `menus` (4,39 kB, plus un fragment partagé avec mat-menu et l'overlay) et `fiches` (710 octets).

- **Menus** : `coquille/menus.ts` (`MenuAjouter`, `MenuProfil`, styles dans `menus.scss`, `:host { display: contents }` comme la cloche) ; la coquille a trois emplacements dans l'ordre du DOM (« + », cloche, profil) et les crée par `import()` + `createComponent`. Le « + » est désormais dans `MenuAjouter`, qui passe son propre bouton à `NouvellePreparation.ouvrir` / `AjouterImage.ouvrir` pour le retour du focus. Les deux `effect` (menus et cloche) abandonnent la création si l'emplacement a disparu avant la fin de l'`import()` (le test de `/preparations/:id` détruisait l'injecteur avant : NG0205).
- **Table des messages** : importer seulement une constante de `message-erreur.ts` ne suffit pas, le découpage d'esbuild entre fragments se fait par fichier (`compte-courant.ts` importait `codeErreur` du même fichier). `MESSAGE_COMPTE_NON_CHARGE`, la nouvelle `MESSAGE_COMPTE_INACTIF` et `codeErreur` passent dans `commun/erreurs/erreurs-demarrage.ts`, que `message-erreur.ts` réexporte (les autres imports ne changent pas) ; la coquille et `CompteCourant` importent `erreurs-demarrage.ts`.
- **Police** : `@fontsource-variable/nunito` 5.3.0 n'exporte pas de CSS par sous-ensemble (seuls `wght.css` et des mixins Sass dépréciés, qui émettent un `@warn`). Les deux faces latin et latin-ext sont reprises de `wght.css` dans `src/styles/_police-interface.scss`, avec les fichiers `woff2` du paquet (`@fontsource-variable/nunito/files/…`, résolus et servis par le build) ; cyrillique et vietnamien ne sont plus émis.
- **Fiches** en `loadComponent` ; `app.spec.ts` la précharge comme les autres pages.

## Spec Change Log

## Review Triage Log

Revue 1 (Blind Hunter BH, Edge Case Hunter ECH, Verification Gap VG).

- VG-1 / BH-1 (medium, patch) : rien ne protège la marge regagnée ; le budget `initial` n'avertit qu'à 600 kB et n'échoue qu'à 1 MB, et la CI ne lit pas les avertissements. Budget resserré sans le relever : erreur à 600 kB (la limite traitée jusqu'ici comme dure), avertissement à 540 kB.
- BH-4 / ECH-1 (low, patch) : l'échec de `import('./menus')` est une promesse rejetée sans `catch`, et la ligne de matrice « échec du chargement d'un menu » n'a pas de test. `catch` explicite qui journalise, et test. L'absence de menu en cas d'échec reste celle décidée dans l'intention (« comme la cloche »).
- BH-3 (low, patch) : les commentaires de `coquille.ts` et `menus.ts` disent le paquet « au bord de son budget », ce que cette action rend faux ; ils donnent maintenant la raison (garder `mat-menu`, l'overlay et le portail hors du démarrage).
- BH-8 (low, patch) : les faces de police copiées de `@fontsource-variable/nunito` 5.3.0 dériveront à une montée de version ; l'en-tête nomme la version et demande de les resynchroniser.
- BH-2 (low, rejeté) : aucune règle n'empêche un import de démarrage de `message-erreur.ts` ; le budget resserré (VG-1) signale une telle régression, et l'en-tête de `erreurs-demarrage.ts` l'explique.
- BH-5 (false) : le retour du focus sur « + » après les vrais dialogues est testé de bout en bout dans `coquille.spec.ts` (l. 256 à 328), pas seulement par des doublures.
- BH-6 (low, rejeté) : la barre se décale à l'arrivée des menus ; délai accepté par l'intention, la réservation de place ajouterait du style pour un instant.
- BH-7 (low, rejeté) : `menus.scss` partagé par les deux composants et classes préfixées `coquille__` ; cosmétique.
- BH-9 (low, rejeté) : deux effets de chargement semblables (cloche, menus) ; une aide commune attendra un troisième cas.
- BH-10 (false) : la vérification et le journal de tri se remplissent à la clôture.

## Verification

**Résultats (2026-11-30) :** `npm test -- --watch=false` : 49 fichiers, 1 126 tests verts (dont `coquille/menus.spec.ts`, 3 nouveaux, plus l’échec du chargement des menus dans `coquille.spec.ts`). `npm run build` : 511,08 kB, aucun avertissement (budget initial resserré : avertissement 540 kB, erreur 600 kB).

**Commandes :**
- `cd front && npm test -- --watch=false` : tests verts.
- `cd front && npm run build` : « Initial total » noté, au moins 80 kB sous 599,96 kB, aucun avertissement de budget.

**Contrôle manuel :** `carte-mot.scss` compile à 5 650 octets, sous l'avertissement de 6 kB d'`anyComponentStyle` : le « au-dessus de 8 kB » du constat C-1 venait de la taille du fichier source, rien à faire.

Vérification à la clôture (relancée après la revue) : front `npm test` 49 fichiers, 1 126 tests verts ; `npm run build` « Initial total » 511,08 kB (127,10 kB transférés), aucun avertissement ni erreur de budget (avertissement 540 kB, erreur 600 kB). Back non touché.
