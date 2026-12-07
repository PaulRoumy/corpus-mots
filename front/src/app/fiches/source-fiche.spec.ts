import {
  libelleDateFiche,
  libelleModele,
  libelleSource,
  parametresSource,
  SANS_TITRE,
  titreFiche,
} from './source-fiche';

const PREPARATION = '0190f0a0-0000-7000-8000-00000000d001';
const THEME = '0190f0a0-0000-7000-8000-0000000c0001';
const IMAGES = ['0190f0a0-0000-7000-8000-00000000a003', '0190f0a0-0000-7000-8000-00000000a001'];

describe('parametresSource', () => {
  it('Préparation : `preparation`', () => {
    expect(
      parametresSource({ type: 'preparation', preparationId: PREPARATION, libelle: 'Loup' }),
    ).toEqual({ preparation: PREPARATION });
  });

  it('Filtres : `source=thematique`, la provenance et les seuls filtres posés', () => {
    expect(
      parametresSource({
        type: 'filtres',
        libelle: 'automne',
        filtres: { provenance: 'mes-mots', section: 'gs', themeId: THEME, categorie: null },
      }),
    ).toEqual({ source: 'thematique', provenance: 'mes-mots', section: 'gs', themeId: THEME });
    expect(parametresSource({ type: 'filtres', filtres: { provenance: 'tout' } })).toEqual({
      source: 'thematique',
      provenance: 'tout',
    });
  });

  it('Source inutilisable : `null`', () => {
    expect(parametresSource({ type: 'preparation', preparationId: null })).toBeNull();
    expect(parametresSource({ type: 'selection', imageIds: [] })).toBeNull();
    expect(parametresSource({ type: 'selection' })).toBeNull();
  });

  it('Sélection : `images`, dans l’ordre de la sélection', () => {
    expect(parametresSource({ type: 'selection', imageIds: IMAGES })).toEqual({
      images: IMAGES.join(','),
    });
  });
});

describe('libelleSource', () => {
  it('Préparation « Loup »', () => {
    expect(
      libelleSource({ type: 'preparation', preparationId: PREPARATION, libelle: 'Loup' }),
    ).toBe('Préparation « Loup »');
  });

  it('Fiche thématique : Thème, Section, catégorie, provenance sauf « Tout »', () => {
    expect(
      libelleSource({
        type: 'filtres',
        libelle: 'automne',
        filtres: { provenance: 'tout', themeId: THEME, section: 'gs' },
      }),
    ).toBe('Fiche thématique : automne, GS');
    expect(
      libelleSource({
        type: 'filtres',
        libelle: 'automne',
        filtres: { provenance: 'mes-mots', themeId: THEME, section: 'ms', categorie: 'verbe' },
      }),
    ).toBe('Fiche thématique : automne, MS, verbe, Mes mots');
    expect(
      libelleSource({
        type: 'filtres',
        libelle: 'automne',
        filtres: { provenance: 'tout', themeId: THEME, categorie: 'inconnue' as 'nom' },
      }),
    ).toBe('Fiche thématique : automne');
    expect(libelleSource({ type: 'filtres', filtres: { provenance: 'banque' } })).toBe(
      "Fiche thématique : Banque de l'école",
    );
    expect(libelleSource({ type: 'filtres', filtres: { provenance: 'tout' } })).toBe(
      'Fiche thématique',
    );
  });

  it('Sélection de 12 images, de 1 image', () => {
    expect(
      libelleSource({ type: 'selection', imageIds: Array.from({ length: 12 }, () => 'x') }),
    ).toBe('Sélection de 12 images');
    expect(libelleSource({ type: 'selection', imageIds: ['x'] })).toBe('Sélection de 1 image');
  });
});

describe('Titre, Modèle et date', () => {
  it('Titre vide : « Sans titre »', () => {
    expect(titreFiche({ titre: '' })).toBe(SANS_TITRE);
    expect(SANS_TITRE).toBe('Sans titre');
    expect(titreFiche({ titre: 'Loup' })).toBe('Loup');
  });

  it('Modèle : libellés des puces', () => {
    expect(libelleModele('cartes')).toBe('Cartes');
    expect(libelleModele('planche')).toBe('Planche de catégorisation');
  });

  it('Date : « 7 décembre 2026 »', () => {
    expect(libelleDateFiche('2026-12-07T12:00:00Z')).toBe('7 décembre 2026');
    expect(libelleDateFiche('pas une date')).toBe('');
  });
});
