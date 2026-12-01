---
title: 'Rétrospective de l''Epic 3, action 17 : découper la Carte d''identité et extraire le Badge d''état'
type: 'refactor'
created: '2026-11-30'
status: 'done'
baseline_commit: '40f499e175ffdb2db4f3231b43ec46cc54eff68a'
route: 'dispatch'
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** `commun/carte-identite/carte-identite.ts` est passé de 1 564 à 2 110 lignes pendant l'Epic 3 (constat B-1 de `docs/realisation/epic-3-retro-2026-11-30.md`). Le Badge d'état est écrit trois fois (Carte d'identité, Carte de Mot, vignette de la Banque ; constat D-1 et `deferred-work.md`, story 3.3.2), et l'Epic 6 ajoutera « supprimée ».

**Approche :** refactorisation sans changement visible ni de comportement :
- **`app-badge-etat`** (`commun/badge-etat/`), composant présentationnel du Badge d'état de DESIGN.md (`badge-etat`, UX-DR-10) : entrée `etat` parmi `versee` (coche, « versée »), `retiree` (triangle d'alerte, `LIBELLE_IMAGE_RETIREE`) et `a-illustrer` (crayon, « à illustrer »). Il remplace les copies de `carte-identite.ts`, `preparations/carte-mot.ts` et `banque/vignette-banque.ts`, avec les mêmes jetons, tailles, icônes et textes. L'Epic 6 y ajoutera `supprimee`.
- **Actions du propriétaire hors de la classe** : la logique de Verser, Ne plus verser, son « Annuler » et Supprimer l'image (environ 280 lignes) passe dans une classe d'aide non-composant du dossier, sur le modèle de `RechercheAlbums`. Elle reçoit de la Carte d'identité ce qu'elle partage (file des enregistrements, numéro de lecture, Carte, affichage des erreurs, transmission à la page) par une interface d'hôte. La Carte d'identité perd au moins 250 lignes.

## Boundaries & Constraints

**Toujours :** rendu identique, à la classe CSS près : mêmes textes, icônes, couleurs, tailles et `aria-hidden` des icônes ; la vignette de la Banque garde le texte « image libre versée » de `.vignette__meta`. Mêmes requêtes, confirmations, annonces, Bandeaux et focus pour les actions du propriétaire ; mêmes gardes contre les réponses périmées. Les specs existantes passent ; seuls les sélecteurs des badges changent.

**Jamais :** aucun changement de contrat, de texte ou de comportement ; pas de nouvelle dépendance ; ne pas toucher au paquet initial (la Carte d'identité, la Préparation et la Banque sont chargées à part ; vérifier que « Initial total » ne bouge pas) ; ne pas découper le formulaire (Sens, classement, Album d'origine) dans cette action.

</frozen-after-approval>

## Code Map

- `front/src/app/commun/carte-identite/carte-identite.ts` :
  - badges l. 402 à 413 (`.carte-identite__versee`, `.carte-identite__retiree`), `libelleRetiree` l. 905 ;
  - actions du propriétaire : `verser` / `envoyerVersement` l. 1486 à 1543, Ne plus verser l. 1544 à 1624, Supprimer l. 1625 à 1691, `annulerNePlusVerser` l. 1692, `echecVersement` l. 1736 ;
  - état partagé à exposer par l'interface d'hôte : `fileEnregistrements` l. 1080, `derniereLecture` l. 1077, `carte` l. 969, `erreurEnregistrement`, `versementEnCours` l. 973, `suppressionEnCours` l. 975, `afficherErreur` l. 1875, `transmettre` l. 1866, `relire` / `reprendreRelue` l. 1767 et 1806, `annoncerRefus` l. 1855, `supprimee` (sortie) ;
  - modèle de classe d'aide : `RechercheAlbums` l. 182 à 250 ; modèle de composant présentationnel : `versement-image.ts` (entrées `versabilite`, `licence`, `enCours`, `versee` ; sorties `verser`, `nePlusVerser`).
- `carte-identite.scss` l. 100 à 125, `preparations/carte-mot.ts` l. 157 à 174 et `carte-mot.scss` l. 194 à 238 (garder la classe hôte `carte-mot--retiree` l. 99), `banque/vignette-banque.ts` l. 89 à 92 et `vignette-banque.scss` l. 82 à 100 : remplacer par `<app-badge-etat>` et retirer les règles devenues inutiles.
- Jetons : `front/src/styles/_jetons.scss` l. 96 à 102 (`--cm-etat-*`), l. 198 et 199 (`--cm-hauteur-badge`, `--cm-taille-icone-badge`).
- Specs à adapter (sélecteurs) : `carte-identite.spec.ts` l. 1387, 2215 à 2226 ; `preparations/carte-mot.spec.ts` l. 75, 251, 315 à 366 ; `preparations/preparation.spec.ts` l. 1753. Nouvelle `commun/badge-etat/badge-etat.spec.ts` (un cas par état : icône, texte, classe).

## Tasks & Acceptance

**Exécution :**
- [x] `app-badge-etat` et sa spec ; remplacement des trois copies et nettoyage des styles.
- [x] Classe d'aide des actions du propriétaire et interface d'hôte ; `carte-identite.ts` allégé ; specs existantes vertes.
- [x] Nombre de lignes de `carte-identite.ts` avant / après et « Initial total » notés dans Implementation Notes.

**Critères d'acceptation :**
- Étant donné le front après refactorisation, quand on lance les tests et le build, alors tous les tests passent, « Initial total » est inchangé, `carte-identite.ts` a perdu au moins 250 lignes, et les badges « versée », « image retirée de la banque » et « à illustrer » sont rendus par `app-badge-etat` partout.

## Implementation Notes

- `commun/badge-etat/badge-etat.ts` (`app-badge-etat`, entrée `etat`, type `EtatBadge`) : icône et libellé par table, comme `BadgeTypeImage` ; styles repris à l'identique des trois copies (le badge « à illustrer » de la Carte de Mot n'avait pas de bordure : aucune n'est ajoutée). L'hôte est `display: inline-flex`. Copies remplacées dans `carte-identite.ts`, `carte-mot.ts` (classe hôte `carte-mot--retiree` gardée) et `vignette-banque.ts` ; règles `.carte-identite__versee/__retiree`, `.carte-mot__etat/__versee/__retiree`, `.vignette__versee(-icone)` et les `libelleRetiree` devenus inutiles retirés. « image libre versée » de `.vignette__meta` inchangé (l'espace vient du Badge de type).
- Specs : sélecteurs passés à `app-badge-etat .badge-etat--<etat>` dans `carte-identite.spec.ts`, `carte-mot.spec.ts` et `preparation.spec.ts` (y compris l. 4491, 5689 et 5711, non listées dans la Code Map) ; dans `carte-mot.spec.ts`, l'icône se lit par `data-mat-icon-name` au lieu de l'attribut `svgicon`, absent d'une liaison `[svgIcon]`.
- `commun/carte-identite/actions-proprietaire.ts` : classe `ActionsProprietaire` (Verser, Ne plus verser et son « Annuler », Supprimer l'image, `echecVersement`, `annoncerRefus`) et interface `HoteActionsProprietaire`. Les signaux `versementEnCours` et `suppressionEnCours`, `CONFIRMATION_SUPPRIMER_IMAGE` (réexportée par `carte-identite.ts`), `CODE_MODIFIEE_ENTRE_TEMPS` et `CODE_VERSEMENT_REUTILISE` y passent ; les services (Api, Dialogue de confirmation, Bandeau « Annuler », annonceur, injecteur) y sont injectés. La Carte la crée dans son constructeur ; `enfiler(envoi, fin)` reproduit `file.then(envoi).catch(() => undefined).finally(fin)`. Le gabarit appelle `actions.verser()`, `actions.nePlusVerser()`, `actions.supprimer()` ; `ErreurAffichee` est exportée (import de type seul dans la classe d'aide).
- `carte-identite.ts` : 2 110 lignes avant, 1 814 après (−296). « Initial total » : 511,08 kB avant et après.

## Spec Change Log

## Review Triage Log

Revue 1 (Blind Hunter BH, Edge Case Hunter ECH, Verification Gap VG). ECH : aucun chemin changé ; le code déplacé est identique ligne à ligne, gardes comprises.

- VG-1 (low, patch) : le badge « versée » de la Banque n'était vérifié que par le texte de `.vignette__meta`. Assertion sur `app-badge-etat .badge-etat--versee` et son icône ajoutée dans `banque.spec.ts`.
- VG-2 (low, patch) : l'entrée de `deferred-work.md` (story 3.3.2) restait ouverte. Réécrite : fait en partie, reste « supprimée » (Epic 6).
- VG-8 (low, patch) : un reformatage de Prettier sans rapport (`modifierDescriptionImage`) restait dans le diff. Annulé.
- VG-7 (defer) : le badge « à compléter » du Sens (`.carte-identite__a-completer`) est une quatrième copie du même style, mais pas un état de DESIGN.md. Noté dans l'entrée de `deferred-work.md`.
- VG-3 / BH-4 / BH-5 (low, rejeté) : l'hôte `app-badge-etat` ajoute un élément dans trois conteneurs flex. Aucune règle parente ne vise les anciennes classes ni les enfants directs (vérifié par recherche), et la hauteur fixe du badge est gardée. Pas de contrôle à l'écran (voir Verification).
- VG-4 (defer, rejeté) : pas de spec propre à `ActionsProprietaire`. Le comportement est couvert par les quelque 25 tests de `carte-identite.spec.ts`.
- BH-7 (rejeté) : les contrôles d'absence ne visent qu'un état. Une Carte peut porter un autre badge légitime (« versée » sans « à illustrer »), donc exiger l'absence de tout `app-badge-etat` serait faux.
- BH-8 (low, rejeté) : `import type` circulaire entre `actions-proprietaire.ts` et `carte-identite.ts`, effacé à la compilation.
- BH-1 / BH-2 / BH-3 (false) : aucun champ ne lit `actions` avant le constructeur ; `annonceur` et les imports gardés servent encore ; aucune règle ne vise les classes retirées (recherche vide).
- BH-6 / VG-5 / VG-6 / VG-9 / VG-10 (false ou rejeté) : pas de spec de vignette à mettre à jour ; les assertions des sélecteurs sont équivalentes ; `flex: none` sur l'icône de la vignette n'a aucun effet visible à 14 px ; aucun code mort ; build et tests relancés à la clôture.

## Verification

**Commandes :**
- `cd front && npm test -- --watch=false` : tests verts.
- `cd front && npm run build` : « Initial total » inchangé (511,08 kB), aucun avertissement de budget, aucun avertissement `anyComponentStyle`.
- `wc -l front/src/app/commun/carte-identite/carte-identite.ts` : au plus 1 860 lignes.

**Résultats (2026-12-01) :**
- Tests : 50 fichiers, 1 129 tests verts (1 126 + 3 de `badge-etat.spec.ts`).
- Build : « Initial total » 511,08 kB (127,16 kB transférés), aucun avertissement.
- `carte-identite.ts` : 1 814 lignes.

Vérification à la clôture (relancée après la revue) : front `npm test` 50 fichiers, 1 129 tests verts ; `npm run build` « Initial total » 511,08 kB (127,16 kB transférés), aucun avertissement ; `carte-identite.ts` 1 814 lignes. Pas de contrôle visuel des trois écrans dans un navigateur. Back non touché.
