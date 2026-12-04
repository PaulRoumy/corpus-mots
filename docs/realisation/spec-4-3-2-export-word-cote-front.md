---
title: 'Story 4.3 partie 2 : export Word et crédits, côté front'
type: 'feature'
created: '2026-12-04'
status: 'done'
baseline_commit: '26828e258b05048953f5cd99634ebf8fd53ec7ca'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** depuis la partie 1, le back exporte une Fiche en .docx (`POST /api/fiches/export-word`) et renvoie ses crédits, mais rien dans la Génération de Fiche ne permet d'exporter ni ne montre les crédits (FR-29, NFR-5).

**Approche :** un bouton plein « Exporter en Word » envoie les réglages courants : tri, cartes par page, Mots exclus, titre, Écritures et article. Le .docx reçu est téléchargé sous le nom du `Content-Disposition`. Une progression s'affiche pendant l'export, et un échec ouvre un Bandeau d'erreur avec « Réessayer », réglages conservés. L'Aperçu affiche `credits` en lecture seule.

Décisions reprises des Design Notes de la partie 1 :
- bouton désactivé sans carte (« Aucune image »), et pendant un export ;
- barre de progression indéterminée et `aria-busy` pendant l'export ;
- téléchargement par `URL.createObjectURL` et `<a download>` ;
- lecture du `code` RFC 9457 d'un corps `Blob` avant `messageErreur`.

Décisions de Paul (2026-12-04) :
- **Crédits (1a)** : en pied de chaque page de l'Aperçu, comme le pied de page Word ; les cartes rapetissent d'autant.
- **Bouton (2a)** : en tête des Réglages, au-dessus du titre ; 4.4 y ajoutera « Exporter en PowerPoint ».
- Spec gardée entière malgré sa taille (environ 2 000 tokens).

## Boundaries & Constraints

**Toujours :**
- Appel par le client généré (`exporterFicheWord`, via `Api.invoke$Response` pour lire l'en-tête).
- Textes en français, au vouvoiement, sans point d'exclamation. Valeurs littérales seulement dans `_jetons.scss`.
- Budgets : paquet initial sous 600 kB, style de composant sous 8 kB.
- « Réessayer » relance l'export avec les réglages du moment, jamais ceux de la tentative échouée.

**Jamais :**
- aucun changement du back ni du contrat ;
- pas de PowerPoint (4.4) ni d'historique (4.7) ;
- l'export ne relance pas l'Aperçu, et l'Aperçu ne relance pas l'export.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Export nominal | Aperçu affiché, clic « Exporter en Word » | un seul `POST /api/fiches/export-word` avec les réglages courants ; téléchargement du nom de `filename*` (sinon `filename`, sinon `fiche.docx`) ; URL révoquée ; annonce polie « Fiche Word téléchargée. » |
| Progression | réponse en attente | bouton `disabled`, barre de progression indéterminée affichée, Réglages `aria-busy="true"` ; tout disparaît à la réponse |
| Aucune image | aucune page, ou tous les Mots décochés | bouton `disabled` |
| Crédits | Aperçu reçu avec 2 mentions et 2 pages | les 2 mentions, dans l'ordre et en lecture seule, en pied de chaque page ; aucun pied avec `credits: []` |
| Échec passager | 500 ou réseau, corps `Blob` RFC 9457 | Bandeau d'export avec le message du `code` lu dans le Blob et « Réessayer » ; réglages, Aperçu et Bandeau de l'Aperçu inchangés |
| Refus | 404 `ressource.introuvable` en `Blob` | Bandeau avec son message, sans « Réessayer » |
| Échec puis « Réessayer » | échec, puis Écritures changées, puis « Réessayer » | nouvel export portant les nouvelles Écritures ; Bandeau fermé au succès |
| Geste concurrent | double clic, ou clic pendant l'export | une seule requête |
| Page quittée ou Préparation changée pendant l'export | composant détruit, ou `preparation` modifiée | ni téléchargement, ni annonce, ni Bandeau |
| Réglage changé pendant l'export | tri changé après le clic | le fichier reçu est téléchargé (export demandé avec les réglages du clic) ; l'Aperçu se recharge normalement |

</frozen-after-approval>

## Code Map

- `front/src/app/fiches/generation/generation-fiche.ts` :
  - `charger()` et le compteur `derniereLecture` : modèle de requête à reprendre pour l'export, avec un compteur à part ;
  - l'`effect` (l. 157-163) ne doit pas lire l'état d'export ;
  - le Bandeau existant reste lié à `charger()`. Ajouter un second Bandeau, celui d'export, lié à `exporter()`.
  - Le corps de la requête reprend `apercuFiche`, avec en plus `titre`, `ecritures` et `afficherArticle`.
- `front/src/app/api/fn/fiches-resource/exporter-fiche-word.ts` (généré, ne pas éditer) : `StrictHttpResponse<Blob>`, `responseType: 'blob'`. `ExportFicheDto` : `afficherArticle` est requis, `titre` facultatif.
- `front/src/app/commun/erreurs/erreurs-demarrage.ts` : `codeErreur` ne lit qu'un objet ou une chaîne JSON.
  - Ajouter, dans un nouveau fichier `commun/erreurs/erreur-blob.ts` (+ spec), une fonction asynchrone `erreurAvecCorpsLu(erreur)` : elle renvoie un `HttpErrorResponse` dont le corps `Blob` est lu en texte, puis rendu à `codeErreur` et `messageErreur`.
  - `erreurPassagere` est inchangée.
  - Le jeton-interceptor ne regarde que le statut 401 : il n'est pas concerné.
- `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.scss`, `.spec.ts`) :
  - le bouton (`matButton="filled"`, en tête de la section, avant le champ Titre), avec les entrées `exportable` et `exportEnCours` et une sortie `exporter` ;
  - `mat-progress-bar` en mode `indeterminate`, `aria-label` « Export Word en cours » ;
  - aucun appel HTTP dans ce composant.
- `front/src/app/fiches/generation/apercu-fiche.ts` (+ `.scss`, `.spec.ts`) : nouvelle entrée `credits`, rendue dans un pied (`page-export__credits`) en bas de chaque `.page-export__contenu`, sous la grille (`flex: 1; min-height: 0`), qui cède la place ; police Andika (`--cm-police-fiche-script`) ; taille en `cqi` par un nouveau jeton `--cm-typo-fiche-credits`, à 8 pt comme le .docx (≈ 1,4 cqi).
- Nom de fichier : petite fonction pure `nomFichierExport(contentDisposition)` dans `generation-fiche.ts` ou un fichier voisin. Elle décode `filename*=UTF-8''…` par `decodeURIComponent`, et retombe sur `fiche.docx`.
- Modèle de test de blob : `front/src/app/commun/image-securisee/image-securisee.spec.ts` remplace `URL.createObjectURL` et `revokeObjectURL`.

## Tasks & Acceptance

**Execution:**
- [x] `front/src/app/commun/erreurs/erreur-blob.ts` (+ `.spec.ts`) : lecture du corps Blob (JSON valide, Blob non JSON, erreur sans Blob).
- [x] `front/src/styles/_jetons.scss` : `--cm-typo-fiche-credits`.
- [x] `front/src/app/fiches/generation/apercu-fiche.ts` (+ `.scss`, `.spec.ts`) : crédits.
- [x] `front/src/app/fiches/generation/reglages-fiche.ts` (+ `.scss`, `.spec.ts`) : bouton, progression, `aria-busy`.
- [x] `front/src/app/fiches/generation/generation-fiche.ts` (+ `.spec.ts`) : `exporter()`, nom de fichier, téléchargement, Bandeau d'export, un test par ligne de la matrice.

**Acceptance Criteria:**
- Given le bouton et la progression, when on les atteint au clavier, then le bouton est focalisable, son état `disabled` est exposé, et la progression a un nom accessible.
- Given `npm test -- --watch=false`, `npm run build` et `npm run jetons`, when ils tournent, then tout est vert et les budgets sont respectés.

## Implementation Notes

- Bouton « Exporter en Word » en `disabledInteractive` (comme la Barre d'actions en lot) : indisponible, il reste focalisable et expose `aria-disabled="true"` au lieu de l'attribut natif `disabled`, et le focus ne tombe pas sur la page au clic. Les clics reçus alors n'émettent rien (`demanderExport`), et `exporter()` se garde aussi.
- `nomFichierExport` vit dans `generation-fiche.ts`, avec un paramètre `defaut` (`fiche.docx`) que 4.4 pourra passer à `.pptx`.
- URL du Blob révoquée par un `setTimeout` après le clic sur le lien, qui est retiré du DOM aussitôt. Le délai de révocation a été allongé à la revue.
- Écart de lecture avec la matrice, accepté : « bouton `disabled` » est rendu par `aria-disabled`, qui expose le même état et satisfait le critère d'accessibilité au clavier.
- Le Bandeau d'export s'affiche sous celui de l'Aperçu ; les deux coexistent, chacun avec ses propres « Réessayer » et « Fermer ».

## Spec Change Log

## Review Triage Log

- 2026-12-04, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - medium, patch : Préparation changée pendant l'export : le bouton restait indisponible, avec la progression ; un Bandeau d'export déjà affiché restait, et son « Réessayer » exportait la nouvelle Préparation. Désormais, l'export en cours est oublié et le Bandeau fermé.
  - medium, patch (VG) : « Réessayer » ne faisait rien quand tous les Mots étaient décochés, et la garde `exportable` du parent n'était pas testée. « Réessayer » n'est plus proposé sans carte, et c'est testé.
  - low, patch :
    - ancien Bandeau visible pendant une nouvelle tentative ;
    - URL du Blob révoquée sans délai, ce qui peut annuler le téléchargement dans certains navigateurs ;
    - liste des crédits sans nom accessible ;
    - jeton des crédits à ≈ 8,3 pt au lieu de 8 (1,34 cqi) ;
    - nœud de test laissé dans le DOM en cas d'échec ;
    - cas non testés de `erreurAvecCorpsLu` (lecture du Blob rejetée, Blob vide, en-têtes).
  - reject :
    - Préparation changée, `exportable` calculé sur l'ancien Aperçu : ce changement oublie maintenant l'export ; des `motsExclus` inconnus sont ignorés par le back, et ce Mot exclu périmé existe déjà dans 4.1.
    - Corps de réponse nul : le back renvoie toujours les octets du .docx.
    - Échec local du téléchargement présenté comme une erreur du serveur : improbable, et le message générique reste juste.
    - Nom de fichier entre guillemets échappés, `filename*` avec balise de langue ou autre jeu de caractères : `Fiches.nomFichier` retire les guillemets, et `FichesResource` envoie toujours `filename*=UTF-8''` sans langue.
    - Pied de crédits sans hauteur maximale : il faudrait des dizaines de mentions, et il reproduit le pied de page Word (point déjà reporté avec la partie 1).
    - Un 404 d'export n'emprunte pas le chemin « Préparation introuvable » : conforme à la ligne « Refus » de la matrice.
    - Pas de délai maximal ni d'annulation de l'export : aucune requête de l'application n'en a, et NFR-5 porte sur le back, couvert par le test des 30 Mots.
    - L'intercepteur ferme un Bandeau « Annuler » sur un POST d'export : comportement existant, partagé avec l'Aperçu.
    - Test des crédits rangé sous `Export Word`, et ordre d'un import : aucune conséquence.

## Design Notes

« Réessayer » relit les signaux au moment du clic, si bien qu'un export échoué ne rejoue jamais des réglages périmés. Un réglage changé pendant un export ne l'annule pas : le fichier correspond au clic, comme un téléchargement ordinaire.

`font-display: swap` des polices de Fiche (`deferred-work.md`) reste reporté : il touche l'Aperçu, pas l'export.

## Verification

**Commands:**
- `cd front && npm test -- --watch=false` -- expected: vert.
- `cd front && npm run build && npm run jetons` -- expected: vert, aucun budget dépassé.

**Manual checks (if no CLI):**
- Dans un vrai navigateur, exporter une Fiche : le fichier téléchargé porte le nom du titre (accents compris), et s'ouvre dans Word.
