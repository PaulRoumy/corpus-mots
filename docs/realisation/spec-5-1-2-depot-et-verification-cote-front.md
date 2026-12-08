---
title: 'Story 5.1 partie 2 : Zone de dépôt, progression et vérification en lecture, côté front'
type: 'feature'
created: '2026-12-08'
status: 'done'
baseline_commit: '4e2236b9133ed72e2e94d4c011cefbc88d5c4940'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-5-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** le back reçoit les imagiers et en extrait les paires (spec 5.1.1), mais aucun écran ne permet de déposer un fichier ni de voir ce qui en sort. Le menu « + » n'a pas « Importer des fichiers » (FR-23, UX-DR-32).

**Approche :**
- Le menu « + » gagne « Importer des fichiers » (icône `importer`), qui ouvre la route différée `/importation` (dossier `src/app/importation/`, `loadComponent`, titre « Importer des fichiers · corpus-mots »).
- Sans brouillon, la page montre la Zone de dépôt (DESIGN.md, `zone-depot-import`) : glisser-déposer et bouton tonal « Choisir des fichiers » (`input type=file multiple`, `.docx,.pptx,.doc,.ppt`).
- Au premier dépôt : `creerImport`, puis l'adresse devient `/importation?brouillon=<id>` (`replaceUrl`, même composant, lu en `input()`). Les fichiers partent ensuite **un par un**, dans l'ordre, par `deposerFichierImport`.
- Chaque fichier a sa ligne : nom, état (« En attente », « Extraction… » avec barre de progression indéterminée, « n paires », problème) et un compteur global « 2 fichiers sur 5 » annoncé en `aria-live`.
- Avant envoi : un fichier de plus de 20 Mo, ou qui ferait dépasser 100 Mo au brouillon, n'est pas envoyé et prend une carte de problème locale.
- Extraction terminée : l'écran de vérification s'affiche. En tête, une carte de problème par fichier en problème ou avec `imagesIgnorees > 0`. Puis une grille de Cartes de vérification (`carte-verification-import`) : miniature (`ImageSecurisee` + `fichierPaireImport`, `taille: 'miniature'`), Mot proposé (ou « Aucun mot proposé », en italique), nom du fichier d'origine. Ordre : fichiers dans l'ordre de dépôt, paires dans l'ordre du document. Lecture seule (5.2 ajoutera la correction).
- `/importation?brouillon=<id>` rechargé : `lireImport` affiche directement la vérification.
- Décision de Paul (2026-12-08) : pas d'ajout de fichiers après l'extraction ; un nouvel Import se lance par « + », la reprise vient en 5.5. Spec gardée entière malgré sa longueur.

## Boundaries & Constraints

**Toujours :**
- Appels par le client généré seulement (`creerImport`, `deposerFichierImport`, `lireImport`, `fichierPaireImport`) ; aucun appel HTTP écrit à la main (AD-7).
- Textes en français, au vouvoiement. Codes traduits dans `commun/erreurs/message-erreur.ts` : `importation.brouillon_clos` ; les codes de problème d'un fichier ont leur phrase sur la carte.
- Zone de dépôt : jamais le glisser-déposer seul ; la zone a un nom accessible ; l'état du survol ne passe pas par la couleur seule.
- Composants autonomes, `OnPush`, signaux ; chargement différé (budget du paquet initial).

**Jamais :**
- pas de correction, de détection, de sélection ni de lot (5.2, 5.3) ; pas de validation (5.4) ; pas de Carte « Import en cours », d'Encart Import ni de lien depuis la Banque (5.5) ;
- aucune modification du back ni de `TeleverserImage` (la zone de dépôt du téléversement reste telle quelle).

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Ouverture | « + › Importer des fichiers » | page `/importation`, Zone de dépôt, focus sur son titre |
| Dépôt multiple | « Imagier automne.docx » et « Loup.pptx » déposés | `creerImport` une fois ; deux `deposerFichierImport` l'un après l'autre ; adresse `?brouillon=<id>` ; puis vérification avec les paires des deux fichiers |
| Choisir des fichiers | bouton, deux fichiers choisis | même résultat que le glisser-déposer |
| Progression | 2ᵉ fichier en cours | 1ʳᵉ ligne « 4 paires », 2ᵉ « Extraction… », annonce « 1 fichier sur 2 » |
| Format ancien | « vieux.doc » parmi trois fichiers | les deux autres extraits ; carte « Ancien format Word ou PowerPoint : enregistrez « vieux.doc » en .docx ou .pptx, puis déposez-le à nouveau. » |
| Illisible | réponse `codeProbleme = importation.fichier_illisible` | carte « « x.docx » n'a pas pu être lu. » ; les autres continuent |
| Images ignorées | `imagesIgnorees = 3` | carte du fichier « 3 images non reprises : format non pris en charge. » |
| Fichier sans paire | `extrait`, aucune paire, aucune ignorée | carte « Aucune image trouvée dans « x.pptx ». » |
| Trop lourd | fichier de 21 Mo | non envoyé ; carte « « x » dépasse 20 Mo. » |
| Plafond | 90 Mo déjà déposés + fichier de 15 Mo | non envoyé ; carte « « x » ferait dépasser 100 Mo pour cet import. » |
| Mot vide | paire avec `motPropose` vide | « Aucun mot proposé » en italique |
| Rechargement | `/importation?brouillon=<id>` | `lireImport` ; vérification, cartes de problème comprises |
| Brouillon introuvable | `lireImport` → 404 | Bandeau d'erreur traduit, sans « Réessayer » ; lien « Nouvel import » vers `/importation` |
| Échec puis Réessayer | `deposerFichierImport` → 500 sur le 2ᵉ fichier | la ligne passe en échec avec « Réessayer » ; les suivants continuent ; « Réessayer » renvoie ce seul fichier, une fois |
| Échec de création | `creerImport` → erreur | Bandeau d'erreur avec « Réessayer » qui relance création et envois |
| Page quittée pendant l'envoi | navigation pendant le 2ᵉ fichier | les fichiers restants ne partent pas ; aucune erreur affichée ensuite |
| Geste concurrent | second dépôt pendant l'extraction | la Zone de dépôt est masquée dès le premier dépôt : impossible. Double clic sur « Réessayer » : un seul envoi. Autre onglet : un autre brouillon, sans interférence |
| Panneau changé d'objet | — | ne s'applique pas : la page n'a pas de panneau, et l'adresse ne change de brouillon que par une nouvelle navigation, qui recrée l'état |

</frozen-after-approval>

## Code Map

- `front/src/app/coquille/menus.ts:30` -- commentaire « Importer des fichiers » à remplacer ; `MenuAjouter` (entrées existantes à imiter) ; icône `importer` dans `commun/icones.ts:27`.
- `front/src/app/app.routes.ts` -- enfants de `Coquille` en `loadComponent` ; modèle de paramètre lu en `input()` : `fiches/generer?preparation=<id>`.
- `front/src/app/preparations/televerser-image-dialogue.ts:193-227` et `:460-491`, `.scss:20-33` -- modèle de zone de dépôt (survol, `relatedTarget`, `preventDefault`, `input` masqué `cm-visuellement-masque`) ; un seul fichier, à reprendre sans modifier ce composant.
- `front/src/app/api/fn/imports-resource/` -- `creer-import`, `deposer-fichier-import` (`body: { fichier }`, multipart), `lire-import`, `fichier-paire-import` (`taille`) ; modèles `ImportBrouillonDto`, `ImportFichierDto` (`statut` `extrait`|`probleme`, `codeProbleme`, `imagesIgnorees`, `paires`), `ImportPaireDto`.
- `front/src/app/commun/` -- `image-securisee` (`[appImageSecurisee]="charger"`, exemple `banque/vignette-banque.ts:78,140`), `bandeau-erreur` (`message`, `reessayable`, `reessayer`), `squelette`, `erreurs/message-erreur.ts` (`MESSAGES_PAR_CODE`, `codeErreur`, `messageErreur`, `CODES_REFUS`).
- Jetons `zone-depot-import` et `carte-verification-import` : `docs/ux-designs/ux-corpus-mots-2026-10-28/DESIGN.md:207-208, 389-390`.
- Tests : Vitest, vrai client avec `provideHttpClient()` + `provideHttpClientTesting()` et `HttpTestingController` ; modèle `preparations/televerser-image-dialogue.spec.ts` (`stabiliser()` :71, dépôt simulé :315-365, `FormData` :225-234).

## Tasks & Acceptance

**Execution:**
- [x] `front/src/app/importation/importation.ts` (+ `.scss`) -- page : Zone de dépôt, file d'envoi séquentielle, lignes de fichier, cartes de problème, grille de vérification, rechargement par `brouillon` -- cœur de la story.
- [x] `front/src/app/importation/carte-verification.ts` -- Carte de vérification en lecture (miniature, Mot proposé, fichier) -- réutilisée et enrichie en 5.2.
- [x] `front/src/app/app.routes.ts` -- route `importation` -- point d'entrée.
- [x] `front/src/app/coquille/menus.ts` -- entrée « Importer des fichiers » (`Router.navigate`) -- critère 1 de la story.
- [x] `front/src/app/commun/erreurs/message-erreur.ts` -- `importation.brouillon_clos` -- codes traduits.
- [x] `front/src/app/importation/importation.spec.ts`, `carte-verification.spec.ts`, et le test du menu -- une ligne de test par ligne de la matrice -- couverture.
- [x] `docs/realisation/deferred-work.md` -- `status: fait` sous l'entrée de la partie 2 -- méthode de l'Epic 4.
- [x] `docs/realisation/sprint-status.yaml` -- story 5.1 à `done` -- dernière partie de la story.

**Acceptance Criteria:**
- Given la page d'Import, when `npm run build` tourne, then le code d'`importation/` est dans un morceau différé, hors du paquet initial.
- Given la Zone de dépôt et la grille, when elles sont parcourues au clavier, then chaque action est atteignable et l'état de chaque fichier est annoncé.

## Implementation Notes

- Page `importation/importation.ts` : la Zone de dépôt disparaît au premier dépôt accepté ; si tous les fichiers sont refusés avant envoi, aucun brouillon n'est créé et la zone reste. File d'envoi séquentielle protégée par un compteur de génération (page quittée, changement de brouillon) et un drapeau contre les doubles « Réessayer ».
- La liste des lignes de fichier reste affichée au-dessus de la vérification ; un fichier en échec garde son « Réessayer » sur sa ligne. Paires et cartes de problème suivent l'`ordre` du back (comme au rechargement), puis les refus avant envoi.
- Région `aria-live` cachée, présente dès l'arrivée : état de chaque fichier avec son nom et le compteur, arrivée de la vérification, refus avant envoi ; le compteur visible n'est plus une région vivante (pas de double annonce).
- Fermer le Bandeau après un échec de création ramène la Zone de dépôt ; `?brouillon=` vide vaut absent ; un brouillon relu vide garde la Zone de dépôt et y dépose.
- Carte de vérification : nom accessible par son Mot proposé (ou « Aucun mot proposé ») ; icône de repli si la miniature ne se charge pas.
- `importation.brouillon_clos` traduit dans `message-erreur.ts` ; jetons de la zone et de la carte dans `styles/_jetons.scss`.
- Story 5.1 passée à `done` dans `sprint-status.yaml` (dernière partie), entrée de la partie 2 marquée `status: fait` dans `deferred-work.md`.

## Review Triage Log

Passe 1 (2026-12-08) : Blind Hunter (BH), Edge Case Hunter (ECH), Verification Gap (VG).

| # | Constat | Verdict | Preuve et suite |
|---|---|---|---|
| VG-1 | La vraie route `importation` n'est exercée par aucun test (`app.spec.ts` n'a pas de cas) | medium | Le menu est testé avec `navigate` simulé, la page avec sa propre table de routes → patch (cas dans `app.spec.ts`) |
| VG-2 | Relecture en échec passager puis « Réessayer » non testée | medium | Seul le 404 est testé ; la branche `lire(id)` de `reessayerPage` n'est jamais prise → patch |
| VG-3 | Brouillon vide relu puis dépôt non testé | medium | Aucun test ne relit `fichiers: []` → patch |
| BH-1 | Après un « Réessayer », l'ordre à l'écran diffère de celui du rechargement | medium | Réel : lignes dans l'ordre local, `lire()` trie par `ordre` du back → patch (tri par `resultat.ordre`) |
| ECH-5 | Même constat que BH-1 | medium | Groupé avec BH-1 |
| ECH-9 | Même constat que BH-1 (promesse de la spec) | medium | Groupé avec BH-1 |
| BH-2 | Un 5xx après enregistrement côté back, puis « Réessayer », ajoute le fichier deux fois | low | Le back ne garde qu'une fois une image par brouillon : le renvoi ne donne aucune paire en double, seulement une ligne de fichier de plus ; cas rare (délai dépassé après écriture) ; une relecture avant renvoi ajouterait une branche ; rejeté |
| BH-3 | `etat` du brouillon ignoré au rechargement | medium | Aucun brouillon ne peut être clos avant 5.4 et 5.5, exclues par l'intention → defer |
| ECH-3 | Même constat que BH-3 | medium | Groupé avec BH-3 |
| BH-4a | Fermer le Bandeau après un échec de création laisse la page sans issue | medium | Réel : lignes « En attente », plus de Zone de dépôt ni de « Réessayer » → patch |
| ECH-1 | Même constat que BH-4a | medium | Groupé avec BH-4a |
| BH-4b | Sur un 409 `brouillon_clos`, aucun lien « Nouvel import » ; les fichiers suivants partent quand même | medium | Injoignable avant 5.4 et 5.5 → defer avec BH-3 |
| ECH-4 | Même constat que BH-4b | medium | Groupé avec BH-3 |
| BH-5 | Seul le compteur est annoncé ; états des fichiers et arrivée de la vérification muets ; région `aria-live` créée avec son premier texte | medium | Critère d'acceptation 2 (« l'état de chaque fichier est annoncé ») → patch |
| ECH-8 | Même constat que BH-5 | medium | Groupé avec BH-5 |
| BH-6 | Un .pdf glissé est envoyé et reçoit « n'a pas pu être lu », sans indication | low | Réel et plausible ; correction directe de la phrase → patch |
| BH-7 | La page entière accepte le glisser ; un fichier lâché hors de la zone disparaît sans retour | low | Sans ce `preventDefault`, le navigateur ouvrirait le fichier ; ajouter `dropEffect` hors zone est une branche de plus ; rejeté |
| BH-8 | Quitter la page en cours d'envoi perd les fichiers restants sans confirmation | false | Comportement décidé par la matrice figée (« les fichiers restants ne partent pas ; aucune erreur ») |
| BH-9 | Entrée du menu en bouton plutôt qu'en lien ; nouvelle navigation vers la même adresse ignorée | low | Les autres entrées du menu sont des boutons ; rejeté |
| BH-10 | Suivi clos (`done`, `fait`) avant la fin de la revue | false | La clôture appartient à cette spec et se confirme à l'étape de présentation, après la revue |
| BH-11 | Les cartes de problème répètent le nom du fichier | low | Les phrases sont fixées par la matrice figée ; les changer modifierait la spec ; rejeté |
| BH-12 | Coquille dans les Design Notes ; morceau différé vérifié au build seulement ; `alt` qui répète le Mot ; `article` sans nom accessible | low | Coquille : correction de la spec, rejetée. Morceau différé : vérifié dans la sortie du build (`importation`, 20,7 kB). `alt` : rejeté. `article` sans nom : attribut direct → patch |
| ECH-2 | `?brouillon=` vide donne `''` : lecture vaine puis « Réessayer » qui part avec un id vide | low | Correction directe (`||`) → patch |
| ECH-6 | Le plafond de 100 Mo compte un fichier refusé par le back | low | Ajouterait une branche ; rejeté |
| ECH-7 | Double clic sur « Réessayer » après une lecture en échec : deux lectures | false | `lire()` efface aussitôt l'erreur, et le Bandeau disparaît avec elle |

## Design Notes

- Pas de pourcentage d'octets : le client généré ne garde que la réponse finale (`HttpResponse`), sans événements de progression. La progression par fichier est donc un état (en attente, extraction, fait, problème) avec une barre indéterminée, et un compteur global.
- Un fichier à la fois : l'ordre des fichiers est celui du dépôt, et le back ne réduit jamais deux fichiers en parallèle pour le même enseignant.
- Le plafond de 100 Mo se compte sur les fichiers déjà envoyés du brouillon et la sélection en cours, côté front seulement (décision de la partie 1).

## Verification

**Commands:**
- `cd front && npm test -- --watch=false` -- expected: tests verts.
- `cd front && npm run build` -- expected: build vert, budgets tenus.

**Manual checks:**
- Déposer un vrai .docx et un vrai .pptx dans l'application lancée ; lire les cartes, les cartes de problème et la progression.

**Résultats (2026-12-08) :**
- `npm test -- --watch=false` : 62 fichiers, 1 405 tests verts.
- `npm run build` : vert, budgets tenus ; `importation/` dans son propre morceau différé (`importation`, 21,9 kB).
- À la démo de fin d'epic : déposer un vrai .docx et un vrai .pptx dans l'application lancée et lire la progression, les cartes de problème et les Cartes de vérification. Non fait ici : aucun parcours connecté (Keycloak) n'était possible pour l'agent ; entrée correspondante dans `deferred-work.md`.
