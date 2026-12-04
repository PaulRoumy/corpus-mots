---
title: 'Story 4.4 partie 2 : export PowerPoint, côté front'
type: 'feature'
created: '2026-12-04'
status: 'done'
baseline_commit: 'a0d98ea62a84f5cbbe64999ce92a3ce0aad3d3c4'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** le back exporte une Fiche en .pptx (`POST /api/fiches/export-powerpoint`, partie 1), mais la Génération de Fiche ne propose que Word, et l'Aperçu ne montre pas la diapositive de crédits (FR-29, UX-DR-34).

**Approche :** ajouter un bouton tonal « Exporter en PowerPoint » à côté d'« Exporter en Word », qui reste le bouton plein, en tête des Réglages. Généraliser l'export de la story 4.3 par format. Sous les pages de l'Aperçu, afficher la vignette 16:9 de la diapositive de crédits.

Ces décisions viennent des Design Notes de la partie 1, prises avec Paul le 2026-12-04 :
- un seul export à la fois, tous formats confondus : pendant un export, les deux boutons sont indisponibles et une seule progression s'affiche ;
- « Réessayer » relance le format qui a échoué, avec les réglages du moment ;
- nom de fichier par défaut `fiche.pptx` ; annonce polie « Fiche PowerPoint téléchargée. » ;
- vignette nommée « Diapositive de crédits (PowerPoint) » : le titre « Crédits », puis les mentions de `credits`, comme sur la diapositive finale ; « Aucune mention. » si la liste est vide.

## Boundaries & Constraints

**Toujours :**
- Appel par le client généré (`exporterFichePowerPoint`, via `Api.invoke$Response`).
- Le comportement de l'export Word (4.3 partie 2) et ses tests restent inchangés, à part ce qui devient commun aux deux formats.
- Textes en français, au vouvoiement. Valeurs littérales seulement dans `_jetons.scss`.
- Budgets : paquet initial sous 600 kB, style de composant sous 8 kB.

**Jamais :**
- aucun changement du back ni du contrat ;
- pas d'autres Modèles (4.5) ni d'historique (4.7) ;
- les pages A4 de l'Aperçu et leur pied de crédits ne changent pas.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Export nominal | clic « Exporter en PowerPoint » | un seul `POST /api/fiches/export-powerpoint` avec les réglages courants ; téléchargement au nom de `Content-Disposition` (sinon `fiche.pptx`) ; URL révoquée après le délai ; annonce « Fiche PowerPoint téléchargée. » |
| Progression | réponse en attente | les deux boutons indisponibles ; une progression nommée « Export PowerPoint en cours » ; Réglages `aria-busy="true"` |
| Aucune image | aucune page, ou tous les Mots décochés | les deux boutons indisponibles |
| Vignette | Aperçu avec 2 mentions | sous la dernière page, vignette au rapport 16:9, nommée « Diapositive de crédits (PowerPoint) » : « Crédits », puis les 2 mentions dans l'ordre ; avec `credits: []`, « Aucune mention. » ; pas de vignette sans page |
| Geste concurrent | double clic sur PowerPoint ; clic Word puis PowerPoint pendant l'export | une seule requête |
| Échec puis « Réessayer » | échec PowerPoint (500, corps `Blob`), Écritures changées, « Réessayer » | Bandeau d'export avec le message du `code` ; « Réessayer » envoie un nouvel export PowerPoint (pas Word) avec les nouvelles Écritures ; Bandeau fermé au succès |
| Refus | 404 en `Blob` | Bandeau sans « Réessayer » |
| Page quittée ou Préparation changée | pendant un export PowerPoint | ni téléchargement, ni annonce, ni Bandeau ; boutons de nouveau disponibles après un changement de Préparation |
| Word inchangé | clic « Exporter en Word » | même requête, nom par défaut, annonce et progression « Export Word en cours » qu'en 4.3 |

</frozen-after-approval>

## Code Map

- `front/src/app/fiches/generation/generation-fiche.ts` :
  - `exporter()` (l. 308-345) passe à `exporter(format)` ;
  - l'état commun reste unique (`exportEnCours`, `erreurExport`, `dernierExport`, l. 199-251), complété par le format de l'export en cours et celui de l'échec ;
  - le `(reessayer)` du Bandeau d'export (l. 130) relance le format qui a échoué ;
  - par format : la fonction générée (`exporterFicheWord`, `exporterFichePowerPoint`), le nom par défaut passé à `nomFichierExport(…, defaut)` (l. 56), l'annonce, et le libellé de progression. Une petite table par format évite les branches ;
  - `ANNONCE_EXPORT_WORD` et `NOM_FICHIER_EXPORT_PAR_DEFAUT` restent exportés pour les tests existants (ou sont renommés avec eux).
- `front/src/app/api/fn/fiches-resource/exporter-fiche-power-point.ts` (généré) : même signature que Word, `StrictHttpResponse<Blob>`.
- `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.scss`, `.spec.ts`) :
  - `.reglages__export` contient le bouton Word (`matButton="filled"`, `disabledInteractive`) et la progression ;
  - ajouter le bouton PowerPoint (`matButton="tonal"`, même `disabledInteractive`), les deux côte à côte (retour à la ligne permis) ;
  - la sortie `exporter` émet le format ;
  - l'entrée `exportEnCours` devient le format en cours ou `null`, pour nommer la progression.
- `front/src/app/fiches/generation/apercu-fiche.ts` (+ `.scss`, `.spec.ts`) :
  - après la boucle des pages, et seulement s'il y a des pages, ajouter un bloc `role="group"` avec l'`aria-label` de la vignette ;
  - fond `--cm-page-export`, ombre de page, `aspect-ratio` donné par un nouveau jeton `--cm-rapport-diapositive-fiche: 16 / 9`, conteneur `cqi` ;
  - « Crédits » et mentions en `--cm-police-fiche-script`, tailles en `cqi` reprises des proportions de la diapositive (titre 32 pt et mentions 18 pt sur 960 pt de large : environ 3,3 et 1,9 cqi) ;
  - largeur de la vignette : la moitié de celle d'une page (jeton).
- `front/src/styles/_jetons.scss` : nouveaux jetons de la vignette.

## Tasks & Acceptance

**Execution:**
- [x] `front/src/styles/_jetons.scss` : jetons de la vignette.
- [x] `front/src/app/fiches/generation/apercu-fiche.ts` (+ `.scss`, `.spec.ts`) : vignette de crédits.
- [x] `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.scss`, `.spec.ts`) : bouton PowerPoint, sortie par format, progression nommée.
- [x] `front/src/app/fiches/generation/generation-fiche.ts` (+ `.spec.ts`) : export par format, « Réessayer » du format échoué, un test par ligne de la matrice ; les tests Word existants restent verts.

**Acceptance Criteria:**
- Given les deux boutons, when on les parcourt au clavier, then chacun est focalisable et son état indisponible est exposé.
- Given `npm test -- --watch=false`, `npm run build` et `npm run jetons`, when ils tournent, then tout est vert et les budgets sont respectés.

## Implementation Notes

## Spec Change Log

## Review Triage Log

- 2026-12-04, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap ; VG sans constat) :
  - low, patch :
    - vignette de crédits de hauteur fixe (`height: 100%`) : des mentions nombreuses pouvaient déborder du fond blanc. Elle passe à `min-height`, avec l'écart avec la diapositive écrit (la diapositive réduit ses mentions, la vignette s'allonge) ;
    - espacements de la vignette différents de ceux de la diapositive ;
    - « Crédits » écrit en dur, et sélecteur littéral dans un test ;
    - table `EXPORTS` typée par la fonction Word ;
    - aucun test d'un échec suivi d'un clic sur l'autre format ;
    - focus du bouton non cliqué plus vérifié au clavier ;
    - ligne de commentaire trop longue.
  - reject :
    - suivi du sprint et spec hors du diff : mis à jour à l'étape de clôture ;
    - rapport 16:9 non testé : jsdom ne calcule pas la mise en page, vérification manuelle.

## Verification

**Commands:**
- `cd front && npm test -- --watch=false` -- expected: vert.
- `cd front && npm run build && npm run jetons` -- expected: vert, aucun budget dépassé.

**Manual checks (if no CLI):**
- Dans un vrai navigateur, exporter en PowerPoint : le fichier `.pptx` porte le nom du titre et s'ouvre dans PowerPoint ; la vignette de crédits apparaît sous les pages.
