---
title: 'Story 4.2 partie 1 : article du Mot, côté back'
type: 'feature'
created: '2026-12-03'
status: 'done'
baseline_commit: '32e67f0ef8e0e1dbd987439bc6a479987e51cb3c'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-4-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** l'option « Afficher l'article » de la Fiche (FR-28, story 4.2) n'a rien à afficher. `Lexique.normaliser` retire l'article saisi (« le loup » → « loup ») et le jette, et la table `mot` n'a pas de colonne pour le garder, alors que la spine prévoit « Mot (forme, article, genre) ».

**Approche :**
- Décision de Paul (2026-12-03, choix 2a) :
  - une migration `vocabulaire` ajoute `mot.article`, nullable, limité à `le`, `la`, `l'`, `les`, `un`, `une`, `des` ;
  - `Lexique.obtenirOuCreerMot(saisie)` enregistre l'article initial de la saisie, celui que `normaliser` retire, en minuscules, apostrophe `’` unifiée en `'` ;
  - un Mot créé sans article reçoit celui de la première saisie qui en porte un. L'article n'est ensuite jamais remplacé ;
  - les Mots existants restent sans article ;
  - pas de genre séparé.
- Décision de Paul (2026-12-03, choix 1a), Q-5 tranchée pour les Fiches : Script = Andika, Capitales = Andika en majuscules, Cursive = Playwrite FR Moderne, Arial = Arial. Elle s'applique dans la partie 2 (front) ; ici, elle n'est que consignée.
- L'Aperçu (`POST /api/fiches/apercu`) renvoie `article` (nullable) sur chaque carte. La valeur circule par `MotVue`, puis `MotPreparationVue`, puis `CarteFicheVue`.

## Boundaries & Constraints

**Toujours :**
- Seul `Lexique` écrit `mot` (AD-19), et il garde ses garanties : idempotent, sans erreur de doublon en parallèle, dans la transaction de l'appelant.
- La migration se limite à `mot` et ne modifie aucune migration publiée (AD-22).
- `normaliser` et la forme du Mot ne changent pas.
- Régénérer et versionner `front/openapi/`.

**Jamais :**
- pas de front (partie 2) ;
- pas de reprise des Mots existants ;
- aucun article modifiable par l'enseignant ni par une route ;
- pas d'export (4.3).

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Article saisi | saisie « Le loup », Mot nouveau | `forme = loup`, `article = le` ; carte de Fiche `article = le` |
| Élision | saisie « L’arbre » | `forme = arbre`, `article = l'` |
| Indéfini, pluriel | « une galette », « les ours » | `une`, `les` |
| Sans article | « four » | `article` nul ; carte `article` nul |
| Complété | « four », puis « le four » | `article` nul, puis `le` |
| Jamais remplacé | « la galette », puis « une galette » | `article` reste `la` |
| Article seul | saisie « la » | Mot « la », `article` nul |
| Parallèle | deux créations simultanées de « le loup » | un seul Mot, `article = le`, aucune erreur |
| Existant | Mot créé avant la migration | `article` nul |

</frozen-after-approval>

## Code Map

- `back/src/main/resources/db/migration/V202611111000__vocabulaire_mot_sens.sql` : table `mot`, à ne pas modifier. Nouvelle migration `V<AAAAMMJJHHMM>__vocabulaire_mot_article.sql` (horodatage postérieur aux migrations existantes).
- `back/src/main/java/fr/corpusmots/vocabulaire/service/Lexique.java` :
  - `ARTICLE_INITIAL` (l. 47), `nettoyer`, `normaliser` (l. 58-62) ;
  - `obtenirOuCreerMot` (l. 108-117) ;
  - `vue(Mot)` (l. 204).
  - Extraire l'article sans dupliquer la règle : un seul motif sert à `normaliser` et à l'extraction.
- `back/src/main/java/fr/corpusmots/vocabulaire/persistance/MotRepository.java` :
  - `insererSiAbsent` (l. 18-25) insère l'article, puis le complète s'il est nul (`update mot set article = :article where forme_cle = :cle and article is null`) ;
  - les requêtes natives qui projettent `Mot.class` (`parFormeRecherche`, l. 38 et suivantes, et les autres) doivent lister `article`.
- `back/src/main/java/fr/corpusmots/vocabulaire/persistance/Mot.java` : champ `article`, avec accesseur.
- `back/src/main/java/fr/corpusmots/vocabulaire/service/MotVue.java` : ajouter `article`. Constructions existantes : `DetectionMots` (l. 123, 215, 267), `Images` (l. 655) et `Lexique.vue`. Passer l'article quand le `Mot` est disponible, sinon `null`.
- `back/src/main/java/fr/corpusmots/preparations/service/MotPreparationVue.java` et `PreparationsService.vue` (l. 931) : `article` depuis `MotVue`.
- `back/src/main/java/fr/corpusmots/fiches/service/CarteFicheVue.java`, `Fiches.carte`, `fiches/api/CarteFicheDto.java` : `article` nullable.
- Tests :
  - le jeu de tests de `Lexique` (normalisation, création idempotente et parallèle) ;
  - `fiches/api/FichesResourceTest` ;
  - les records construits dans `fiches/service/FichesTest` et `preparations/api/SensPreparationResourceTest`.

## Tasks & Acceptance

**Execution:**
- [x] `back/src/main/resources/db/migration/V…__vocabulaire_mot_article.sql`, `Mot.java`, `MotRepository.java`, `Lexique.java`, `MotVue.java` -- capture, complément et lecture de l'article.
- [x] `back/.../preparations/service/MotPreparationVue.java`, `PreparationsService.java`, `fiches/service/CarteFicheVue.java`, `Fiches.java`, `fiches/api/CarteFicheDto.java` -- article jusqu'à la carte.
- [x] `back/src/test/...` -- tests du Lexique pour chaque ligne de la matrice (création parallèle comprise), `FichesResourceTest` (`article = le` sur la carte de « le loup », nul pour « four »), records adaptés.
- [x] `front/openapi/` -- `./mvnw package -DskipTests`, puis versionner.

**Acceptance Criteria:**
- Given `./mvnw verify`, when il tourne, then tous les tests et ArchUnit sont verts.

## Implementation Notes

- Migration `V202612031000__vocabulaire_mot_article.sql` : colonne `article` nullable, contrainte `mot_article_valide`.
- `Lexique.decouper` applique `ARTICLE_INITIAL` une seule fois et rend la forme et l'article ; `normaliser` et `article(saisie)` s'en servent tous les deux.
- `MotRepository.insererSiAbsent(forme, cle, article)` insère l'article, puis le complète (`update … where article is null`) et dit s'il l'a complété ; `Lexique` rafraîchit alors l'entité, qui a pu être lue plus tôt dans la même transaction.
- Revue (2026-12-03) :
  - `decouper` ne garde l'article que s'il est l'un des sept (`ARTICLES`) une fois en minuscules : « leſ ours » (s long, égal à « s » sans casse Unicode) donne la forme « ours », inchangée, sans article, au lieu d'une violation de `mot_article_valide`.
  - `obtenirOuCreerMot` relit l'entité dès que la saisie porte un article et que l'entité chargée n'en a pas : couvre aussi une transaction concurrente validée entre-temps (mise à jour qui rend 0).
  - `insererSiAbsent` saute la mise à jour quand l'insertion a créé la ligne ; sa valeur de retour ne change pas.
  - Mot détecté : `PreparationsService.ajouterMot` appelle `Lexique.completerArticle(motId, saisie)` dans les branches `motId` et `sensId`. L'article nul est complété (`update … where id = :id and article is null`) seulement si la saisie porte un article et désigne ce Mot (même clé). La description de `saisie` dans `NouveauMotPreparationDto` le dit (contrat régénéré).
  - Banque : `ImageRepository.pageBanque` projette `m.article` (`ImageBanqueLigne.article`), `MotVue.article` nul veut seulement dire « inconnu ».
  - Migration : commentaire « pas de reprise », les Mots existants reçoivent l'article de la prochaine saisie qui en porte un.
  - `CarteFicheDto.article` : toujours en minuscules, `l'` accolé à la forme, les autres suivis d'une espace.
  - Tests ajoutés : s long, Mot ancien complété, `completerArticle` (Lexique et route, branches `motId` + `nouveauSens`, `sensId`, `motId` + `sensId`, autre Mot), article sur les cartes illustrée, supprimée et à illustrer (`FichesTest`, `FichesResourceTest`).

## Spec Change Log

- 2026-12-03 — Portée (décision de Paul). La story 4.2 est découpée : celle-ci (back, article du Mot) et 4.2 partie 2 (front, Écritures), inscrite dans `deferred-work.md`. Décisions 1a (polices) et 2a (article) consignées dans l'Intent.

## Review Triage Log

- 2026-12-03, passe 1 (Blind Hunter, Edge Case Hunter, Verification Gap) :
  - patch : article hors des sept valeurs (« leſ ») refusé par le CHECK ; article perdu dans les branches `motId` / `sensId` de `ajouterMot` (`Lexique.completerArticle`) ; relecture manquée après un article complété par une autre transaction ; UPDATE inutile après une insertion ; Banque sans article ; commentaire de migration trompeur sur les Mots existants ; Javadoc de `Lexique` ; tests de l'article sur les cartes illustrée et « image supprimée » ; description du contrat (minuscules, « l' » sans espace).
  - defer (`deferred-work.md`, Epic 6) : genre dépendant du Sens (le/la moule) ; article erroné impossible à corriger.
  - reject : test de concurrence entre deux articles différents (dépend du minutage ; garanti par `where article is null`).

## Design Notes

Remplir un article nul par une saisie ultérieure est une écriture du Lexique, pas une modification par l'enseignant. La forme reste celle de la première saisie, et l'article n'est jamais remplacé. Cela rattrape les Mots d'abord tapés sans article.

Décisions prises pour la partie 2 (front), à reprendre dans sa spec :
- **Puces d'Écriture** : « Capitales », « Script », « Cursive », « Arial », « Sans texte », à choix multiple. Script et Cursive sont cochées par défaut (EXPERIENCE.md, parcours 8).
- **« Sans texte »** :
  - le cocher décoche les autres Écritures et les rend indisponibles ;
  - le décocher remet Script et Cursive ;
  - tout décocher vaut « Sans texte » ;
  - la légende « image supprimée » reste affichée.
- **« Afficher l'article »** : interrupteur désactivé par défaut, indisponible avec « Sans texte ». Activé, il donne « le loup », « l'arbre » sans espace, « LE LOUP » en capitales ; un Mot sans article s'affiche seul.
- **Lignes sous l'Image** : une par Écriture cochée, toujours dans l'ordre capitales, script, cursive, Arial. Les Écritures et l'article ne relancent pas l'Aperçu.
- **Jetons** : `--cm-police-fiche-cursive` (`'Playwrite FR Moderne'` seule) et `--cm-police-fiche-arial` (`Arial` seule), sans police de repli dans les jetons de Fiche. `$police-cursive`, la pile de l'interface, n'est pas touchée.
- **Matrice front** : réglage pendant une requête (aucune requête de plus), double clic sur une puce.

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: vert, `front/openapi/openapi.json` régénéré.
- `git status front/openapi` -- expected: contrat versionné avec le changement.
