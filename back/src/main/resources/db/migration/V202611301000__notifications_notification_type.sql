-- Story 3.6 : type image_supprimee, Notification d'un collègue dont le propriétaire a supprimé une Image qu'il utilise
-- (passage à abandonnee). V202611271000 n'est pas modifiée (AD-22) : la contrainte est remplacée.
ALTER TABLE notification DROP CONSTRAINT notification_type_valide;
ALTER TABLE notification ADD CONSTRAINT notification_type_valide CHECK (type IN ('image_retiree', 'image_supprimee'));
