/**
 * État de navigation posé par la page d'Import après un abandon (story 5.5) :
 * `router.navigate(['/preparations'], { state: { [ETAT_IMPORT_ABANDONNE]: true } })`. L'accueil annonce alors
 * {@link MESSAGE_IMPORT_ABANDONNE}. Un booléen, pas un texte : l'accueil n'annonce que ses propres messages. Fichier
 * commun, pour que l'accueil n'importe rien du morceau `importation`.
 */
export const ETAT_IMPORT_ABANDONNE = 'importAbandonne';
export const MESSAGE_IMPORT_ABANDONNE = 'Import abandonné.';
