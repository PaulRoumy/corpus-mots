import { HttpErrorResponse } from '@angular/common/http';
import { codeErreur, MESSAGE_COMPTE_INACTIF, membreProbleme } from './erreurs-demarrage';

export { codeErreur, MESSAGE_COMPTE_INACTIF, MESSAGE_COMPTE_NON_CHARGE } from './erreurs-demarrage';

/**
 * Traduction des erreurs du back en messages français (UX-DR-37). Le back répond en RFC 9457
 * (`application/problem+json`) avec un champ `code` stable (`commun.api.ErreursMappers`, `comptes.service`) ;
 * le front ne montre jamais le `title` ni le `detail` du back, seulement le message associé au `code`.
 */

const SERVICE_INDISPONIBLE = 'Le service ne répond pas comme prévu. Réessayez dans un instant.';
// Messages communs à plusieurs codes, écrits une seule fois.
const ALBUM_DISPARU = "Cet album n'existe plus. Choisissez-en un autre.";
const MOT_INVALIDE = 'Saisissez un mot de 1 à 100 caractères.';
const SENS_NON_PROPOSE = "Ce sens n'est plus proposé pour ce mot. Choisissez-en un autre.";

/** Statut `0` : la requête n'a pas atteint le serveur (réseau coupé, serveur arrêté). */
export const MESSAGE_RESEAU =
  'Connexion au serveur impossible. Vérifiez votre réseau, puis réessayez.';

/** Message de chaque `code` d'erreur que le back peut renvoyer. */
export const MESSAGES_PAR_CODE: Readonly<Record<string, string>> = {
  'authentification.requise': 'Session expirée. Reconnectez-vous : votre saisie est conservée.',
  'compte.inconnu_ou_inactif': MESSAGE_COMPTE_INACTIF,
  'acces.refuse': "Cette action est réservée à l'administrateur.",
  'compte.email_deja_utilise': 'Cet e-mail est déjà associé à un compte.',
  'compte.invitation_inutile': 'Ce compte est déjà actif : aucune invitation à renvoyer.',
  'compte.dernier_administrateur': 'Il doit rester au moins un administrateur actif.',
  'compte.auto_desactivation': 'Vous ne pouvez pas désactiver votre propre compte.',
  'compte.nom_affiche_invalide': 'Saisissez un nom de 1 à 100 caractères.',
  'compte.statut_incompatible': 'Ce compte a changé entre-temps. La liste est rechargée.',
  'preparation.section_invalide': 'Choisissez la section : PS, MS ou GS.',
  'preparation.album_introuvable': ALBUM_DISPARU,
  'preparation.module_invalide': "Ce module n'appartient plus à l'album. Choisissez-en un autre.",
  'preparation.theme_introuvable': "Ce thème n'existe plus. Choisissez-en un autre.",
  'preparation.temps_passe_invalide':
    "Saisissez un nombre d'heures entre 0 et 100, par demi-heure.",
  'preparation.mot_invalide': MOT_INVALIDE,
  'preparation.mot_deja_present': 'Ce mot est déjà dans la préparation.',
  'preparation.sens_invalide': "Ce sens n'appartient pas à ce mot.",
  'preparation.mot_deja_illustre': 'Ce mot a déjà une image dans la préparation.',
  'preparation.nom_trop_long': 'Le nom ne doit pas dépasser 100 caractères.',
  'image.album_requis': "Album d'origine requis.",
  'image.album_introuvable': ALBUM_DISPARU,
  'image.mot_invalide': MOT_INVALIDE,
  'image.sens_different': 'Cette image illustre un autre sens ou un autre mot.',
  'image.indisponible':
    "Cette image n'est plus disponible. Choisissez-en une autre, ou appuyez sur Entrée pour ajouter le mot sans image.",
  'image.reservee_au_proprietaire':
    "Seul le propriétaire de l'image peut modifier sa carte d'identité.",
  'image.versement.reutilisee': 'Des collègues utilisent cette image.',
  'image.theme_introuvable': "Un de ces thèmes n'existe plus. Retirez-le, puis réessayez.",
  'image.module_introuvable': "Ce module n'existe plus. Choisissez-en un autre.",
  'image.sens_invalide': SENS_NON_PROPOSE,
  'image.sens_non_modifiable':
    'Cette image est déjà utilisée dans une préparation : son sens ne peut plus changer. Pour un autre sens, ajoutez une nouvelle image.',
  'sens.libelle_invalide':
    'Le libellé du sens est obligatoire (40 caractères au plus) et ne peut pas valoir « à compléter ».',
  'album.titre_invalide': 'Saisissez un titre de 1 à 200 caractères.',
  'album.auteur_invalide': 'Saisissez un auteur de 1 à 200 caractères.',
  'album.editeur_invalide': 'Saisissez un éditeur de 200 caractères au plus.',
  'album.deja_existant':
    'Cet album existe déjà. Choisissez-le dans la liste des albums au titre proche.',
  'album.reserve_au_createur':
    "Seuls le créateur de l'album et l'administrateur peuvent le corriger.",
  'module.nom_invalide': 'Le nom du module doit compter de 1 à 200 caractères.',
  'module.reserve_au_createur':
    "Seuls le créateur du module et l'administrateur peuvent le modifier.",
  'module.deja_existant': 'Un module de ce nom existe déjà pour cet album.',
  'theme.nom_invalide': 'Le nom du thème doit compter de 1 à 200 caractères.',
  'theme.deja_existant': 'Un thème de ce nom existe déjà.',
  'theme.reserve_au_createur':
    "Seuls le créateur du thème et l'administrateur peuvent le modifier.",
  'theme.utilise': 'Ce thème est utilisé par des images : réaffectez-les avant de le supprimer.',
  'arasaac.indisponible': "ARASAAC ne répond pas pour l'instant.",
  'arasaac.pictogramme_introuvable': "Ce pictogramme n'est plus disponible chez ARASAAC.",
  'importation.brouillon_clos':
    "Cet import est terminé : lancez un nouvel import pour déposer d'autres fichiers.",
  'importation.mot_invalide': 'Le mot ne doit pas dépasser 100 caractères.',
  'importation.mot_manquant': "Saisissez d'abord le mot de la paire, puis choisissez son sens.",
  'importation.sens_invalide': SENS_NON_PROPOSE,
  'importation.source_invalide': 'La source ne doit pas dépasser 500 caractères.',
  'importation.album_introuvable': ALBUM_DISPARU,
  'importation.module_introuvable': "Ce module n'existe plus. Choisissez-en un autre.",
  'importation.theme_introuvable': "Un de ces thèmes n'existe plus. Retirez-le, puis réessayez.",
  'importation.paire_bloquante': "Cette paire est à compléter avant d'être validée.",
  'importation.paire_validee': 'Cette paire est déjà validée : elle ne se modifie plus.',
  'importation.paire_modifiee': 'Cette paire a changé pendant sa validation. Réessayez.',
  'ressource.introuvable': "Cet élément n'existe plus. Rechargez la page.",
  'ressource.modifiee_entre_temps':
    "Cet élément vient d'être modifié par ailleurs. Rechargez la page, puis réessayez.",
  'requete.invalide': 'La demande est incomplète. Vérifiez la saisie, puis réessayez.',
  'requete.trop_volumineuse':
    'Envoi trop volumineux : 20 Mo au plus par fichier, 100 Mo par envoi.',
  'format.non_supporte': 'Format de fichier non pris en charge.',
  'erreur.interne': SERVICE_INDISPONIBLE,
  'format.non_acceptable': SERVICE_INDISPONIBLE,
  'methode.non_autorisee': SERVICE_INDISPONIBLE,
};

/**
 * Phrase de chaque `raison` d'un refus `importation.paire_bloquante` (membre `raison` du problème RFC 9457), affichée
 * sur la carte de la paire refusée.
 */
export const RAISONS_PAIRE_BLOQUANTE: Readonly<Record<string, string>> = {
  mot_manquant: 'Mot manquant : saisissez le mot de la paire.',
  mot_invalide: 'Mot trop long : 100 caractères au plus.',
  sens_a_choisir: 'Sens à choisir : ce mot a plusieurs sens.',
  album_requis: "Album d'origine requis : choisissez l'album de cette image.",
  ecartee: 'Cette paire est écartée : elle ne sera pas importée.',
};

/** Phrase d'une raison de paire bloquante ; raison absente ou inconnue : le message du code. */
export function phraseRaisonPaireBloquante(raison: string | null): string {
  return raison !== null && Object.hasOwn(RAISONS_PAIRE_BLOQUANTE, raison)
    ? RAISONS_PAIRE_BLOQUANTE[raison]
    : MESSAGES_PAR_CODE['importation.paire_bloquante'];
}

/** `raison` du corps RFC 9457 d'une réponse HTTP en erreur (elle précise le `code`), ou `null` s'il n'y en a pas. */
export function raisonErreur(erreur: unknown): string | null {
  return membreProbleme(erreur, 'raison');
}

/** Code absent ou inconnu : le statut HTTP choisit le code dont on reprend le message. */
const CODE_PAR_STATUT: Readonly<Record<number, string>> = {
  400: 'requete.invalide',
  401: 'authentification.requise',
  403: 'acces.refuse',
  404: 'ressource.introuvable',
  413: 'requete.trop_volumineuse',
  415: 'format.non_supporte',
  422: 'requete.invalide',
};

/**
 * Vrai si l'erreur est passagère et mérite « Réessayer » : la requête n'a pas atteint le serveur (statut `0`) ou le
 * serveur a échoué (statut 5xx). Un refus du back (4xx) ou une erreur qui ne vient pas de HttpClient ne se réessaie pas.
 */
export function erreurPassagere(erreur: unknown): boolean {
  return erreur instanceof HttpErrorResponse && (erreur.status === 0 || erreur.status >= 500);
}

/**
 * Message à montrer pour une erreur : celui de son `code` s'il est connu ; sinon celui que désigne le statut HTTP ;
 * statut `0`, message de connexion impossible ; tout autre cas, « Le service ne répond pas comme prévu… ».
 */
export function messageErreur(erreur: unknown): string {
  const code = codeErreur(erreur);
  if (code !== null && Object.hasOwn(MESSAGES_PAR_CODE, code)) {
    return MESSAGES_PAR_CODE[code];
  }
  if (!(erreur instanceof HttpErrorResponse)) {
    return SERVICE_INDISPONIBLE;
  }
  if (erreur.status === 0) {
    return MESSAGE_RESEAU;
  }
  const codeDuStatut = CODE_PAR_STATUT[erreur.status];
  return codeDuStatut ? MESSAGES_PAR_CODE[codeDuStatut] : SERVICE_INDISPONIBLE;
}
