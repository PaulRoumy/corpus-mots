-- Un seul brouillon d'Import en cours par enseignant (FR-25, story 5.5) : « Nouvel import » rouvre le brouillon ouvert
-- au lieu d'en créer un de plus. Les brouillons en cours en surnombre (créés avant cette règle) passent d'abord à
-- abandonne, clos maintenant, sauf le plus récemment modifié de chaque enseignant ; la purge quotidienne les effacera
-- dans 30 jours, sans toucher aux Images déjà validées.
UPDATE import_brouillon b
SET etat = 'abandonne', clos_le = now()
WHERE b.etat = 'en_cours'
  AND EXISTS (
      SELECT 1 FROM import_brouillon autre
      WHERE autre.proprietaire_id = b.proprietaire_id
        AND autre.etat = 'en_cours'
        AND (autre.modifie_le, autre.id) > (b.modifie_le, b.id)
  );

CREATE UNIQUE INDEX import_brouillon_un_en_cours ON import_brouillon (proprietaire_id) WHERE etat = 'en_cours';
