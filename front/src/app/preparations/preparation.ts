import { BreakpointObserver, Breakpoints } from '@angular/cdk/layout';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  ComponentRef,
  Component,
  computed,
  DestroyRef,
  effect,
  ElementRef,
  inject,
  Injector,
  input,
  PendingTasks,
  signal,
  untracked,
  viewChild,
  viewChildren,
  ViewContainerRef,
} from '@angular/core';
import {
  AbstractControl,
  FormControl,
  ReactiveFormsModule,
  ValidationErrors,
} from '@angular/forms';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatSelect, MatSelectModule } from '@angular/material/select';
import { Title } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { Api } from '../api/api';
import { creerModule } from '../api/fn/albums-resource/creer-module';
import { lireAlbum } from '../api/fn/albums-resource/lire-album';
import { listerModulesDeLAlbum } from '../api/fn/albums-resource/lister-modules-de-l-album';
import { renommerModule } from '../api/fn/modules-resource/renommer-module';
import { supprimerModule } from '../api/fn/modules-resource/supprimer-module';
import { ajouterMotPreparation } from '../api/fn/preparations-resource/ajouter-mot-preparation';
import { lirePreparation } from '../api/fn/preparations-resource/lire-preparation';
import { listerMotsPreparation } from '../api/fn/preparations-resource/lister-mots-preparation';
import { reglerPreparation } from '../api/fn/preparations-resource/regler-preparation';
import { retablirMotPreparation } from '../api/fn/preparations-resource/retablir-mot-preparation';
import { retirerMotPreparation } from '../api/fn/preparations-resource/retirer-mot-preparation';
import { reutiliserImageMotPreparation } from '../api/fn/preparations-resource/reutiliser-image-mot-preparation';
import { creerTheme } from '../api/fn/themes-resource/creer-theme';
import { listerThemes } from '../api/fn/themes-resource/lister-themes';
import { renommerTheme } from '../api/fn/themes-resource/renommer-theme';
import { supprimerTheme } from '../api/fn/themes-resource/supprimer-theme';
import { AlbumDto } from '../api/models/album-dto';
import { CarteIdentiteImageDto } from '../api/models/carte-identite-image-dto';
import { ModuleDto } from '../api/models/module-dto';
import { MotPreparationDto } from '../api/models/mot-preparation-dto';
import { PreparationDto } from '../api/models/preparation-dto';
import { ThemeDto } from '../api/models/theme-dto';
import { nomImage } from '../commun/nom-image';
import { BandeauAnnuler } from '../commun/bandeau-annuler/bandeau-annuler';
import { BandeauErreur } from '../commun/bandeau-erreur/bandeau-erreur';
import {
  BarreActionsLot,
  libelleSelectionMots,
} from '../commun/barre-actions-lot/barre-actions-lot';
import { CarteIdentite } from '../commun/carte-identite/carte-identite';
import { ChampThemes, themesParNom } from '../commun/champ-themes/champ-themes';
import { CompteCourant } from '../commun/compte-courant';
import { DialogueConfirmation } from '../commun/dialogue-confirmation/dialogue-confirmation';
import { CODES_IMAGE_INDISPONIBLE } from '../commun/erreurs/codes-image-indisponible';
import {
  codeErreur,
  erreurPassagere,
  MESSAGE_RESEAU,
  MESSAGES_PAR_CODE,
  messageErreur,
} from '../commun/erreurs/message-erreur';
import { RepereSection } from '../commun/repere-section/repere-section';
import { BasculeSelection } from '../commun/selection/case-selection';
import { echapDeSaisieOuMenu } from '../commun/selection/echap';
import { Selection } from '../commun/selection/selection';
import { Squelette } from '../commun/squelette/squelette';
import {
  LIBELLE_VERSEMENT_EN_COURS,
  RAISON_PAS_D_IMAGE,
} from '../commun/versement/raisons-versement';
import { RecapitulatifVersementLot } from '../commun/versement/recapitulatif-versement-lot';
import { RefusAffiche, VersementLot } from '../commun/versement/versement-lot';
import { CarteMot } from './carte-mot';
import { ChampNomModule } from './champ-nom-module';
import { map } from 'rxjs';
import { ouvrirDialogueCorrigerAlbum } from './corriger-album-dialogue';
import { Annonces } from './annonces';
import { EncartMotsDejaIllustres } from './encart-mots-deja-illustres';
import { GrilleMots } from './grille-mots';
import { nomPreparation } from './nom-preparation';
import { libelleMots } from './preparations';
import type { PanneauChoixImage } from './panneau-choix-image';
import { AjoutAvecSens, ChoixImage, PanneauDetection } from './panneau-detection';
import { SaisieRapide } from './saisie-rapide';
import { ouvrirDialogueTeleverserImage } from './televerser-image-dialogue';
import {
  ChangementTheme,
  ouvrirDialogueThemeMot,
  phraseSuppressionTheme,
} from './theme-mot-dialogue';

/**
 * « 1 déjà illustré », « 3 déjà illustrés » ; à zéro, l'accord suit le nombre de Mots : « 1 mot, 0 déjà illustré »,
 * « 2 mots, 0 déjà illustrés ».
 */
export function libelleIllustres(nombre: number, nombreMots: number = nombre): string {
  const accord = nombre === 0 ? nombreMots : nombre;
  return `${nombre} déjà illustré${accord === 1 ? '' : 's'}`;
}

/** Borne haute du Temps passé, en heures (le back refuse au-delà de 6 000 minutes). */
export const TEMPS_PASSE_MAXIMUM_HEURES = 100;

export const MESSAGE_TEMPS_PASSE_INVALIDE = MESSAGES_PAR_CODE['preparation.temps_passe_invalide'];

/**
 * Temps passé saisi en heures (« 3,5 » ou « 3.5 »), converti en minutes : `null` pour un champ vide, `undefined` pour
 * une saisie invalide (pas un nombre, hors de 0 à 100, ou pas un multiple d'une demi-heure).
 */
export function heuresEnMinutes(saisie: string): number | null | undefined {
  const texte = saisie.trim().replace(',', '.');
  if (texte === '') {
    return null;
  }
  if (!/^\d+(\.\d+)?$/.test(texte)) {
    return undefined;
  }
  const demiHeures = Number(texte) * 2;
  if (!Number.isInteger(demiHeures) || demiHeures > TEMPS_PASSE_MAXIMUM_HEURES * 2) {
    return undefined;
  }
  return demiHeures * 30;
}

/** Minutes affichées en heures, avec la virgule : 210 → « 3,5 », 60 → « 1 », absent → « ». */
export function minutesEnHeures(minutes: number | null | undefined): string {
  return minutes === null || minutes === undefined
    ? ''
    : String(Number((minutes / 60).toFixed(2))).replace('.', ',');
}

function heuresValides(controle: AbstractControl<string>): ValidationErrors | null {
  return heuresEnMinutes(controle.value) === undefined ? { heures: true } : null;
}

/** Valeur de l'option « Nouveau module » de la liste Module, distincte de tout Module. */
const OPTION_NOUVEAU_MODULE = Symbol('nouveau-module');
type ValeurModule = string | null | typeof OPTION_NOUVEAU_MODULE;

/** Champ en ligne du nom d'un Module : création, ou renommage de `module`. */
interface SaisieModule {
  readonly module?: ModuleDto;
}

interface ErreurAffichee {
  readonly message: string;
  readonly reessayer: () => void;
}

/**
 * Ajout en attente dans la file : la saisie tapée, et l'Image retenue dans le Panneau de détection s'il y en a une
 * (réutilisation : le Mot de l'Image est ajouté avec elle), ou le Sens choisi ou créé dans le panneau (le Mot est
 * ajouté avec ce Sens). La saisie revient dans le champ en cas de refus. `issue` est celle de la Création de Sens, qui
 * attend la réponse pour se replier ou afficher le refus.
 */
interface Ajout {
  readonly saisie: string;
  readonly image?: ChoixImage;
  readonly sens?: AjoutAvecSens;
  readonly issue?: IssueCreationSens;
}

/**
 * Issue d'un ajout lancé par la Création de Sens : `champ` est le texte du Champ de saisie rapide à l'envoi, vidé au
 * succès seulement s'il n'a pas changé depuis.
 */
interface IssueCreationSens {
  readonly champ: string;
  readonly resoudre: () => void;
  readonly rejeter: (erreur: unknown) => void;
}

/** Ajout de la Création de Sens abandonné (Préparation fermée ou rechargée) : rien n'a été appliqué. */
const ERREUR_AJOUT_ABANDONNE = 'Ajout abandonné : la préparation a changé';

/**
 * Refus d'un Sens choisi devenu invisible (`preparation.sens_invalide`), sous le champ. Même texte que
 * `MESSAGE_SENS_INDISPONIBLE` du Panneau de choix d'Image, recopié : l'importer chargerait ce panneau, chargé à la
 * demande, dans la page.
 */
export const MESSAGE_SENS_PLUS_PROPOSE = "Ce sens n'est plus proposé pour ce mot.";

/** Mots dont l'ajout a échoué (autrement que par un refus à corriger), et le message du dernier échec. */
interface EchecAjout {
  readonly ajouts: readonly Ajout[];
  readonly message: string;
}

/** Mot nommé pour un ajout : celui de l'Image retenue ou du Sens choisi, sinon la saisie. */
function motDeLAjout(ajout: Ajout): string {
  return ajout.image?.forme ?? ajout.sens?.forme ?? ajout.saisie;
}

/**
 * « « étalé » ajouté (chute, nom). », ou « « étalé » ajouté (chute). » pour un Sens sans catégorie ; « « étalé » ajouté
 * avec son image (chute, nom). » quand le back lui a lié la première Image de ce Sens (story 2.11).
 */
export function annonceAjoutAvecSens(mot: MotPreparationDto): string {
  const sens = mot.sens.categorie ? `${mot.sens.libelle}, ${mot.sens.categorie}` : mot.sens.libelle;
  return `« ${mot.forme} » ajouté${mot.image ? ' avec son image' : ''} (${sens}).`;
}

/** « « citrouille » n'a pas été ajouté. », « « a », « b » n'ont pas été ajoutés. », suivi du message de l'échec. */
export function messageEchecAjout(echec: EchecAjout): string {
  const mots = echec.ajouts.map((ajout) => `« ${motDeLAjout(ajout)} »`).join(', ');
  const verbe = echec.ajouts.length === 1 ? "n'a pas été ajouté" : "n'ont pas été ajoutés";
  return `${mots} ${verbe}. ${echec.message}`;
}

/**
 * Refus d'un Mot déjà présent, qui le nomme : l'enseignant peut déjà taper le Mot suivant quand il s'affiche.
 * « Ce mot est déjà dans la préparation : « citrouille ». »
 */
export function messageMotDejaPresent(saisie: string): string {
  const message = MESSAGES_PAR_CODE['preparation.mot_deja_present'].replace(/\.$/, '');
  return `${message} : « ${saisie} ».`;
}

/** Mots dont le retrait a échoué, revenus à leur place, et le message du dernier échec. */
interface EchecRetrait {
  readonly mots: readonly MotPreparationDto[];
  readonly message: string;
}

/** Mots nommés au plus dans un Bandeau d'erreur ; au-delà, leur nombre. */
const MOTS_NOMMES_MAXIMUM = 3;

/**
 * « « renard » n'a pas été retiré. », « « a », « b » n'ont pas été retirés. », « 12 mots n'ont pas été retirés. » :
 * `participe` au singulier (« retiré »), accordé au pluriel.
 */
function phraseEchecMots(mots: readonly MotPreparationDto[], participe: string): string {
  if (mots.length === 1) {
    return `« ${mots[0].forme} » n'a pas été ${participe}.`;
  }
  const sujet =
    mots.length > MOTS_NOMMES_MAXIMUM
      ? `${mots.length} mots`
      : mots.map((mot) => `« ${mot.forme} »`).join(', ');
  return `${sujet} n'ont pas été ${participe}s.`;
}

/** Phrase des Mots dont le retrait a échoué (`phraseEchecMots`), suivie du message de l'échec. */
export function messageEchecRetrait(echec: EchecRetrait): string {
  return `${phraseEchecMots(echec.mots, 'retiré')} ${echec.message}`;
}

/**
 * Rétablissement de Mots retirés qui a échoué (un seul Mot, ou ceux d'un retrait en lot) ; `reessayable` n'est vrai que
 * pour une erreur réseau ou 5xx.
 */
interface EchecRetablissement {
  readonly preparationId: string;
  readonly mots: readonly MotPreparationDto[];
  readonly message: string;
  readonly reessayable: boolean;
}

/** Phrase des Mots dont le rétablissement a échoué (`phraseEchecMots`), suivie du message de l'échec. */
export function messageEchecRetablissement(echec: EchecRetablissement): string {
  return `${phraseEchecMots(echec.mots, 'rétabli')} ${echec.message}`;
}

/** « 3 mots retirés de la préparation. », ou le message du retrait d'un seul Mot. */
export function messageRetraitLot(retires: readonly MotPreparationDto[]): string {
  return retires.length === 1
    ? `« ${retires[0].forme} » retiré de la préparation.`
    : `${retires.length} mots retirés de la préparation.`;
}

/** Champ de l'En-tête relu après une suppression : le Module ou le Thème par défaut. */
type Source = 'module' | 'theme';

/**
 * Page d'une Préparation (`/preparations/:id`), réduite pour l'instant à son En-tête (key-preparation.html › `.hero`) :
 * titre de l'Album, Repère de Section, Module, Thème par défaut, « N mots, M déjà illustrés » et Temps passé.
 * La Préparation d'un collègue est introuvable pour le back : son message traduit s'affiche dans le Bandeau d'erreur.
 *
 * Module, Thème par défaut et Temps passé sont modifiables (story 2.2, partie 1) et enregistrés sans bouton : au choix
 * dans une liste, ou à la sortie du champ Temps passé. Chaque enregistrement envoie les trois valeurs affichées, un à
 * la fois. En cas d'échec, la saisie reste affichée et un Bandeau d'erreur propose « Réessayer », qui renvoie les
 * valeurs affichées. Les listes de Modules et de Thèmes se chargent avec la Préparation et ont leur propre Bandeau.
 *
 * Modules (story 2.2, partie 2) : la liste Module, affichée dès que les listes sont chargées, se termine par
 * « Nouveau module », qui déplie à sa place un champ en ligne ; le Module créé s'ajoute à la liste, est choisi, donc
 * enregistré. Le menu « Actions du module », à côté du Module choisi, n'apparaît que pour son créateur et
 * l'administrateur (le back revérifie) : « Renommer » rouvre le même champ prérempli, « Supprimer » passe par le
 * Dialogue de confirmation puis relit la Préparation et les Modules. Après `preparation.module_invalide` (Module
 * supprimé entre-temps par un collègue), les Modules sont relus et le Module disparu retiré du choix.
 *
 * Thèmes (story 2.2, partie 3) : le Thème par défaut est un Champ à étiquettes limité à une étiquette ; choisir un
 * autre Thème la remplace, la retirer laisse la Préparation sans Thème par défaut, chaque changement est enregistré.
 * « Créer le thème « … » » crée un Thème pour toute l'école, aussitôt choisi. Le menu d'une étiquette (son créateur,
 * l'administrateur) propose « Renommer », qui ouvre à la place du champ le même champ en ligne que le Module, et
 * « Supprimer », qui passe par le Dialogue de confirmation puis relit la Préparation et les Thèmes ; un Thème utilisé
 * par des Images est refusé (`theme.utilise`). Après `preparation.theme_introuvable`, les Thèmes sont relus et le
 * Thème disparu retiré du choix.
 *
 * Corriger l'album (story 2.2, partie 4) : l'Album est lu avec les listes. À côté du titre, le menu « Actions de
 * l'album », réservé à son créateur et à l'administrateur (le back revérifie), propose « Corriger l'album », qui ouvre
 * le dialogue de correction ; l'Album corrigé met à jour le titre de l'En-tête et de l'onglet, sans recharger la page.
 * Le focus revient au bouton du menu à la fermeture du dialogue.
 *
 * Mots (story 2.3, partie 1) : sous l'En-tête, le Champ de saisie rapide et la Grille des Mots, chargés avec la
 * Préparation ; le champ prend le focus si la Préparation n'a aucun Mot. Chaque Mot tapé suivi d'Entrée est envoyé dès
 * que le précédent a reçu sa réponse, dans l'ordre de frappe ; la Carte « à illustrer » du Mot ajouté apparaît en fin
 * de Grille sans prendre le focus, et le compteur de l'En-tête suit la Grille. Un Mot déjà présent est refusé sous le
 * champ, où la saisie revient s'il est vide ; tout autre échec ouvre un Bandeau d'erreur qui nomme le Mot, et
 * « Réessayer » le renvoie.
 *
 * Retenir une Image (story 2.7, partie 2) : Entrée avec une Image choisie au clavier dans le Panneau de détection, ou
 * un clic sur une Image, ajoute le Mot de l'Image avec elle (réutilisation, sans copie), dans la même file que les
 * Entrées ; annonce « « farine » ajouté avec son image. ». Une Image qui n'est plus disponible est refusée sous le
 * champ, où la saisie revient et relance la détection.
 *
 * Sens dans la détection (story 2.8, partie 3) : Entrée sans Image choisie, avec un Sens choisi dans les puces du
 * panneau, ajoute le Mot de ce Sens avec lui ; « Créer le sens » de la Création de Sens du panneau ajoute le Mot avec le
 * Sens tapé (obtenu ou créé par le back), dans la même file : le champ est vidé, le panneau masqué, le focus rendu au
 * champ et « « étalé » ajouté (chute, nom). » annoncé. Un refus de cet ajout s'affiche dans la Création de Sens, la
 * saisie gardée ; celui d'un Sens choisi, sous le champ.
 *
 * Retrait d'un Mot (story 2.3, partie 2) : « Retirer » sur une Carte la fait disparaître aussitôt, sans confirmation,
 * et le compteur suit ; le focus passe au bouton « Retirer » de la Carte suivante, sinon de la précédente, sinon au
 * Champ de saisie rapide. Une fois le retrait enregistré, le Bandeau « Annuler » (8 s) propose de rétablir le Mot, avec
 * le Sens et la place que le back a renvoyés ; le Mot rétabli reprend sa place dans la Grille et son bouton « Retirer »
 * prend le focus. Échec du retrait : la Carte revient à sa place et un Bandeau d'erreur propose « Réessayer ». Échec du
 * rétablissement : Bandeau d'erreur avec « Réessayer », sauf si le Mot est revenu entre-temps (message seul).
 *
 * Thème de chaque Mot (story 2.3, partie 3) : un Mot ajouté prend le Thème par défaut (le back l'applique), et un Mot
 * rétabli le Thème qu'il avait. Le bouton du Thème d'une Carte, affiché une fois les Thèmes chargés, ouvre le Dialogue
 * « Thème de « … » » ; le Mot renvoyé met à jour la Carte et le focus revient au bouton à la fermeture. Un Thème créé,
 * renommé ou supprimé depuis le Dialogue met aussitôt à jour les Thèmes, l'En-tête et les Cartes ; supprimer un Thème
 * depuis l'En-tête le retire aussi des Cartes.
 *
 * Téléverser une image (story 2.5, partie 1) : « Téléverser » d'une Carte « à illustrer » ouvre le Dialogue
 * « Téléverser une image » ; le Mot illustré renvoyé remplace celui de la Carte, qui passe sur une colonne avec sa
 * vignette et son Badge de type, sans recharger la page ; le focus va à son bouton « Retirer ». Le compteur « M déjà
 * illustrés » suit la Grille une fois chargée. Retirer un Mot illustré ne supprime pas son Image : « Annuler » le
 * rétablit avec la même Image.
 *
 * Choisir un pictogramme (story 2.4, partie 2) : une suggestion ARASAAC d'une Carte « à illustrer » illustre le Mot ;
 * la Carte illustrée remplace la Carte comme après un téléversement (focus sur « Retirer », compteur, annonce
 * « « renard » illustré. »). Un Mot illustré entre-temps (autre onglet) affiche le message traduit en Bandeau d'erreur
 * et les Mots sont relus.
 *
 * Panneau de choix d'Image (story 2.7, partie 3) : la vignette d'une Carte (miniature, ou « + » d'une Carte « à
 * illustrer ») ouvre à droite, sur 400 px, le Panneau de choix d'Image du Mot, chargé à la demande (import
 * dynamique), sans masquer la Grille ; une autre vignette le remplace. L'Image choisie, ou téléversée par « Ajouter une image » (qui
 * remplace l'actuelle), met à jour la Carte ; le panneau se ferme, le focus revient à la vignette et « Image de
 * « farine » changée. » est annoncé. « Fermer » ou Échap le ferment sans rien changer. Une réponse arrivée après
 * la fermeture du panneau, ou après son passage à un autre Mot, met quand même la Carte à jour et s'annonce, sans
 * fermer ni déplacer le focus (rappels `appliquerChoix` et `appliquerSens`).
 *
 * Carte d'identité (story 2.6, partie 1) : « Carte d'identité » dans le Panneau de choix d'Image ouvre à sa place le
 * Panneau Carte d'identité de l'Image. Un seul panneau latéral est ouvert à la fois. « Fermer » ou Échap le ferment et
 * rendent le focus à la vignette ; retirer le Mot le ferme aussi. Sous 600 px de large, le panneau couvre l'écran et
 * la page dessous est inerte. Un panneau latéral dont le Mot disparaît de la Grille à une relecture se ferme, « « loup »
 * n'est plus dans la préparation. » est annoncé et le focus va au Champ de saisie rapide.
 *
 * Sous le champ, l'Encart « mots déjà illustrés » (story 2.9, `EncartMotsDejaIllustres`) propose les Mots déjà
 * illustrés pour l'Album ; les Mots qu'il reprend arrivent en fin de Grille et le compteur suit. Quand il disparaît
 * après un geste, le focus revient au Champ de saisie rapide.
 *
 * Sélection et actions en lot (story 3.3, partie 3b, UX-DR-12) : chaque Carte de Mot porte une Case de sélection
 * (`commun/selection`) ; la Barre d'actions en lot (`commun/barre-actions-lot`), en haut de la Grille, montre « N mots
 * sélectionnés », « Tout sélectionner », « Désélectionner », « Verser » et « Retirer de la préparation ». Maj+clic
 * sélectionne une plage dans l'ordre de la Grille. Échap ferme d'abord le panneau latéral ouvert ; sinon il vide la
 * sélection, sauf pendant un versement ou depuis un champ (saisie rapide comprise), le Panneau de détection ou un menu.
 * La sélection se vide à l'ouverture d'une autre Préparation ; un Mot qui quitte la Grille (retrait, relecture) en sort.
 * « Verser » envoie les Images des Mots sélectionnés comme la Banque (`commun/versement`, même récapitulatif, même
 * reprise) ; un Mot sans Image reste hors du lot avec la raison « pas d'image ». « Retirer de la préparation » retire
 * les Mots sélectionnés comme le geste unitaire, un par un, avec un seul Bandeau « Annuler » pour le lot.
 *
 * Le Temps passé est un champ texte en mode de saisie décimal plutôt qu'un `type="number"` : celui-ci, selon la langue
 * du navigateur, refuse la virgule sans le dire (sa valeur devient vide, comme un champ effacé).
 */
@Component({
  selector: 'app-preparation',
  imports: [
    BandeauErreur,
    BarreActionsLot,
    CarteIdentite,
    CarteMot,
    ChampNomModule,
    ChampThemes,
    EncartMotsDejaIllustres,
    MatButtonModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatMenuModule,
    MatSelectModule,
    ReactiveFormsModule,
    RecapitulatifVersementLot,
    RepereSection,
    RouterLink,
    PanneauDetection,
    SaisieRapide,
    Squelette,
  ],
  // État de la Grille et région `aria-live` propres à la page : une autre page repart de zéro.
  providers: [GrilleMots, Annonces],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { '(keydown.escape)': 'echap($event)' },
  styleUrls: [
    '../commun/page-rubrique.scss',
    '../commun/disposition-panneau.scss',
    './preparation.scss',
  ],
  template: `
    <div
      class="disposition"
      [class.disposition--panneau]="panneauOuvert()"
      [class.disposition--plein-ecran]="pleinEcran()"
    >
      <div class="page" [attr.inert]="pageInerte() ? '' : null">
        @if (erreur(); as message) {
          <h1 class="cm-visuellement-masque">Préparation</h1>
          <app-bandeau-erreur
            [message]="message"
            (reessayer)="charger(id())"
            (fermer)="erreur.set(null)"
          />
        }

        @if (preparation(); as courante) {
          @if (erreurEnregistrement(); as message) {
            <app-bandeau-erreur
              class="erreur-enregistrement"
              [message]="message"
              (reessayer)="enregistrer()"
              (fermer)="erreurEnregistrement.set(null)"
            />
          }
          @if (erreurModule(); as affichee) {
            <app-bandeau-erreur
              class="erreur-module"
              [message]="affichee.message"
              (reessayer)="affichee.reessayer()"
              (fermer)="erreurModule.set(null)"
            />
          }
          @if (erreurTheme(); as affichee) {
            <app-bandeau-erreur
              class="erreur-theme"
              [message]="affichee.message"
              (reessayer)="affichee.reessayer()"
              (fermer)="erreurTheme.set(null)"
            />
          }
          @if (erreurMots(); as message) {
            <app-bandeau-erreur
              class="erreur-mots"
              [message]="message"
              (reessayer)="chargerMots(courante.id)"
              (fermer)="erreurMots.set(null)"
            />
          }
          @if (echecAjout(); as echec) {
            <app-bandeau-erreur
              class="erreur-ajout"
              [message]="messageEchecAjout(echec)"
              (reessayer)="reessayerAjouts()"
              (fermer)="echecAjout.set(null)"
            />
          }
          @if (echecRetrait(); as echec) {
            <app-bandeau-erreur
              class="erreur-retrait"
              [message]="messageEchecRetrait(echec)"
              [reessayable]="!retraitLotEnCours()"
              (reessayer)="reessayerRetraits()"
              (fermer)="echecRetrait.set(null)"
            />
          }
          @if (echecRetablissement(); as echec) {
            <app-bandeau-erreur
              class="erreur-retablissement"
              [message]="messageEchecRetablissement(echec)"
              [reessayable]="echec.reessayable"
              (reessayer)="reessayerRetablissement(echec)"
              (fermer)="echecRetablissement.set(null)"
            />
          }
          @if (erreurPictogramme(); as message) {
            <app-bandeau-erreur
              class="erreur-pictogramme"
              [message]="message"
              [reessayable]="false"
              (fermer)="erreurPictogramme.set(null)"
            />
          }
          @if (erreurListes(); as message) {
            <app-bandeau-erreur
              class="erreur-listes"
              [message]="message"
              (reessayer)="chargerListes(courante.albumId)"
              (fermer)="erreurListes.set(null)"
            />
          }
          <section class="entete" aria-labelledby="entete-titre">
            <span class="entete__couverture" aria-hidden="true">
              <mat-icon svgIcon="livre" />
            </span>
            <div class="entete__corps">
              <p class="entete__rubrique">Préparation</p>
              <div class="entete__ligne-titre">
                <h1 id="entete-titre" class="entete__titre">{{ nomPreparation(courante) }}</h1>
                @if (albumCorrigeable(); as corrigeable) {
                  <button
                    #declencheurAlbum
                    matIconButton
                    class="entete__actions-album"
                    type="button"
                    aria-label="Actions de l'album"
                    [matMenuTriggerFor]="menuAlbum"
                  >
                    <mat-icon svgIcon="actions" aria-hidden="true" />
                  </button>
                  <mat-menu #menuAlbum="matMenu">
                    <button mat-menu-item type="button" (click)="corrigerAlbum(corrigeable)">
                      Corriger l'album
                    </button>
                  </mat-menu>
                }
              </div>
              <div class="entete__meta">
                <app-repere-section [section]="courante.section" />
                @if (saisieModule(); as saisie) {
                  <app-champ-nom-module
                    class="entete__saisie-module"
                    [etiquette]="saisie.module ? 'Nouveau nom du module' : 'Nom du nouveau module'"
                    [libelleValider]="saisie.module ? 'Renommer' : 'Ajouter'"
                    [valeurInitiale]="saisie.module?.nom ?? ''"
                    [enCours]="saisieEnCours()"
                    [erreur]="erreurSaisieModule()"
                    (valider)="validerSaisieModule($event)"
                    (annuler)="fermerSaisieModule()"
                  />
                } @else if (listesChargees()) {
                  <mat-form-field class="entete__champ entete__module" subscriptSizing="dynamic">
                    <mat-label>Module</mat-label>
                    <mat-select
                      #listeModule
                      [value]="module()"
                      (selectionChange)="choisirModule($event.value)"
                    >
                      <mat-option [value]="null">Aucun module</mat-option>
                      @for (choix of modules(); track choix.id) {
                        <mat-option [value]="choix.id">{{ choix.nom }}</mat-option>
                      }
                      <mat-option class="entete__nouveau-module" [value]="optionNouveauModule">
                        <mat-icon svgIcon="plus" aria-hidden="true" />
                        Nouveau module
                      </mat-option>
                    </mat-select>
                  </mat-form-field>
                  @if (moduleGerable(); as gere) {
                    <button
                      matIconButton
                      class="entete__actions-module"
                      type="button"
                      aria-label="Actions du module"
                      [disabled]="suppressionEnCours()"
                      [matMenuTriggerFor]="menuModule"
                    >
                      <mat-icon svgIcon="actions" aria-hidden="true" />
                    </button>
                    <mat-menu #menuModule="matMenu">
                      <button mat-menu-item type="button" (click)="ouvrirRenommage(gere)">
                        Renommer
                      </button>
                      <button mat-menu-item type="button" (click)="supprimerModule(gere)">
                        Supprimer
                      </button>
                    </mat-menu>
                  }
                } @else if (courante.nomModule) {
                  <span class="entete__nom-module">{{ courante.nomModule }}</span>
                }
                @if (themeARenommer(); as aRenommer) {
                  <app-champ-nom-module
                    class="entete__saisie-module"
                    etiquette="Nouveau nom du thème"
                    libelleValider="Renommer"
                    [valeurInitiale]="aRenommer.nom"
                    [enCours]="renommageThemeEnCours()"
                    [erreur]="erreurRenommageTheme()"
                    (valider)="validerRenommageTheme($event)"
                    (annuler)="fermerRenommageTheme()"
                  />
                } @else if (listesChargees()) {
                  <app-champ-themes
                    class="entete__themes"
                    etiquette="Thème par défaut"
                    [themes]="themes()"
                    [choisis]="themesChoisis()"
                    [limite]="1"
                    [gerable]="themeGerable()"
                    [enCours]="creationThemeEnCours()"
                    [erreur]="erreurCreationTheme()"
                    (choisisChange)="choisirTheme($event[0] ?? null)"
                    (creer)="creerTheme($event)"
                    (renommer)="ouvrirRenommageTheme($event)"
                    (supprimer)="supprimerTheme($event)"
                  />
                } @else if (courante.nomThemeDefaut) {
                  <span class="entete__nom-theme"
                    ><span class="cm-visuellement-masque">Thème par défaut : </span
                    >{{ courante.nomThemeDefaut }}</span
                  >
                }
              </div>
              <div class="entete__bas">
                <p class="entete__compteur">
                  <strong>{{ libelleMots(nombreMots()) }}</strong
                  >,
                  {{ libelleIllustres(nombreIllustres(), nombreMots()) }}
                </p>
                <mat-form-field class="entete__champ entete__temps" subscriptSizing="dynamic">
                  <mat-label>Temps passé (facultatif)</mat-label>
                  <mat-icon matPrefix svgIcon="horloge" aria-hidden="true" />
                  <input
                    matInput
                    type="text"
                    inputmode="decimal"
                    autocomplete="off"
                    [formControl]="tempsPasse"
                    (blur)="quitterTempsPasse()"
                  />
                  <span matTextSuffix>h</span>
                  @if (tempsPasse.hasError('heures')) {
                    <mat-error>{{ messageTempsInvalide }}</mat-error>
                  }
                </mat-form-field>
              </div>
            </div>
            <a
              matButton="filled"
              class="entete__generer"
              routerLink="/fiches/generer"
              [queryParams]="{ preparation: courante.id }"
            >
              Générer une fiche
            </a>
          </section>
          @if (mots(); as motsCharges) {
            <app-saisie-rapide
              [focusInitial]="motsCharges.length === 0"
              [idListe]="detection.idListe"
              [deplie]="detection.deplie()"
              [idActif]="detection.idActif()"
              (ajouter)="ajouterMot($event)"
              (naviguer)="detection.naviguer($event)"
              (saisieModifiee)="saisieTapee.set($event)"
            />
            <app-panneau-detection
              #detection
              [preparationId]="courante.id"
              [saisie]="saisieTapee()"
              [envoyerNouveauSens]="ajouterAvecNouveauSens"
              (retenir)="retenirImage($event)"
              (focusChamp)="rendreFocusChamp()"
            />
            <app-encart-mots-deja-illustres
              [preparationId]="courante.id"
              [motsPresents]="motsPresents()"
              (ajoutes)="ajouterReprises($event)"
              (annonce)="annonces.annoncer($event)"
              (focusChamp)="rendreFocusChamp()"
            />
            <app-barre-actions-lot
              class="mots__barre-lot"
              [nombre]="selection.nombre()"
              [libelleNombre]="libelleSelectionMots"
              [ouverte]="versement.recapitulatif() !== null || versement.erreur() !== null"
              [figee]="selection.figee() || actionsLotIndisponibles()"
              [annoncer]="!versement.enCours() && versement.recapitulatif() === null"
              (toutSelectionner)="toutSelectionner()"
              (deselectionner)="deselectionner()"
            >
              @if (selection.nombre() > 0) {
                <button
                  matButton="tonal"
                  class="mots__verser"
                  type="button"
                  disabledInteractive
                  [disabled]="versement.enCours() || actionsLotIndisponibles()"
                  [attr.aria-busy]="versement.enCours()"
                  (click)="verserSelection()"
                >
                  {{ versement.enCours() ? libelleVersementEnCours : 'Verser' }}
                </button>
                <button
                  matButton
                  class="mots__retirer-lot"
                  type="button"
                  disabledInteractive
                  [disabled]="versement.enCours() || actionsLotIndisponibles()"
                  (click)="retirerSelection()"
                >
                  Retirer de la préparation
                </button>
              }
              <app-recapitulatif-versement-lot
                barreActionsLotSuite
                libelleRefusees="Mots non versés"
                [recapitulatif]="versement.recapitulatif()"
                [erreur]="versement.erreur()"
                (reessayer)="reessayerVersement()"
                (fermerErreur)="fermerErreurVersement()"
                (fermerRecapitulatif)="fermerRecapitulatif()"
              />
            </app-barre-actions-lot>
            @if (motsCharges.length > 0) {
              <section class="mots" aria-labelledby="mots-titre">
                <h2 id="mots-titre" class="mots__titre">Mots de la préparation</h2>
                <ul class="mots__grille">
                  @for (mot of motsCharges; track mot.id) {
                    <li class="mots__element" [class.mots__element--a-illustrer]="!mot.illustre">
                      <app-carte-mot
                        [mot]="mot"
                        [theme]="nomTheme(mot)"
                        (retirer)="retirerMot(mot)"
                        (changerTheme)="ouvrirThemeMot(mot)"
                        [preparationId]="courante.id"
                        (televerser)="ouvrirTeleverser(mot)"
                        (illustre)="appliquerPictogramme($event)"
                        (aRecharger)="signalerMotChange(mot, $event)"
                        (choisirImage)="ouvrirChoixImage(mot)"
                        [selectionnee]="selection.estSelectionne(mot.id)"
                        [selectionActive]="selection.active()"
                        [selectionFigee]="selection.figee()"
                        [retraitIndisponible]="retraitLotEnCours()"
                        (basculerSelection)="basculerSelection(mot.id, $event)"
                      />
                    </li>
                  }
                </ul>
              </section>
            }
          } @else if (!erreurMots()) {
            <app-squelette forme="carte" [nombre]="3" />
          }
          <p class="cm-visuellement-masque" aria-live="polite">{{ annonces.texte() }}</p>
        } @else if (chargementEnCours()) {
          <app-squelette forme="texte" [nombre]="3" />
        }
      </div>
      <!-- Panneau de choix d'Image, chargé à la demande (import dynamique) : le paquet initial reste sous 600 kB. -->
      <ng-container #emplacementChoix />
      @if (carteOuverte(); as ouverte) {
        <app-carte-identite
          class="disposition__panneau"
          [imageId]="ouverte.imageId"
          (fermer)="fermerCarteIdentite()"
          (supprimee)="imageSupprimee($event)"
          [appliquer]="appliquerCarteIdentite"
        />
      }
    </div>
  `,
})
export class Preparation {
  private readonly api = inject(Api);
  private readonly titre = inject(Title);
  private readonly compteCourant = inject(CompteCourant);
  private readonly confirmation = inject(DialogueConfirmation);
  private readonly injecteur = inject(Injector);
  private readonly bandeauAnnuler = inject(BandeauAnnuler);
  private readonly destruction = inject(DestroyRef);
  private readonly dialogues = inject(MatDialog);
  /** Seules écritures de la liste des Mots. */
  private readonly grille = inject(GrilleMots);
  /** Seule écriture de la région `aria-live`. */
  protected readonly annonces = inject(Annonces);

  /** Identifiant de la Préparation, lu dans l'URL (`withComponentInputBinding`). */
  readonly id = input.required<string>();

  protected readonly libelleMots = libelleMots;
  protected readonly nomPreparation = nomPreparation;
  protected readonly libelleIllustres = libelleIllustres;
  protected readonly messageTempsInvalide = MESSAGE_TEMPS_PASSE_INVALIDE;
  protected readonly optionNouveauModule = OPTION_NOUVEAU_MODULE;
  protected readonly messageEchecAjout = messageEchecAjout;
  protected readonly messageEchecRetrait = messageEchecRetrait;
  protected readonly messageEchecRetablissement = messageEchecRetablissement;

  /** Préparation telle que le back l'a renvoyée en dernier. */
  protected readonly preparation = signal<PreparationDto | null>(null);
  protected readonly chargementEnCours = signal(false);
  protected readonly erreur = signal<string | null>(null);

  /** Valeurs affichées dans l'En-tête, envoyées à chaque enregistrement. */
  protected readonly module = signal<string | null>(null);
  protected readonly theme = signal<string | null>(null);
  protected readonly tempsPasse = new FormControl('', {
    nonNullable: true,
    validators: heuresValides,
  });

  /** Album de la Préparation, lu avec les listes : son créateur décide du menu « Actions de l'album ». */
  protected readonly album = signal<AlbumDto | null>(null);
  protected readonly modules = signal<ModuleDto[]>([]);
  protected readonly themes = signal<ThemeDto[]>([]);
  protected readonly erreurListes = signal<string | null>(null);
  protected readonly erreurEnregistrement = signal<string | null>(null);
  /** Vrai une fois les listes chargées : la liste Module, avec « Nouveau module », s'affiche alors toujours. */
  protected readonly listesChargees = signal(false);

  /** Champ en ligne du nom d'un Module, ouvert à la place de la liste Module. */
  protected readonly saisieModule = signal<SaisieModule | null>(null);
  protected readonly saisieEnCours = signal(false);
  protected readonly erreurSaisieModule = signal<string | null>(null);
  protected readonly suppressionEnCours = signal(false);
  /** Échec d'une suppression de Module, ou de la relecture qui la suit. */
  protected readonly erreurModule = signal<ErreurAffichee | null>(null);
  private readonly listeModule = viewChild<MatSelect>('listeModule');
  private readonly declencheurAlbum = viewChild('declencheurAlbum', {
    read: ElementRef<HTMLButtonElement>,
  });
  private readonly champThemes = viewChild(ChampThemes);

  /** Thème par défaut choisi, en liste pour le Champ à étiquettes (une étiquette au plus). */
  protected readonly themesChoisis = computed(() => {
    const theme = this.theme();
    return theme === null ? [] : [theme];
  });
  protected readonly creationThemeEnCours = signal(false);
  protected readonly erreurCreationTheme = signal<string | null>(null);
  /** Thème en cours de renommage : le champ en ligne remplace le Champ à étiquettes. */
  protected readonly themeARenommer = signal<ThemeDto | null>(null);
  protected readonly renommageThemeEnCours = signal(false);
  protected readonly erreurRenommageTheme = signal<string | null>(null);
  /** Échec d'une suppression de Thème, ou de la relecture qui la suit. */
  protected readonly erreurTheme = signal<ErreurAffichee | null>(null);
  private suppressionThemeEnCours = false;

  /** Le menu d'une étiquette n'est proposé qu'à son créateur et à l'administrateur (le back revérifie). */
  protected readonly themeGerable = computed(() => {
    const compte = this.compteCourant.compte();
    return (theme: ThemeDto) =>
      compte !== null && (compte.administrateur || theme.createurId === compte.id);
  });

  /** Module choisi, si l'enseignant peut le renommer ou le supprimer : son créateur, ou l'administrateur. */
  protected readonly moduleGerable = computed(() => {
    const choisi = this.modules().find((module) => module.id === this.module());
    const compte = this.compteCourant.compte();
    if (choisi === undefined || compte === null) {
      return null;
    }
    return compte.administrateur || choisi.createurId === compte.id ? choisi : null;
  });

  /** Album de la Préparation, si l'enseignant peut le corriger : son créateur, ou l'administrateur. */
  protected readonly albumCorrigeable = computed(() => {
    const album = this.album();
    const compte = this.compteCourant.compte();
    if (album === null || compte === null) {
      return null;
    }
    return compte.administrateur || album.createurId === compte.id ? album : null;
  });

  /** Nom de chaque Thème par identifiant, `null` tant que les Thèmes ne sont pas chargés. */
  private readonly nomsThemes = computed(() =>
    this.listesChargees() ? new Map(this.themes().map((theme) => [theme.id, theme.nom])) : null,
  );

  /** Mots de la Préparation dans l'ordre de leur place ; `null` tant qu'ils ne sont pas chargés (`GrilleMots`). */
  protected readonly mots = this.grille.mots;
  protected readonly erreurMots = signal<string | null>(null);
  /** Refus du choix d'un pictogramme pour un Mot illustré entre-temps (autre onglet), `null` sinon. */
  protected readonly erreurPictogramme = signal<string | null>(null);
  protected readonly echecAjout = signal<EchecAjout | null>(null);
  /** Compteur de l'En-tête : la Grille une fois chargée, sinon le nombre lu avec la Préparation. */
  protected readonly nombreMots = computed(
    () => this.mots()?.length ?? this.preparation()?.nombreMots ?? 0,
  );
  /** Compteur « M déjà illustrés » : la Grille une fois chargée, sinon le nombre lu avec la Préparation. */
  protected readonly nombreIllustres = computed(
    () => this.grille.nombreIllustres() ?? this.preparation()?.nombreIllustres ?? 0,
  );
  /** Mots du Lexique de la Grille : l'Encart « mots déjà illustrés » ne les propose plus. */
  protected readonly motsPresents = this.grille.motsPresents;
  private readonly saisieRapide = viewChild(SaisieRapide);
  private readonly encart = viewChild(EncartMotsDejaIllustres);
  private readonly panneauDetection = viewChild(PanneauDetection);
  /** Saisie en cours du Champ de saisie rapide, suivie par le Panneau de détection. */
  protected readonly saisieTapee = signal('');
  /** Panneau Carte d'identité ouvert : le Mot dont la vignette l'a ouvert et son Image ; un seul à la fois. */
  protected readonly carteOuverte = signal<{
    readonly motId: string;
    readonly imageId: string;
  } | null>(null);
  private readonly panneauCarteIdentite = viewChild(CarteIdentite);
  /**
   * Panneau de choix d'Image ouvert : le Mot dont la vignette l'a ouvert. Un seul panneau latéral à la fois : il exclut
   * le Panneau Carte d'identité.
   */
  protected readonly choixOuvert = signal<string | null>(null);
  /** Mot du Panneau de choix d'Image, à jour de la Grille ; `null` si le panneau est fermé. */
  protected readonly motChoixImage = computed(() => {
    const motId = this.choixOuvert();
    return motId === null ? null : (this.mots()?.find((mot) => mot.id === motId) ?? null);
  });
  /** Vrai quand un panneau latéral (choix d'Image ou Carte d'identité) est ouvert. */
  protected readonly panneauOuvert = computed(
    () => this.carteOuverte() !== null || this.motChoixImage() !== null,
  );
  private readonly tachesEnCours = inject(PendingTasks);
  /** Emplacement du Panneau de choix d'Image, créé à la demande après le chargement de son code. */
  private readonly emplacementChoix = viewChild('emplacementChoix', { read: ViewContainerRef });
  private panneauChoix: ComponentRef<PanneauChoixImage> | null = null;
  private codePanneauChoix: Promise<typeof import('./panneau-choix-image')> | null = null;
  /** Sous 600 px de large, le Panneau Carte d'identité couvre l'écran. */
  protected readonly pleinEcran = toSignal(
    inject(BreakpointObserver)
      .observe(Breakpoints.XSmall)
      .pipe(map((etat) => etat.matches)),
    { initialValue: false },
  );
  /** Panneau ouvert en plein écran : la page dessous est inerte (ni Tab ni lecteur d'écran). */
  protected readonly pageInerte = computed(() => this.panneauOuvert() && this.pleinEcran());
  private readonly cartesMots = viewChildren(CarteMot);

  /** Identifiants des Mots de la Grille, dans son ordre. */
  private readonly ordreMots = computed(() => (this.mots() ?? []).map((mot) => mot.id));
  /** Mots sélectionnés (story 3.3, partie 3b), dans l'ordre de la Grille. */
  protected readonly selection = new Selection(() => this.ordreMots());
  /** Mots sélectionnés, à jour de la Grille, dans son ordre. */
  private readonly motsSelectionnes = computed(() => {
    const selectionnes = new Set(this.selection.identifiants());
    return (this.mots() ?? []).filter((mot) => selectionnes.has(mot.id));
  });
  /** Versement en lot des Images des Mots sélectionnés (`commun/versement`, partagé avec la Banque). */
  protected readonly versement = new VersementLot({
    selection: this.selection,
    imagesSelectionnees: () =>
      new Set(this.motsSelectionnes().flatMap((mot) => (mot.image ? [mot.image.id] : []))),
    appliquer: (imageIds) => this.appliquerVersement(imageIds),
  });
  protected readonly libelleSelectionMots = libelleSelectionMots;
  protected readonly libelleVersementEnCours = LIBELLE_VERSEMENT_EN_COURS;
  private readonly recapitulatifLot = viewChild(RecapitulatifVersementLot);
  /** Vrai pendant un retrait en lot : sélection figée, actions en lot et « Retirer » des Cartes en attente. */
  protected readonly retraitLotEnCours = signal(false);
  /** Relectures des Mots en cours. */
  private readonly lecturesMots = signal(0);
  /**
   * Actions de la Barre d'actions en lot indisponibles : retrait en lot en cours, Grille relue ou en échec de lecture
   * (comme la Banque pendant un rechargement).
   */
  protected readonly actionsLotIndisponibles = computed(
    () => this.retraitLotEnCours() || this.lecturesMots() > 0 || this.erreurMots() !== null,
  );

  protected readonly echecRetrait = signal<EchecRetrait | null>(null);
  protected readonly echecRetablissement = signal<EchecRetablissement | null>(null);
  /** Ajouts en attente d'envoi (saisies et réutilisations), dans l'ordre des gestes ; envoyés un à un. */
  private fileAjouts: Ajout[] = [];
  private ajoutEnCours = false;

  /** Numéro du dernier chargement : la réponse d'une Préparation quittée depuis n'écrit rien. */
  private dernierChargement = 0;
  /** Vrai pendant un enregistrement : un changement survenu entre-temps est envoyé après lui. */
  private enregistrementEnCours = false;
  private enregistrementEnAttente = false;

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => void this.charger(id));
    });
    effect(() => {
      const emplacement = this.emplacementChoix();
      const mot = this.motChoixImage();
      const preparationId = this.id();
      if (emplacement !== undefined) {
        untracked(() => void this.afficherChoixImage(emplacement, mot, preparationId));
      }
    });
    // Un Mot qui quitte la Grille (retrait, relecture, autre Préparation) sort de la sélection.
    effect(() => {
      const ids = this.ordreMots();
      untracked(() => this.selection.garderSeulement(ids));
    });
  }

  /**
   * Crée le Panneau de choix d'Image à la première ouverture, une fois son code chargé, et lui passe le Mot à jour ; le
   * détruit à la fermeture.
   */
  private async afficherChoixImage(
    emplacement: ViewContainerRef,
    mot: MotPreparationDto | null,
    preparationId: string,
  ): Promise<void> {
    if (mot === null) {
      emplacement.clear();
      this.panneauChoix = null;
      return;
    }
    if (this.panneauChoix === null) {
      const fin = this.tachesEnCours.add();
      try {
        this.codePanneauChoix ??= import('./panneau-choix-image');
        let code: typeof import('./panneau-choix-image');
        try {
          code = await this.codePanneauChoix;
        } catch {
          // Code introuvable (hors ligne, nouvelle version déployée) : rien ne reste ouvert, un prochain clic réessaie.
          this.codePanneauChoix = null;
          this.choixOuvert.set(null);
          this.annonces.annoncer(MESSAGE_RESEAU);
          return;
        }
        const { PanneauChoixImage } = code;
        // Fermé ou déjà créé pendant le chargement : la dernière demande l'emporte.
        if (this.motChoixImage() === null || this.panneauChoix !== null) {
          return;
        }
        const panneau = emplacement.createComponent(PanneauChoixImage);
        panneau.location.nativeElement.classList.add('disposition__panneau');
        panneau.instance.fermer.subscribe(() => this.fermerChoixImage());
        // Rappels plutôt que sorties : une réponse s'applique même panneau fermé ou passé à un autre Mot (B-2).
        panneau.setInput('appliquerChoix', this.appliquerChoixImage);
        panneau.setInput('appliquerSens', this.appliquerChangementSens);
        panneau.instance.ouvrirCarteIdentite.subscribe(() => {
          const courant = this.motChoixImage();
          if (courant !== null) {
            this.ouvrirCarteIdentite(courant);
          }
        });
        panneau.instance.ajouterImage.subscribe((declencheur) => {
          const courant = this.motChoixImage();
          if (courant !== null) {
            void this.ajouterImageDepuisChoix(courant, declencheur);
          }
        });
        this.panneauChoix = panneau;
      } finally {
        fin();
      }
    }
    const courant = this.motChoixImage();
    if (this.panneauChoix !== null && courant !== null) {
      this.panneauChoix.setInput('preparationId', preparationId);
      this.panneauChoix.setInput('mot', courant);
    }
  }

  async charger(id: string): Promise<void> {
    const numero = ++this.dernierChargement;
    this.chargementEnCours.set(true);
    this.preparation.set(null);
    this.album.set(null);
    this.modules.set([]);
    this.themes.set([]);
    this.erreurListes.set(null);
    this.erreurEnregistrement.set(null);
    this.listesChargees.set(false);
    this.saisieModule.set(null);
    this.erreurSaisieModule.set(null);
    this.erreurModule.set(null);
    this.erreurCreationTheme.set(null);
    this.themeARenommer.set(null);
    this.erreurRenommageTheme.set(null);
    this.erreurTheme.set(null);
    this.enregistrementEnAttente = false;
    this.grille.vider();
    // Le Champ de saisie rapide est recréé vide : la détection ne suit plus l'ancienne saisie.
    this.saisieTapee.set('');
    this.erreurMots.set(null);
    this.erreurPictogramme.set(null);
    this.echecAjout.set(null);
    this.echecRetrait.set(null);
    this.echecRetablissement.set(null);
    this.annonces.effacer();
    this.carteOuverte.set(null);
    this.choixOuvert.set(null);
    // La sélection, le récapitulatif et l'échec d'un versement valent pour la Préparation quittée.
    this.selection.reinitialiser();
    this.versement.changerDeContexte();
    this.retraitLotEnCours.set(false);
    // Une Création de Sens en attente n'est pas envoyée : elle reste ouverte avec l'erreur.
    for (const ajout of this.fileAjouts) {
      ajout.issue?.rejeter(new Error(ERREUR_AJOUT_ABANDONNE));
    }
    this.fileAjouts = [];
    try {
      const preparation = await this.api.invoke(lirePreparation, { id });
      if (numero === this.dernierChargement) {
        this.module.set(preparation.moduleId ?? null);
        this.theme.set(preparation.themeDefautId ?? null);
        this.tempsPasse.reset(minutesEnHeures(preparation.tempsPasseMinutes));
        this.preparation.set(preparation);
        this.erreur.set(null);
        this.titre.setTitle(`${nomPreparation(preparation)} · corpus-mots`);
        void this.chargerListes(preparation.albumId);
        void this.chargerMots(preparation.id);
      }
    } catch (erreur) {
      if (numero === this.dernierChargement) {
        this.erreur.set(messageErreur(erreur));
      }
    } finally {
      if (numero === this.dernierChargement) {
        this.chargementEnCours.set(false);
      }
    }
  }

  /** Album, Modules de l'Album et Thèmes ; en échec, leur propre Bandeau d'erreur, l'En-tête reste affiché. */
  async chargerListes(albumId: string): Promise<void> {
    const numero = this.dernierChargement;
    try {
      const [album, modules, themes] = await Promise.all([
        this.api.invoke(lireAlbum, { id: albumId }),
        this.api.invoke(listerModulesDeLAlbum, { id: albumId }),
        this.api.invoke(listerThemes),
      ]);
      if (numero === this.dernierChargement) {
        this.album.set(album);
        this.modules.set(modules);
        this.themes.set(themes);
        this.listesChargees.set(true);
        this.erreurListes.set(null);
      }
    } catch (erreur) {
      if (numero === this.dernierChargement) {
        this.erreurListes.set(messageErreur(erreur));
      }
    }
  }

  /**
   * Mots de la Préparation ; en échec, leur propre Bandeau d'erreur, l'En-tête reste affiché. Une écriture locale
   * pendant la lecture (ajout, reprise, retrait, Thème, Sens, Image) l'emporte : la liste lue est ignorée, sans fusion,
   * puis relue au plus `relances` fois. Vrai si la liste lue a fermé un panneau latéral dont le Mot n'y est plus (le
   * focus est alors déjà envoyé au Champ de saisie rapide).
   */
  async chargerMots(id: string, relances = 0): Promise<boolean> {
    this.lecturesMots.update((lectures) => lectures + 1);
    try {
      return await this.lireMots(id, relances);
    } finally {
      this.lecturesMots.update((lectures) => lectures - 1);
    }
  }

  private async lireMots(id: string, relances: number): Promise<boolean> {
    const numero = this.dernierChargement;
    this.erreurMots.set(null);
    for (let reste = relances; reste >= 0; reste--) {
      const revision = this.grille.revision();
      try {
        const mots = await this.api.invoke(listerMotsPreparation, { id });
        if (numero !== this.dernierChargement) {
          return false;
        }
        const avant = this.mots();
        if (this.grille.charger(mots, revision)) {
          return this.fermerPanneauSansMot(avant);
        }
      } catch (erreur) {
        if (numero === this.dernierChargement) {
          this.erreurMots.set(messageErreur(erreur));
        }
        return false;
      }
    }
    return false;
  }

  /**
   * Entrée dans le Champ de saisie rapide : avec une Image choisie dans le Panneau de détection, son Mot est ajouté avec
   * elle ; sinon la saisie (ou le Mot du Sens choisi) est ajoutée, et c'est le back qui lui lie la première Image
   * proposée, celle que le panneau met en avant, ou l'ajoute « à illustrer » s'il n'en a aucune (story 2.11) : le
   * résultat ne dépend pas d'une détection encore attendue. L'ajout attend son tour, derrière les précédents.
   */
  protected ajouterMot(saisie: string): void {
    const panneau = this.panneauDetection();
    const image = panneau?.choix() ?? null;
    const sens = image === null ? (panneau?.choixSens() ?? null) : null;
    this.fileAjouts.push(
      image !== null ? { saisie, image } : sens !== null ? { saisie, sens } : { saisie },
    );
    void this.envoyerAjouts();
  }

  /**
   * « Créer le sens » dans le Panneau de détection : le Mot est ajouté avec le Sens tapé, derrière les ajouts en
   * attente ; la promesse suit la réponse (rejetée en cas de refus, que la Création de Sens affiche).
   */
  protected readonly ajouterAvecNouveauSens = (sens: AjoutAvecSens): Promise<void> =>
    new Promise<void>((resoudre, rejeter) => {
      const champ = this.saisieTapee().trim();
      // Mot nouveau : le back crée le Mot affiché par le panneau, pas une frappe plus récente du champ.
      const saisie = sens.motId === null || champ === '' ? sens.forme : champ;
      this.fileAjouts.push({ saisie, sens, issue: { champ, resoudre, rejeter } });
      void this.envoyerAjouts();
    });

  /** Mots repris depuis l'Encart « mots déjà illustrés » : ils arrivent à leur place, en fin de Grille. */
  protected ajouterReprises(ajoutes: readonly MotPreparationDto[]): void {
    for (const ajoute of ajoutes) {
      this.grille.ajouter(ajoute);
    }
  }

  /** Puce de Sens choisie ou Création de Sens repliée : le focus revient au Champ de saisie rapide. */
  protected rendreFocusChamp(): void {
    this.saisieRapide()?.focus();
  }

  /** Clic sur une Image du Panneau de détection : son Mot est ajouté avec elle ; le champ est vidé et garde le focus. */
  protected retenirImage(image: ChoixImage): void {
    const saisie = this.saisieTapee().trim();
    this.saisieRapide()?.vider();
    this.fileAjouts.push({ saisie: saisie === '' ? image.forme : saisie, image });
    void this.envoyerAjouts();
  }

  /** « Réessayer » : les Mots en échec repartent, dans leur ordre, derrière ceux qui attendent déjà. */
  protected reessayerAjouts(): void {
    const echec = this.echecAjout();
    this.echecAjout.set(null);
    if (echec !== null) {
      this.fileAjouts.push(...echec.ajouts);
      void this.envoyerAjouts();
    }
  }

  /** Envoie les ajouts en attente un à un, chacun après la réponse du précédent. */
  private async envoyerAjouts(): Promise<void> {
    if (this.ajoutEnCours) {
      return;
    }
    this.ajoutEnCours = true;
    try {
      let ajout = this.fileAjouts.shift();
      while (ajout !== undefined) {
        await this.envoyerAjout(ajout);
        ajout = this.fileAjouts.shift();
      }
    } finally {
      this.ajoutEnCours = false;
    }
  }

  private async envoyerAjout(ajout: Ajout): Promise<void> {
    const preparation = this.preparation();
    if (preparation === null) {
      ajout.issue?.rejeter(new Error(ERREUR_AJOUT_ABANDONNE));
      return;
    }
    const numero = this.dernierChargement;
    const { saisie, image, sens, issue } = ajout;
    try {
      const ajoute =
        image !== undefined
          ? await this.api.invoke(reutiliserImageMotPreparation, {
              id: preparation.id,
              body: { motId: image.motId, imageId: image.imageId },
            })
          : await this.api.invoke(ajouterMotPreparation, {
              id: preparation.id,
              body: {
                saisie,
                ...(sens?.motId ? { motId: sens.motId } : {}),
                ...(sens?.sensId ? { sensId: sens.sensId } : {}),
                ...(sens?.nouveauSens ? { nouveauSens: sens.nouveauSens } : {}),
              },
            });
      if (numero !== this.dernierChargement) {
        // Réponse d'une Préparation qui n'est plus affichée : rien n'est appliqué, la Création de Sens ne se replie pas.
        issue?.rejeter(new Error(ERREUR_AJOUT_ABANDONNE));
        return;
      }
      this.grille.ajouter(ajoute);
      if (issue !== undefined) {
        // Création de Sens : le champ est vidé (le panneau se masque), sauf s'il a changé depuis l'envoi, et reprend
        // le focus.
        if (this.saisieTapee().trim() === issue.champ) {
          this.saisieRapide()?.vider();
        } else {
          this.saisieRapide()?.focus();
        }
      }
      this.annonces.annoncer(
        sens !== undefined && image === undefined
          ? annonceAjoutAvecSens(ajoute)
          : image !== undefined || ajoute.image
            ? `« ${ajoute.forme} » ajouté avec son image.`
            : `« ${ajoute.forme} » ajouté.`,
      );
      issue?.resoudre();
    } catch (erreur) {
      if (issue !== undefined) {
        // Refus ou échec affiché dans la Création de Sens, qui reste ouverte : rien d'ajouté, saisie gardée.
        issue.rejeter(erreur);
        return;
      }
      if (numero !== this.dernierChargement) {
        return;
      }
      const code = codeErreur(erreur);
      if (code === 'preparation.mot_deja_present') {
        this.saisieRapide()?.refuser(messageMotDejaPresent(motDeLAjout(ajout)), saisie);
        return;
      }
      if (sens !== undefined && code !== null) {
        // Sens choisi refusé (devenu invisible entre-temps) : sous le champ, la saisie remise relance la détection.
        this.saisieRapide()?.refuser(
          code === 'preparation.sens_invalide' ? MESSAGE_SENS_PLUS_PROPOSE : messageErreur(erreur),
          saisie,
        );
        return;
      }
      if (image !== undefined && code !== null) {
        // Refus définitif : « Réessayer » échouerait de nouveau. Image indisponible : la saisie remise relance la
        // détection, l'enseignant choisit une autre Image ou Entrée sans Image. Autre refus (Préparation ou Mot
        // disparu, `ressource.introuvable`) : son message sous le champ, la saisie est remise.
        this.saisieRapide()?.refuser(
          CODES_IMAGE_INDISPONIBLE.has(code)
            ? MESSAGES_PAR_CODE['image.indisponible']
            : messageErreur(erreur),
          saisie,
        );
        return;
      }
      this.echecAjout.update((echec) => ({
        ajouts: [...(echec?.ajouts ?? []), ajout],
        message: messageErreur(erreur),
      }));
    }
  }

  /**
   * « Retirer » sur une Carte : elle disparaît aussitôt et le focus passe à la Carte voisine ; le retrait part ensuite.
   */
  protected retirerMot(mot: MotPreparationDto): void {
    const mots = this.mots();
    const preparation = this.preparation();
    const index = mots?.findIndex((autre) => autre.id === mot.id) ?? -1;
    if (mots === null || preparation === null || index < 0 || this.retraitLotEnCours()) {
      return;
    }
    const restants = mots.filter((autre) => autre.id !== mot.id);
    this.grille.retirer(mot.id);
    if (this.carteOuverte()?.motId === mot.id) {
      this.carteOuverte.set(null);
    }
    if (this.choixOuvert() === mot.id) {
      this.choixOuvert.set(null);
    }
    this.focaliserApresRendu(restants[index] ?? restants[index - 1]);
    void this.envoyerRetrait(preparation.id, mot);
  }

  /**
   * « Réessayer » : les Mots dont le retrait a échoué sont retirés de nouveau, un seul comme par « Retirer », plusieurs
   * comme un retrait en lot (un seul Bandeau « Annuler »). Indisponible pendant un retrait en lot.
   */
  protected reessayerRetraits(): void {
    const echec = this.echecRetrait();
    if (echec === null || this.retraitLotEnCours()) {
      return;
    }
    this.echecRetrait.set(null);
    if (echec.mots.length === 1) {
      this.retirerMot(echec.mots[0]);
    } else {
      this.retirerLot(new Set(echec.mots.map((mot) => mot.id)));
    }
  }

  /** « Réessayer » : le rétablissement repart. */
  protected reessayerRetablissement(echec: EchecRetablissement): void {
    this.echecRetablissement.set(null);
    if (echec.mots.length === 1) {
      void this.retablirMot(echec.preparationId, echec.mots[0], this.dernierChargement);
    } else {
      void this.retablirLot(echec.preparationId, echec.mots, this.dernierChargement);
    }
  }

  /**
   * Retire le Mot ; en cas de succès, le Bandeau « Annuler » propose de le rétablir avec le Sens et la place renvoyés.
   * En échec, la Carte revient à sa place et le Bandeau d'erreur nomme le Mot.
   */
  private async envoyerRetrait(preparationId: string, mot: MotPreparationDto): Promise<void> {
    const numero = this.dernierChargement;
    try {
      const retire = await this.api.invoke(retirerMotPreparation, {
        id: preparationId,
        motPreparationId: mot.id,
      });
      if (numero === this.dernierChargement) {
        // Le Mot retiré redevient candidat de l'Encart « mots déjà illustrés ».
        void this.encart()?.recharger();
        this.bandeauAnnuler.afficher(
          `« ${retire.forme} » retiré de la préparation.`,
          () => void this.retablirMot(preparationId, retire, numero),
          this.destruction,
        );
      }
    } catch (erreur) {
      if (numero !== this.dernierChargement) {
        return;
      }
      this.grille.ajouter(mot);
      this.echecRetrait.update((echec) => ({
        mots: [...(echec?.mots ?? []), mot],
        message: messageErreur(erreur),
      }));
    }
  }

  /**
   * Rétablit un Mot retiré, avec son Sens, à sa place si elle est libre (sinon le back le met en fin) ; son bouton
   * « Retirer » prend le focus. Le rétablissement est envoyé même si l'enseignant a ouvert une autre Préparation entre-
   * temps, mais il n'écrit alors rien dans la page : `numero` est le chargement où le retrait a réussi.
   */
  private async retablirMot(
    preparationId: string,
    retire: MotPreparationDto,
    numero: number,
  ): Promise<void> {
    try {
      const retabli = await this.envoyerRetablissement(preparationId, retire);
      if (numero === this.dernierChargement) {
        this.grille.ajouter(retabli);
        void this.encart()?.recharger();
        // L'Image retirée qui n'est plus proposable ou a changé de Sens n'est pas reliée : le Mot revient « à illustrer ».
        this.annonces.annoncer(
          retire.image && !retabli.image
            ? `« ${retabli.forme} » rétabli, sans son image, qui n'est plus disponible.`
            : `« ${retabli.forme} » rétabli.`,
        );
        this.focaliserApresRendu(retabli);
      }
    } catch (erreur) {
      if (numero !== this.dernierChargement) {
        return;
      }
      this.echecRetablissement.set({
        preparationId,
        mots: [retire],
        message: messageErreur(erreur),
        // Un refus du back (Mot revenu entre-temps, Sens disparu…) se répéterait : seuls le réseau et les 5xx se
        // réessaient.
        reessayable: erreurPassagere(erreur),
      });
      this.rendreFocusAuChampSiPerdu();
    }
  }

  /** Le Bandeau « Annuler » ou « Réessayer », qui avait le focus, a disparu : le focus revient au Champ de saisie. */
  private rendreFocusAuChampSiPerdu(): void {
    if (
      !(document.activeElement instanceof HTMLElement) ||
      document.activeElement === document.body
    ) {
      this.focaliserApresRendu(undefined);
    }
  }

  /** Rétablit `retire` avec son Sens, sa place, son Thème et son Image. */
  private envoyerRetablissement(
    preparationId: string,
    retire: MotPreparationDto,
  ): Promise<MotPreparationDto> {
    return this.api.invoke(retablirMotPreparation, {
      id: preparationId,
      body: {
        motId: retire.motId,
        sensId: retire.sens.id,
        ordre: retire.ordre,
        themeId: retire.themeId ?? null,
        imageId: retire.image?.id ?? null,
      },
    });
  }

  /**
   * « Retirer de la préparation » de la Barre d'actions en lot (story 3.3, partie 3b) : les Mots sélectionnés
   * disparaissent aussitôt de la Grille, les panneaux ouverts sur l'un d'eux se ferment, le focus va à la Carte qui suit
   * le dernier Mot retiré (sinon au Champ de saisie rapide), puis les retraits partent un par un dans l'ordre de la
   * Grille.
   */
  protected retirerSelection(): void {
    if (this.selection.figee() || this.versement.enCours() || this.actionsLotIndisponibles()) {
      return;
    }
    this.retirerLot(new Set(this.selection.identifiants()));
  }

  /** Retire en lot les Mots `ids` encore dans la Grille (sélection, ou « Réessayer » de plusieurs retraits). */
  private retirerLot(ids: ReadonlySet<string>): void {
    const mots = this.mots();
    const preparation = this.preparation();
    if (mots === null || preparation === null || this.retraitLotEnCours()) {
      return;
    }
    const lot = mots.filter((mot) => ids.has(mot.id));
    if (lot.length === 0) {
      return;
    }
    const dernier = mots.findIndex((mot) => mot.id === lot[lot.length - 1].id);
    const suivant = mots.slice(dernier + 1).find((mot) => !ids.has(mot.id));
    for (const mot of lot) {
      this.grille.retirer(mot.id);
    }
    this.selection.retirer(ids);
    const ouverte = this.carteOuverte();
    if (ouverte !== null && ids.has(ouverte.motId)) {
      this.carteOuverte.set(null);
    }
    const choix = this.choixOuvert();
    if (choix !== null && ids.has(choix)) {
      this.choixOuvert.set(null);
    }
    this.focaliserApresRendu(suivant);
    void this.envoyerRetraitsLot(preparation.id, lot);
  }

  /**
   * Retraits d'un lot, un par un : un Mot dont le retrait échoue revient aussitôt à sa place et le Bandeau d'erreur le
   * nomme. À la fin, l'Encart est relu une fois et un seul Bandeau « Annuler » porte les retraits réussis
   * (« N mots retirés de la préparation. », ou le message d'un retrait unitaire pour un seul Mot). Les retraits partent
   * même si une autre Préparation s'ouvre entre-temps, mais rien n'est plus écrit dans la page.
   */
  private async envoyerRetraitsLot(
    preparationId: string,
    lot: readonly MotPreparationDto[],
  ): Promise<void> {
    const numero = this.dernierChargement;
    const retires: MotPreparationDto[] = [];
    // Un seul Bandeau « Annuler » à la fois : rien d'autre ne retire pendant le lot.
    this.retraitLotEnCours.set(true);
    this.selection.figer(true);
    try {
      for (const mot of lot) {
        try {
          retires.push(
            await this.api.invoke(retirerMotPreparation, {
              id: preparationId,
              motPreparationId: mot.id,
            }),
          );
        } catch (erreur) {
          if (numero !== this.dernierChargement) {
            continue;
          }
          this.grille.ajouter(mot);
          this.echecRetrait.update((echec) => ({
            mots: [...(echec?.mots ?? []), mot],
            message: messageErreur(erreur),
          }));
        }
      }
    } finally {
      // Autre Préparation ouverte entre-temps : `charger` a déjà tout remis à zéro.
      if (numero === this.dernierChargement) {
        this.retraitLotEnCours.set(false);
        this.selection.figer(false);
      }
    }
    if (numero !== this.dernierChargement || retires.length === 0) {
      return;
    }
    // Les Mots retirés redeviennent candidats de l'Encart « mots déjà illustrés ».
    void this.encart()?.recharger();
    this.bandeauAnnuler.afficher(
      messageRetraitLot(retires),
      () =>
        retires.length === 1
          ? void this.retablirMot(preparationId, retires[0], numero)
          : void this.retablirLot(preparationId, retires, numero),
      this.destruction,
      // Plus d'un Mot retiré : geste en lot, sans minuterie (UX-DR-13, story 3.7).
      { lot: retires.length > 1 },
    );
  }

  /**
   * « Annuler » d'un retrait en lot : les Mots retirés sont rétablis un par un, chacun à sa place (si elle est libre),
   * puis l'Encart est relu une fois, « N mots rétablis. » est annoncé et le bouton « Retirer » du premier prend le focus.
   * Les rétablissements en échec sont nommés dans un seul Bandeau d'erreur. Comme pour un seul Mot, rien n'est écrit si
   * une autre Préparation s'est ouverte entre-temps.
   */
  private async retablirLot(
    preparationId: string,
    retires: readonly MotPreparationDto[],
    numero: number,
  ): Promise<void> {
    const retablis: MotPreparationDto[] = [];
    const echecs: MotPreparationDto[] = [];
    const erreurs: unknown[] = [];
    for (const retire of retires) {
      try {
        const retabli = await this.envoyerRetablissement(preparationId, retire);
        if (numero === this.dernierChargement) {
          this.grille.ajouter(retabli);
          retablis.push(retabli);
        }
      } catch (erreur) {
        echecs.push(retire);
        erreurs.push(erreur);
      }
    }
    if (numero !== this.dernierChargement) {
      return;
    }
    if (retablis.length > 0) {
      void this.encart()?.recharger();
      this.annonces.annoncer(
        retablis.length === 1
          ? `« ${retablis[0].forme} » rétabli.`
          : `${retablis.length} mots rétablis.`,
      );
    }
    if (echecs.length > 0) {
      // « Réessayer » seulement si chaque échec est passager ; le message vient d'un échec qui le justifie.
      const reessayable = erreurs.every((erreur) => erreurPassagere(erreur));
      const raison = reessayable
        ? erreurs[erreurs.length - 1]
        : erreurs.find((erreur) => !erreurPassagere(erreur));
      this.echecRetablissement.set({
        preparationId,
        mots: echecs,
        message: messageErreur(raison),
        reessayable,
      });
    }
    if (retablis.length > 0) {
      this.focaliserApresRendu(retablis[0]);
    } else {
      this.rendreFocusAuChampSiPerdu();
    }
  }

  /** Case de sélection d'une Carte : bascule, ou plage (Maj+clic) ; le récapitulatif se ferme. */
  protected basculerSelection(motId: string, geste: BasculeSelection): void {
    if (this.selection.figee()) {
      return;
    }
    this.versement.fermerRecapitulatifLibre();
    if (geste.plage) {
      this.selection.selectionnerPlage(motId);
    } else {
      this.selection.basculer(motId);
    }
  }

  /** « Tout sélectionner » : tous les Mots de la Grille. */
  protected toutSelectionner(): void {
    if (this.selection.figee() || this.actionsLotIndisponibles()) {
      return;
    }
    this.versement.fermerRecapitulatifLibre();
    this.selection.toutSelectionner();
  }

  /** « Désélectionner » : sélection vide ; la barre disparaît, le focus va au Champ de saisie rapide s'il est perdu. */
  protected deselectionner(): void {
    if (this.selection.figee() || this.actionsLotIndisponibles()) {
      return;
    }
    this.versement.fermerRecapitulatifLibre();
    this.selection.toutDeselectionner();
    this.rendreFocusSiPerdu();
  }

  protected fermerRecapitulatif(): void {
    this.versement.fermerRecapitulatif();
    this.rendreFocusSiPerdu();
  }

  /** Bandeau du versement fermé : plus de reprise ; le récapitulatif partiel reste. */
  protected fermerErreurVersement(): void {
    this.versement.fermerErreur();
    this.rendreFocusSiPerdu();
  }

  /**
   * Échap dans la page (les panneaux latéraux, le Champ de saisie rapide, les menus et les dialogues le traitent
   * d'abord). Venu d'un champ (saisie rapide comprise) ou d'un menu, il ne fait rien ici. Sinon, le panneau ouvert se
   * ferme d'abord : Carte d'identité, Panneau de choix, puis Panneau de détection (masqué, le champ garde sa saisie) ;
   * sans panneau ouvert, la sélection se vide, sauf pendant une action en lot.
   */
  protected echap(evenement: Event): void {
    if (
      evenement.defaultPrevented ||
      this.dialogues.openDialogs.length > 0 ||
      echapDeSaisieOuMenu(evenement.target, ['mat-form-field', '.mat-mdc-select'])
    ) {
      return;
    }
    if (this.carteOuverte() !== null) {
      this.fermerCarteIdentite();
      return;
    }
    if (this.choixOuvert() !== null) {
      this.fermerChoixImage();
      return;
    }
    const detection = this.panneauDetection();
    if (detection?.ouvert()) {
      detection.masquer();
      this.rendreFocusSiPerdu();
      return;
    }
    if (
      (!this.selection.active() && this.versement.recapitulatif() === null) ||
      this.selection.figee()
    ) {
      return;
    }
    this.selection.toutDeselectionner();
    this.versement.fermerRecapitulatifLibre();
    this.rendreFocusSiPerdu();
  }

  /** Après le rendu, si l'élément focalisé a disparu, focus à `repli` ou au Champ de saisie rapide. */
  private rendreFocusSiPerdu(repli?: () => HTMLElement | undefined): void {
    afterNextRender(
      () => {
        const actif = document.activeElement;
        if (actif === null || actif === document.body || !actif.isConnected) {
          const element = repli?.();
          if (element === undefined) {
            this.saisieRapide()?.focus();
          } else {
            element.focus();
          }
        }
      },
      { injector: this.injecteur },
    );
  }

  /**
   * « Verser » de la Barre d'actions en lot : les Images des Mots sélectionnés, dans l'ordre de la Grille, chacune une
   * seule fois ; les Mots sans Image restent hors du lot avec la raison « pas d'image ». Le récapitulatif nomme les
   * Images par la forme et le Sens du premier Mot qui les montre.
   */
  protected verserSelection(): void {
    const mots = this.motsSelectionnes();
    if (this.versement.enCours() || this.actionsLotIndisponibles() || mots.length === 0) {
      return;
    }
    const noms = new Map<string, string>();
    const refusesAvant: RefusAffiche[] = [];
    for (const mot of mots) {
      const nom = nomImage(mot.forme, mot.sens.libelle);
      if (!mot.image) {
        refusesAvant.push({ cle: `mot:${mot.id}`, texte: `${nom} : ${RAISON_PAS_D_IMAGE}` });
      } else if (!noms.has(mot.image.id)) {
        noms.set(mot.image.id, nom);
      }
    }
    void this.versement
      .verser([...noms.keys()], noms, refusesAvant)
      .then((complet) => this.apresVersement(complet));
  }

  /** « Réessayer » : les Images non envoyées du lot en échec encore sélectionnées, dans le même récapitulatif. */
  protected reessayerVersement(): void {
    if (this.actionsLotIndisponibles()) {
      return;
    }
    void this.versement.reessayer().then((complet) => this.apresVersement(complet));
  }

  /** Récapitulatif complet : « Verser » disparu (plus rien de sélectionné), le focus va au bouton qui le ferme. */
  private apresVersement(complet: boolean): void {
    if (complet) {
      this.rendreFocusSiPerdu(() => this.recapitulatifLot()?.elementFermer());
    }
  }

  /**
   * Images versées ou déjà versées par un paquet : les Cartes qui les montrent prennent `etat = versee` (badge
   * « versée ») et `versabilite = null`, leurs Mots sortent de la sélection, et la Carte d'identité ouverte sur l'une
   * d'elles est relue.
   */
  private appliquerVersement(imageIds: readonly string[]): void {
    const versees = new Set(imageIds);
    const sortis: string[] = [];
    for (const mot of this.mots() ?? []) {
      const image = mot.image;
      if (!image || !versees.has(image.id)) {
        continue;
      }
      sortis.push(mot.id);
      if (image.etat !== 'versee' || image.versabilite != null) {
        this.grille.remplacer({ ...mot, image: { ...image, etat: 'versee', versabilite: null } });
      }
    }
    this.selection.retirer(sortis);
    const ouverte = this.carteOuverte();
    if (ouverte !== null && versees.has(ouverte.imageId)) {
      this.panneauCarteIdentite()?.actualiser();
    }
  }

  /**
   * Nom du Thème de `mot` pour sa Carte : `null` sans thème (ou pour un Thème disparu), `undefined` tant que les Thèmes
   * ne sont pas chargés.
   */
  protected nomTheme(mot: MotPreparationDto): string | null | undefined {
    const noms = this.nomsThemes();
    if (noms === null) {
      return undefined;
    }
    return mot.themeId ? (noms.get(mot.themeId) ?? null) : null;
  }

  /**
   * Bouton du Thème d'une Carte : ouvre le Dialogue du Thème ; le Mot renvoyé remplace celui de la Carte. Le focus
   * revient au bouton du Thème à la fermeture.
   */
  protected async ouvrirThemeMot(mot: MotPreparationDto): Promise<void> {
    const preparation = this.preparation();
    if (preparation === null || !this.listesChargees()) {
      return;
    }
    const numero = this.dernierChargement;
    const declencheur = this.cartesMots()
      .find((carte) => carte.mot().id === mot.id)
      ?.elementTheme();
    const change = await ouvrirDialogueThemeMot(
      this.injecteur,
      {
        preparationId: preparation.id,
        mot,
        themes: this.themes(),
        gerable: this.themeGerable(),
        themesModifies: (changement) => {
          if (numero === this.dernierChargement) {
            this.appliquerChangementTheme(changement);
          }
        },
      },
      declencheur,
    );
    if (change === undefined || numero !== this.dernierChargement) {
      return;
    }
    this.grille.remplacer(change);
  }

  /**
   * « Téléverser » d'une Carte « à illustrer » : ouvre le Dialogue « Téléverser une image » ; le Mot illustré renvoyé
   * remplace celui de la Carte et son bouton « Retirer » prend le focus. Fermé sans enregistrement, le focus revient au
   * bouton « Téléverser ».
   */
  protected async ouvrirTeleverser(mot: MotPreparationDto): Promise<void> {
    const preparation = this.preparation();
    if (preparation === null) {
      return;
    }
    const numero = this.dernierChargement;
    const declencheur = this.cartesMots()
      .find((carte) => carte.mot().id === mot.id)
      ?.elementTeleverser();
    const illustre = await ouvrirDialogueTeleverserImage(
      this.injecteur,
      { preparationId: preparation.id, mot, titreAlbum: preparation.titreAlbum },
      declencheur,
    );
    if (
      illustre === undefined ||
      numero !== this.dernierChargement ||
      !this.remplacerMotIllustre(illustre)
    ) {
      return;
    }
    this.annonces.annoncer(`Image enregistrée pour « ${illustre.forme} ».`);
    this.focaliserApresRendu(illustre);
  }

  /**
   * Pictogramme ARASAAC choisi dans les suggestions d'une Carte « à illustrer » (story 2.4, partie 2) : comme après un
   * téléversement, le Mot illustré renvoyé remplace celui de la Carte, le compteur suit, son bouton « Retirer » prend le
   * focus et « « renard » illustré. » est annoncé.
   */
  protected appliquerPictogramme(illustre: MotPreparationDto): void {
    // Mot retiré entre-temps : rien à annoncer ni à focaliser.
    if (!this.remplacerMotIllustre(illustre)) {
      return;
    }
    this.annonces.annoncer(`« ${illustre.forme} » illustré.`);
    this.focaliserApresRendu(illustre);
  }

  /**
   * Le Mot a été illustré ou retiré entre-temps (autre onglet) : le message traduit s'affiche en Bandeau d'erreur et les Mots de la
   * Préparation sont relus ; le focus va au bouton « Retirer » de la Carte rechargée.
   */
  protected async signalerMotChange(mot: MotPreparationDto, message: string): Promise<void> {
    const preparation = this.preparation();
    if (preparation === null) {
      return;
    }
    const numero = this.dernierChargement;
    this.erreurPictogramme.set(message);
    // Le Mot a changé ailleurs : la relecture repart si un geste local l'a rendue périmée.
    const panneauFerme = await this.chargerMots(preparation.id, 2);
    // Un panneau fermé faute de Mot a déjà envoyé le focus au Champ de saisie rapide.
    if (numero === this.dernierChargement && !panneauFerme) {
      this.focaliserApresRendu(this.mots()?.find((autre) => autre.id === mot.id));
    }
  }

  /**
   * Remplace dans la Grille le Mot qui vient de recevoir une Image ; faux s'il n'y est plus. Le Bandeau d'un refus de
   * pictogramme précédent disparaît, et une lecture des Mots déjà partie ne reviendra pas en arrière (`GrilleMots`).
   */
  private remplacerMotIllustre(illustre: MotPreparationDto): boolean {
    if (!this.grille.remplacer(illustre)) {
      return false;
    }
    this.erreurPictogramme.set(null);
    return true;
  }

  /**
   * Vignette d'une Carte (miniature ou « + ») : ouvre le Panneau de choix d'Image du Mot, à la place du panneau latéral
   * ouvert ; le panneau prend le focus. Déjà ouvert pour ce Mot, il reprend seulement le focus.
   */
  protected ouvrirChoixImage(mot: MotPreparationDto): void {
    this.carteOuverte.set(null);
    if (this.choixOuvert() === mot.id) {
      this.panneauChoix?.instance.focus();
      return;
    }
    this.choixOuvert.set(mot.id);
  }

  /** « Fermer » ou Échap dans le Panneau de choix d'Image : rien ne change, le focus revient à la vignette. */
  protected fermerChoixImage(): void {
    const motId = this.choixOuvert();
    this.choixOuvert.set(null);
    this.rendreFocusVignette(motId);
  }

  /**
   * Image choisie dans le Panneau de choix d'Image (ou téléversée depuis lui), rappel `appliquerChoix` : la Carte prend
   * le Mot renvoyé (vignette, badge, Sens) et le changement est annoncé. Si le panneau qui a envoyé le choix montre
   * encore ce Mot (`encoreAffiche`), il se ferme et le focus revient à la vignette ; fermé (même rouvert depuis) ou
   * passé à un autre Mot pendant l'envoi, rien d'autre ne bouge. Mot sorti de la Grille entre-temps : rien n'est écrit,
   * annoncé ni focalisé.
   */
  protected readonly appliquerChoixImage = (
    change: MotPreparationDto,
    encoreAffiche: boolean,
  ): void => {
    if (!this.remplacerMotIllustre(change)) {
      return;
    }
    this.annonces.annoncer(`Image de « ${change.forme} » changée.`);
    if (encoreAffiche && this.choixOuvert() === change.id) {
      this.choixOuvert.set(null);
      this.rendreFocusVignette(change.id);
    }
  };

  /**
   * Sens changé ou créé dans le Panneau de choix d'Image, rappel `appliquerSens` : la Carte prend le Mot renvoyé (Sens,
   * « à illustrer » si l'Image a été déliée), même panneau fermé entre-temps, et le changement est annoncé ; le panneau
   * et le focus ne bougent pas. Mot sorti de la Grille entre-temps : rien n'est écrit ni annoncé.
   */
  protected readonly appliquerChangementSens = (change: MotPreparationDto): void => {
    const avant = this.mots()?.find((mot) => mot.id === change.id);
    if (!this.grille.remplacer(change)) {
      return;
    }
    const imageRetiree = !!avant?.image && !change.image;
    // Même format que le champ Sens : « libellé (catégorie) ».
    const sens = change.sens.categorie
      ? `${change.sens.libelle} (${change.sens.categorie})`
      : change.sens.libelle;
    this.annonces.annoncer(
      `Sens de « ${change.forme} » : ${sens}.${imageRetiree ? ' Image retirée.' : ''}`,
    );
  };

  /**
   * « Ajouter une image » du Panneau de choix d'Image : ouvre le Dialogue « Téléverser une image » pour ce Mot ; l'Image
   * téléversée remplace l'actuelle et le panneau se ferme. Fermé sans enregistrement, le focus revient au bouton.
   */
  protected async ajouterImageDepuisChoix(
    mot: MotPreparationDto,
    declencheur: HTMLElement,
  ): Promise<void> {
    const preparation = this.preparation();
    if (preparation === null) {
      return;
    }
    const numero = this.dernierChargement;
    const illustre = await ouvrirDialogueTeleverserImage(
      this.injecteur,
      { preparationId: preparation.id, mot, titreAlbum: preparation.titreAlbum, remplacer: true },
      declencheur,
    );
    if (illustre === undefined || numero !== this.dernierChargement) {
      return;
    }
    this.appliquerChoixImage(illustre, this.choixOuvert() === illustre.id);
  }

  /**
   * « Carte d'identité » du Panneau de choix d'Image : ouvre à sa place le Panneau Carte d'identité de l'Image du Mot,
   * ou le remplace s'il était ouvert sur une autre ; le panneau prend le focus.
   */
  protected ouvrirCarteIdentite(mot: MotPreparationDto): void {
    const image = this.mots()?.find((autre) => autre.id === mot.id)?.image ?? mot.image;
    if (!image) {
      return;
    }
    this.choixOuvert.set(null);
    const dejaOuverte = this.carteOuverte()?.imageId === image.id;
    this.carteOuverte.set({ motId: mot.id, imageId: image.id });
    // Même Image : le panneau ne relit rien, il reprend seulement le focus.
    if (dejaOuverte) {
      this.panneauCarteIdentite()?.focus();
    }
  }

  /** « Fermer » ou Échap : le panneau se ferme et le focus revient à la vignette qui l'a ouvert. */
  protected fermerCarteIdentite(): void {
    const ouverte = this.carteOuverte();
    this.carteOuverte.set(null);
    this.rendreFocusVignette(ouverte?.motId ?? null);
  }

  /**
   * Après une relecture des Mots : si le Mot du panneau latéral ouvert (Panneau de choix d'Image ou Carte d'identité)
   * n'est plus dans la Grille, le panneau se ferme (la page redevient active en plein écran), sa disparition est
   * annoncée et le focus va au Champ de saisie rapide (B-3, rétrospective de l'Epic 2), sauf si un dialogue est ouvert :
   * il garde le focus. `avant` : la Grille avant la relecture, pour nommer le Mot. Vrai si un panneau a été fermé.
   */
  private fermerPanneauSansMot(avant: readonly MotPreparationDto[] | null): boolean {
    const motId = this.choixOuvert() ?? this.carteOuverte()?.motId ?? null;
    if (motId === null || this.mots()?.some((mot) => mot.id === motId)) {
      return false;
    }
    this.choixOuvert.set(null);
    this.carteOuverte.set(null);
    const forme = avant?.find((mot) => mot.id === motId)?.forme;
    if (forme !== undefined) {
      this.annonces.annoncer(`« ${forme} » n'est plus dans la préparation.`);
    }
    if (this.dialogues.openDialogs.length === 0) {
      afterNextRender(() => this.saisieRapide()?.focus(), { injector: this.injecteur });
    }
    return true;
  }

  /** Après le rendu, focus à la vignette de la Carte du Mot `motId`, ou au Champ de saisie rapide sans elle. */
  private rendreFocusVignette(motId: string | null): void {
    afterNextRender(
      () => {
        const vignette = this.cartesMots()
          .find((carte) => carte.mot().id === motId)
          ?.elementVignette();
        if (vignette === undefined) {
          this.saisieRapide()?.focus();
        } else {
          vignette.focus();
        }
      },
      { injector: this.injecteur },
    );
  }

  /**
   * Image supprimée depuis la Carte d'identité (story 3.6) : chaque Mot qui la montrait redevient « à illustrer », le
   * panneau qui la montrait se ferme (focus rendu à la vignette du Mot) et « Image supprimée. » est annoncé.
   */
  protected imageSupprimee(imageId: string): void {
    for (const mot of this.mots() ?? []) {
      if (mot.image?.id === imageId) {
        this.grille.remplacer({ ...mot, illustre: false, image: null });
      }
    }
    if (this.carteOuverte()?.imageId === imageId) {
      this.fermerCarteIdentite();
    }
    this.annonces.annoncer('Image supprimée.');
  }

  /**
   * Carte d'identité modifiée ou versée dans le panneau : le type, le repère « à compléter » et l'état de l'Image
   * (`etat`, `aRemplacer`, `reutilisable`, `versabilite`) sont reportés sur chaque Carte de Mot qui l'affiche (Badge de
   * type, Badge « versée »).
   */
  protected readonly appliquerCarteIdentite = (carte: CarteIdentiteImageDto): void => {
    for (const mot of this.mots() ?? []) {
      if (mot.image?.id === carte.id) {
        this.grille.remplacer({
          ...mot,
          image: {
            ...mot.image,
            typeImage: carte.typeImage,
            aCompleter: carte.aCompleter,
            etat: carte.etat,
            aRemplacer: carte.aRemplacer,
            reutilisable: carte.reutilisable,
            versabilite: carte.versabilite,
          },
        });
      }
    }
  };

  /** Thème créé, renommé ou supprimé depuis le Dialogue du Thème d'un Mot. */
  private appliquerChangementTheme({ type, theme }: ChangementTheme): void {
    if (type === 'cree') {
      this.themes.update((themes) =>
        themes.some((existant) => existant.id === theme.id)
          ? themes
          : themesParNom([...themes, theme]),
      );
    } else if (type === 'renomme') {
      this.themes.update((themes) =>
        themesParNom(themes.map((existant) => (existant.id === theme.id ? theme : existant))),
      );
      this.preparation.update((courante) =>
        courante?.themeDefautId === theme.id
          ? { ...courante, nomThemeDefaut: theme.nom }
          : courante,
      );
    } else {
      this.themes.update((themes) => themes.filter((existant) => existant.id !== theme.id));
      this.retirerThemeDesMots(theme.id);
      if (this.theme() === theme.id) {
        this.theme.set(null);
      }
      this.preparation.update((courante) =>
        courante?.themeDefautId === theme.id
          ? { ...courante, themeDefautId: undefined, nomThemeDefaut: undefined }
          : courante,
      );
    }
  }

  /** Le Thème `themeId` a été supprimé : le back l'a retiré des Mots qui le portaient, les Cartes suivent. */
  private retirerThemeDesMots(themeId: string): void {
    for (const mot of this.mots() ?? []) {
      if (mot.themeId === themeId) {
        this.grille.remplacer({ ...mot, themeId: null });
      }
    }
  }

  /** Après le rendu, focus au bouton « Retirer » de la Carte de `mot`, ou au Champ de saisie rapide sans Carte. */
  private focaliserApresRendu(mot: MotPreparationDto | undefined): void {
    afterNextRender(
      () => {
        const carte =
          mot === undefined
            ? undefined
            : this.cartesMots().find((autre) => autre.mot().id === mot.id);
        if (carte === undefined) {
          this.saisieRapide()?.focus();
        } else {
          carte.focusRetirer();
        }
      },
      { injector: this.injecteur },
    );
  }

  /**
   * « Corriger l'album » : ouvre le dialogue de correction ; l'Album corrigé met à jour le titre de l'En-tête et de
   * l'onglet. Le focus revient au bouton du menu.
   */
  protected async corrigerAlbum(album: AlbumDto): Promise<void> {
    const numero = this.dernierChargement;
    const corrige = await ouvrirDialogueCorrigerAlbum(
      this.injecteur,
      album,
      this.declencheurAlbum()?.nativeElement,
    );
    if (corrige === undefined || numero !== this.dernierChargement) {
      return;
    }
    this.album.set(corrige);
    this.preparation.update((courante) =>
      courante?.albumId === corrige.id ? { ...courante, titreAlbum: corrige.titre } : courante,
    );
    const corrigee = this.preparation();
    this.titre.setTitle(`${corrigee ? nomPreparation(corrigee) : corrige.titre} · corpus-mots`);
  }

  protected choisirModule(valeur: ValeurModule): void {
    if (valeur === OPTION_NOUVEAU_MODULE) {
      this.ouvrirSaisieModule({});
      return;
    }
    this.module.set(valeur);
    void this.enregistrer();
  }

  protected ouvrirRenommage(module: ModuleDto): void {
    this.ouvrirSaisieModule({ module });
  }

  private ouvrirSaisieModule(saisie: SaisieModule): void {
    this.erreurSaisieModule.set(null);
    this.saisieModule.set(saisie);
  }

  /** Replie le champ en ligne sans rien enregistrer ; le focus revient à la liste Module. */
  protected fermerSaisieModule(): void {
    this.saisieModule.set(null);
    this.erreurSaisieModule.set(null);
    this.rendreFocusALaListe();
  }

  private rendreFocusALaListe(): void {
    afterNextRender(() => this.listeModule()?.focus(), { injector: this.injecteur });
  }

  /**
   * Crée le Module nommé `nom`, l'ajoute à la liste, le choisit et l'enregistre ; ou renomme le Module en cours de
   * renommage. En échec, le champ reste ouvert avec sa saisie et affiche le message.
   */
  protected async validerSaisieModule(nom: string): Promise<void> {
    const saisie = this.saisieModule();
    const preparation = this.preparation();
    if (saisie === null || preparation === null || this.saisieEnCours()) {
      return;
    }
    const numero = this.dernierChargement;
    this.saisieEnCours.set(true);
    // Un nouvel échec réaffiche son message, même identique au précédent.
    this.erreurSaisieModule.set(null);
    try {
      if (saisie.module) {
        const renomme = await this.api.invoke(renommerModule, {
          id: saisie.module.id,
          body: { nom },
        });
        if (numero === this.dernierChargement) {
          this.modules.update((modules) =>
            modules.map((module) => (module.id === renomme.id ? renomme : module)),
          );
          this.preparation.update((courante) =>
            courante?.moduleId === renomme.id ? { ...courante, nomModule: renomme.nom } : courante,
          );
          this.fermerSaisieModule();
        }
      } else {
        const cree = await this.api.invoke(creerModule, { id: preparation.albumId, body: { nom } });
        if (numero === this.dernierChargement) {
          this.modules.update((modules) => [...modules, cree]);
          this.module.set(cree.id);
          this.fermerSaisieModule();
          void this.enregistrer();
        }
      }
    } catch (erreur) {
      if (numero === this.dernierChargement) {
        this.erreurSaisieModule.set(messageErreur(erreur));
      }
    } finally {
      this.saisieEnCours.set(false);
    }
  }

  /** « Supprimer » : Dialogue de confirmation, puis suppression et relecture de la Préparation et des Modules. */
  protected async supprimerModule(module: ModuleDto): Promise<void> {
    const confirme = await this.confirmation.confirmer({
      titre: 'Supprimer le module ?',
      phrase:
        `Le module « ${module.nom} » sera retiré de l'album et de toutes les préparations qui l'utilisent, ` +
        'chez tous les enseignants.',
      libelleConfirmer: 'Supprimer le module',
    });
    if (confirme) {
      await this.envoyerSuppression(module);
    }
  }

  private async envoyerSuppression(module: ModuleDto): Promise<void> {
    const numero = this.dernierChargement;
    this.suppressionEnCours.set(true);
    try {
      await this.api.invoke(supprimerModule, { id: module.id });
      if (numero === this.dernierChargement) {
        this.erreurModule.set(null);
        await this.relire('module');
      }
    } catch (erreur) {
      if (numero !== this.dernierChargement) {
        return;
      }
      const code = codeErreur(erreur);
      if (code === 'ressource.introuvable') {
        // Déjà supprimé par un autre : le résultat attendu est là, il suffit de relire.
        this.erreurModule.set(null);
        await this.relire('module');
        return;
      }
      this.erreurModule.set({
        message: messageErreur(erreur),
        // Un refus (403) se répéterait à l'identique : « Réessayer » efface seulement le message.
        reessayer: () =>
          code === 'module.reserve_au_createur'
            ? this.erreurModule.set(null)
            : void this.envoyerSuppression(module),
      });
    } finally {
      this.suppressionEnCours.set(false);
    }
  }

  /**
   * Relit la Préparation et les listes après la suppression d'un Module ou d'un Thème ; seul le champ de cette
   * `source` reprend la valeur relue, les autres valeurs affichées restent. Le focus revient à ce champ.
   */
  private async relire(source: Source): Promise<void> {
    const numero = this.dernierChargement;
    const erreurSource = source === 'module' ? this.erreurModule : this.erreurTheme;
    try {
      const preparation = await this.api.invoke(lirePreparation, { id: this.id() });
      if (numero !== this.dernierChargement) {
        return;
      }
      if (source === 'module') {
        this.module.set(preparation.moduleId ?? null);
      } else {
        this.theme.set(preparation.themeDefautId ?? null);
      }
      this.preparation.set(preparation);
      erreurSource.set(null);
      await this.chargerListes(preparation.albumId);
      if (source === 'module') {
        this.rendreFocusALaListe();
      } else {
        this.rendreFocusAuxThemes();
      }
    } catch (erreur) {
      if (numero === this.dernierChargement) {
        erreurSource.set({
          message: messageErreur(erreur),
          reessayer: () => void this.relire(source),
        });
      }
    }
  }

  protected choisirTheme(themeId: string | null): void {
    this.theme.set(themeId);
    void this.enregistrer();
  }

  private rendreFocusAuxThemes(): void {
    afterNextRender(() => this.champThemes()?.focus(), { injector: this.injecteur });
  }

  /** « Créer le thème « … » » : le Thème créé, visible de toute l'école, est ajouté, choisi et enregistré. */
  protected async creerTheme(nom: string): Promise<void> {
    if (this.creationThemeEnCours()) {
      return;
    }
    const numero = this.dernierChargement;
    this.creationThemeEnCours.set(true);
    // Un nouvel échec réaffiche son message, même identique au précédent.
    this.erreurCreationTheme.set(null);
    try {
      const cree = await this.api.invoke(creerTheme, { body: { nom } });
      if (numero === this.dernierChargement) {
        this.themes.update((themes) => themesParNom([...themes, cree]));
        this.choisirTheme(cree.id);
      }
    } catch (erreur) {
      if (numero === this.dernierChargement) {
        this.erreurCreationTheme.set(messageErreur(erreur));
      }
    } finally {
      this.creationThemeEnCours.set(false);
    }
  }

  protected ouvrirRenommageTheme(theme: ThemeDto): void {
    this.erreurRenommageTheme.set(null);
    this.themeARenommer.set(theme);
  }

  /** Replie le champ en ligne sans rien renommer ; le focus revient au Champ à étiquettes. */
  protected fermerRenommageTheme(): void {
    this.themeARenommer.set(null);
    this.erreurRenommageTheme.set(null);
    this.rendreFocusAuxThemes();
  }

  /** Renomme le Thème ; en échec, le champ reste ouvert avec sa saisie et affiche le message. */
  protected async validerRenommageTheme(nom: string): Promise<void> {
    const theme = this.themeARenommer();
    if (theme === null || this.renommageThemeEnCours()) {
      return;
    }
    const numero = this.dernierChargement;
    this.renommageThemeEnCours.set(true);
    this.erreurRenommageTheme.set(null);
    try {
      const renomme = await this.api.invoke(renommerTheme, { id: theme.id, body: { nom } });
      if (numero === this.dernierChargement) {
        this.themes.update((themes) =>
          themesParNom(themes.map((existant) => (existant.id === renomme.id ? renomme : existant))),
        );
        this.preparation.update((courante) =>
          courante?.themeDefautId === renomme.id
            ? { ...courante, nomThemeDefaut: renomme.nom }
            : courante,
        );
        this.fermerRenommageTheme();
      }
    } catch (erreur) {
      if (numero === this.dernierChargement) {
        this.erreurRenommageTheme.set(messageErreur(erreur));
      }
    } finally {
      this.renommageThemeEnCours.set(false);
    }
  }

  /** « Supprimer » : Dialogue de confirmation, puis suppression et relecture de la Préparation et des Thèmes. */
  protected async supprimerTheme(theme: ThemeDto): Promise<void> {
    const confirme = await this.confirmation.confirmer({
      titre: 'Supprimer le thème ?',
      phrase: phraseSuppressionTheme(theme),
      libelleConfirmer: 'Supprimer le thème',
    });
    if (confirme) {
      await this.envoyerSuppressionTheme(theme);
    }
  }

  private async envoyerSuppressionTheme(theme: ThemeDto): Promise<void> {
    if (this.suppressionThemeEnCours) {
      return;
    }
    const numero = this.dernierChargement;
    this.suppressionThemeEnCours = true;
    try {
      await this.api.invoke(supprimerTheme, { id: theme.id });
      if (numero === this.dernierChargement) {
        this.erreurTheme.set(null);
        this.retirerThemeDesMots(theme.id);
        await this.relire('theme');
      }
    } catch (erreur) {
      if (numero !== this.dernierChargement) {
        return;
      }
      const code = codeErreur(erreur);
      if (code === 'ressource.introuvable') {
        // Déjà supprimé par un autre : le résultat attendu est là, il suffit de relire.
        this.erreurTheme.set(null);
        this.retirerThemeDesMots(theme.id);
        await this.relire('theme');
        return;
      }
      // Un refus (403, Thème utilisé) se répéterait à l'identique : « Réessayer » efface seulement le message.
      const refus = code === 'theme.reserve_au_createur' || code === 'theme.utilise';
      this.erreurTheme.set({
        message: messageErreur(erreur),
        reessayer: () =>
          refus ? this.erreurTheme.set(null) : void this.envoyerSuppressionTheme(theme),
      });
    } finally {
      this.suppressionThemeEnCours = false;
    }
  }

  /** Sortie du champ : une saisie invalide n'est pas envoyée, une valeur inchangée non plus. */
  protected quitterTempsPasse(): void {
    const minutes = heuresEnMinutes(this.tempsPasse.value);
    if (minutes === undefined) {
      return;
    }
    if (
      minutes === (this.preparation()?.tempsPasseMinutes ?? null) &&
      this.erreurEnregistrement() === null
    ) {
      return;
    }
    void this.enregistrer();
  }

  /**
   * Envoie le Module, le Thème par défaut et le Temps passé affichés. Un Temps passé invalide n'est pas envoyé : le
   * dernier enregistré le remplace.
   */
  async enregistrer(): Promise<void> {
    const preparation = this.preparation();
    if (preparation === null) {
      return;
    }
    if (this.enregistrementEnCours) {
      this.enregistrementEnAttente = true;
      return;
    }
    const numero = this.dernierChargement;
    const saisi = heuresEnMinutes(this.tempsPasse.value);
    this.enregistrementEnCours = true;
    try {
      const reglee = await this.api.invoke(reglerPreparation, {
        id: preparation.id,
        body: {
          moduleId: this.module(),
          themeDefautId: this.theme(),
          tempsPasseMinutes: saisi === undefined ? (preparation.tempsPasseMinutes ?? null) : saisi,
        },
      });
      if (numero === this.dernierChargement) {
        this.preparation.set(reglee);
        this.erreurEnregistrement.set(null);
      }
    } catch (erreur) {
      if (numero === this.dernierChargement) {
        this.erreurEnregistrement.set(messageErreur(erreur));
        const code = codeErreur(erreur);
        if (code === 'preparation.module_invalide') {
          void this.retirerModuleDisparu(preparation.albumId, numero);
        } else if (code === 'preparation.theme_introuvable') {
          void this.retirerThemeDisparu(preparation.albumId, numero);
        }
      }
    } finally {
      this.enregistrementEnCours = false;
      // `charger` efface l'attente : celle qui reste vient d'un changement sur la Préparation affichée.
      if (this.enregistrementEnAttente) {
        this.enregistrementEnAttente = false;
        void this.enregistrer();
      }
    }
  }

  /**
   * Après `preparation.module_invalide` : le Module choisi a été supprimé entre-temps. Les Modules sont relus et, s'il
   * n'y figure plus, il n'est plus choisi (« Réessayer » enverra alors « Aucun module »).
   */
  private async retirerModuleDisparu(albumId: string, numero: number): Promise<void> {
    await this.chargerListes(albumId);
    const choisi = this.module();
    if (
      numero === this.dernierChargement &&
      this.listesChargees() &&
      choisi !== null &&
      !this.modules().some((module) => module.id === choisi)
    ) {
      this.module.set(null);
    }
  }

  /**
   * Après `preparation.theme_introuvable` : le Thème choisi a été supprimé entre-temps. Les Thèmes sont relus et, s'il
   * n'y figure plus, il n'est plus choisi (« Réessayer » enverra alors l'absence de Thème par défaut).
   */
  private async retirerThemeDisparu(albumId: string, numero: number): Promise<void> {
    await this.chargerListes(albumId);
    const choisi = this.theme();
    if (
      numero === this.dernierChargement &&
      this.listesChargees() &&
      choisi !== null &&
      !this.themes().some((theme) => theme.id === choisi)
    ) {
      this.theme.set(null);
    }
  }
}
