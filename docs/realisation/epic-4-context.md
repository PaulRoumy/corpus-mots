# Epic 4 Context: Générer des fiches et les exporter en Word et PowerPoint

<!-- Compiled from planning artifacts. Edit freely. Regenerate with compile-epic-context if planning docs change. -->

## Goal

Faire passer l'enseignant de sa liste de mots au support de classe sans rien remonter : il génère une Fiche depuis une Préparation, un Module, un filtre ou une sélection faite dans la Banque. Il choisit un Modèle (cartes, liste illustrée, planche de catégorisation, fiche d'activité) et une ou plusieurs Écritures. Il vérifie un Aperçu fidèle à l'export, crédits compris, puis exporte en .docx (imprimer) et en .pptx (projeter), tous deux éditables. Depuis l'historique, il refait une Fiche en un clic. L'epic remplit le module `fiches` (squelette vide côté back, page « Fiches » réduite à un État vide côté front). Les Fiches sont le seul support que voient les enfants et l'ATSEM : elles suivent leurs propres règles, pas celles de l'interface. **Deux préalables restent ouverts** et doivent être tranchés par Paul avant les stories concernées : les polices des Fiches (Q-5) et le texte exact d'attribution ARASAAC (Q-2). Voir Cross-Story Dependencies.

## Stories

- Story 4.1 : Générer une Fiche de cartes depuis une Préparation
- Story 4.2 : Écritures combinables
- Story 4.3 : Exporter une Fiche en Word, avec les crédits
- Story 4.4 : Exporter une Fiche en PowerPoint pour projeter
- Story 4.5 : Modèles liste illustrée, planche de catégorisation et fiche d'activité
- Story 4.6 : Fiche thématique par filtre et depuis la Banque
- Story 4.7 : Historique des Fiches et « Refaire » en un clic

## Requirements & Constraints

- **Sources** : Préparation (titre prérempli avec celui de l'Album, modèle « cartes », 4 cartes par page A4), Module (seuls ses Mots), Fiche thématique par filtres (Thème, Section, catégorie grammaticale, provenance), sélection de la Banque (« Créer une fiche avec cette sélection » dans la Barre d'actions en lot). Désélectionner un Mot le retire de la Fiche, pas de la Préparation.
- **Réglages** : tri (alphabétique, ordre de saisie, catégorie grammaticale), cartes par page (1, 2, 4, 6, 8), titre, consigne (fiche d'activité seulement). Chaque changement met l'Aperçu à jour. Une nouvelle Fiche reprend les réglages de la dernière.
- **Modèles** : cartes (une Image grande par carte, le Mot dessous) ; liste illustrée (plusieurs Mots par page) ; planche de catégorisation (plusieurs Images par Sens quand il en existe de `proposable` ou liées) ; fiche d'activité (Images et Mots à côté d'une zone de consigne libre, modifiable dans Word).
- **Écritures** : puces capitales, script, cursive, Arial, sans texte. Affichées sous chaque Image dans cet ordre. « Sans texte » désélectionne les autres et les bloque tant qu'il reste actif. « Afficher l'article » est désactivé par défaut ; activé, il montre l'article ou le genre enregistré du Mot.
- **Polices** : l'Aperçu et l'export utilisent les mêmes polices, et l'Aperçu n'utilise jamais une police de repli à la place. La licence des polices doit permettre de les intégrer aux exports : une police non intégrée s'affiche mal sur un autre poste.
- **Export** : .docx et .pptx éditables (textes et images modifiables). En PowerPoint, le modèle cartes donne une carte par diapositive, les autres modèles une page par diapositive. Une Fiche de 30 Mots s'exporte en moins de 10 s, avec une progression affichée. En cas d'échec : Bandeau d'erreur avec « Réessayer », réglages conservés.
- **Crédits** : ajoutés automatiquement à partir des Cartes d'identité. Ils comprennent les mentions exigées par chaque licence (pour ARASAAC : auteur, ARASAAC, Gobierno de Aragón, licence), ainsi que le titre et l'auteur de l'Album de chaque image d'album (droits d'auteur : jamais d'image d'album sans sa référence, export compris). Ils figurent en pied de page en Word, sur une diapositive finale en PowerPoint, et dans l'Aperçu. Ils citent le champ `auteur`, jamais le nom du propriétaire.
- **Visibilité** : une Fiche de Préparation montre les Images retirées de la Banque (encore `consultable` par leur lien) ; une Image `supprimee` devient un cadre vide légendé « image supprimée », signalé dans la réponse. Une Fiche par filtre ne contient que des Images `proposable`, de tous les Albums, jamais une Image non versée d'un collègue (test obligatoire). Les Fiches déjà exportées ne changent pas quand une Image est retirée.
- **Sélection vide ou filtre sans résultat** : « Aucune image » (avec « Effacer les filtres » pour un filtre) et export désactivé.
- **Historique** : à chaque export réussi, enregistrer les réglages (modèle, Écritures, article, tri, cartes par page, titre, consigne) et la source (Préparation, Module, filtres ou sélection), jamais le fichier.
- **Commun** : accessibilité AA, vouvoiement, ni émoji ni point d'exclamation, chaque nouveau `code` d'erreur traduit dans `MESSAGES_PAR_CODE`.

## Technical Decisions

- **Module `fiches`** : il dépend de `preparations`, `vocabulaire` et `referentiels`, par leur couche `service` seulement (graphe figé par ArchUnit). Il référence ses sources par UUID, sans clé étrangère vers les autres modules. Il est purgé par `comptes` à la suppression d'un compte.
- **AD-12, Fiches régénérées** : `fiches` stocke les réglages et la source, jamais le .docx ni le .pptx. Le fichier est généré à la demande par Apache POI (version dans `back/pom.xml`), en une requête synchrone. **Un seul composant de crédits** sert aux deux formats et à l'Aperçu.
- **Visibilité** : elle se décide uniquement par `VisibiliteImages` (`consultable` pour une Fiche de Préparation, `proposable` pour une Fiche par filtre ou par sélection). Aucun filtrage d'Images dans `fiches` ni dans le front. Les octets ne sortent de `vocabulaire` que par `FichiersImages.lire(imageId, enseignantId, usage)`. Seuls des `record` `…Vue` et `…Commande` franchissent les frontières entre modules.
- **Source supprimée** : `fiches` observe `PreparationSupprimee` (événement existant de `preparations`) avec `@Observes` synchrone et marque `source_disponible = false` dans la transaction de l'émetteur. Jamais `@ObservesAsync`, `REQUIRES_NEW` ni `AFTER_*`.
- **Auteur (AD-20)** : les crédits citent `auteur` de la Carte d'identité. Pour un pictogramme ARASAAC, `vocabulaire` pose aujourd'hui l'auteur « Sergio Palao, propriété du Gouvernement d'Aragon » et la source « ARASAAC (https://arasaac.org), pictogramme n° N ». Ces textes sont provisoires tant que Q-2 n'est pas tranché.
- **Filtres de Fiche thématique** : ils reprennent les paramètres et la sémantique de la Banque, y compris le filtre Album élargi (album d'origine ou lien de l'enseignant). `barre-filtres.ts` (≈ 773 lignes) est à découper au moment de le réutiliser.
- **Téléchargement côté front** : par le client généré, en `blob`. `codeErreur` ne lit qu'un corps JSON déjà décodé : il faut lire le `code` RFC 9457 d'une réponse `Blob` avant `messageErreur` (point reporté exprès à cet epic).
- **Front** : `src/app/fiches/` est déjà chargé en différé. Le paquet initial a regagné de la marge (≈ 511 kB pour un budget de 600 kB, mesuré à la fin de l'Epic 3) : charger aussi à part les polices propres aux Fiches. Aucune police servie par un CDN. La pile cursive actuelle de l'interface (`'Segoe Script', 'Playwrite FR Moderne', cursive`, Playwrite auto-hébergée par `@fontsource`) n'est pas une police de Fiche validée.
- **REST et migrations** : noms de DTO uniques dans tout le back, et toute représentation d'Image porte `id`, `proprietaireId`, `etat`, `aRemplacer`, `reutilisable`. Migrations `V<AAAAMMJJHHMM>__fiches_<objet>.sql`. Régénérer et versionner `front/openapi/` après tout changement de contrat.

## UX & Interaction Patterns

- **UX-DR-33, rubrique Fiches** : historique en Lignes de 56 px (titre, modèle, source, date, bouton tonal « Refaire ») et bouton « Fiche thématique » ; sans Fiche, l'État vide propose « Fiche thématique ». La Génération de Fiche place les Réglages à gauche (titre, consigne, filtres, modèle, Écritures en puces, « Afficher l'article », tri, cartes par page) et l'Aperçu à droite, mis à jour à chaque changement. Elle s'ouvre depuis la Préparation (« Générer une fiche »), depuis Fiches (« Fiche thématique », « Refaire ») ou depuis la Banque (sélection). « Refaire » rouvre la même source et les mêmes réglages, et l'enseignant peut changer un filtre avant d'exporter.
- **UX-DR-34, Aperçu et rendu** : page blanche (`page-export`) fidèle à l'export, dans la police de l'export. Image grande et seule, peu de texte, aucun décor ; couleur autorisée. Crédits et référence d'Album visibles en lecture seule : pied de page (Word) et vignette de la diapositive finale (PowerPoint). Les jetons de l'interface (couleurs, Nunito, cursive de l'interface) ne s'appliquent pas aux Fiches : c'est un document, pas de l'interface.
- Puces d'Écriture : même composant que les puces de filtre (32 px, `secondary-container` sélectionnée). Squelette de liste pour l'historique, progression pendant l'export, Bandeau d'erreur en cas d'échec.

## Cross-Story Dependencies

- **Préalable Q-5, polices des Fiches (ouvert)** : cursive scolaire, script et capitales restent à choisir, avec une licence qui permet l'intégration aux exports. Segoe Script est provisoire, avec un repli sur Playwrite FR Moderne (OFL). La décision revient à Paul « avant le développement des exports » : elle bloque 4.2 (critère « mêmes polices »), 4.3 et 4.4, et conditionne l'Aperçu de 4.1. Aucune rétrospective ni aucune entrée de `deferred-work.md` ne l'a tranchée. Décision provisoire de Paul (2026-12-01, story 4.1, choix 1b) : l'Aperçu utilise une police script sous licence OFL servie par l'application (Andika), derrière un jeton `--cm-police-fiche-script`, à remplacer quand Q-5 sera tranchée ; Q-5 reste bloquante pour 4.2.
- **Préalable Q-2, attribution ARASAAC (ouvert)** : il reste à confirmer le texte exact d'attribution, la portée de la clause SA (partage à l'identique) sur les Fiches exportées, les licences Sclera et Mulberry, et le cas Pixabay. Q-2 est donné comme bloquant avant les crédits (4.3, 4.4, Aperçu de 4.1). La story 2.4 a avancé sans le trancher, avec des textes provisoires ; un cache ARASAAC attend aussi Q-2.
- 4.1 pose le service de génération et l'Aperçu. 4.2 ajoute les Écritures. 4.3 crée le composant de crédits et l'export Word, que 4.4 réutilise tel quel. 4.5 étend les modèles aux deux formats. 4.6 ajoute les sources filtre et sélection. 4.7 persiste réglages et source, et observe `PreparationSupprimee`.
- **Héritage** : `VisibiliteImages`, `FichiersImages`, `aRemplacer` (`supprimee` n'est renvoyé qu'à partir de l'Epic 6, mais le cadre vide doit déjà exister), filtres et Barre d'actions en lot de la Banque (Epic 3), bouton « Générer une fiche » de l'en-tête de Préparation.
- **Rétrospective de l'Epic 3** : les actions 15 à 21 sont faites. Dès cet epic, chaque spec qui touche le front a une ligne de matrice et un test pour « panneau changé pendant la requête », « échec puis Réessayer » et « geste concurrent ». Tenir le journal des changements de spec, et faire une démo en fin d'epic.
- **Exploitation** : l'historique des Fiches est une donnée conservée nouvelle. Vérifier qu'il est bien déclaré dans la page Données personnelles (`front/src/app/compte/donnees-personnelles.ts`) et relire `deploiement/README.md` et `RESTAURATION.md`.
