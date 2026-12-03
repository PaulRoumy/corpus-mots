/**
 * Écritures d'une Fiche (story 4.2, FR-28) : logique pure, sans Angular, réutilisée par l'export (story 4.3). Une liste
 * vide représente « Sans texte » ; une liste non vide est toujours dans l'ordre capitales, script, cursive, Arial.
 */
export type EcritureFiche = 'capitales' | 'script' | 'cursive' | 'arial';

/** Ordre fixe des lignes sous l'Image et des puces, quel que soit l'ordre des clics. */
export const ORDRE_ECRITURES: readonly EcritureFiche[] = [
  'capitales',
  'script',
  'cursive',
  'arial',
];

/** Libellés des puces d'Écriture. */
export const LIBELLES_ECRITURES: Readonly<Record<EcritureFiche, string>> = {
  capitales: 'Capitales',
  script: 'Script',
  cursive: 'Cursive',
  arial: 'Arial',
};

/** Libellé de la puce « Sans texte ». */
export const LIBELLE_SANS_TEXTE = 'Sans texte';

/** Écritures cochées par défaut, et remises en sortant de « Sans texte ». */
export const ECRITURES_PAR_DEFAUT: readonly EcritureFiche[] = ['script', 'cursive'];

/** Coche ou décoche une Écriture, en gardant l'ordre fixe ; décocher la dernière donne `[]` (« Sans texte »). */
export function basculerEcriture(
  ecritures: readonly EcritureFiche[],
  ecriture: EcritureFiche,
): EcritureFiche[] {
  const cochees = new Set(ecritures);
  if (cochees.has(ecriture)) {
    cochees.delete(ecriture);
  } else {
    cochees.add(ecriture);
  }
  return ORDRE_ECRITURES.filter((candidate) => cochees.has(candidate));
}

/** Puce « Sans texte » : la cocher vide les Écritures, la décocher remet celles par défaut. */
export function basculerSansTexte(ecritures: readonly EcritureFiche[]): EcritureFiche[] {
  return ecritures.length === 0 ? [...ECRITURES_PAR_DEFAUT] : [];
}

/**
 * Texte d'une ligne : la forme, précédée de l'article s'il est demandé et connu (`l'` accolé, les autres suivis d'une
 * espace), en majuscules françaises pour les capitales.
 */
export function texteEcriture(
  forme: string,
  article: string | null | undefined,
  ecriture: EcritureFiche,
  afficherArticle: boolean,
): string {
  let texte = forme;
  if (afficherArticle && article) {
    texte =
      article.endsWith("'") || article.endsWith('’') ? article + forme : `${article} ${forme}`;
  }
  return ecriture === 'capitales' ? texte.toLocaleUpperCase('fr-FR') : texte;
}
