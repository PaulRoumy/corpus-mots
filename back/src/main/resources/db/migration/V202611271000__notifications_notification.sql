-- Notifications d'un enseignant (FR-33), écrites uniquement par notifications.service à la demande de
-- vocabulaire.service, dans la transaction de la transition d'Image (AD-3, AD-17). enseignant_id (comptes) et image_id
-- (vocabulaire) sont des UUID d'autres modules, sans clé étrangère (AD-1, AD-22). mot_forme et sens_libelle sont un
-- instantané pris à la création : jamais le fichier ni le nom de l'acteur. motif et texte_motif restent nuls jusqu'au
-- retrait par l'administrateur (Epic 6). lue_le est nul tant que la Notification n'a pas été affichée.
CREATE TABLE notification (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    enseignant_id uuid NOT NULL,
    type text NOT NULL,
    image_id uuid NOT NULL,
    mot_forme text NOT NULL,
    sens_libelle text NOT NULL,
    motif text,
    texte_motif text,
    cree_le timestamptz NOT NULL DEFAULT now(),
    lue_le timestamptz,
    CONSTRAINT notification_type_valide CHECK (type IN ('image_retiree'))
);

CREATE INDEX notification_enseignant_recentes ON notification (enseignant_id, cree_le DESC);
