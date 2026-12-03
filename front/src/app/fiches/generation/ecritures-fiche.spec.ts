import {
  basculerEcriture,
  basculerSansTexte,
  ECRITURES_PAR_DEFAUT,
  ORDRE_ECRITURES,
  texteEcriture,
} from './ecritures-fiche';

describe('ecritures-fiche', () => {
  it('Défaut : Script et Cursive', () => {
    expect(ECRITURES_PAR_DEFAUT).toEqual(['script', 'cursive']);
    expect(ORDRE_ECRITURES).toEqual(['capitales', 'script', 'cursive', 'arial']);
  });

  it('Ordre : clic Arial puis Capitales donne capitales, script, cursive, Arial', () => {
    const apresArial = basculerEcriture(ECRITURES_PAR_DEFAUT, 'arial');
    expect(apresArial).toEqual(['script', 'cursive', 'arial']);
    expect(basculerEcriture(apresArial, 'capitales')).toEqual([
      'capitales',
      'script',
      'cursive',
      'arial',
    ]);
  });

  it('Décocher une Écriture cochée la retire', () => {
    expect(basculerEcriture(['script', 'cursive'], 'script')).toEqual(['cursive']);
  });

  it('Dernière décochée : état « Sans texte »', () => {
    expect(basculerEcriture(['script'], 'script')).toEqual([]);
  });

  it('Geste concurrent : deux bascules de la même Écriture reviennent à l’état de départ', () => {
    const une = basculerEcriture(ECRITURES_PAR_DEFAUT, 'capitales');
    expect(basculerEcriture(une, 'capitales')).toEqual(['script', 'cursive']);
  });

  it('Sans texte : vide les Écritures, puis remet Script et Cursive', () => {
    expect(basculerSansTexte(['capitales', 'arial'])).toEqual([]);
    expect(basculerSansTexte([])).toEqual(['script', 'cursive']);
  });

  it('Article : « le loup », « l’arbre » accolé, « four » sans article', () => {
    expect(texteEcriture('loup', 'le', 'script', true)).toBe('le loup');
    expect(texteEcriture('arbre', "l'", 'script', true)).toBe("l'arbre");
    expect(texteEcriture('four', null, 'script', true)).toBe('four');
    expect(texteEcriture('four', undefined, 'cursive', true)).toBe('four');
  });

  it('Article désactivé : la forme seule', () => {
    expect(texteEcriture('loup', 'le', 'script', false)).toBe('loup');
  });

  it('Capitales : « L’ARBRE », « LE LOUP », majuscules françaises', () => {
    expect(texteEcriture('arbre', "l'", 'capitales', true)).toBe("L'ARBRE");
    expect(texteEcriture('loup', 'le', 'capitales', true)).toBe('LE LOUP');
    expect(texteEcriture('été', null, 'capitales', false)).toBe('ÉTÉ');
  });
});
