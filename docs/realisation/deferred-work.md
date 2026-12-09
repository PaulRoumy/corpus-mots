# Travail reporté

- source_spec: `docs/realisation/spec-1-1-socle-de-l-application-deployable.md`
  summary: Ajouter une règle ArchUnit de couches internes à chaque module (api → service → persistance, api ne touche pas persistance).
  evidence: Le paradigme de l'architecture décrit ces couches, mais aucun test ne les fige (revue story 1.1, constat 8).
- source_spec: `docs/realisation/spec-1-1-socle-de-l-application-deployable.md`
  summary: Étendre l'unicité AD-16 à tous les types exposés par l'API REST (énumérations, records), pas seulement aux classes `*Dto`.
  evidence: Deux énumérations homonymes dans deux modules produiraient deux schémas OpenAPI en conflit sans faire échouer `nomsDeDtoUniques` (revue story 1.1, constat 9).
- source_spec: `docs/realisation/spec-1-1-socle-de-l-application-deployable.md`
  summary: Ajouter des en-têtes de sécurité (HSTS, X-Content-Type-Options, CSP stricte) au Caddyfile public.
  evidence: `deploiement/Caddyfile` n'en pose aucun ; une CSP stricte vérifierait aussi l'absence de ressources tierces (revue story 1.1, constat 15).
- source_spec: `docs/realisation/spec-1-1-socle-de-l-application-deployable.md`
  summary: Vérifier l'import du realm Keycloak (placeholders SMTP `${env.X}` résolus) sur un Keycloak réel.
  evidence: Non exécuté pendant la story 1.1 faute de moteur de conteneurs ; à faire avec la story 1.3 (revue story 1.1, constat 21).
- source_spec: `docs/realisation/spec-1-2-sauvegarde-nocturne-de-la-base.md`
  summary: Alerter Paul quand la sauvegarde échoue ou n'a pas réussi depuis plus d'un jour (unité `OnFailure=`, e-mail par le relais SMTP, ou indicateur au tableau de bord de l'Epic 6).
  evidence: Seul le fichier d'état trace l'échec ; NFR-8 exige au moins une sauvegarde par jour sans moyen d'être prévenu (revue story 1.2, constat 6).
- source_spec: `docs/realisation/spec-1-2-sauvegarde-nocturne-de-la-base.md`
  summary: Ajouter à `AGENTS.md` (« Lancer et vérifier ») le test `sh deploiement/tests/sauvegarde.test.sh` et `shellcheck`.
  evidence: Commandes exécutées par la CI mais absentes des instructions des agents (revue story 1.2, constat 17).
- source_spec: `docs/realisation/spec-1-3-premier-administrateur-et-connexion.md`
  summary: Tester `IdentitesKeycloak` contre un vrai Keycloak (409 → `IdentiteDejaExistante`, suppression tolérant 404, actions et durée de l'e-mail d'invitation).
  evidence: Tous les tests remplacent Keycloak par `IdentitesFactices` ; circuit vérifié à la main avec `compose.dev.yaml` (revue story 1.3, constat 2). Utile avant la story 1.5, qui réutilise l'adaptateur.
- source_spec: `docs/realisation/spec-1-3-premier-administrateur-et-connexion.md`
  summary: Décrire dans le contrat OpenAPI les réponses d'erreur (`401`, `403`, `ProblemeDto`) pour que le front lise `code` par un type généré.
  evidence: `accueil.ts` lit `erreur.error?.code` sans type ; aucune réponse d'erreur dans `front/openapi/` depuis 1.1 (revue story 1.3, constat 21). À traiter avec le service de traduction des codes (story 1.4).
- source_spec: `docs/realisation/spec-1-3-premier-administrateur-et-connexion.md`
  summary: Refuser au démarrage les secrets restés à `a-remplacer` ou trop courts dans `deploiement/.env` (dont `KEYCLOAK_BACK_SECRET`).
  evidence: `${VAR:?}` accepte la valeur du modèle ; le compte de service `corpus-mots-back` a `manage-users` (revue story 1.3, constat 27).
- source_spec: `docs/realisation/spec-1-3-premier-administrateur-et-connexion.md`
  summary: Ajouter le lien « Données personnelles » aux pages Keycloak (Connexion, Créer mon mot de passe, Mot de passe oublié) par surcharge du gabarit du thème.
  evidence: UX-DR-39 ; la page n'existe pas encore : à faire avec la story 1.7 (revue story 1.3, constat 23).
  status: fait (story 1.7, partie 2, `footer.ftl` du thème corpus-mots).
- source_spec: none
  summary: Story 1.4, seconde partie : composants partagés de `commun/` (Bandeau « Annuler », Bandeau d'erreur, Dialogue de confirmation, squelettes de chargement, avec leurs tests de composant) et service qui traduit chaque `code` d'erreur du back en message français.
  evidence: Découpage de la story 1.4 décidé par Paul (2026-11-03) : la coquille et le système de design partent d'abord ; ces composants ne servent qu'à partir de la story 1.5 et doivent être livrés avant elle.
- source_spec: `docs/realisation/spec-1-4-2-composants-partages-et-messages-d-erreur.md`
  summary: Lire le `code` d'erreur d'une réponse `Blob` ou texte (téléchargement des Fiches et des archives) avant d'appeler `messageErreur`.
  evidence: `codeErreur` ne lit qu'un corps JSON déjà décodé ; avec `responseType: 'blob'`, le message retombe sur le statut (revue story 1.4.2, constat 5). À faire avec les exports (Epic 4).
  status: fait pour les Fiches (`docs/realisation/spec-4-3-2-export-word-cote-front.md`, `front/src/app/commun/erreurs/erreur-blob.ts`) ; les archives le réutiliseront.
- source_spec: `docs/realisation/spec-1-4-2-composants-partages-et-messages-d-erreur.md`
  summary: Vérifier avec un lecteur d'écran (NVDA) que le squelette annonce « Chargement » et qu'une page à plusieurs squelettes ne multiplie pas les annonces.
  evidence: Région `role="status"` insérée déjà remplie (revue story 1.4.2, constat 12) ; à faire au premier écran qui l'utilise (story 1.5).
- source_spec: `docs/realisation/spec-1-4-2-composants-partages-et-messages-d-erreur.md`
  summary: Conserver la saisie en cours quand la session expire (Connexion puis retour à la même page), comme le promet le message de `authentification.requise`.
  evidence: Depuis la story 1.3, `Authentification` redirige vers Keycloak et la page se recharge : la saisie est perdue (revue story 1.4.2, constat 15 ; EXPERIENCE.md › State Patterns, session expirée).
- source_spec: `docs/realisation/spec-1-5-inviter-un-collegue.md`
  summary: Tester aussi `IdentitesKeycloak.lister()` contre un vrai Keycloak : plus de 100 utilisateurs (pages), membres du rôle `admin` marqués administrateurs.
  evidence: Tous les tests passent par `IdentitesFactices` (revue story 1.5, constat 1) ; à joindre au test de l'adaptateur déjà reporté (spec 1.3).
- source_spec: none
  summary: Story 1.6, deuxième partie : tâche planifiée de `comptes` (au démarrage puis chaque heure) qui rejoue les étapes Keycloak restées en échec et supprime les utilisateurs Keycloak sans `Enseignant` (AD-18).
  evidence: Découpage de la story 1.6 décidé par Paul (2026-11-03) : les actions sur les comptes partent d'abord ; la réconciliation est à livrer avant le déploiement (un utilisateur Keycloak orphelin bloque sinon son adresse, revue story 1.5).
- source_spec: none
  summary: Story 1.6, troisième partie : annuaire `GET /api/enseignants` (`id`, `nomAffiche`, `statut`, comptes `invite` exclus) et son cache front `commun/annuaire` (AD-20).
  evidence: Découpage de la story 1.6 décidé par Paul (2026-11-03) : aucun écran ne l'utilise avant l'Epic 3 ; à livrer avant lui.
- source_spec: `docs/realisation/spec-1-6-gerer-les-comptes-de-l-equipe.md`
  summary: Tester aussi contre un vrai Keycloak `desactiver` (`enabled=false` puis révocation des sessions), `reactiver`, `retirerRoleAdministrateur` et `administrateursActives` (membres activés du rôle `admin`, pages).
  evidence: Tous les tests passent par `IdentitesFactices` (revue story 1.6, constat 2) ; la règle du dernier administrateur dépend de cette lecture. À joindre au test de l'adaptateur reporté (specs 1.3 et 1.5).
- source_spec: `docs/realisation/spec-1-6-gerer-les-comptes-de-l-equipe.md`
  summary: La tâche de réconciliation (story 1.6, partie 2) doit aussi corriger le sens inverse : Keycloak modifié (désactivé, réactivé) mais statut non écrit en base.
  evidence: Désactiver ou réactiver appelle Keycloak puis écrit la base ; si l'écriture échoue, les deux divergent jusqu'au rejeu manuel (revue story 1.6, constat 4).
- source_spec: `docs/realisation/spec-1-6-2-reconciliation-des-comptes.md`
  summary: Le circuit de suppression de compte (Epic 6) doit laisser, s'il s'interrompt après Keycloak `enabled=false`, un état que `ReconciliationComptes` distingue d'une désactivation interrompue (sinon l'effacement RGPD est achevé en simple désactivation, sans trace).
  evidence: Revue story 1.6, partie 2, constat 9 : Keycloak désactivé et Enseignant encore `actif` est aujourd'hui corrigé en `desactive` ; à vérifier quand AD-18 §1 sera implémenté.

- source_spec: none
  summary: Story 1.7, partie 2 : page « Données personnelles » accessible sans connexion et depuis Mes données, lien depuis les pages Keycloak, vérification de l'absence de traceur (NFR-13).
  evidence: Découpage de la story 1.7 choisi par Paul ; la page publique impose une entrée hors de la connexion forcée au démarrage, indépendante de Mon compte (partie 1).
  status: fait (`docs/realisation/spec-1-7-2-donnees-personnelles.md`).
- source_spec: `docs/realisation/spec-1-7-2-donnees-personnelles.md`
  summary: Relire la page Données personnelles à la story 6.8 (périmètre réel, réponse à Q-3).
  evidence: Le texte (`front/src/app/compte/donnees-personnelles.ts`) décrit le périmètre prévu de la V1 (Images et leur auteur, Préparations, historique des Fiches, notifications, mois d'activité, sort des Images versées après suppression) et annonce une durée de conservation « en cours de validation avec le délégué à la protection des données ».
- source_spec: `docs/realisation/spec-1-7-2-donnees-personnelles.md`
  summary: Vérifier en CI que les pages Keycloak rendues (thème corpus-mots) portent le lien « Données personnelles » vers `/donnees-personnelles`.
  evidence: Revue story 1.7, partie 2, constat 13 : seul un contrôle à la main l'a vu ; un renommage de `footer.ftl`, de la macro `content` ou de la clé `donneesPersonnelles`, ou une montée de version de keycloak.v2, le ferait disparaître sans échec de la CI. Piste : Keycloak 26.8 en `start-dev` dans le job `configuration`, puis `curl` de la page de connexion.
- source_spec: `docs/realisation/spec-1-7-2-donnees-personnelles.md`
  summary: Décider si le prénom et le nom saisis à l'activation (profil Keycloak) restent gardés, et mettre FR-3 ou le profil Keycloak en accord.
  evidence: Revue story 1.7, partie 2, constat 8 : FR-3 limite le compte à nom affiché, e-mail, mot de passe et rôle ; la page Données personnelles déclare aussi le prénom et le nom.
- source_spec: `docs/realisation/spec-1-7-2-donnees-personnelles.md`
  summary: Inspecter aussi les bundles `*.js` du front pour des URL externes chargées à l'exécution (`fetch`, `import()`), avec une liste d'exceptions pour les URL de documentation d'Angular.
  evidence: Revue story 1.7, partie 2, constat 6 : le contrôle de la CI ne lit que `*.html` et `*.css` (et le thème) depuis la story 1.4.
- source_spec: `docs/realisation/spec-2-1-creer-une-preparation-pour-un-album.md`
  summary: Story 2.1, partie 2 : « Créer l'album » dans le Dialogue « Nouvelle préparation » (titre, auteur, éditeur facultatif), signalement des titres proches (casse, accents, article, trigramme) avec choix de l'existant, et refus `409 album.deja_existant` d'un Album de même titre et même auteur normalisés (décision de Paul).
  evidence: Découpage de la story 2.1 choisi par Paul (spec d'environ 4 500 tokens) ; la partie 1 livre la Préparation sur un Album existant, la création d'Album s'y ajoute sans la modifier.
  status: fait (`docs/realisation/spec-2-1-2-creer-un-album.md`).
- source_spec: `docs/realisation/spec-2-1-creer-une-preparation-pour-un-album.md`
  summary: Dialogue « Nouvelle préparation » : une erreur par source (recherche, Modules, Thèmes, création), réessais liés à l'Album et au texte courants, et tests des chemins d'échec de la recherche, des Modules et des Thèmes.
  evidence: Revue de la story 2.1, partie 1, lignes 9 et 21 du journal de tri. Le signal unique `erreur` est effacé par une recherche réussie, si bien qu'un échec du chargement des Thèmes laisse le champ masqué sans « Réessayer ». Un réessai du chargement des Modules après un changement d'Album affiche les Modules de l'ancien Album. Aucun test ne fait échouer `rechercherAlbums`, `listerModulesDeLAlbum` ni `listerThemes`. À reprendre avec la partie 2, qui retravaille le champ Album.
  status: fait (`docs/realisation/spec-2-1-2-creer-un-album.md`).
- source_spec: `docs/realisation/spec-2-1-2-creer-un-album.md`
  summary: Fixer par des tests le seuil des titres proches (0,4) et leur ordre complet (similarité, puis titre), avec un Album juste sous le seuil.
  evidence: Revue de la story 2.1, partie 2, ligne 21 du journal de tri : remplacer `SEUIL_PROCHE` par `SEUIL_SIMILARITE` ou retirer le départage par titre ne ferait échouer aucun test. Il faut des données dont la similarité trigramme a été mesurée.
- source_spec: `docs/realisation/spec-2-2-en-tete-de-preparation-modifiable.md`
  summary: Story 2.2, partie 2 : Modules. « Nouveau module » depuis l'En-tête et le Dialogue « Nouvelle préparation », ajouté en fin d'Album et visible aussitôt de tous ; renommer ou supprimer, réservé au créateur et à l'administrateur (`403` pour les autres) ; événement synchrone `ModuleSupprime`, observé par `preparations`, qui retire le Module de ses Préparations dans la même transaction.
  evidence: Découpage de la story 2.2 choisi par Paul (quatre objectifs livrables séparément) ; la partie 1 rend l'En-tête modifiable, qui sert de cadre.
  status: fait (`docs/realisation/spec-2-2-2-modules.md`).
- source_spec: `docs/realisation/spec-2-2-en-tete-de-preparation-modifiable.md`
  summary: Story 2.2, partie 3 : Thèmes. Champ à étiquettes (UX-DR-17) qui propose les Thèmes existants, « Créer le thème « … » » pour toute l'école, Entrée pour ajouter, Retour arrière pour retirer ; renommer ou supprimer, réservé au créateur et à l'administrateur (`403`) ; suppression refusée si le Thème est encore utilisé, par les interfaces `…Utilisation` des modules aval (AD-15).
  evidence: Découpage de la story 2.2 choisi par Paul.
  status: fait (`docs/realisation/spec-2-2-3-themes.md`).
- source_spec: `docs/realisation/spec-2-2-en-tete-de-preparation-modifiable.md`
  summary: Story 2.2, partie 4 : « Corriger l'album » dans le menu de l'En-tête, réservé au créateur de l'Album et à l'administrateur, pour modifier le titre, l'auteur et l'éditeur ; la correction se voit partout.
  evidence: Découpage de la story 2.2 choisi par Paul.
  status: fait (`docs/realisation/spec-2-2-4-corriger-l-album.md`).
- source_spec: `docs/realisation/spec-2-2-en-tete-de-preparation-modifiable.md`
  summary: Story 2.3 : brancher `Usages.changerContextePreparation` sur le changement de Module dans `PreparationsService.regler`.
  evidence: Revue de la story 2.2, partie 1, ligne 12 du journal de tri. `Usages` n'existait pas avant la story 2.3, et l'appel prévu par AD-14 et par le critère de la story 2.2 n'est pas fait.
  status: sans objet (`docs/realisation/spec-2-3-saisir-des-mots-en-serie.md`, Design Notes) : `sens_retenu` n'a pas de colonne Module (AD-14), un changement de Module ne touche aucun usage ; `changerContextePreparation` (Album, Section) attend son premier appelant, la duplication (story 2.10).
- source_spec: `docs/realisation/spec-2-2-en-tete-de-preparation-modifiable.md`
  summary: Story 2.2, partie 2 : après `preparation.module_invalide` dans l'En-tête, recharger la liste des Modules et retirer le Module disparu, au lieu de renvoyer la même valeur.
  evidence: Revue de la story 2.2, partie 1, ligne 17 du journal de tri. Une fois un Module supprimé, « Réessayer » renverrait le même Module invalide, et tout enregistrement suivant échouerait.
  status: fait (`docs/realisation/spec-2-2-2-modules.md`).
- source_spec: `docs/realisation/spec-2-2-2-modules.md`
  summary: Page Données personnelles : déclarer les Albums, les Modules et les Thèmes créés par l'enseignant, et le lien au créateur gardé sur eux (`album.createur_id`, `module.createur_id`, `theme.createur_id` depuis la story 2.2, partie 3), visible des collègues par `createurId`.
  evidence: Revue de la story 2.2, partie 2, ligne 13 du journal de tri. AGENTS.md demande cette mise à jour quand les données conservées changent ; `donnees-personnelles.ts` ne cite que les Préparations, et l'oubli date de la story 2.1.
- source_spec: `docs/realisation/spec-2-2-3-themes.md`
  summary: Story 2.6 : quand `vocabulaire` implémentera `UtilisationThemes`, empêcher qu'une Image reçoive un Thème en cours de suppression (verrou partagé entre la vérification `theme.utilise` et l'affectation).
  evidence: Revue de la story 2.2, partie 3, ligne 10 du journal de tri (non vérifié, gravité moyenne si confirmé) : `supprimerTheme` interroge les utilisations sans verrou ; aucune affectation n'existe encore pour le démontrer.
  status: fait (`docs/realisation/spec-2-6-3-sections-module-et-themes.md`).
- source_spec: none
  summary: Story 2.3, partie 2 : retirer un Mot de la Préparation sans confirmation, Bandeau « Annuler » de 8 s, Mot libéré par `Usages.libererPreparationMot`, et « Annuler » qui le rétablit avec son Sens (et sa place).
  evidence: Découpage de la story 2.3 choisi par Paul (trois objectifs livrables séparément) ; la partie 1 pose la saisie, le Lexique, `Usages` et la Grille.
  status: fait (`docs/realisation/spec-2-3-2-retirer-un-mot.md`).
- source_spec: none
  summary: Story 2.3, partie 3 : Thème de chaque Mot, prérempli par le Thème par défaut de la Préparation et modifiable mot par mot (FR-6) ; stockage dans `preparation_mot` et retrait par `ThemesDesPreparations` à la suppression du Thème ; interface à concevoir (aucune maquette ne la décrit).
  evidence: Découpage de la story 2.3 choisi par Paul ; ni l'architecture ni l'UX ne fixent où vit le Thème d'un Mot ni comment le changer sur une Carte.
  status: fait (`docs/realisation/spec-2-3-3-theme-de-chaque-mot.md`).
- source_spec: `docs/realisation/spec-2-3-saisir-des-mots-en-serie.md`
  summary: Story 2.10 : supprimer une Préparation appelle d'abord `Usages.libererPreparation`, pour ne laisser aucun `sens_retenu` (ni `lien_image`) orphelin ; la cascade de `preparation_mot` ne touche pas les tables de `vocabulaire`.
  evidence: Revue de la story 2.3, partie 1, ligne 8 du journal de tri : des `sens_retenu` orphelins garderaient `enseignant_id` et continueraient d'alimenter le Sens « le plus récent ».
  status: fait (`docs/realisation/spec-2-10-gerer-ses-preparations.md`).
- source_spec: `docs/realisation/spec-2-3-saisir-des-mots-en-serie.md`
  summary: Epic 6 : la fusion d'Albums (`AlbumsFusionnes`) réécrit aussi `sens_retenu.album_id` (et `lien_image.album_id`), copiés depuis la Préparation.
  evidence: Revue de la story 2.3, partie 1, ligne 9 du journal de tri : seule la réécriture de `preparation.album_id` est prévue aujourd'hui.
- source_spec: `docs/realisation/spec-2-3-2-retirer-un-mot.md`
  summary: Story 2.4 : `Usages.libererPreparationMot` supprime aussi le `lien_image` du Mot de Préparation, et le rétablissement par « Annuler » rétablit son Image.
  evidence: Revue de la story 2.3, partie 2, ligne 16 du journal de tri : seul un commentaire Javadoc le prévoit aujourd'hui.
  status: fait (`docs/realisation/spec-2-5-televerser-depuis-la-carte.md` ; rétablissement sans Image si elle n'est plus proposable : `docs/realisation/spec-retro-e1-11-corrections-revue-mi-epic-2.md`).
- source_spec: `docs/realisation/spec-2-3-3-theme-de-chaque-mot.md`
  summary: Thème supprimé en même temps qu'il est écrit sur un Mot de Préparation (ajout, changement, rétablissement) ou comme Thème par défaut : verrou partagé côté `referentiels` (`SELECT … FOR SHARE` sur `theme`) pris par `preparations` avant d'écrire, à traiter avec l'entrée de la story 2.6 sur `UtilisationThemes`.
  evidence: Revue de la story 2.3, partie 3, ligne 9 du journal de tri : sans clé étrangère (AD-1), un `theme_id` orphelin reste en base, affiché « Sans thème ».
- source_spec: none
  summary: Story 2.4, partie 2 : choisir un pictogramme ARASAAC crée l'Image (téléchargement hors transaction, `ReductionImages`, `image` et `image_fichier`, état `privee`, licence `arasaac_cc_by_nc_sa`), la lie au Mot par `Usages.lierImage` (origine `nouvelle`, verrou sur l'Image), et la Carte affiche la vignette servie en blob par `commun/image-securisee` (`?taille=miniature`, `Cache-Control`, `ETag`), avec `VisibiliteImages` et ses trois prédicats testés.
  evidence: Découpage de la story 2.4 choisi par Paul ; la partie 1 pose les suggestions ARASAAC dans la Carte par le proxy de `vocabulaire`.
  status: fait (`docs/realisation/spec-2-4-2-choisir-un-pictogramme.md`).
- source_spec: `docs/realisation/spec-2-4-suggestions-arasaac.md`
  summary: Cache court des recherches (par `forme`) et des PNG (par identifiant) d'ARASAAC, et plafond d'appels sortants simultanés, une fois les conditions d'usage de l'API connues (Q-2).
  evidence: Revue de la story 2.4, partie 1, ligne 12 du journal de tri : chaque Carte « à illustrer » fait 1 + 3 appels bloquants (jusqu'à 3 s) à chaque affichage.
- source_spec: `docs/realisation/spec-2-4-suggestions-arasaac.md`
  summary: Story 2.4, partie 2 : une Carte illustrée n'interroge pas ARASAAC et occupe une seule colonne ; décider du placement des Cartes « à illustrer » sur 3 colonnes parmi les Cartes illustrées (trous de la Grille), et tester `illustre: true` dans `carte-mot.spec.ts` et `preparation.spec.ts`.
  evidence: Revue de la story 2.4, partie 1, ligne 13 du journal de tri : `grid-column: span 3` avec `auto-fill` laisse des cellules vides en fin de ligne.
- source_spec: none
  summary: Story 2.5, partie 2 : « + › Ajouter une image » ouvre le même téléversement avec la saisie du Mot (normalisé comme en story 2.3), et l'Image est enregistrée dans Mes mots sans lien vers une Préparation.
  evidence: Découpage de la story 2.5 choisi par Paul ; la partie 1 pose le téléversement depuis la Carte « à illustrer » et les fondations de l'Image.
  status: fait (`docs/realisation/spec-2-5-2-ajouter-une-image.md`).
- source_spec: none
  summary: Story 2.7 : le Panneau de choix d'Image propose « Téléverser » (« Ajouter une image ») avec le formulaire de la story 2.5.
  evidence: Critère de la story 2.5 qui dépend d'un Panneau livré par la story 2.7.
  status: fait (`docs/realisation/spec-2-7-3-panneau-de-choix-d-image.md`).
- source_spec: none
  summary: Avant la story 2.4, partie 2 : ajouter `vocabulaire.service.SuggestionsArasaac` aux cibles de la règle ArchUnit `aucunAppelHttpSortantEnTransaction` (`ReglesArchitecture.APPELS_HTTP_SORTANTS`), avec sa fixture en violation.
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille verification-gap : la règle ne voit que les appels directs à `SourceArasaac` ; un `@Transactional` qui appellerait `SuggestionsArasaac.pictogramme` tiendrait une connexion jusqu'à 3 s sans faire échouer le test.
- source_spec: none
  summary: Test des migrations Flyway (sans Quarkus) : nom `V<AAAAMMJJHHMM>__<module>_<objet>.sql` avec un module du graphe d'AD-1, aucun `REFERENCES` vers une table d'un autre module, et somme de contrôle des migrations publiées vérifiée en CI (AD-22).
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille verification-gap : seul `MigrationInitialeTest` lit les migrations (extensions) ; la règle est respectée aujourd'hui mais rien ne l'impose, alors que la story 2.10 et la fusion d'Albums (Epic 6) tenteront une clé étrangère vers `preparation_mot`.
- source_spec: none
  summary: Test de concurrence : retrait d'un Mot de Préparation et téléversement (ou rétablissement) simultanés ; aucun `lien_image` orphelin et `nombreAIllustrer` jamais négatif.
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille verification-gap : seul le verrou de la Préparation (`PreparationsService.verrouillee`) sérialise ces écritures, sans clé étrangère `lien_image` → `preparation_mot` (AD-1), et aucun test de `preparations` n'exerce deux requêtes parallèles.
- source_spec: none
  summary: Calculer `aRemplacer` dans `vocabulaire.service` (`Images.vue`), au lieu de `null`, avant que l'Epic 3 ne s'en serve.
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille adversarial : le champ est publié dans le contrat (AD-16) mais vaut toujours `null`, y compris pour une Image liée qui deviendrait `abandonnee` ou `supprimee`.
- source_spec: none
  summary: Fixer `quarkus.http.body.uploads-directory` vers un dossier inscriptible par l'utilisateur 1001 (`${java.io.tmpdir}` ou `tmpfs` du `compose.yaml`), vérifier un téléversement sur l'image construite (`podman run`), et corriger dans `deploiement/README.md` la phrase « aucun fichier sur le disque du serveur ».
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille adversarial (non vérifié dans un conteneur, gravité haute si confirmé) : le réglage n'est pas fixé, Quarkus écrit les fichiers reçus par rapport au répertoire courant `/app`, créé par root, alors que le `Containerfile` passe en `USER 1001` ; les `@QuarkusTest`, hors conteneur, ne le voient pas.
  status: fait (`docs/realisation/spec-5-1-1-depot-et-extraction-cote-back.md` : `uploads-directory=${java.io.tmpdir}`, phrase du README corrigée ; vérification sur l'image construite renvoyée à la démo de fin de l'Epic 5).
- source_spec: none
  summary: Limiter les réductions d'images simultanées dans `ReductionImages` (sémaphore, 503 au-delà) pour borner la mémoire du décodage AWT.
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille edge-case-hunter : plusieurs fichiers de 20 Mo décodés en parallèle peuvent épuiser le tas et faire tomber tout le back.
- source_spec: none
  summary: Avant l'ouverture du pilote : permettre au propriétaire de supprimer une Image sans lien de Mes mots (transition AD-3 par `vocabulaire.service`), ou dire sur la page Données personnelles qu'elle n'est pas encore consultable ni supprimable. Décision de Paul.
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille adversarial : depuis la story 2.5, une Image (photo personnelle comprise) entre dans Mes mots sans écran pour la voir ni moyen de l'effacer avant l'Epic 3 ; le droit à l'effacement n'est pas tenu.
- source_spec: none
  summary: Lire la taille maximale d'un fichier (`corpusmots.limites.taille-fichier`) depuis le back plutôt que `TAILLE_MAX_FICHIER` et le texte « 20 Mo » codés dans le front, ou documenter dans `deploiement/README.md` qu'elle ne change pas sans recompiler le front.
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille adversarial : un administrateur qui change la limite fait diverger le contrôle du front et celui du back.
- source_spec: none
  summary: Supprimer un Module en même temps qu'une Préparation l'écrit (`creer`, `regler`) : verrou partagé côté `referentiels` (`SELECT … FOR SHARE` sur `module`) pris par `preparations`, comme prévu pour les Thèmes.
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille adversarial : `supprimerModule` émet `ModuleSupprime` sans verrou commun avec la vérification puis l'écriture de `preparation.module_id` ; sans clé étrangère (AD-1), un `module_id` orphelin peut rester.
- source_spec: none
  summary: Thèmes des Mots de Préparation : brancher une `UtilisationThemes` dans `preparations.service` (Thème porté par un Mot d'un collègue = utilisé), ou faire valider que FR-5 ne protège pas ces Mots et le dire dans le Dialogue de suppression. Décision de Paul.
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille adversarial : depuis la story 2.3, partie 3, le créateur d'un Thème peut l'effacer des Mots de toutes les Préparations des collègues, sans préavis.
- source_spec: none
  summary: Nouvelle migration `preparations` : index partiels sur `preparation.module_id` et `preparation.theme_defaut_id`, utilisés par les mises à jour en masse de `ModulesDesPreparations` et `ThemesDesPreparations`.
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille adversarial : la suppression d'un Module ou d'un Thème parcourt toute la table `preparation` dans la transaction ; `preparation_mot.theme_id` a déjà son index. (Le nom de `V202611091000__referentiels_album.sql`, qui crée aussi `module` et `theme`, ne peut plus changer : une migration par objet pour les suivantes.)
- source_spec: none
  summary: Relire `deploiement/RESTAURATION.md` et `deploiement/README.md` pour les Images en `bytea` (`image_fichier`) : taille des sauvegardes et durée d'une restauration.
  evidence: Revue de mi-epic de l'Epic 2 (2026-11-13, diff 757d63c..8a08761, action 11 de la rétrospective de l'Epic 1), lentille adversarial : AGENTS.md demande cette relecture quand les données conservées changent ; la story 2.5 a ajouté les fichiers d'Image en base sans la faire.
- source_spec: none
  summary: Story 2.6, partie 2 : le propriétaire modifie dans la Carte d'identité le type, la source, la licence et l'auteur de son Image (enregistrement à la sortie du champ, valeur gardée et Bandeau d'erreur en cas d'échec) ; passage en `image_album` avec Album exigé, réduction immédiate à 400 × 400 px, mention « basse résolution » et référence de l'Album ; `403` pour tout autre enseignant, administrateur compris.
  evidence: Découpage de la story 2.6 en quatre parties choisi par Paul ; la partie 1 pose le Panneau Carte d'identité en lecture.
  status: fait (`docs/realisation/spec-2-6-2-modifier-la-carte-d-identite.md`).
- source_spec: none
  summary: Story 2.6, partie 3 : Sections (PS, MS, GS cochées librement), Module et Thèmes d'une Image (nouvelles tables de `vocabulaire`, Champ à étiquettes) ; `vocabulaire` implémente `UtilisationThemes` (suppression d'un Thème porté par une Image refusée) et observe `ModuleSupprime` pour détacher le Module de ses Images dans la même transaction (AD-15).
  evidence: Découpage de la story 2.6 en quatre parties choisi par Paul ; l'Image n'a encore ni Sections, ni Module, ni Thèmes en base.
  status: fait (`docs/realisation/spec-2-6-3-sections-module-et-themes.md`).
- source_spec: none
  summary: Story 2.6, partie 4 : Sens et catégorie grammaticale dans la Carte d'identité ; changer le Sens d'une Image refusé dès qu'elle a un lien, chez quiconque, avec un message qui propose d'ajouter une nouvelle Image (AD-5) ; la Création de Sens dans le panneau arrive avec la story 2.8.
  evidence: Découpage de la story 2.6 en quatre parties choisi par Paul.
  status: fait (`docs/realisation/spec-2-6-4-sens-de-l-image.md`).
- source_spec: `docs/realisation/spec-2-6-2-modifier-la-carte-d-identite.md`
  summary: Epic 3 (versement) : modifier la description d'une Image versée (licence non partageable, passage en photo personnelle, image d'album ou type inconnu) doit appliquer les règles du versement — refuser, ou retirer l'Image de la Banque.
  evidence: Revue de la story 2.6, partie 2, ligne 9 du journal de tri : `Images.modifierDescription` ne regarde pas l'`etat` ; sans conséquence tant que l'état `versee` n'existe pas.
- source_spec: `docs/realisation/spec-2-6-3-sections-module-et-themes.md`
  summary: Pré-remplir la Carte d'identité d'une Image créée depuis une Préparation (téléversement depuis la Carte « à illustrer », pictogramme ARASAAC de la story 2.4, partie 2) : Section de la Préparation, son Module et le Thème du Mot (PRD §4.4).
  evidence: Décision de Paul pendant la planification de la story 2.6, partie 3 : reporté avec la story 2.4, partie 2, pour garder cette partie plus petite.
- source_spec: `docs/realisation/spec-2-6-4-sens-de-l-image.md`
  summary: `Images.sensVisibles` charge toutes les Images des Sens du Mot (tous enseignants, tous états) pour décider des Sens proposés ; lire une projection (`proprietaire_id`, `etat`, `sens_id`) toujours filtrée par `VisibiliteImages.proposable`.
  evidence: Revue de la story 2.6, partie 4, ligne 5 du journal de tri (maybe-false, medium si confirmé) : à mesurer sur un Mot courant quand la Banque partagée de l'Epic 3 contiendra beaucoup d'Images ; la lecture se fait aussi sous le verrou de l'Image dans `PUT /images/{id}/sens`.
- source_spec: none
  summary: Story 2.7, partie 2 : retenir une Image proposée dans le Panneau de détection (↑ ↓ puis Entrée, ou clic) ajoute le Mot et lie l'Image par `Usages.lierImage` avec l'origine `reutilisee`, sans copie (AD-5) ; l'Entrée seule, sans choix, ajoute toujours le Mot « à illustrer ».
  evidence: Découpage de la story 2.7 en trois parties choisi par Paul ; la partie 1 pose le Panneau de détection en lecture.
  status: fait (`docs/realisation/spec-2-7-2-retenir-une-image-dans-la-detection.md`).
- source_spec: none
  summary: Story 2.7, partie 3 : Panneau de choix d'Image ouvert depuis une Carte de Mot (clic ou Entrée), à droite sans masquer la grille : Mot et Sens, Repère de qualité, Images classées comme la détection, « Ajouter une image » ; choisir une autre Image la remplace par `Usages.remplacerImage` puis ferme ; Échap ferme sans rien changer.
  evidence: Découpage de la story 2.7 en trois parties choisi par Paul.
  status: fait (`docs/realisation/spec-2-7-3-panneau-de-choix-d-image.md`).
- source_spec: none
  summary: Story 2.8, partie 2 : Création de Sens dépliée sur place (libellé court obligatoire, Sélecteur de catégorie grammaticale prérempli avec la catégorie du Sens existant, Entrée ou « Créer le sens », Échap replie sans rien créer), par `Lexique.obtenirOuCreerSens` (libellé déjà connu réutilisé sans erreur, AD-19), dans le Panneau de choix d'Image et la Carte d'identité.
  evidence: Découpage de la story 2.8 en trois parties choisi par Paul ; la partie 1 rend le Sens modifiable dans le Panneau de choix d'Image.
  status: fait (`docs/realisation/spec-2-8-2-creation-de-sens.md`).
- source_spec: none
  summary: Story 2.8, partie 3 : choisir le Sens d'un Mot existant dans le Panneau de détection (Images proposées limitées à ce Sens, Mot ajouté ou Image retenue avec ce Sens) et « Nouveau sens » avec la Création de Sens de la partie 2.
  evidence: Découpage de la story 2.8 en trois parties choisi par Paul.
  status: fait (`docs/realisation/spec-2-8-3-sens-dans-la-detection.md`).
- source_spec: `docs/realisation/spec-2-10-gerer-ses-preparations.md`
  summary: Epic 3 : un lien `reutilisee` peut viser une Image de l'enseignant lui-même (duplication d'une Préparation, reprise de sa propre Image dans la détection ou l'Encart) ; tout calcul « réutilisée par des collègues » (notifications de retrait, protection contre la suppression, indicateurs) filtre `lien_image.enseignant_id <> image.proprietaire_id`.
  evidence: Revue de la story 2.10, ligne 8 du journal de tri.
- source_spec: `docs/realisation/spec-retro-e2-1-grille-mots.md`
  summary: Action 1 de la rétrospective de l'Epic 2, partie 2 : `appliquerChangementSens` et `appliquerChoixImage` n'annoncent rien et ne déplacent pas le focus quand `grille.remplacer` renvoie faux (Mot sorti de la Grille), avec B-2 et B-3.
  status: fait (partie 2, spec-retro-e2-1-2-panneaux.md)
  evidence: Revue de la partie 1, ligne 4 du journal de tri.
- source_spec: `docs/realisation/spec-retro-e2-1-grille-mots.md`
  summary: Action 2 de la rétrospective de l'Epic 2 : le Bandeau « Annuler » annonce par `LiveAnnouncer`, hors du service `Annonces` de la page ; à coordonner avec sa fermeture à la navigation (B-4).
  evidence: Revue de la partie 1, ligne 5 du journal de tri.
- source_spec: `docs/realisation/spec-retro-e2-1-2-panneaux.md`
  summary: Panneau de choix : deux réponses pour un même Mot venues de deux ouvertures successives du panneau peuvent s'appliquer dans le désordre, et un panneau rouvert pendant un changement de Sens garde le Sens et les propositions d'avant la réponse. Un numéro d'envoi par Mot tenu par la page réglerait les deux.
  evidence: Revue de la partie 2, lignes 6 et 7 du journal de tri.
- source_spec: `docs/realisation/spec-3-1-1-grille-de-la-banque.md`
  summary: Banque — pagination par décalage (une Image retirée entre deux « Afficher plus » fait sauter la première de la page suivante ; une pagination par clé la réglerait), absence d'index sur `image.etat` (pages tardives non mesurées) et miniatures toutes demandées à l'affichage (chargement à l'entrée dans l'écran). À reprendre avec les filtres de la story 3.2 ou quand la Banque grossira.
  evidence: Revue de la story 3.1 partie 1, lignes 10 à 12 du journal de tri.
- source_spec: `docs/realisation/spec-3-1-2-carte-identite-dans-la-banque.md`
  summary: Panneaux latéraux — la logique plein écran sous 600 px, page inerte et focus rendu est recopiée entre Préparation et Banque (à partager au troisième usage) ; le seuil `Breakpoints.XSmall` n'est vérifié par aucun test, les deux specs remplaçant `BreakpointObserver` sans regarder la requête.
  evidence: Revue de la story 3.1 partie 2, lignes 9 et 11 du journal de tri.
- source_spec: `docs/realisation/spec-3-2-2-barre-de-filtres-et-recherche.md`
  summary: Barre de filtres de la Banque — les menus `mat-menu` contiennent des messages et un champ de recherche hors `menuitem` (rôle ARIA `menu` ; un combobox ou un petit dialogue conviendrait mieux à la recherche d'Album) ; `barre-filtres.ts` est gros (773 lignes, trois lectures au même garde-fou de péremption) : découper au moment où la Génération de Fiche réutilisera les filtres ; listes des propriétaires et des Thèmes lues une fois par page.
  evidence: Revue de la story 3.2 partie 2, lignes 13 à 15 du journal de tri.
- source_spec: `docs/realisation/spec-3-2-2-barre-de-filtres-et-recherche.md`
  summary: Paquet initial à 599,78 kB (après la story 3.3 partie 1, message 409 ajouté) pour un budget de 600 kB ; le morceau partagé `@angular/core` a pris 0,38 kB avec la barre de filtres sans cause trouvée. Faire de la place avant la prochaine story qui touche la coquille ou les styles globaux.
  evidence: Build de clôture de la story 3.2 partie 2.
- source_spec: `docs/realisation/spec-3-3-1-verser-cote-back.md`
  summary: Retrait admin — le motif et le texte (`retrait_admin_motif`, `retrait_admin_texte`) ne sont exposés à aucun DTO : le propriétaire ne voit que `versabilite = image.versement.retrait_admin`. À montrer sur la Carte d'identité, et à décrire dans la page Données personnelles, quand la modération (Epic 6) écrira ces colonnes.
  evidence: Revue de la story 3.3 partie 1, lignes 11 et 12 du journal de tri.
- source_spec: `docs/realisation/spec-3-3-2-verser-depuis-la-carte-identite.md`
  summary: (Fait en partie par l'action 17 de la rétrospective de l'Epic 3 : `app-badge-etat` rend « versée », « image retirée de la banque » et « à illustrer ».) Reste à y ajouter « supprimée » (Epic 6) ; et le badge « à compléter » du Sens de la Carte d'identité (`.carte-identite__a-completer`, même pilule et mêmes couleurs que « à illustrer ») en est une quatrième copie, à rapprocher quand le composant sera étendu.
  evidence: Revue de la story 3.3 partie 2, ligne 13 du journal de tri ; revue de l'action 17 de la rétrospective de l'Epic 3 (VG-7).
- source_spec: none
  summary: Story 2.11 partie 2 — une Image créée depuis une Préparation (pictogramme ARASAAC, « Téléverser » depuis la carte, Panneau de choix, « Ajouter une image » ouvert pour un Mot) reçoit d'office la Section de la Préparation ; sans Préparation, aucune Section d'office.
  evidence: Découpage de la story 2.11 en trois parties (choix de Paul, 2026-11-26) ; livrable back indépendant de la partie 1.
  status: fait (`docs/realisation/spec-2-11-2-section-heritee.md`).
- source_spec: none
  summary: Story 2.11 partie 3 — Carte « à illustrer » sans doublon : Images existantes classées d'abord avec la Marque « déjà utilisée », colonne `arasaac_id` par nouvelle migration remplie depuis `source`, pictogramme ARASAAC déjà possédé marqué et réutilisé (lien `reutilisee`, rien de téléchargé ni créé).
  evidence: Découpage de la story 2.11 en trois parties (choix de Paul, 2026-11-26) ; livrable back + front indépendant, le plus gros.
  status: fait (`docs/realisation/spec-2-11-3-carte-a-illustrer-sans-doublon.md`).
- source_spec: `docs/realisation/spec-2-11-2-section-heritee.md`
  summary: Une Image créée depuis une Préparation n'hérite ni du Module ni du Thème de la Préparation (ou du Mot), alors que le §4.4 du PRD veut une Carte d'identité « remplie automatiquement à partir du contexte (Mot, Sens, Album, Module, Thème, Section de la Préparation) » ; seule la Section l'est depuis la story 2.11, partie 2.
  evidence: Revue de la story 2.11 partie 2 (BH-1) ; `Images.televerser` classe l'Image neuve avec Module nul et Thèmes vides, comme avant la story.
- source_spec: none
  summary: Story 3.7 partie 2 — Bandeau « Annuler » sans minuterie pour un geste en lot (« Retirer de la Préparation » sur plusieurs Mots) : il reste jusqu'au geste suivant qui modifie des données, à un autre bandeau ou à sa fermeture, et se ferme sans annuler quand l'enseignant quitte la page ; un geste unitaire garde 8 s, décompte suspendu au survol et au focus (UX-DR-13).
  evidence: Découpage de la story 3.7 en trois parties (choix de Paul, 2026-11-27) ; livrable front indépendant du filtre Album.
  status: fait (`docs/realisation/spec-3-7-2-annuler-en-lot-sans-minuterie.md`).
- source_spec: none
  summary: Story 3.7 partie 3 — Verser une Image versable dont le Sens est « à compléter » (versée, Sens toujours mis en avant dans la Carte d'identité, test dédié) et finitions de la Banque et de la Carte d'identité (libellé « Temps passé (facultatif) » lisible en entier, pas de fond de focus résiduel sur une puce de provenance après un clic, cartes avec et sans badge « versée » alignées).
  evidence: Découpage de la story 3.7 en trois parties (choix de Paul, 2026-11-27) ; petits livrables indépendants du filtre Album, regroupés.
  status: fait (`docs/realisation/spec-3-7-3-verser-a-completer-et-finitions.md`).
- source_spec: `docs/realisation/spec-3-7-1-filtre-album-par-usage.md`
  summary: Dans la Banque, Album + Module ne retient que les Images dont le Module est celui du filtre (`i.module_id`) : une Image retenue par l'Album grâce à mon lien (pictogramme, photo, souvent sans Module) disparaît dès qu'on choisit un Module de cet Album.
  evidence: Revue de la story 3.7 partie 1 (BH-1) ; la barre de filtres n'offre le Module qu'après l'Album (`barre-filtres.ts`), le lien `lien_image` n'a pas de colonne Module, et une Image créée depuis une Préparation n'hérite pas du Module (entrée de la story 2.11 partie 2). Décider si le Module d'une Préparation doit compter via le lien.
- source_spec: none
  summary: Story 3.5 partie 2 — module `notifications` : table et instantané (`type`, `image_id`, `mot_forme`, `sens_libelle`, `cree_le`, `lue_le`, jamais le fichier ni le nom de l'acteur), une Notification par enseignant distinct qui a un lien, créée dans la transaction `versee → privee` de « Ne plus verser » (AD-3, AD-17), et cloche de la barre supérieure (pastille, menu déroulant marqué lu à l'ouverture, « Aucune notification », UX-DR-7).
  evidence: Découpage de la story 3.5 en deux parties (choix de Paul, 2026-11-27) ; la partie 1 livre « Ne plus verser » et l'état « image retirée de la banque », la partie 2 y branche les Notifications.
  status: fait (`docs/realisation/spec-3-5-2-notifications.md`).
- source_spec: `docs/realisation/spec-3-5-2-notifications.md`
  summary: L'échec de `POST /notifications/lues` (attrapé sans message, pastille effacée, Notifications de nouveau non lues au chargement suivant) n'a pas de spec dans `coquille/notifications.spec.ts`.
  evidence: Revue de la story 3.5 partie 2 (VG-2) ; tous les tests répondent 204 à « lues ». À ajouter à la prochaine retouche du composant.

- source_spec: `docs/realisation/spec-3-6-supprimer-ses-images.md`
  summary: « Afficher plus » de la Banque demande la page suivante par numéro ; une Image retirée de la grille (suppression, story 3.6) ou ailleurs entre deux pages décale la suite, et une Image n'est pas montrée avant rechargement.
  evidence: `Banque.lire` (`page: this.pagesRecues`) ne gère que les ajouts entre deux pages (filtre `dejaLues`) ; `imageSupprimee` retire une Image de `images()` sans ajuster le décalage.

- source_spec: `docs/realisation/spec-retro-e3-18-annuler-et-dupliquer-images-retirees.md`
  summary: « Annuler » d'un retrait en lot annonce seulement « N mots rétablis. » (ou « « loup » rétabli. » pour un lot d'un Mot), sans dire qu'un Mot est revenu « à illustrer » parce que son Image n'est plus disponible (retirée de la banque, ou supprimée par sa propriétaire), contrairement au rétablissement d'un seul Mot.
  evidence: Rétrospective de l'Epic 3, action 18 (constat A-2) ; `retablirLot` (`front/src/app/preparations/preparation.ts`) ne compare pas l'Image renvoyée à celle du Mot retiré, alors que `retablirMot` annonce « … rétabli, sans son image, qui n'est plus disponible. ». Comportement back accepté et testé (`SuppressionImagesResourceTest`), seule l'annonce manque.
- source_spec: none
  summary: Recherche par Mot de la Banque (`ImageRepository.nombreBanque` et la page) sensible aux statistiques du planificateur : `fm.forme_recherche = unaccent(:mot)` n'a qu'un index trigramme GIN, et un plan bâti sur des statistiques périmées (table vidée puis remplie en masse) parcourt sens et mot pour chaque Image. En service, l'autovacuum tient les statistiques ; un Import massif interrogé aussitôt pourrait toucher le même plan. Durcissement possible : calculer la clé sans accents en Java et ajouter un index btree sur `mot(forme_recherche)` par une nouvelle migration.
  evidence: Enquête sur la CI rouge (2026-12-01) : `BanqueImagesResourceTest.laPremierePageFiltreeDeCinqCentsImagesRepondEnMoinsDeDeuxSecondes` bloquait 30 s dans la suite complète, plan estimé à une ligne par table ; corrigé côté test par un `ANALYZE` après l'insertion en masse.
- source_spec: none
  summary: "Epic 6, à la planification (action 22 de la rétrospective de l'Epic 3) : (1) la suppression de compte libère les liens de l'enseignant par `Usages`/`SuppressionsImages.supprimerLiens`, pour que les Images `abandonnee` restées sans lien soient effacées, et purge ses Notifications ; (2) décider d'une rétention des Notifications (aujourd'hui ni purge ni durée, et au-delà des 50 plus récentes une non lue n'est jamais vue, `Notifications.java`) et des liens d'un compte désactivé, qui gardent indéfiniment une Image abandonnée ; (3) une seule méthode de Notification par type : `RetraitsBanque` (`image_retiree`) et `SuppressionsImages.notifierSuppression` (`image_supprimee`) se ressemblent, la modération en ajoutera une troisième ; (4) badge « supprimée » dans `app-badge-etat` et `aRemplacer = supprimee` (FR-31)."
  evidence: Rétrospective de l'Epic 3 (`docs/realisation/epic-3-retro-2026-11-30.md`), constats A-6, D-2 et E-3, action 22.
- source_spec: `docs/realisation/spec-4-1-1-apercu-de-fiche-cote-back.md`
  summary: Story 4.1 partie 2, front de la Génération de Fiche : bouton « Générer une fiche » dans l'en-tête de la Préparation, route différée `/fiches/generer?preparation=<id>`, Réglages (titre, tri, cartes par page, Mots à cocher), Aperçu en pages A4 blanches dans une police script provisoire OFL (Andika, décision 1b de Paul), « Retirer de la fiche », « Aucune image ».
  evidence: Découpage back/front de la story 4.1 (choix de Paul, 2026-12-01), la spec unique dépassant 3 000 tokens ; décisions front consignées dans les Design Notes de la partie 1.
  status: fait (`docs/realisation/spec-4-1-2-generation-de-fiche-cote-front.md`).
- source_spec: `docs/realisation/spec-4-1-1-apercu-de-fiche-cote-back.md`
  summary: Module comme source d'une Fiche (critère de la story 4.1, FR-26) : il demande d'abord un Module par Mot dans `preparations` (colonne de `preparation_mot`, choix dans la Préparation), reporté depuis la spec 2.3.3.
  evidence: Une Préparation n'a qu'un Module, celui de son en-tête (`preparation.module_id`) ; décision 2a de Paul (2026-12-01) : 4.1 ne propose que la Préparation entière.
  status: retiré : le critère est retiré de la story 4.1 dans `epics.md` (rétrospective de l'Epic 4, action 25).
- source_spec: `docs/realisation/spec-4-1-1-apercu-de-fiche-cote-back.md`
  summary: Quand l'Epic 6 produira `aRemplacer = supprimee` (FR-31), ajouter un cas `FichesResourceTest` de bout en bout (carte `cadreVide = image_supprimee`, `image` nulle, `nombreImagesSupprimees = 1`) et remplacer le littéral `"supprimee"` de `Fiches` par une constante partagée de `vocabulaire`.
  evidence: Revue de la story 4.1 partie 1 (VG-1, BH-1, ECH-1) : `VisibiliteImages.aRemplacer` ne renvoie que `retiree` ou `null`, et seul un test unitaire qui construit `ImageVue` à la main couvre le cadre « image supprimée » ; si l'Epic 6 choisit une autre valeur, la Fiche montrerait l'Image supprimée sans qu'aucun test échoue.
- source_spec: `docs/realisation/spec-4-1-1-apercu-de-fiche-cote-back.md`
  summary: Critère de la story 4.1 « sélection vide : l'export est désactivé » à reprendre avec le premier bouton d'export (story 4.3), en plus d'« Aucune image » de la partie 2.
  evidence: Revue de la story 4.1 partie 1 (BH-10) : le report n'était consigné que dans le journal des changements de la spec, et les critères de 4.3 ne le mentionnent pas.
  status: fait (`docs/realisation/spec-4-3-2-export-word-cote-front.md`, garde `exportable` de `generation-fiche.ts`).
- source_spec: `docs/realisation/spec-4-2-1-article-du-mot-cote-back.md`
  summary: Story 4.2 partie 2, front des Écritures : puces Capitales, Script, Cursive, Arial et Sans texte (Script et Cursive par défaut), interrupteur « Afficher l'article », lignes ordonnées sous chaque Image, jetons de police de Fiche sans repli (Andika, Playwrite FR Moderne, Arial ; décision 1a de Paul sur Q-5).
  evidence: Découpage back/front de la story 4.2 (choix de Paul, 2026-12-03) ; décisions front consignées dans les Design Notes de la partie 1.
  status: fait (`docs/realisation/spec-4-2-2-ecritures-cote-front.md`).
- source_spec: `docs/realisation/spec-4-2-1-article-du-mot-cote-back.md`
  summary: Article porté par le Mot, partagé par toute l'école : un Mot dont le genre dépend du Sens (le/la moule, tour, livre, voile, poêle) reçoit l'article de la première saisie qui en porte un, pour tous les Sens. Un article erroné (« la loup ») ou un pluriel non voulu ne peut être corrigé par personne. À traiter avec l'Epic 6 (outils de l'administrateur) : correction de l'article par l'administrateur, voire article par Sens.
  evidence: Revue de la story 4.2 partie 1 (Blind Hunter), constats différés le 2026-12-03 ; règle « jamais remplacé » de la décision 2a de Paul.
- source_spec: `docs/realisation/spec-4-2-2-ecritures-cote-front.md`
  summary: Fidélité des polices pendant leur chargement : Andika et Playwrite FR Moderne sont en `font-display: swap`, si bien que l'Aperçu peut afficher brièvement la police par défaut du navigateur avant la bonne ; à régler avec l'export (4.3), par exemple en attendant `document.fonts.load` ou en passant les faces de Fiche en `font-display: block`.
  evidence: Revue de la story 4.2 partie 2 (Blind Hunter), 2026-12-03 ; effet transitoire, non vérifié dans un vrai navigateur (medium, non vérifié : à confirmer en ouvrant l'Aperçu sur un cache vide).
- source_spec: `docs/realisation/spec-4-3-1-export-word-cote-back.md`
  summary: Story 4.3 partie 2, front de l'export Word : bouton « Exporter en Word », progression, téléchargement du .docx, lecture du code RFC 9457 d'un corps Blob, Bandeau d'erreur avec « Réessayer » et réglages conservés, crédits affichés sous la dernière page de l'Aperçu.
  evidence: Découpage back/front de la story 4.3 (choix de Paul, 2026-12-03) ; décisions front consignées dans les Design Notes de la partie 1.
  status: fait (`docs/realisation/spec-4-3-2-export-word-cote-front.md`).
- source_spec: `docs/realisation/spec-4-3-1-export-word-cote-back.md`
  summary: Rendu du .docx dans Word à vérifier à la main : Playwrite FR Moderne est intégrée en police variable (axe wght), dont l'affichage par Word sur un poste sans la police n'est pas garanti (sinon, intégrer une instance statique Regular) ; la mise en page à hauteurs estimées (titre, pied de page des crédits, plancher d'image) peut encore pousser une grille sur une page de plus avec des crédits très longs.
  evidence: Revue de la story 4.3 partie 1 (Blind Hunter, Edge Case Hunter), 2026-12-03 ; medium non vérifié : aucun Word ni LibreOffice dans l'environnement. Se règle en ouvrant un export dans Word sur un poste sans Andika ni Playwrite, avec 8 cartes par page et beaucoup de crédits.
- source_spec: `docs/realisation/spec-4-4-1-export-powerpoint-cote-back.md`
  summary: Story 4.4 partie 2, front de l'export PowerPoint : bouton tonal « Exporter en PowerPoint » à côté d'« Exporter en Word », export généralisé par format (un seul à la fois, « Réessayer » du format échoué, nom par défaut fiche.pptx, annonce « Fiche PowerPoint téléchargée. »), vignette 16:9 de la diapositive de crédits sous les pages de l'Aperçu.
  evidence: Découpage back/front de la story 4.4 (choix 3a de Paul, 2026-12-04) ; décisions front consignées dans les Design Notes de la partie 1.
  status: fait (`docs/realisation/spec-4-4-2-export-powerpoint-cote-front.md`).
- source_spec: `docs/realisation/spec-4-4-1-export-powerpoint-cote-back.md`
  summary: Affichage dans PowerPoint de Playwrite FR Moderne intégrée au .pptx : police variable (axe wght) placée derrière un en-tête EOT fait main ; Andika est confirmée (export PDF de PowerPoint), Playwrite non, PowerPoint la remplaçant par Calibri à l'export PDF même installée. Si la ligne cursive s'affiche dans une police de remplacement, intégrer une instance statique Regular (même remède possible pour le .docx).
  evidence: Revue de la story 4.4 partie 1 (Blind Hunter, Verification Gap), 2026-12-04 ; medium non vérifié. Se règle en ouvrant un export dans PowerPoint, à l'écran, sur un poste sans Playwrite FR Moderne.
- source_spec: none
  summary: Story 4.5, Modèle « fiche d'activité » : champ « Consigne » dans les Réglages (ce Modèle seulement), page plaçant Images et Mots à côté d'une zone de consigne libre modifiable dans Word, respectée par l'Aperçu, le .docx et le .pptx, crédits compris.
  evidence: Découpage de la story 4.5 en trois Modèles livrables séparément (choix de Paul, 2026-12-04) ; la liste illustrée passe d'abord, avec le socle Modèle (choix du Modèle dans les Réglages, composition par Modèle).
  status: fait (`docs/realisation/spec-4-5-3-fiche-activite-cote-back.md`, `docs/realisation/spec-4-5-4-fiche-activite-cote-front.md`).
- source_spec: none
  summary: Story 4.5, Modèle « planche de catégorisation » : Images de la sélection réunies sur une page, avec plusieurs Images par Sens quand il en existe plusieurs de proposable ou liées (lecture dans vocabulaire, visibilité par VisibiliteImages, AD-2), respectée par l'Aperçu, le .docx et le .pptx, crédits compris.
  evidence: Découpage de la story 4.5 en trois Modèles livrables séparément (choix de Paul, 2026-12-04) ; le plus lourd, il demande une nouvelle lecture d'Images dans vocabulaire.
  status: fait (`docs/realisation/spec-4-5-5-planche-categorisation-cote-back.md`, `docs/realisation/spec-4-5-6-planche-categorisation-cote-front.md`).
- source_spec: `docs/realisation/spec-4-5-1-liste-illustree-cote-back.md`
  summary: Story 4.5 partie 2 (liste illustrée), front : puces « Modèle » (« Cartes », « Liste illustrée ») dans les Réglages avant les Écritures, `modele` envoyé à l'Aperçu (qui se recharge) et aux deux exports, « Cartes par page » masqué pour la liste, Aperçu de la liste (une ligne par Mot, petite Image à gauche, Écritures à droite, 8 par page).
  evidence: Découpage back/front de la story 4.5 partie 1 (choix 3a de Paul, 2026-12-04) ; décisions front consignées dans les Design Notes de la partie back.
  status: fait (`docs/realisation/spec-4-5-2-liste-illustree-cote-front.md`).
- source_spec: `docs/realisation/spec-4-5-3-fiche-activite-cote-back.md`
  summary: Story 4.5 partie 4 (fiche d'activité), front : puce « Fiche d'activité » dans les puces Modèle, champ « Consigne » (200 caractères au plus) dans les Réglages pour ce Modèle seulement, `modele: "activite"` envoyé à l'Aperçu et aux exports avec `consigne`, Aperçu avec le bandeau encadré de la consigne en tête de chaque page puis la grille des cartes (celle de la page Word : 1 colonne jusqu'à 2 cartes, 2 au-delà).
  evidence: Découpage back/front de la fiche d'activité (choix 4a de Paul, 2026-12-07) ; décisions dans la partie Intent de la partie back.
  status: fait (`docs/realisation/spec-4-5-4-fiche-activite-cote-front.md`).
- source_spec: `docs/realisation/spec-4-5-5-planche-categorisation-cote-back.md`
  summary: Story 4.5 partie 6 (planche de catégorisation), front : puce « Planche de catégorisation » dans les puces Modèle, « Cartes par page » masqué pour ce Modèle, `modele: "planche"` envoyé à l'Aperçu et aux exports, Aperçu de la planche (4 rangées par page : le Mot dans les Écritures à gauche, puis l'Image liée et les `autresImages`, 4 au plus, sans texte dessous ; cadre vide seulement sans aucune Image), et `autresImages` rendu `required` dans `CarteFicheDto` avec `autresImages: []` dans les jeux de données des tests du front.
  evidence: Découpage back/front de la planche (choix 4a de Paul, 2026-12-07) ; `required` différé par le Spec Change Log de la partie back (un front inchangé ne compilait plus).
  status: fait (`docs/realisation/spec-4-5-6-planche-categorisation-cote-front.md`).
- source_spec: `docs/realisation/spec-4-6-1-fiche-thematique-et-selection-cote-back.md`
  summary: Story 4.6 partie 2, front : bouton « Fiche thématique » dans la rubrique Fiches (et son État vide), Génération de Fiche ouverte par les filtres (Thème, Section, catégorie grammaticale, provenance « Tout » par défaut, dans l'adresse) ou par une sélection d'Images (`imageIds` dans l'adresse), filtres dans les Réglages (barre de filtres de la Banque réduite à ces filtres), « Aucune image » avec « Effacer les filtres » et export désactivé, avertissement quand `tronquee`, titre prérempli du Thème, retrait d'une rangée de planche par tous ses identifiants, et action « Créer une fiche avec cette sélection » dans la Barre d'actions en lot de la Banque.
  evidence: Découpage back/front de la story 4.6 (choix 3a de Paul, 2026-12-07) ; décisions dans la partie Intent de la partie back.
  status: fait (`docs/realisation/spec-4-6-2-fiche-thematique-et-selection-cote-front.md`).
- source_spec: `docs/realisation/spec-4-6-2-fiche-thematique-et-selection-cote-front.md`
  summary: Fiche thématique ouverte par une adresse dont le Thème n'existe plus : le back répond 400 « Thème inconnu », la page n'affiche que le Bandeau (sans Réglages ni « Effacer les filtres ») ; proposer d'effacer les filtres ou ignorer le Thème inconnu.
  evidence: Revue de la story 4.6 partie 2 (Verification Gap), 2026-12-07 ; cas rare (lien gardé après la suppression d'un Thème), différé.
- source_spec: `docs/realisation/spec-4-7-1-historique-des-fiches-cote-back.md`
  summary: Une Préparation ou un Thème supprimé entre la composition d'un export et l'enregistrement de son historique laisse une Fiche marquée disponible (l'observateur a déjà tourné) ; revérifier la source à l'enregistrement.
  evidence: Revue de la story 4.7 partie 1 (Blind Hunter), 2026-12-07 ; fenêtre de quelques centaines de millisecondes, différé.
- source_spec: `docs/realisation/spec-4-7-1-historique-des-fiches-cote-back.md`
  summary: L'historique des Fiches (table fiche) devra être purgé avec la suppression de compte (AD-18), comme les Notifications.
  evidence: Revue de la story 4.7 partie 1 (Blind Hunter), 2026-12-07.
- source_spec: `docs/realisation/spec-4-7-1-historique-des-fiches-cote-back.md`
  summary: Story 4.7 partie 2 (front) : rubrique Fiches avec Lignes d'historique (titre, Modèle, source, date, « Refaire » tonal ; squelette de liste ; État vide « Fiche thématique » sans Fiche ; source indisponible signalée et « Refaire » désactivé) via GET /fiches ; « Refaire » rouvre la Génération de Fiche avec la même source (adresse) et les mêmes réglages ; une nouvelle Fiche reprend Modèle, Écritures, article, tri et cartes par page de la dernière (GET /fiches, premier élément).
  evidence: Découpage de la story 4.7 décidé par Paul le 2026-12-07 (4a).
  status: fait (`docs/realisation/spec-4-7-2-historique-des-fiches-cote-front.md`).
- source_spec: `docs/realisation/spec-5-1-1-depot-et-extraction-cote-back.md`
  summary: Story 5.1 partie 2 (front) : entrée « Importer des fichiers » du menu « + » vers une route différée `importation/` ; Zone de dépôt (glisser-déposer et bouton « Choisir des fichiers », plusieurs .docx/.pptx, 20 Mo par fichier et 100 Mo au total contrôlés avant envoi) ; POST /imports puis un POST /imports/{id}/fichiers par fichier, l'un après l'autre, avec la progression de chaque fichier ; carte de problème par fichier (format ancien, illisible, images non reprises) ; écran de vérification en lecture (Carte de vérification : image par GET …/paires/{paireId}/fichier, Mot proposé, fichier d'origine). Codes à traduire : `importation.format_ancien`, `importation.fichier_illisible` (`codeProbleme` d'un fichier) et `importation.brouillon_clos` (409 au dépôt).
  evidence: Découpage de la story 5.1 décidé par Paul le 2026-12-08 (1a).
  status: fait (`docs/realisation/spec-5-1-2-depot-et-verification-cote-front.md`).
- source_spec: `docs/realisation/spec-5-1-1-depot-et-extraction-cote-back.md`
  summary: Les brouillons d'Import (`import_brouillon`, en cascade `import_fichier` et `import_paire`) devront être purgés avec la suppression de compte (AD-18), comme l'historique des Fiches et les Notifications.
  evidence: Story 5.1 partie 1 (2026-12-08) : la suppression de compte n'existe pas encore ; la page Données personnelles annonce déjà l'effacement des données à la suppression du compte.
- source_spec: `docs/realisation/spec-5-1-1-depot-et-extraction-cote-back.md`
  summary: Vérifier `quarkus.http.body.uploads-directory=${java.io.tmpdir}` sur l'image construite (`podman run`, utilisateur 1001) : un dépôt d'Import écrit puis efface son fichier temporaire.
  evidence: Revue de la story 5.1 partie 1 (Verification Gap, VG-6), 2026-12-08 ; les @QuarkusTest tournent hors conteneur. Renvoyé à la démo de fin de l'Epic 5.
- source_spec: `docs/realisation/spec-5-1-1-depot-et-extraction-cote-back.md`
  summary: Un brouillon d'Import `en_cours` vide ou délaissé n'est jamais purgé, et rien n'impose un seul brouillon ouvert par enseignant ; décider en 5.5 (reprise du brouillon ouvert, ou index unique partiel) et l'inclure dans la purge.
  evidence: Revue de la story 5.1 partie 1 (Blind Hunter BH-2, Edge Case Hunter ECH-15), 2026-12-08 ; chaque POST /imports crée un brouillon ; la purge d'AD-11 ne vise que `valide` et `abandonne`.
  status: fait (`docs/realisation/spec-5-5-reprendre-un-import-interrompu.md` : index unique partiel `import_brouillon_un_en_cours`, doublons existants passés à `abandonne` par la migration, `POST /imports` rend le brouillon ouvert ; un brouillon `en_cours` n'est pas purgé, par décision de la spec, mais l'enseignant le voit à l'accueil et peut l'abandonner).
- source_spec: `docs/realisation/spec-5-1-1-depot-et-extraction-cote-back.md`
  summary: Borner un dépôt d'Import : nombre de paires par fichier, mémoire des réductions (avec le sémaphore de `ReductionImages` déjà reporté) et taille décompressée des .docx et .pptx (`ZipSecureFile`), pour éviter un `OutOfMemoryError`.
  evidence: Revue de la story 5.1 partie 1 (BH-4, ECH-4, ECH-5), 2026-12-08 ; toutes les images réduites d'un fichier restent en mémoire jusqu'à l'écriture.
- source_spec: `docs/realisation/spec-5-1-1-depot-et-extraction-cote-back.md`
  summary: Couverture de l'extraction à confronter aux vrais imagiers (démo) : images dans un contrôle de contenu, une zone de texte ou en VML (.docx) et dans un tableau ou un remplissage (.pptx), ni extraites ni comptées ; cellules fusionnées (cellule du dessous prise par rang) ; texte d'une zone de texte Word non lu ; plusieurs images d'un paragraphe avec la même ligne ; ordre d'empilement au lieu de l'ordre de lecture.
  evidence: Revue de la story 5.1 partie 1 (BH-5, BH-6, BH-7, ECH-10, ECH-11, ECH-13, VG-o1), 2026-12-08 ; constaté par lecture de POI, fréquence inconnue.
- source_spec: `docs/realisation/spec-5-1-1-depot-et-extraction-cote-back.md`
  summary: Réconcilier AD-11 dans la spine (et `epic-5-context.md`) : troisième table `import_fichier` (fichiers en problème gardés pour leur carte), empreinte SHA-256 qui ne garde qu'une fois une image répétée par brouillon, un fichier par requête de dépôt.
  evidence: Revue de la story 5.1 partie 1 (BH-12), 2026-12-08.
- source_spec: `docs/realisation/spec-5-1-1-depot-et-extraction-cote-back.md`
  summary: Avec la validation et l'abandon (5.4, 5.5), compléter le texte de conservation des brouillons d'Import (page Données personnelles, `deploiement/README.md`) : effacés 30 jours après la validation ou l'abandon.
  evidence: Revue de la story 5.1 partie 1 (BH-1, ECH-16), 2026-12-08 ; le texte dit aujourd'hui seulement « conservé tant que l'Import n'est pas terminé ».
  status: fait (`docs/realisation/spec-5-4-1-valider-l-import-cote-back.md` : page Données personnelles, `deploiement/README.md`, `deploiement/RESTAURATION.md`).
- source_spec: `docs/realisation/spec-5-1-2-depot-et-verification-cote-front.md`
  summary: Vérification manuelle de la story 5.1 partie 2 : déposer un vrai .docx et un vrai .pptx dans l'application lancée, puis lire la progression par fichier, les cartes de problème et les Cartes de vérification (miniatures comprises).
  evidence: Implémentation du 2026-12-08 : tests Vitest et build verts, mais aucun parcours connecté (Keycloak) n'a pu être mené par l'agent. Renvoyé à la démo de fin de l'Epic 5.
- source_spec: `docs/realisation/spec-5-1-2-depot-et-verification-cote-front.md`
  summary: Page d'Import et brouillon clos (avec 5.4 et 5.5) : au rechargement, lire `etat` et ne plus proposer la Zone de dépôt pour un brouillon `valide` ou `abandonne` ; sur un 409 `importation.brouillon_clos`, arrêter la file d'envoi et proposer « Nouvel import ».
  evidence: Revue de la story 5.1 partie 2 (BH-3, BH-4b, ECH-3, ECH-4), 2026-12-08 ; injoignable tant que la validation et l'abandon n'existent pas.
  status: fait (`docs/realisation/spec-5-4-2-valider-l-import-cote-front.md` : `etat` relu, brouillon `valide` sans Zone de dépôt avec récapitulatif, brouillon `abandonne` et 409 `importation.brouillon_clos` (dépôt, carte, lot, validation) en lecture seule avec « Nouvel import », file d'envoi arrêtée).
- source_spec: `docs/realisation/spec-5-2-1-verifier-les-paires-cote-back.md`
  summary: Story 5.2 partie 2 (front) : Carte de vérification modifiable — Mot corrigé sur place, enregistré à la sortie du champ (`corrigerPaireImport`) ; « existe déjà » ou « nouveau mot » et Sens proposés (`detection`) ; « Sens à choisir » avec puces de Sens et Création de Sens dépliée sur place (`choisirSensPaireImport`) ; carte « mot manquant » en `error-container` ; « Écarter » sans confirmation avec Bandeau « Annuler » de 8 s (`ecarterPaireImport`, `retablirPaireImport`), paires écartées masquées au rechargement ; badge de type (`typeImage`, « inconnu »).
  evidence: Découpage de la story 5.2 décidé par Paul le 2026-12-08 (a).
  status: fait (`docs/realisation/spec-5-2-2-verifier-les-paires-cote-front.md`).
- source_spec: `docs/realisation/spec-5-2-1-verifier-les-paires-cote-back.md`
  summary: Validation (5.4) : refuser une paire dont le Mot extrait dépasse 100 caractères une fois normalisé (texte extrait jusqu'à 200), et le signaler sur la carte (mot à corriger) ; appliquer aussi la règle du Sens unique, calculée à la lecture et non enregistrée dans `sens_id`.
  evidence: Revue de la story 5.2 partie 1 (BH-2, ECH-1, ECH-2), 2026-12-08 ; aujourd'hui seule une correction est refusée (`importation.mot_invalide`).
  status: fait (`docs/realisation/spec-5-4-1-valider-l-import-cote-back.md` : 409 `importation.paire_bloquante`, raison `mot_invalide` ; Sens unique repris à la validation ; `docs/realisation/spec-5-4-2-valider-l-import-cote-front.md` : carte « Mot de plus de 100 caractères », qui bloque « Valider »).
- source_spec: `docs/realisation/spec-5-2-1-verifier-les-paires-cote-back.md`
  summary: `DetectionMots.detecterFormes` fait une requête par forme (`parCle`) et charge tous les Sens et Images des Mots détectés, à chaque lecture ou écriture d'un brouillon ; passer à une requête `forme_cle in (…)` si un brouillon de centaines de paires devient lent.
  evidence: Revue de la story 5.2 partie 1 (BH-5), 2026-12-08 ; acceptable pour quelques dizaines de paires.
- source_spec: `docs/realisation/spec-5-2-2-verifier-les-paires-cote-front.md`
  summary: Vérification manuelle de la story 5.2 partie 2 : sur un vrai Import dans l'application lancée, corriger un Mot, choisir un Sens, créer un Sens, écarter une paire puis l'annuler, et relire le brouillon.
  evidence: Implémentation du 2026-12-08 : tests Vitest et build verts, mais aucun parcours connecté (Keycloak) n'a été mené par l'agent. Renvoyé à la démo de fin de l'Epic 5.
- source_spec: `docs/realisation/spec-5-2-2-verifier-les-paires-cote-front.md`
  summary: Carte de vérification : pour un Mot à un seul Sens, une fois un « Nouveau sens » choisi, rien ne permet de revenir au Sens existant (les puces ne s'affichent qu'à partir de deux Sens) ; afficher la puce du Sens unique quand un nouveau Sens est choisi.
  evidence: Revue de la story 5.2 partie 2 (BH-11), 2026-12-08.
- source_spec: `docs/realisation/spec-5-3-1-completer-en-lot-cote-back.md`
  summary: Story 5.3 partie 2 (front) : Case de sélection sur chaque Carte de vérification, Maj+clic pour une plage, « Tout sélectionner » (`Selection`, `app-case-selection`) ; Barre d'actions en lot (`app-barre-actions-lot`) avec Album (recherche), Module, Thème (Champ à étiquettes, ajout et retrait), Sections (ajout et retrait), type d'image, source et licence (Sélecteur de licence) via `completerPairesImport` ; valeurs visibles sur la carte ; carte « Album d'origine requis » (`albumRequis`) ; Écarter en lot (`ecarterPairesImport`) avec Bandeau « Annuler » sans minuterie (`{ lot: true }`, UX-DR-13) ; traduire dans `message-erreur.ts` les codes ajoutés par la partie 1 : `importation.source_invalide`, `importation.album_introuvable`, `importation.module_introuvable`, `importation.theme_introuvable`.
  evidence: Découpage de la story 5.3 décidé par Paul le 2026-12-08 (1a).
  status: fait (`docs/realisation/spec-5-3-2-completer-en-lot-cote-front.md`).
- source_spec: `docs/realisation/spec-5-3-1-completer-en-lot-cote-back.md`
  summary: Validation (5.4) : un Album, un Module ou un Thème supprimé après avoir été donné à une paire reste dans le brouillon par son UUID (aucune clé étrangère, aucun observateur de `ThemeSupprime` ni `ModuleSupprime` dans `importation`, un Thème porté seulement par un brouillon ne compte pas pour `UtilisationThemes`) ; la lecture l'ignore déjà (Album ou Module nul, `albumRequis` recalculé, Thème omis), la validation doit relire les référentiels (verrous partagés `moduleVerrouille`, `themesVerrouilles`) et ignorer ou refuser ces valeurs.
  evidence: Implémentation de la story 5.3 partie 1, 2026-12-08.
  status: fait (`docs/realisation/spec-5-4-1-valider-l-import-cote-back.md` : Module et Thèmes relus en verrou partagé et ignorés s'ils ont disparu ; Album relu par la vérification, `album_requis` s'il manque ; les Albums ne se suppriment pas, d'où aucun verrou).
- source_spec: `docs/realisation/spec-5-3-2-completer-en-lot-cote-front.md`
  summary: Vérification manuelle de la story 5.3 partie 2 : sur un vrai Import dans l'application lancée, plage par Maj+clic, Album et Module (et création d'Album dans le panneau), Thème, type « image d'album » sans Album (carte « Album d'origine requis »), Écarter en lot puis Annuler.
  evidence: Implémentation du 2026-12-09 : tests Vitest et build verts, mais aucun parcours connecté (Keycloak) n'a été mené par l'agent. Renvoyé à la démo de fin de l'Epic 5.
- source_spec: `docs/realisation/spec-5-4-1-valider-l-import-cote-back.md`
  summary: Story 5.4 partie 2 (front) : bouton « Valider » désactivé tant qu'une carte bloque (mot manquant, Sens à choisir, Album d'origine requis) ; choix facultatif d'une Préparation (`DialogueChoixPreparation`) ; validation paire par paire (`validerPaireImport`) avec progression ; carte signalée quand le Mot existait déjà (`motExistant`) ou quand l'Image n'a pas été liée à la Préparation (`non_liee`, « déjà illustré dans la préparation ») ; Bandeau d'erreur « Réessayer » pour les paires restantes, paires créées gardées ; fin vers la Banque sur Mes mots ; brouillon `valide` au rechargement (plus de Zone de dépôt ni de vérification modifiable) et 409 `importation.brouillon_clos` traité ; codes `importation.paire_bloquante` (raison lue dans le champ `raison` du problème : `mot_manquant`, `mot_invalide`, `sens_a_choisir`, `album_requis`, `ecartee`), `importation.paire_validee` et `importation.paire_modifiee` traduits ; paires validées exclues de la sélection et des corrections.
  evidence: Découpage de la story 5.4 décidé par Paul le 2026-12-09 (1a).
  status: fait (`docs/realisation/spec-5-4-2-valider-l-import-cote-front.md`).
- source_spec: `docs/realisation/spec-5-4-2-valider-l-import-cote-front.md`
  summary: Vérification manuelle de la story 5.4 partie 2 : dans l'application lancée, sur un vrai Import, valider avec une Préparation, suivre la progression, couper le réseau puis « Réessayer », ouvrir Mes mots et filtrer les Images importées.
  evidence: Implémentation du 2026-12-09 : tests Vitest et build verts, mais aucun parcours connecté (Keycloak) n'a été mené par l'agent. Renvoyé à la démo de fin de l'Epic 5.
- source_spec: `docs/realisation/spec-5-4-2-valider-l-import-cote-front.md`
  summary: Récapitulatif de l'Import : « dont n rattachées à un Mot existant » et « n non liées à la préparation » ne sont connus que pour les paires validées pendant la visite (`ImportPaireDto` ne porte ni `motExistant` ni le sort du lien) ; dès qu'une Image existait avant la visite (rechargement, paire validée ailleurs), ces deux lignes sont masquées et seul « n images créées dans Mes mots » s'affiche. Exposer ces deux informations sur la paire si la démo le demande.
  evidence: Implémentation de la story 5.4 partie 2, 2026-12-09.
- source_spec: `docs/realisation/spec-5-4-1-valider-l-import-cote-back.md`
  summary: Abandon (5.5) : poser `clos_le = now()` en même temps que `etat = 'abandonne'` (sinon la purge ne l'efface jamais), et envisager la contrainte `(etat = 'en_cours') = (clos_le is null)` ; traiter aussi le brouillon dont toutes les paires sont écartées sans aucune Image.
  evidence: Revue de la story 5.4 partie 1 (BH-7, ECH-5), 2026-12-09.
  status: fait (`docs/realisation/spec-5-5-reprendre-un-import-interrompu.md` : `POST /imports/{id}/abandon` pose `etat = 'abandonne'` et `clos_le = now()` dans la même requête SQL ; « Toutes les paires sont écartées. » propose « Abandonner l'import » ; la contrainte `(etat = 'en_cours') = (clos_le is null)` n'est pas ajoutée).
- source_spec: `docs/realisation/spec-5-5-reprendre-un-import-interrompu.md`
  summary: Vérification manuelle de la story 5.5 : dans l'application lancée, interrompre un Import, revenir à l'accueil (Carte « Import en cours »), « Reprendre », puis « Abandonner l'import » et lire l'annonce ; avec un compte sans Image, Encart Import à l'accueil et lien « Importer des fichiers » de la Banque.
  evidence: Implémentation du 2026-12-09 : `./mvnw verify`, tests Vitest et build verts, mais aucun parcours connecté (Keycloak) n'a été mené par l'agent. Renvoyé à la démo de fin de l'Epic 5.
