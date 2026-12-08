-- Vérification des paires d'un brouillon d'Import (FR-24, AD-11, story 5.2) : chaque paire peut être écartée, porte
-- son type d'Image (AD-8, « inconnu » par défaut ; changé en lot par la story 5.3) et son Sens choisi explicitement :
-- un Sens existant du Mot (sens_id, UUID de vocabulaire sans clé étrangère, AD-1, AD-22), ou un nouveau Sens (libellé
-- et catégorie), créé seulement à la validation (AD-19). Aucun des deux : Sens unique du Mot pris d'office, ou Sens
-- « à compléter » pour un Mot nouveau.
ALTER TABLE import_paire
    ADD COLUMN ecartee boolean NOT NULL DEFAULT false,
    ADD COLUMN type_image text NOT NULL DEFAULT 'inconnu',
    ADD COLUMN sens_id uuid,
    ADD COLUMN nouveau_sens_libelle text,
    ADD COLUMN nouveau_sens_categorie text,
    ADD CONSTRAINT import_paire_type_image_valide
        CHECK (type_image IN ('image_album', 'image_libre', 'photo_personnelle', 'inconnu')),
    ADD CONSTRAINT import_paire_nouveau_sens_complet
        CHECK ((nouveau_sens_libelle IS NULL) = (nouveau_sens_categorie IS NULL)),
    ADD CONSTRAINT import_paire_nouveau_sens_valide CHECK (
        nouveau_sens_libelle IS NULL
        OR (char_length(nouveau_sens_libelle) BETWEEN 1 AND 40
            AND nouveau_sens_categorie IN ('nom', 'verbe', 'adjectif', 'adverbe', 'autre'))
    ),
    ADD CONSTRAINT import_paire_un_seul_sens CHECK (sens_id IS NULL OR nouveau_sens_libelle IS NULL);
