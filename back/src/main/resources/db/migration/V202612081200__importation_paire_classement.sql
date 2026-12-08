-- Classement des paires d'un brouillon d'Import, complété en lot (FR-24, AD-11, story 5.3) : les valeurs que portera
-- l'Image créée à la validation (story 5.4). album_id et module_id désignent un Album et un Module de referentiels par
-- leur UUID, sans clé étrangère (AD-1, AD-22) ; le Module est indépendant de l'Album, comme sur une Image
-- (V202611131020). source : rognée, 500 caractères au plus, NULL si aucune. licence : une licence du Sélecteur de
-- licence ; la licence imposée par le type (photo, image d'album) sera posée à la validation.
ALTER TABLE import_paire
    ADD COLUMN album_id uuid,
    ADD COLUMN module_id uuid,
    ADD COLUMN source text,
    ADD COLUMN licence text,
    ADD CONSTRAINT import_paire_source_valide CHECK (source IS NULL OR char_length(source) BETWEEN 1 AND 500),
    ADD CONSTRAINT import_paire_licence_valide CHECK (licence IS NULL OR licence IN ('arasaac_cc_by_nc_sa',
        'sclera_cc_by_nc', 'mulberry_cc_by_sa', 'cc0_domaine_public', 'pixabay', 'autre_inconnue'));

-- Sections d'une paire, sur le modèle de image_section (V202611131000) ; paire_id est une clé étrangère, à l'intérieur
-- du module, supprimée avec la paire.
CREATE TABLE import_paire_section (
    paire_id uuid NOT NULL REFERENCES import_paire (id) ON DELETE CASCADE,
    section text NOT NULL,
    CONSTRAINT import_paire_section_valide CHECK (section IN ('ps', 'ms', 'gs')),
    PRIMARY KEY (paire_id, section)
);

-- Thèmes d'une paire, sur le modèle de image_theme (V202611131010) : theme_id désigne un Thème de referentiels par son
-- UUID, sans clé étrangère (AD-1, AD-22).
CREATE TABLE import_paire_theme (
    paire_id uuid NOT NULL REFERENCES import_paire (id) ON DELETE CASCADE,
    theme_id uuid NOT NULL,
    PRIMARY KEY (paire_id, theme_id)
);

-- Paires qui portent un Thème (Thème supprimé, validation de la story 5.4), sans parcourir toutes les paires.
CREATE INDEX import_paire_theme_theme_idx ON import_paire_theme (theme_id);
