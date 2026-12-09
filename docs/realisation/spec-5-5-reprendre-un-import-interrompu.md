---
title: 'Story 5.5 : reprendre ou abandonner un Import interrompu, Encart Import'
type: 'feature'
created: '2026-12-09'
status: 'done'
baseline_commit: 'bbe8fb2fe10f21aa39ea37aaabe4567fca508238'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-5-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** un Import interrompu reste introuvable. Rien ne le signale à l'accueil, on ne peut pas l'abandonner, et chaque « Nouvel import » ouvre un brouillon de plus, jamais purgé. Un enseignant sans Image n'a pas non plus d'entrée vers l'Import, ni à l'accueil ni dans la Banque (FR-25, UX-DR-23).

**Approche :**

- **Un seul brouillon ouvert par enseignant :**
  - un index unique partiel sur le propriétaire, pour l'état `en_cours` ;
  - `POST /imports` rend le brouillon ouvert s'il existe (200), sinon en crée un (201) ;
  - ouvrir l'Import sans brouillon (menu « + », Encart, Banque) rouvre donc le brouillon en cours.
- **`GET /imports/en-cours` (`lireImportEnCours`) :** le brouillon ouvert de l'enseignant (`id`, noms des fichiers dans leur ordre, `pairesAVerifier` = paires non écartées sans Image), ou 204 s'il n'y en a pas.
- **`POST /imports/{id}/abandon` (`abandonnerImport`) :**
  - effet : `etat = abandonne` et `clos_le = now()` dans la même requête SQL (comme `valider`), aucune Image créée ni supprimée ; réponse 204 ;
  - erreurs : 404 pour le brouillon d'une collègue, 409 `importation.brouillon_clos` s'il est déjà `valide` ;
  - rejeu idempotent sur un brouillon déjà `abandonne` (204).
- **Carte « Import en cours » à l'accueil :**
  - en tête des cartes de Préparation, en `primary-container` ;
  - noms des fichiers (les trois premiers, puis « et n autres »), « n paires à vérifier » ;
  - bouton tonal « Reprendre » vers `/importation?brouillon=<id>`, qui relit corrections, écarts et valeurs de lot (déjà en place).
- **« Abandonner l'import »** sur la page d'Import, brouillon `en_cours` seulement, hors validation en cours :
  - `DialogueConfirmation` (« Abandonner l'import ? », « Les paires non validées seront perdues. Les images déjà créées restent dans Mes mots. », bouton « Abandonner ») ;
  - puis retour à l'accueil, annonce « Import abandonné. ».
  - Quand toutes les paires sont écartées sans aucune Image, « Toutes les paires sont écartées. » propose aussi ce bouton.
- **Encart Import** à l'accueil, en `primary-container` :
  - visible quand Mes mots est vide (`listerImagesBanque`, provenance `mes-mots`, taille 1, `total = 0`) et qu'aucun Import n'est en cours ;
  - « Importer vos anciens imagiers » et un bouton vers l'Import.
- **Banque :** l'État vide de Mes mots gagne le lien « Importer des fichiers » vers l'Import.
- Textes de conservation : un seul Import en cours à la fois ; inchangés sur le reste.

## Boundaries & Constraints

**Toujours :**
- Index unique : migration `V<…>__importation_brouillon_unique_en_cours.sql`. Si des enseignants ont déjà plusieurs brouillons `en_cours`, la migration les passe d'abord à `abandonne` avec `clos_le`, sauf le plus récemment modifié.
- `POST /imports` concurrents : un seul brouillon créé (conflit d'insertion → relecture du brouillon ouvert).
- Client généré seulement (AD-7) ; `DialogueConfirmation`, `EtatVide` réutilisés sans modification.
- Accessibilité : la carte et l'Encart sont des régions nommées, « Reprendre » nomme l'Import (« Reprendre l'import de Imagier automne.docx »).
- Code de l'accueil léger : aucun import du morceau `importation` dans l'accueil.

**Jamais :**
- pas de purge des brouillons `en_cours` oubliés (gardés jusqu'à validation ou abandon, comme le dit déjà le texte de conservation) ;
- pas de purge à la suppression de compte (entrée d'AD-18 inchangée).

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Brouillon ouvert | Claire, brouillon `en_cours`, 2 fichiers, 12 paires dont 2 écartées et 3 validées | `GET /imports/en-cours` : id, 2 noms dans l'ordre, `pairesAVerifier = 7` ; accueil : carte en tête, « 7 paires à vérifier », « Reprendre » |
| Aucun brouillon ouvert | brouillons `valide` ou `abandonne` seulement | 204 ; pas de carte |
| Reprendre | « Reprendre » | `/importation?brouillon=<id>` ; Mots corrigés, Sens choisis, écarts et valeurs de lot relus |
| Nouvel import avec brouillon ouvert | `POST /imports` | 200 avec le brouillon existant ; aucun second brouillon |
| `POST` concurrents | deux `POST /imports` simultanés sans brouillon | un seul brouillon `en_cours` |
| Abandonner | « Abandonner l'import », puis « Abandonner » | `POST …/abandon` ; `abandonne`, `clos_le` posé ; aucune Image créée, Images déjà validées gardées ; retour à l'accueil, plus de carte |
| Abandon annulé | « Annuler » dans le dialogue | aucune requête |
| Abandon d'un brouillon validé | brouillon `valide` | 409 `importation.brouillon_clos` |
| Abandon rejoué | brouillon déjà `abandonne` | 204 |
| Abandon d'une collègue | brouillon de Zoé | 404 `ressource.introuvable` |
| Purge après abandon | abandonné il y a 31 jours | supprimé par la purge existante |
| Toutes écartées | toutes les paires écartées, aucune Image | message « Toutes les paires sont écartées. » avec « Abandonner l'import » |
| Encart | Mes mots vide, aucun Import en cours | Encart visible ; son bouton ouvre l'Import |
| Encart masqué | Mes mots non vide, ou Import en cours | pas d'Encart (la carte prime) |
| Banque vide | Mes mots vide | État vide avec « Importer des fichiers » |
| Migration | Claire a 3 brouillons `en_cours` | le plus récemment modifié reste `en_cours`, les autres `abandonne` avec `clos_le` |
| Échec de l'abandon puis Réessayer | `POST …/abandon` → 500 | Bandeau d'erreur « Réessayer » qui renvoie l'abandon une fois ; page inchangée |
| Échec du chargement de la carte | `GET /imports/en-cours` → 500 | accueil sans carte ni Encart, cartes de Préparation affichées ; aucun Bandeau bloquant |
| Page quittée pendant l'abandon | navigation pendant le `POST` | aucune annonce ni navigation ensuite |
| Geste concurrent | double clic sur « Abandonner » ; abandon pendant une validation | une seule requête ; bouton indisponible pendant la validation |

</frozen-after-approval>

## Decisions

- 2026-12-09, Paul : un seul Import en cours par enseignant (1a) ; une seule spec back + front (2a).

## Code Map

- `back/src/main/java/fr/corpusmots/importation/service/Imports.java` -- `creer()` :79-85 (crée toujours un brouillon) : rendre l'ouvert. `ImportBrouillonRepository` -- `duProprietaire` :18, `verrouille` :26, `purgerClos` :37, `valider(id)` :48-53 (modèle d'`abandonner(id)`), `toucher` :56. `ImportBrouillon` -- états :20-22. `DepotsImport.ouvert` :85 (409 `brouillon_clos`). `ImportPaireRepository.nombreAValider` :253 (paires à vérifier). `VerificationImport.validerSiTermine` :233.
- `back/src/main/java/fr/corpusmots/importation/api/ImportsResource.java` -- endpoints existants ; ajouter `lireImportEnCours`, `abandonnerImport` ; `creerImport` rend 200 ou 201. `ImportBrouillonDto` :9-13.
- `back/src/main/resources/db/migration/V202612081000__importation_import_brouillon.sql` -- table `import_brouillon` (`proprietaire_id`, `etat`, `modifie_le`), `clos_le` (V202612091010).
- `front/src/app/preparations/preparations.ts` -- accueil : cartes `ul.preparations` / `li.carte` :117-162, `charger()` :201-223, État vide :102-115, `DialogueConfirmation` :282-290 ; `preparations.scss:1-60`.
- `front/src/app/banque/banque.ts` -- État vide de Mes mots :293-303, Javadoc :122 ; `listerImagesBanque` (`provenance`, `taille`, `total`).
- `front/src/app/importation/importation.ts` -- `lire` :1190-1229, `verrouille` :820-822, « Nouvel import » :345-349, « Toutes les paires sont écartées. » (vers :540), création du brouillon au premier dépôt :1019-1036.
- `front/src/app/commun/dialogue-confirmation/dialogue-confirmation.ts` -- `confirmer({titre, phrase, libelleConfirmer})` ; `commun/etat-vide/etat-vide.ts` ; icône `importer` (`commun/icones.ts:27`).
- Textes : `front/src/app/compte/donnees-personnelles.ts:57-63`, `deploiement/README.md:94`.
- UX : `EXPERIENCE.md:163-164, 178, 181` ; `DESIGN.md:401-402`.
- Tests : back `ValidationImportResourceTest` (helpers Claire, Zoé) ; front `preparations.spec.ts`, `banque.spec.ts`, `importation.spec.ts`.

## Tasks & Acceptance

**Execution:**
- [x] `back/src/main/resources/db/migration/` -- index unique partiel, avec mise au propre des doublons -- un brouillon ouvert.
- [x] `back/src/main/java/fr/corpusmots/importation/**` -- `creer` rend l'ouvert, `lireImportEnCours`, `abandonnerImport` -- back.
- [x] `back/src/test/java/fr/corpusmots/importation/api/ReprisImportResourceTest.java` -- lignes back de la matrice -- couverture back.
- [x] `front/openapi/` -- régénéré -- contrat.
- [x] `front/src/app/preparations/preparations.ts` (+ `.scss`, composant de carte si besoin) -- Carte « Import en cours », Encart Import -- accueil.
- [x] `front/src/app/importation/importation.ts` -- « Abandonner l'import », confirmation, retour à l'accueil -- page d'Import.
- [x] `front/src/app/banque/banque.ts` -- lien « Importer des fichiers » dans l'État vide -- Banque.
- [x] `front/src/app/**/*.spec.ts` -- lignes front de la matrice -- couverture front.
- [x] `front/src/app/compte/donnees-personnelles.ts`, `deploiement/README.md` -- un seul Import en cours -- exploitation.
- [x] `docs/realisation/deferred-work.md` -- `status: fait` sous les entrées « brouillon en_cours délaissé », « abandon et `clos_le` » ; vérification manuelle renvoyée à la démo -- méthode.
- [x] `docs/realisation/sprint-status.yaml` -- story 5.5 à `done` -- clôture.

**Acceptance Criteria:**
- Given l'accueil, when il est parcouru au clavier, then la carte, « Reprendre », l'Encart et son bouton sont atteignables et nommés.
- Given `./mvnw verify` et `npm run build`, when ils tournent, then tests, ArchUnit et budgets passent, et l'accueil n'embarque pas le morceau `importation`.

## Spec Change Log

## Implementation Notes

- Back : migration `V202612091100__importation_brouillon_unique_en_cours.sql` (doublons `en_cours` abandonnés sauf le plus récemment modifié, puis index unique partiel `import_brouillon_un_en_cours`). `ImportBrouillonRepository.creerSiAucunOuvert` (`INSERT … ON CONFLICT DO NOTHING` puis relecture, une nouvelle tentative si l'ouvert a disparu entre-temps), `ouvertDe`, `abandonner` (`etat` et `clos_le` en une requête). `Imports.ouvrir`, `lireEnCours`, `abandonner` (sous verrou ; 404, 409 `brouillon_clos` si `valide`, rejeu idempotent). Endpoints `creerImport` (200 ou 201), `lireImportEnCours` (200 ou 204), `abandonnerImport` (204). `nouvelIdentifiant` et `ImportBrouillon.nouveau` supprimés.
- Front, accueil : Carte « Import en cours » et Encart Import dans `preparations.ts` ; lecture en échec → ni carte ni Encart, sans Bandeau. Annonce « Import abandonné. » par drapeau d'état de navigation (`commun/import-abandonne.ts`), effacé de l'historique après l'annonce.
- Front, Import : à l'arrivée sans `?brouillon`, `lireImportEnCours` puis redirection `replaceUrl` vers le brouillon ouvert ; un `creerImport` à 200 prend le même chemin (les fichiers déposés pendant cette course sont à redéposer). « Abandonner l'import » dans la zone de validation et sous « Toutes les paires sont écartées. » / « Aucune paire image + mot extraite. », indisponible pendant toute requête en vol ; disponibilité revérifiée après la confirmation et sur « Réessayer » ; 409 → lecture seule.
- Banque : lien « Importer des fichiers » dans l'État vide de Mes mots.
- Textes : un seul Import en cours (`donnees-personnelles.ts`, `deploiement/README.md`) ; `RESTAURATION.md` : la restauration remplace tous les brouillons, et une sauvegarde antérieure retrouve l'index par la migration.
- Tests existants adaptés à la règle d'un brouillon ouvert (aides SQL qui abandonnent le précédent ; `app.spec.ts` répond à `GET /api/imports/en-cours`).

## Review Triage Log

Passe 1 (2026-12-09) : Blind Hunter (BH), Edge Case Hunter (ECH), Verification Gap (VG).

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| ECH-6 | Ouvrir l'Import sans brouillon ne rouvre pas l'Import en cours avant le premier dépôt | medium | Écart à l'Intent → patch : `lireImportEnCours` à l'arrivée, redirection `replaceUrl` |
| BH-3 | Deux chemins de chargement d'un brouillon existant (`reprendreFichiers` / `lire`) | medium | → patch : un seul chemin |
| BH-4, ECH-2, ECH-3 | Abandon possible pendant un dépôt, une requête de carte ou de lot ; « Réessayer » et confirmation ne revérifient pas | medium | → patch |
| BH-1, ECH-1 | « Import abandonné. » réannoncé au rechargement ou par Précédent | low | → patch |
| ECH-4 | Course perdue puis brouillon abandonné avant relecture → 500 | low | → patch (une nouvelle tentative) |
| BH-2, ECH-5 | Code mort `nouvelIdentifiant`, `ImportBrouillon.nouveau` | low | → patch |
| BH-13 | Javadoc trop longue | low | → patch |
| BH-7, BH-8, BH-9, BH-10, VG-1, VG-2, VG-autre | Tests manquants : bouton absent sur `valide`, abandon 409, clavier de l'Encart, statuts 201/200, abandon puis nouvel import | low | → patch |
| BH-6 | `RESTAURATION.md` non relu | low | → patch (relecture, phrase si utile) |
| BH-5 | Story `done` avant la revue | false | Méthode : la story passe à `done` à la clôture de la spec |
| BH-11 | `modifie_le` non mis à jour à l'ouverture et à l'abandon | false | `clos_le` porte la clôture ; `modifie_le` suit les écritures de contenu, ce que la migration utilise |
| BH-12 | Carte qui nomme aussi les fichiers en échec | false | Ce sont les fichiers de l'Import ; la ligne de fichier de la page les montre de même |
| BH-14 | Deux requêtes de plus à l'accueil ; absence de contrôle du morceau | false | Voulu par l'Intent (Encart, carte) ; morceau vérifié dans `dist` à l'implémentation |

## Verification

**Commands:**
- `cd back && ./mvnw verify` -- expected: tests verts, `front/openapi/` régénéré.
- `cd front && npm test -- --watch=false && npm run build` -- expected: tests et build verts.

**Manual checks:**
- Dans l'application lancée : interrompre un Import, revenir à l'accueil, « Reprendre », puis « Abandonner l'import » ; compte sans Image : Encart et lien de la Banque.

**Résultats (2026-12-09) :**
- `./mvnw -o verify` : vert (tests et ArchUnit), `front/openapi/` régénéré.
- `npm test -- --watch=false` : 62 fichiers, 1 550 tests verts ; `npm run build` : vert, sans alerte de budget, l'accueil n'embarque pas le morceau `importation`.
- À la démo de fin d'epic : la vérification manuelle ci-dessus (entrée de `deferred-work.md`).
