-- Brouillon d'Import (FR-23, AD-11, story 5.1) : les fichiers .docx et .pptx déposés par un enseignant et les paires
-- image + mot qu'en a extraites importation.service, octets déjà réduits par vocabulaire.service.ReductionImages. Rien
-- n'est créé dans vocabulaire avant la validation (story 5.4). proprietaire_id (comptes) est un UUID d'un autre module,
-- sans clé étrangère (AD-1, AD-22) ; les clés étrangères restent internes au module, en cascade pour la purge.
-- Un fichier en problème (format ancien, illisible) est gardé, sans paire, pour sa carte de problème. empreinte est le
-- SHA-256 (hexadécimal) des octets d'origine de l'image : une image répétée n'est gardée qu'une fois par brouillon.
CREATE TABLE import_brouillon (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    proprietaire_id uuid NOT NULL,
    etat text NOT NULL DEFAULT 'en_cours',
    cree_le timestamptz NOT NULL DEFAULT now(),
    modifie_le timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT import_brouillon_etat_valide CHECK (etat IN ('en_cours', 'valide', 'abandonne'))
);

-- Brouillons d'un enseignant (lecture, reprise, purge à la suppression du compte).
CREATE INDEX import_brouillon_proprietaire ON import_brouillon (proprietaire_id);

CREATE TABLE import_fichier (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    brouillon_id uuid NOT NULL REFERENCES import_brouillon (id) ON DELETE CASCADE,
    nom text NOT NULL,
    ordre integer NOT NULL,
    statut text NOT NULL,
    code_probleme text,
    images_ignorees integer NOT NULL DEFAULT 0,
    CONSTRAINT import_fichier_ordre_unique UNIQUE (brouillon_id, ordre),
    CONSTRAINT import_fichier_nom_valide CHECK (char_length(nom) BETWEEN 1 AND 255),
    CONSTRAINT import_fichier_statut_valide CHECK (statut IN ('extrait', 'probleme')),
    CONSTRAINT import_fichier_code_probleme_valide CHECK (
        (statut = 'extrait' AND code_probleme IS NULL)
        OR (statut = 'probleme'
            AND code_probleme IN ('importation.format_ancien', 'importation.fichier_illisible'))
    ),
    CONSTRAINT import_fichier_images_ignorees_valide CHECK (images_ignorees >= 0)
);

CREATE TABLE import_paire (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    fichier_id uuid NOT NULL REFERENCES import_fichier (id) ON DELETE CASCADE,
    ordre integer NOT NULL,
    mot_propose text NOT NULL DEFAULT '',
    octets bytea NOT NULL,
    miniature bytea NOT NULL,
    type_mime text NOT NULL,
    largeur integer NOT NULL,
    hauteur integer NOT NULL,
    empreinte text NOT NULL,
    CONSTRAINT import_paire_ordre_unique UNIQUE (fichier_id, ordre),
    CONSTRAINT import_paire_mot_propose_longueur CHECK (char_length(mot_propose) <= 200),
    CONSTRAINT import_paire_type_mime_valide CHECK (type_mime IN ('image/jpeg', 'image/png')),
    CONSTRAINT import_paire_dimensions_valides CHECK (largeur > 0 AND hauteur > 0),
    CONSTRAINT import_paire_empreinte_valide CHECK (empreinte ~ '^[0-9a-f]{64}$')
);
