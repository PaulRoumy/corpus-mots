-- Image créée par la validation d'une paire d'Import (FR-25, AD-11, story 5.4) : import_paire_id désigne la paire
-- d'importation par son UUID, sans clé étrangère (AD-1, AD-22) ; il reste après la purge du brouillon. Unique : une
-- paire ne crée jamais qu'une Image, même rejouée ou validée deux fois en même temps (idempotence). NULL pour toute
-- Image créée autrement.
ALTER TABLE image ADD COLUMN import_paire_id uuid;

CREATE UNIQUE INDEX image_import_paire_unique ON image (import_paire_id) WHERE import_paire_id IS NOT NULL;
