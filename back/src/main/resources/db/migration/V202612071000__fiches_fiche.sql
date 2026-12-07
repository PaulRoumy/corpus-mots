-- Historique des Fiches exportées (FR-29, story 4.7), écrit uniquement par fiches.service après chaque export Word ou
-- PowerPoint réussi : la source et les réglages, jamais le fichier généré ni les Mots retirés (AD-12). enseignant_id
-- (comptes), preparation_id (preparations), theme_id (referentiels) et image_ids (vocabulaire) sont des UUID d'autres
-- modules, sans clé étrangère (AD-1, AD-22). source_libelle est un instantané pris à l'export (nom de la Préparation,
-- nom du Thème filtré, ou nul). source_disponible passe à faux quand la Préparation ou le Thème filtré est supprimé,
-- dans la transaction de la suppression (AD-15). exportee_le est la date du dernier export identique, prise à
-- l'horloge (clock_timestamp) et non au début de la transaction, pour que l'ordre de l'historique suive celui des
-- enregistrements.
CREATE TABLE fiche (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    enseignant_id uuid NOT NULL,
    source_type text NOT NULL,
    preparation_id uuid,
    provenance text,
    theme_id uuid,
    section text,
    categorie text,
    image_ids uuid[],
    source_libelle text,
    source_disponible boolean NOT NULL DEFAULT true,
    modele text NOT NULL,
    ecritures text[] NOT NULL,
    afficher_article boolean NOT NULL,
    tri text NOT NULL,
    cartes_par_page integer NOT NULL,
    titre text NOT NULL,
    consigne text NOT NULL DEFAULT '',
    exportee_le timestamptz NOT NULL DEFAULT clock_timestamp(),
    CONSTRAINT fiche_source_type_valide CHECK (source_type IN ('preparation', 'filtres', 'selection')),
    CONSTRAINT fiche_source_coherente CHECK (
        (source_type = 'preparation' AND preparation_id IS NOT NULL AND provenance IS NULL AND theme_id IS NULL
            AND section IS NULL AND categorie IS NULL AND image_ids IS NULL)
        OR (source_type = 'filtres' AND preparation_id IS NULL AND provenance IS NOT NULL AND image_ids IS NULL)
        OR (source_type = 'selection' AND preparation_id IS NULL AND provenance IS NULL AND theme_id IS NULL
            AND section IS NULL AND categorie IS NULL AND image_ids IS NOT NULL AND cardinality(image_ids) > 0)
    ),
    CONSTRAINT fiche_provenance_valide CHECK (provenance IN ('mes-mots', 'banque', 'tout')),
    CONSTRAINT fiche_section_valide CHECK (section IN ('ps', 'ms', 'gs')),
    CONSTRAINT fiche_categorie_valide CHECK (categorie IN ('nom', 'verbe', 'adjectif', 'adverbe', 'autre')),
    CONSTRAINT fiche_modele_valide CHECK (modele IN ('cartes', 'liste', 'activite', 'planche')),
    CONSTRAINT fiche_ecritures_valides CHECK (ecritures <@ ARRAY['capitales', 'script', 'cursive', 'arial']::text[]),
    CONSTRAINT fiche_tri_valide CHECK (tri IN ('saisie', 'alphabetique', 'categorie')),
    CONSTRAINT fiche_cartes_par_page_valide CHECK (cartes_par_page IN (1, 2, 4, 6, 8)),
    CONSTRAINT fiche_titre_longueur CHECK (char_length(titre) <= 200),
    CONSTRAINT fiche_consigne_longueur CHECK (char_length(consigne) <= 200)
);

-- Historique de l'enseignant (les plus récentes d'abord) et dernière Fiche (doublon d'export).
CREATE INDEX fiche_enseignant_recentes ON fiche (enseignant_id, exportee_le DESC, id DESC);
-- Suppression d'une Préparation ou d'un Thème : Fiches dont la source devient indisponible.
CREATE INDEX fiche_preparation ON fiche (preparation_id);
CREATE INDEX fiche_theme ON fiche (theme_id);
