---
title: 'Story 3.5, partie 2 : Notifications de « Ne plus verser » et cloche de la barre supérieure'
type: 'feature'
created: '2026-11-27'
status: 'done'
baseline_commit: '33ee573453684608311337392246c4539c48bc69'
route: 'dispatch'
review_loop_iteration: 0
context:
  - '{project-root}/docs/realisation/epic-3-context.md'
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problème :** quand une propriétaire ne verse plus une Image que des collègues utilisent (partie 1), ils ne l'apprennent qu'en ouvrant la Préparation concernée. La cloche de la barre supérieure affiche toujours « Aucune notification » (FR-33, UX-DR-7).

**Approche :**
- **Module `notifications`** (paquetages vides aujourd'hui) : table `notification` et instantané `type`, `image_id`, `mot_forme`, `sens_libelle`, `motif`, `texte_motif` (nuls ici, pour l'Epic 6), `cree_le`, `lue_le`. Jamais le fichier ni le nom de l'acteur. Seul `type` aujourd'hui : `image_retiree`.
- **Création :** `Versements.nePlusVerser`, quand l'Image passe vraiment de `versee` à `privee`, crée dans sa transaction une Notification par enseignant distinct, autre que la propriétaire, qui a un lien vers l'Image (AD-3, AD-17). Appel direct de `notifications.service`, sans événement.
- **Lecture :** `GET /notifications` renvoie les 50 plus récentes de l'enseignant courant, de la plus récente à la plus ancienne. `POST /notifications/lues` avec les identifiants affichés pose `lue_le` sur celles de l'enseignant encore non lues ; les autres identifiants sont ignorés. Ainsi une Notification arrivée entre la lecture et l'ouverture n'est pas marquée lue sans avoir été vue.
- **Cloche (front) :** chargée au démarrage de la coquille et à chaque changement de rubrique (chemin de l'URL, pas les paramètres). Pastille `error` s'il y a des non lues, `aria-label` « Notifications, N non lues ». À l'ouverture du menu, les non lues sont marquées lues et la pastille disparaît ; pendant cette ouverture, elles restent distinguées (point et texte en gras). Sans Notification : « Aucune notification ». Échec de chargement : « Les notifications n'ont pas pu être chargées. ». Les entrées ne mènent nulle part (pas de Préparation dans l'instantané).
- **Texte d'une Notification `image_retiree`** (décision de Paul) : « L'image de « chat » (animal) n'est plus dans la banque. Vos préparations l'affichent « image retirée de la banque ». », avec la date dessous (« 27 novembre »). Le Sens entre parenthèses est omis s'il vaut « à compléter ».
- Marquer lues n'est pas un geste de l'enseignant : la requête ne ferme pas le Bandeau « Annuler » d'un geste en lot.

## Boundaries & Constraints

**Toujours :** seul `vocabulaire.service` crée des Notifications ; `notifications` ne dépend que de `commun` (AD-1). Références par UUID, aucune clé étrangère vers d'autres modules (AD-22). Un enseignant ne lit et ne marque que les siennes. Textes en français, au vouvoiement, sans point d'exclamation. Régénérer et versionner `front/openapi/`.

**Jamais :** pas de Notification pour la propriétaire, pour « Annuler » (reverser), pour une Image déjà privée, ni sur un `409`. Pas d'e-mail, pas de suppression de Notification, pas de purge (suppression de compte non réalisée). Pas de `@ObservesAsync`, `REQUIRES_NEW` ni `AFTER_*`.

## I/O & Edge-Case Matrix

| Scénario | Entrée / État | Résultat attendu |
|---|---|---|
| Confirmé, plusieurs collègues | Zoé liée dans 2 Préparations, Marc dans 1, moi aussi | 2 Notifications (Zoé, Marc) `image_retiree`, `mot_forme`, `sens_libelle` de l'Image, `lue_le` nul |
| Sans collègue | Liée seulement par moi | Aucune Notification |
| `409` | Non confirmé, Zoé liée | Aucune Notification |
| Déjà privée | `confirme=true` | Aucune Notification |
| Lecture | Zoé : 2 Notifications, Marc : 1 | Zoé reçoit ses 2, la plus récente d'abord ; jamais celles de Marc |
| Marquer lues | Zoé envoie son id et celui de Marc | `204` ; la sienne lue, celle de Marc intacte ; déjà lue : `lue_le` inchangé |
| Corps invalide | Liste absente ou > 50 | `400 requete.invalide` |
| Front, non lues | 1 non lue | Pastille ; ouverture → requête « lues », pastille retirée, entrée en gras |
| Front, aucune | Liste vide | « Aucune notification », pas de requête « lues » |
| Front, Bandeau lot | Bandeau sans minuterie affiché | Ouvrir la cloche ne le ferme pas |

</frozen-after-approval>

## Code Map

- `back/src/main/resources/db/migration/V202611271000__notifications_notification.sql` (nouvelle) : table, `CHECK (type IN ('image_retiree'))`, index `(enseignant_id, cree_le DESC)` ; `id uuid DEFAULT uuidv7()` comme `V202611121010__vocabulaire_lien_image.sql`.
- `back/.../notifications/persistance/` : entité `Notification` et `NotificationRepository` sur le modèle de `vocabulaire/persistance/LienImage*`.
- `back/.../notifications/service/Notifications.java` : `notifier(NotificationCommande)` (`@Transactional` REQUIRED, type, imageId, motForme, sensLibelle, destinataires), `lister(UUID)` → `List<NotificationVue>`, `marquerLues(UUID, Collection<UUID>)`. Records `*Commande` / `*Vue` (AD-16).
- `back/.../notifications/api/NotificationsResource.java` : `@Path("/notifications")`, `listerNotifications`, `marquerNotificationsLues` (`204`), DTO `NotificationDto` et `NotificationsLuesDto` (noms uniques) ; enseignant par `commun.service.EnseignantCourant.id()`. Modèle : `referentiels/api/ThemesResource.java`.
- `back/.../vocabulaire/service/Versements.java` `nePlusVerser` (l. 85 à 103) : après `changerEtat`, destinataires par `LienImageRepository` (nouvelle `enseignantsHorsProprietaire(imageId, proprietaireId)`, `select distinct`), `Sens` et `Mot` par leurs repositories (le Sens « à compléter » a pour libellé « à compléter »). Retirer « Aucune Notification n'est encore créée » de la Javadoc de la classe.
- ArchUnit : `architecture/ReglesArchitecture.java` autorise déjà `vocabulaire → notifications` ; ne pas le modifier.
- Front :
  - `coquille/notifications.ts` (nouveau composant `app-notifications`, bouton cloche + `mat-menu`, `(menuOpened)`) remplace le bloc l. 115 à 125 de `coquille/coquille.ts` ; styles dans son propre `.scss`, pastille par jeton `error`.
  - Appels par `Api.invoke(listerNotifications)` et `marquerNotificationsLues` (fonctions générées) ; modèle : `commun/compte-courant.ts`.
  - `commun/bandeau-annuler/geste-suivant.ts` : `HttpContextToken` `HORS_GESTE` ; `bandeau-lot-interceptor.ts` l'ignore. Passé en `context` à `invoke`.
- `front/src/app/compte/donnees-personnelles.ts` l. 47 : « vos notifications » devient « les notifications reçues quand une Image que vous utilisez est retirée de la banque ». `deploiement/README.md` et `RESTAURATION.md` : relus ; la nouvelle table est dans `pg_dumpall`, rien à changer.

## Tasks & Acceptance

**Exécution :**
- [x] Back : migration, persistance, `Notifications`, ressource, branchement dans `nePlusVerser`, et tests (`NotificationsResourceTest`, lignes de la matrice dans `VersementImagesResourceTest`).
- [x] `front/openapi/` : régénérer et versionner.
- [x] Front : `HORS_GESTE` et sa spec d'intercepteur ; `app-notifications` et `notifications.spec.ts` ; coquille et sa spec ; page Données personnelles.

**Critères d'acceptation :**
- Étant donné mon Image versée que Zoé utilise, quand je ne la verse plus et confirme, alors Zoé voit à sa prochaine connexion une pastille sur la cloche, et à l'ouverture du menu la Notification, qui est alors marquée lue.

## Implementation Notes

- Paquet initial déjà à 600,03 kB à la base : la cloche `app-notifications` est chargée à part (`import()` puis `createComponent` dans `<ng-container #emplacementNotifications>` de la coquille, une fois le compte chargé) ; `@defer` et `NgComponentOutlet` dépassaient le budget. Build : 599,96 kB.
- `aria-label` accordé au singulier (« 1 non lue »). Échec de « marquer lues » silencieux : rechargées non lues au chargement suivant.
- `@QuarkusTest` contre un PostgreSQL lancé à la main (Dev Services sans pipe Podman) : `verify` complet 859 tests, 3 erreurs de délai ou de `@BeforeEach` sans lien, relancées vertes avec les tests de la story (83). Front : 1 102 tests verts.

## Spec Change Log

## Review Triage Log

Revue 1 (Blind Hunter BH, Edge Case Hunter ECH, Verification Gap VG).

- ECH-1 / ECH-6 / BH-2 (medium, patch) : après un rechargement en échec, ouvrir le menu (qui n'affiche que l'erreur) marquait lues les anciennes non lues. `ouvrir()` ne fait plus rien hors de l'état `pret`.
- ECH-2 / BH-3 (low, patch) : « Aucune notification » s'affichait avant la première réponse. Ajout de l'état « Chargement des notifications… ».
- ECH-3 / BH-4 (low, patch) : un GET en cours au moment de l'ouverture pouvait rallumer la pastille. `ouvrir()` invalide le chargement en cours.
- VG-1 (patch) : la garde `rangChargement` n'avait pas de test. Spec ajoutée (réponses dans le désordre).
- BH-9 (low, patch) : la date d'une Notification d'une autre année ressemblait à celle d'aujourd'hui. L'année s'affiche quand elle diffère de l'année en cours.
- BH-5 / BH-6 (low, patch) : la Javadoc de `Notifications` disait « jamais supprimées », contredisant la purge d'AD-18 ; le message de `400` était faux pour une liste absente ou un identifiant nul. Javadoc et message corrigés.
- VG-2 (defer) : l'échec de « marquer lues » n'a pas de test. Reporté dans `deferred-work.md`.
- ECH-4 / BH-10 (false) : la cloche créée dans un conteneur détruit. Le `@switch` de la coquille ne se redessine plus une fois le statut `compte` atteint : `CompteCourant` ne charge qu'une fois, et `mettreAJour` garde ce statut. L'emplacement ne change donc pas.
- ECH-5 / BH-7 (false pour les nuls, low rejeté pour le N+1) : les nuls de la commande sont impossibles, car son seul appelant lit des colonnes `NOT NULL`. `select uuidv7()` par destinataire est la convention du projet, pour quelques collègues au plus.
- BH-1 (false) : il n'y a pas de Bandeau « Annuler » après un « Ne plus verser » confirmé (partie 1). Reverser plus tard ne rend pas faux le retrait notifié à l'époque.
- BH-8 (low, rejeté) : le front reconnaît le Sens par défaut à son libellé. « à compléter » est réservé par `Lexique` et stocké tel quel ; le changer demanderait une migration, et la correction ajouterait un champ au contrat.
- BH-11 (low, rejeté) : des collègues désactivés reçoivent la Notification. C'est sans effet visible, et la purge de compte (AD-18) les effacera.
- BH-12 (low, rejeté) : pas de test de retour arrière transactionnel, qui garantit seulement `@Transactional` REQUIRED. La liste des types en trois endroits suit le motif des autres énumérations du back.

## Verification

**Commandes :**
- `cd back && ./mvnw verify` : tests verts, `front/openapi/` à jour.
- `cd front && npm test -- --watch=false && npm run build` : tests verts, paquet initial ≤ 600 kB (la coquille est dans le paquet initial : surveiller).

Vérification à la clôture : front `npm test` 1 107 tests verts, `npm run build` 599,96 kB. Back : `./mvnw verify` de l'implémentation (859 tests, 3 erreurs de délai ou de `@BeforeEach` sans lien, relancées vertes avec les 83 tests de la story) ; les correctifs de revue ne touchent qu'une Javadoc et un message (compilation). `front/openapi/` régénéré (`listerNotifications`, `marquerNotificationsLues`).
