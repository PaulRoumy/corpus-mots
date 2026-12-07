---
title: 'Story 4.6 partie 2 : Fiche thématique par filtre et depuis une sélection de la Banque, côté front'
type: 'feature'
created: '2026-12-07'
status: 'done'
baseline_commit: '5be7dedabac8f70f9bbed8efdd9778267d5c3536'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** depuis la partie 1, l'API compose une Fiche à partir de `filtres` ou d'`imageIds`. L'interface ne permet pas encore :
- d'ouvrir une « Fiche thématique » ni de régler ses filtres ;
- de créer une Fiche depuis une sélection de la Banque (FR-26, UJ-4).

**Approche :**
- **Rubrique Fiches :** l'État vide propose un bouton « Fiche thématique ». Il ouvre `/fiches/generer?source=thematique`.
- **Génération de Fiche thématique :**
  - dans les Réglages, sous « Titre » et « Consigne », un groupe de puces « Provenance » (Mes mots, Banque de l'école, Tout ; « Tout » par défaut) suivi de la barre de filtres de la Banque, réduite à Section, Thème et catégorie ;
  - filtres et provenance sont dans l'adresse (`provenance`, `section`, `themeId`, `categorie`), et chaque changement recharge l'Aperçu ;
  - sans résultat, l'Aperçu affiche « Aucune image » avec « Effacer les filtres », et l'export est désactivé ;
  - si `tronquee`, une phrase sous les filtres l'annonce : « Seules les 100 premières images sont retenues. Précisez les filtres. ».
- **Banque :** dans la Barre d'actions en lot, un bouton « Créer une fiche avec cette sélection » ouvre `/fiches/generer?images=<id>,<id>…`, dans l'ordre affiché.
- **Titre :** il est prérempli par chaque Aperçu tant que l'enseignant ne l'a pas modifié.
- **Retrait :** en planche, retirer une rangée envoie tous ses identifiants (`image` et `autresImages`).

Décisions de Paul (2026-12-07, partie 1) reprises :
- une carte par Image ;
- 100 Images au plus ;
- la planche regroupe les Images par Sens.

Décisions de l'agent :
- **Sélection de plus de 100 Images :** le bouton reste visible mais indisponible, avec l'indication « Une fiche compte 100 images au plus. » ;
- **Lien de retour :** « Retour aux fiches » pour une Fiche thématique, « Retour à la Banque » pour une sélection.

## Boundaries & Constraints

**Toujours :**
- Client généré ; aucun appel HTTP écrit à la main.
- La Fiche d'une Préparation garde exactement son comportement et ses tests.
- Une seule source à la fois, déduite de l'adresse : `preparation`, puis `source=thematique`, puis `images`. Sans aucune : le message actuel de source absente.
- Les réglages communs (Modèle, Écritures, tri, cartes par page, titre, consigne, exports) restent identiques pour toutes les sources.
- Textes en français, au vouvoiement. Valeurs littérales seulement dans `_jetons.scss`.
- Budgets : paquet initial sous 600 kB, style de composant sous 8 kB.

**Jamais :**
- aucun changement du back ni du contrat ;
- pas d'historique ni de « Refaire » (4.7) ;
- la Banque garde son comportement, à part le nouveau bouton.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Ouvrir | « Fiche thématique » dans Fiches | `/fiches/generer?source=thematique` ; Aperçu avec `filtres: { provenance: "tout" }` ; puces Provenance et filtres Section, Thème, catégorie visibles ; « Retour aux fiches » |
| Filtrer | Thème « automne », puis GS | adresse mise à jour ; chaque changement relance l'Aperçu avec les `filtres` courants ; titre prérempli « automne » |
| Titre modifié | titre saisi, puis Thème changé | le titre saisi reste |
| Sans résultat | filtre sans Image | « Aucune image » et « Effacer les filtres » ; les deux exports indisponibles ; « Effacer les filtres » retire Section, Thème et catégorie, garde la provenance, et relance l'Aperçu |
| Tronquée | réponse `tronquee: true` | la phrase d'avertissement s'affiche (`role="status"`) ; absente sinon |
| Exports | thématique filtrée, Word | le corps porte les mêmes `filtres` que l'Aperçu affiché, sans `preparationId` |
| Retrait en planche | « Retirer » sur une rangée de 3 Images | `motsExclus` reçoit les 3 identifiants ; annonce ; nouvel Aperçu |
| Banque | 3 Images sélectionnées, « Créer une fiche avec cette sélection » | navigation vers `/fiches/generer?images=a,b,c` dans l'ordre affiché ; Aperçu avec `imageIds` ; « Retour à la Banque » |
| Plus de 100 | 101 Images sélectionnées | bouton indisponible (`disabledInteractive`), indication liée par `aria-describedby` |
| Filtre changé pendant une requête | Thème changé pendant un Aperçu en cours | seul le dernier Aperçu s'affiche ; la réponse périmée n'écrit rien |
| Échec puis « Réessayer » | Aperçu thématique en échec, filtre changé, « Réessayer » | la requête rejouée porte les filtres du moment |
| Geste concurrent | double clic sur « Créer une fiche avec cette sélection » | une seule navigation |
| Page quittée | sortie pendant un Aperçu thématique | rien n'est écrit ni annoncé |
| Préparation inchangée | `?preparation=…` | requêtes et comportement d'aujourd'hui |

</frozen-after-approval>

## Code Map

- `front/src/app/fiches/fiches.ts` (+ `.spec.ts`) : projeter dans `app-etat-vide` un `routerLink` bouton (`matButton="filled"`) « Fiche thématique » vers `/fiches/generer`, `queryParams: { source: 'thematique' }`.
- `front/src/app/fiches/generation/generation-fiche.ts` (+ `.spec.ts`) :
  - nouvelles entrées liées à l'adresse (`withComponentInputBinding`, à côté de `preparation`, l. 222) : `source`, `provenance`, `section`, `themeId`, `categorie`, `images` ;
  - un `computed` donne la source : `{ preparationId }`, `{ filtres }` ou `{ imageIds }` ;
  - `charger()` (l. 311-337) et `exporter` (l. 365-414) envoient le corps selon la source ;
  - le premier `effect` lit la source ;
  - le préremplissage du titre (l. 328-331) devient « tant que l'enseignant ne l'a pas modifié » ;
  - les changements de filtres passent par `Router.navigate([], { queryParams, queryParamsHandling: 'merge', replaceUrl: true })` ;
  - le retrait en planche ajoute `autresImages` ;
  - lien de retour selon la source (l. 153).
- `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.spec.ts`) :
  - pour la thématique seulement : groupe de puces « Provenance », recopié du groupe « Tri » et alimenté par `PROVENANCES` (`banque/banque.ts:59`) ;
  - puis `app-barre-filtres` avec `[cles]="['section', 'themeId', 'categorie']"` ;
  - phrase `tronquee` ;
  - nouvelles entrées et sorties (`filtres`, `provenance`, `tronquee`, `changerFiltres`, `effacerFiltres`).
- `front/src/app/banque/barre-filtres.ts` (+ `.spec.ts`) : nouvelle entrée facultative `cles: readonly CleFiltre[]`, toutes les clés par défaut. Chaque puce (l. 125-185) n'est rendue que si sa clé y figure. La Banque ne change pas.
- `front/src/app/fiches/generation/apercu-fiche.ts` (+ `.spec.ts`) : l'État vide reçoit une action projetée facultative. La Génération y passe « Effacer les filtres » en thématique.
- `front/src/app/banque/banque.ts` (+ `.spec.ts`) :
  - à côté de « Verser » (l. 224-235), un bouton `matButton="tonal"` « Créer une fiche avec cette sélection » ;
  - au clic : `router.navigate(['/fiches/generer'], { queryParams: { images: ids.join(',') } })`, avec les identifiants dans l'ordre affiché (`ordreAffiche`) ;
  - au-delà de 100, `disabled` + `disabledInteractive` + indication ;
  - une garde empêche la double navigation.
- `front/src/styles/_jetons.scss` : seulement si un espacement nouveau est nécessaire.

## Tasks & Acceptance

**Execution:**
- [x] `barre-filtres.ts` (+ spec) : entrée `cles`.
- [x] `fiches.ts` (+ spec) : bouton « Fiche thématique ».
- [x] `reglages-fiche.ts` et `apercu-fiche.ts` (+ specs) : provenance, filtres, phrase `tronquee`, action « Effacer les filtres ».
- [x] `generation-fiche.ts` (+ spec) : sources, adresse, titre, retrait de rangée ; un test par ligne de la matrice.
- [x] `banque.ts` (+ spec) : bouton de la Barre d'actions en lot.

**Acceptance Criteria:**
- Given les puces Provenance et les filtres, when on les parcourt au clavier, then chacun est atteignable et son état est exposé.
- Given `npm test -- --watch=false`, `npm run build` et `npm run jetons`, when ils tournent, then tout est vert et les budgets sont respectés.

## Spec Change Log

## Review Triage Log

- 2026-12-07, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - medium, patch :
    - rangée de planche retirée entière mais rétablie Image par Image ;
    - exclusions gardées d'un filtre à l'autre, qui s'accumulent.
  - low, patch :
    - titre « modifié » non remis à zéro au changement de source ;
    - message de source absente resté « depuis une préparation » ;
    - adresse de plus de 100 Images envoyée au back ;
    - focus déplacé au titre par « Effacer les filtres » de la barre ;
    - comparaison de sources par `JSON.stringify` ;
    - « 100 » écrit en dur dans les messages ;
    - « Créer une fiche » disponible pendant un versement ou sans Image affichée, et rejet de navigation non traité ;
    - tests manquants : État vide sans filtre, exports d'une sélection, filtre changé pendant un export, navigation refusée puis nouveau clic ;
    - changements de mise en forme sans rapport.
  - defer :
    - adresse thématique avec un Thème supprimé : `400` sans moyen d'effacer le filtre sur la page (inscrit dans `deferred-work.md`).
  - reject :
    - « Effacer les filtres » en double dans l'État vide : la barre et l'État vide le portent chacun, comme la Banque ;
    - « Retour à la Banque » sans les filtres de la Banque : décision de la spec, le retour du navigateur les garde ;
    - puce Provenance si la navigation échoue : navigation dans la même route, cas non atteignable en pratique ;
    - docs hors du diff : exclus exprès.

## Verification

**Commands:**
- `cd front && npm test -- --watch=false && npm run build && npm run jetons` -- expected: vert, aucun budget dépassé.

**Manual checks (if no CLI):**
- Dans un vrai navigateur : Fiches → « Fiche thématique » → filtrer « automne » + GS → exporter ; Banque → sélectionner → « Créer une fiche avec cette sélection ».
