-- Article du Mot (story 4.2, FR-28) : article initial de la saisie, retiré par Lexique.normaliser et gardé ici, en
-- minuscules, apostrophe unifiée. Écrit seulement par Lexique (AD-19) : à la création, ou à la première saisie qui en
-- porte un si le Mot n'en avait pas ; jamais remplacé ensuite. Pas de reprise : les Mots existants commencent sans
-- article et reçoivent celui de la prochaine saisie qui en porte un.
ALTER TABLE mot ADD COLUMN article text;

ALTER TABLE mot ADD CONSTRAINT mot_article_valide
    CHECK (article IN ('le', 'la', 'l''', 'les', 'un', 'une', 'des'));
