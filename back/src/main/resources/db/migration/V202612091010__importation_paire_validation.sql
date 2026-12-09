-- Validation d'un brouillon d'Import (FR-25, AD-11, story 5.4). image_id : Image créée par la validation de la paire,
-- UUID de vocabulaire sans clé étrangère (AD-1, AD-22) ; NULL tant que la paire n'est pas validée. mot_existant : le Mot
-- existait déjà au moment de la validation, rendu tel quel au rejeu ; NULL avant la validation. clos_le : date du
-- passage du brouillon à valide (ou à abandonne, story 5.5), NULL tant qu'il est en cours ; la purge quotidienne
-- efface les brouillons clos depuis plus de 30 jours, avec leurs fichiers et paires (cascade), sans toucher aux Images.
ALTER TABLE import_paire
    ADD COLUMN image_id uuid,
    ADD COLUMN mot_existant boolean;

ALTER TABLE import_brouillon ADD COLUMN clos_le timestamptz;

-- Brouillons à purger, sans parcourir les brouillons en cours.
CREATE INDEX import_brouillon_clos_le ON import_brouillon (clos_le) WHERE clos_le IS NOT NULL;
