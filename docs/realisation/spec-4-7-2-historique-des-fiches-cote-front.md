---
title: 'Story 4.7 partie 2 : historique des Fiches et « Refaire », côté front'
type: 'feature'
created: '2026-12-07'
status: 'done'
baseline_commit: '288037f9beb602d8e02df4a61bf6e8237c5263ba'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** depuis la partie 1, `GET /fiches` rend l'historique des 50 dernières Fiches exportées. La rubrique Fiches ne montre pourtant qu'un État vide, et la Génération de Fiche repart toujours des réglages par défaut (FR-29, UJ-4).

**Approche :**
- **Rubrique Fiches :**
  - pendant le chargement de l'historique, un squelette de liste s'affiche ;
  - une Ligne d'historique par Fiche (DESIGN.md › ligne-historique-fiche : 56 px, `surface`, `rounded.md`). Elle montre le titre, le Modèle, la source et la date, avec un bouton tonal « Refaire » à droite ;
  - au-dessus de la liste, le bouton « Fiche thématique » ;
  - sans aucune Fiche, l'État vide actuel s'affiche ;
  - en cas d'échec, un Bandeau d'erreur avec « Réessayer ».
- **Libellés d'une Ligne :**
  - titre vide → « Sans titre » ;
  - Modèle → libellés de `CHOIX_MODELE` ;
  - source :
    - Préparation : « Préparation « Loup » » ;
    - filtres : « Fiche thématique : » puis le Thème (son libellé), la Section, la catégorie, et la provenance si ce n'est pas « Tout » ;
    - sélection : « Sélection de 12 images » ;
  - date : « 7 décembre 2026 », par `Intl.DateTimeFormat('fr-FR')` comme `coquille/notifications.ts`.
- **Source indisponible :** la Ligne dit « Source supprimée ». « Refaire » est indisponible (`disabledInteractive`), avec cette phrase liée par `aria-describedby`.
- **« Refaire » :** il ouvre `/fiches/generer` avec l'adresse de la source (comme en 4.6) et `fiche=<id>`. La Génération y applique les réglages de cette Fiche : Modèle, Écritures, article, tri, cartes par page, titre et consigne. L'enseignant peut ensuite changer un filtre, par exemple le Thème.
- **Nouvelle Fiche :** sans `fiche`, la Génération reprend le Modèle, les Écritures, l'article, le tri et les cartes par page de la Fiche la plus récente.

Décisions de Paul reprises :
- 50 Fiches, sans pagination ;
- trois sources ;
- Mots retirés non enregistrés.

Décisions de l'agent :
- **Ordre de chargement :** la Génération attend la réponse de `GET /fiches` avant son premier Aperçu, pour éviter un double Aperçu. Si cette réponse échoue, elle part des réglages par défaut, sans Bandeau.
- **Titre refait :** il est rétabli. Il est tenu pour « modifié » seulement s'il diffère du libellé de la source, qui est le titre prérempli. Ainsi, après « Refaire » d'une Fiche « automne », passer au Thème « hiver » donne le titre « hiver », sauf si le titre avait été saisi à la main.
- **Fiche absente :** si `fiche` n'est pas dans les 50 rendues, la Génération applique les réglages de la plus récente, comme pour une nouvelle Fiche.
- **Geste avant la réponse :** si l'enseignant change un réglage avant la réponse de l'historique, la réponse n'écrase rien.

## Boundaries & Constraints

**Toujours :**
- Client généré (`historiqueFiches`) ; aucun appel HTTP écrit à la main.
- Une seule lecture de l'historique par ouverture de page.
- Les Fiches de Préparation, thématiques et de sélection gardent leur comportement une fois les réglages appliqués.
- Textes en français, au vouvoiement. Valeurs littérales seulement dans `_jetons.scss`.
- Budgets : paquet initial sous 600 kB, style de composant sous 8 kB.

**Jamais :**
- aucun changement du back ni du contrat ;
- pas de suppression d'une Ligne d'historique ;
- pas de pagination.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Chargement | rubrique Fiches, réponse en attente | squelette de liste, `aria-busy` |
| Historique | 3 Fiches (Préparation « Loup », thématique « automne » GS, sélection de 12) | 3 Lignes dans l'ordre reçu : titre, Modèle, source, date, « Refaire » ; « Fiche thématique » au-dessus |
| Sans titre | titre vide | « Sans titre » |
| Vide | `[]` | État vide « Pas encore de fiche. » avec « Fiche thématique » |
| Source supprimée | `sourceDisponible: false` | « Source supprimée » ; « Refaire » indisponible, phrase liée par `aria-describedby` ; un clic ne navigue pas |
| Échec puis « Réessayer » | `GET /fiches` en échec, puis « Réessayer » | Bandeau d'erreur, puis nouvelle lecture et Lignes |
| Page quittée | sortie pendant la lecture | rien n'est écrit |
| Refaire une Préparation | « Refaire » sur une Fiche de Préparation | `/fiches/generer?preparation=<id>&fiche=<id>` ; premier Aperçu avec le Modèle, le tri et les cartes par page de la Fiche ; Écritures, article, titre et consigne rétablis |
| Refaire une thématique | Fiche thématique, Thème « automne », titre « automne » | adresse de la source et `fiche` ; changement de Thème pour « hiver » → nouvel Aperçu, titre « hiver », autres réglages gardés |
| Titre saisi | Fiche refaite au titre « Mes fruits », puis Thème changé | le titre reste « Mes fruits » |
| Refaire une sélection | « Refaire » sur une sélection | `?images=<ids dans l'ordre>&fiche=<id>` |
| Nouvelle Fiche | historique non vide, Génération ouverte depuis une Préparation | premier Aperçu avec le Modèle, le tri et les cartes par page de la plus récente ; Écritures et article repris ; titre et consigne non repris |
| Historique vide ou en échec | Génération ouverte | réglages par défaut ; Aperçu lancé ; aucun Bandeau dû à l'historique |
| Fiche absente | `fiche=<id inconnu>` | réglages de la plus récente |
| Réglage changé avant la réponse | Modèle changé pendant la lecture de l'historique | la réponse n'écrase rien ; un seul Aperçu, avec le Modèle choisi |
| Geste concurrent | double clic sur « Refaire » | une seule navigation |

</frozen-after-approval>

## Code Map

- `front/src/app/fiches/fiches.ts` (+ `.spec.ts`, nouveau `.scss` si nécessaire) :
  - à l'initialisation, `historiqueFiches` par `Api.invoke`, avec un `DestroyRef` pour la page quittée ;
  - états : chargement (`app-squelette`, forme `ligne`), échec (`app-bandeau-erreur` avec « Réessayer », comme les autres rubriques), vide (État vide actuel), liste ;
  - une Ligne par Fiche, avec les libellés de l'Intent. Libellés des Thèmes : `Annuaire` ou le service utilisé par `barre-filtres.ts`. Sections et catégories : `SECTIONS_FILTRE` et `LIBELLES_CATEGORIE`. Provenance : `PROVENANCES` ;
  - « Refaire » : un `button` qui fait `router.navigate(['/fiches/generer'], { queryParams })`, gardé contre le double clic, comme `Banque.creerFiche`.
- `front/src/app/fiches/source-fiche.ts` (nouveau, + `.spec.ts`) : fonctions pures.
  - `parametresSource(source)` rend les paramètres d'adresse que la Génération lit déjà : `preparation` ; `source=thematique` + `provenance`, `section`, `themeId`, `categorie` ; `images`.
  - `libelleSource(...)` rend le texte de la source.
- `front/src/app/fiches/generation/generation-fiche.ts` (+ `.spec.ts`) :
  - nouvelle entrée `fiche` ;
  - à l'initialisation, une lecture `historiqueFiches`, puis application des réglages ;
  - un signal `reglagesPrets` bloque le premier Aperçu dans l'`effect` existant ;
  - un drapeau `reglageTouche`, posé par chaque setter de réglage, empêche d'écraser un geste ;
  - titre refait : `titreModifie = titre !== (source.libelle ?? '')`.
- `front/src/styles/_jetons.scss` : jetons de la Ligne si les existants ne suffisent pas (`--cm-hauteur-squelette-ligne` vaut déjà 56 px).

## Tasks & Acceptance

**Execution:**
- [x] `source-fiche.ts` (+ spec) : paramètres d'adresse et libellés.
- [x] `fiches.ts` (+ spec) : historique, états, Lignes, « Refaire ».
- [x] `generation-fiche.ts` (+ spec) : réglages repris, `fiche`, titre refait ; un test par ligne de la matrice.

**Acceptance Criteria:**
- Given la liste des Lignes, when on la parcourt au clavier, then chaque « Refaire » est atteignable et nommé avec le titre de sa Fiche (`aria-label` « Refaire <titre> »).
- Given `npm test -- --watch=false`, `npm run build` et `npm run jetons`, when ils tournent, then tout est vert et les budgets sont respectés.

## Spec Change Log

- 2026-12-07 (implémentation) :
  - le libellé du Thème d'une Ligne vient de `source.libelle` (nom figé à l'export) plutôt que d'`Annuaire` : aucune lecture de plus, et un Thème renommé ou supprimé garde son nom ;
  - les Réglages n'apparaissent qu'après le premier Aperçu, qui attend l'historique : la ligne « Réglage changé avant la réponse » n'est pas atteignable par l'interface ; la garde reste, testée en appelant le composant ;
  - une source supprimée garde son libellé, suivi de « Source supprimée » ;
  - après revue : une liste d'Écritures vide reprise de l'historique reste acceptée, puisqu'elle signifie « Sans texte » ; seules les Écritures inconnues sont écartées.

## Review Triage Log

- 2026-12-07, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap ; VG sans constat) :
  - medium, patch :
    - titre refait d'une Préparation comparé au nom de la Préparation, alors que le titre prérempli est celui de l'Album ;
    - Fiche de `fiche=` appliquée même si sa source diffère de celle de l'adresse ;
    - `fiche` resté dans l'adresse, qui réappliquait l'ancienne Fiche au rechargement ;
    - Bandeau d'erreur fermé avant tout historique : page blanche.
  - low, patch :
    - valeurs de l'historique appliquées sans contrôle ;
    - « Réessayer » relancé pendant une lecture ;
    - `aria-label` identiques pour les Fiches sans titre ;
    - source sans identifiant rendue refaisable ;
    - date invalide qui cassait la liste, catégorie sans repli ;
    - phrase « Source supprimée » sans style ;
    - jeton de hauteur aliasé au squelette ;
    - tests « Source supprimée » et « Page quittée » trop faibles ;
    - garde `reglageTouche` commentée comme défensive.
  - reject :
    - historique lu à chaque ouverture de la Génération : décision de la spec (un seul Aperçu, réglages repris) ;
    - délai d'attente sur `GET /fiches` : même comportement que toute requête de l'application ;
    - transmission de la Fiche par l'état du routeur : l'adresse suffit et survit au rechargement ;
    - docs hors du diff, vérification manuelle : laissée à Paul.

## Verification

**Commands:**
- `cd front && npm test -- --watch=false && npm run build && npm run jetons` -- expected: vert, aucun budget dépassé.

**Manual checks (if no CLI):**
- Dans un vrai navigateur : exporter une Fiche thématique « automne », ouvrir Fiches, « Refaire », passer à « hiver », exporter ; puis supprimer une Préparation et vérifier « Source supprimée ».
