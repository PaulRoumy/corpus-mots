import { Params } from '@angular/router';
import { FicheHistoriqueDto } from '../api/models/fiche-historique-dto';
import { SourceFicheDto } from '../api/models/source-fiche-dto';
import { PROVENANCES } from '../banque/banque';
import { SECTIONS_FILTRE } from '../banque/filtres-banque';
import { LIBELLES_CATEGORIE } from '../commun/libelles-images';
import { CHOIX_MODELE } from './generation/reglages-fiche';

/**
 * Source et libellés d'une Fiche de l'historique (story 4.7, FR-29, UJ-4) : fonctions pures, sans Angular, pour les
 * Lignes d'historique de la rubrique Fiches et l'adresse de « Refaire ».
 */

/** Titre affiché d'une Fiche enregistrée sans titre. */
export const SANS_TITRE = 'Sans titre';

/** Phrase d'une Ligne dont la Préparation ou le Thème a été supprimé : « Refaire » est indisponible. */
export const SOURCE_SUPPRIMEE = 'Source supprimée';

/** Provenance qu'un libellé de Fiche thématique ne mentionne pas. */
const PROVENANCE_SANS_LIBELLE = 'tout';

const FORMAT_DATE_FICHE = new Intl.DateTimeFormat('fr-FR', {
  day: 'numeric',
  month: 'long',
  year: 'numeric',
});

/**
 * Paramètres d'adresse que la Génération de Fiche lit déjà (story 4.6) : `preparation` ; `source=thematique` avec
 * `provenance`, `section`, `themeId` et `categorie` ; `images` (identifiants dans l'ordre de la sélection). `null` pour
 * une source inutilisable : Préparation sans identifiant, sélection sans Image.
 */
export function parametresSource(source: SourceFicheDto): Params | null {
  if (source.type === 'preparation') {
    return source.preparationId ? { preparation: source.preparationId } : null;
  }
  if (source.type === 'selection') {
    const ids = source.imageIds ?? [];
    return ids.length > 0 ? { images: ids.join(',') } : null;
  }
  const filtres = source.filtres;
  const parametres: Params = { source: 'thematique', provenance: filtres?.provenance ?? 'tout' };
  for (const cle of ['section', 'themeId', 'categorie'] as const) {
    const valeur = filtres?.[cle];
    if (valeur !== null && valeur !== undefined) {
      parametres[cle] = valeur;
    }
  }
  return parametres;
}

/**
 * Texte de la source d'une Ligne : « Préparation « Loup » » ; « Fiche thématique : automne, GS, nom, Mes mots » (le
 * Thème par son libellé figé à l'export, la Section, la catégorie, et la provenance si ce n'est pas « Tout ») ;
 * « Sélection de 12 images ».
 */
export function libelleSource(source: SourceFicheDto): string {
  if (source.type === 'preparation') {
    return source.libelle ? `Préparation « ${source.libelle} »` : 'Préparation';
  }
  if (source.type === 'selection') {
    const nombre = source.imageIds?.length ?? 0;
    return `Sélection de ${nombre} image${nombre > 1 ? 's' : ''}`;
  }
  const filtres = source.filtres;
  const morceaux: string[] = [];
  if (filtres?.themeId && source.libelle) {
    morceaux.push(source.libelle);
  }
  if (filtres?.section) {
    const section = filtres.section;
    morceaux.push(SECTIONS_FILTRE.find((option) => option.valeur === section)?.libelle ?? section);
  }
  const categorie = filtres?.categorie ? LIBELLES_CATEGORIE[filtres.categorie] : undefined;
  if (categorie) {
    morceaux.push(categorie);
  }
  if (filtres && filtres.provenance !== PROVENANCE_SANS_LIBELLE) {
    const provenance = PROVENANCES.find((option) => option.valeur === filtres.provenance);
    if (provenance) {
      morceaux.push(provenance.libelle);
    }
  }
  return morceaux.length > 0 ? `Fiche thématique : ${morceaux.join(', ')}` : 'Fiche thématique';
}

/** Titre d'une Fiche : « Sans titre » s'il est vide. */
export function titreFiche(fiche: Pick<FicheHistoriqueDto, 'titre'>): string {
  return fiche.titre.trim() || SANS_TITRE;
}

/** Libellé du Modèle, celui des puces des Réglages. */
export function libelleModele(modele: FicheHistoriqueDto['modele']): string {
  return CHOIX_MODELE.find((choix) => choix.valeur === modele)?.libelle ?? modele;
}

/** Date d'export : « 7 décembre 2026 », dans le fuseau du navigateur ; vide pour une date illisible. */
export function libelleDateFiche(exporteeLe: string): string {
  const date = new Date(exporteeLe);
  return Number.isNaN(date.getTime()) ? '' : FORMAT_DATE_FICHE.format(date);
}
