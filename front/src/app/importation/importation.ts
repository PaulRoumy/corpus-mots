import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  ElementRef,
  inject,
  Injector,
  input,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Api } from '../api/api';
import { abandonnerImport } from '../api/fn/imports-resource/abandonner-import';
import { completerPairesImport } from '../api/fn/imports-resource/completer-paires-import';
import { creerImport } from '../api/fn/imports-resource/creer-import';
import { deposerFichierImport } from '../api/fn/imports-resource/deposer-fichier-import';
import { ecarterPaireImport } from '../api/fn/imports-resource/ecarter-paire-import';
import { ecarterPairesImport } from '../api/fn/imports-resource/ecarter-paires-import';
import { lireImport } from '../api/fn/imports-resource/lire-import';
import { lireImportEnCours } from '../api/fn/imports-resource/lire-import-en-cours';
import { retablirPaireImport } from '../api/fn/imports-resource/retablir-paire-import';
import { validerPaireImport } from '../api/fn/imports-resource/valider-paire-import';
import { CartePreparationDto } from '../api/models/carte-preparation-dto';
import { ImportBrouillonDto } from '../api/models/import-brouillon-dto';
import { ImportFichierDto } from '../api/models/import-fichier-dto';
import { ImportPaireDto } from '../api/models/import-paire-dto';
import { BandeauAnnuler } from '../commun/bandeau-annuler/bandeau-annuler';
import { BandeauErreur } from '../commun/bandeau-erreur/bandeau-erreur';
import { BarreActionsLot } from '../commun/barre-actions-lot/barre-actions-lot';
import { DialogueChoixPreparation } from '../commun/carte-identite/dialogue-choix-preparation';
import { DialogueConfirmation } from '../commun/dialogue-confirmation/dialogue-confirmation';
import {
  codeErreur,
  erreurPassagere,
  MESSAGES_PAR_CODE,
  messageErreur,
  raisonErreur,
} from '../commun/erreurs/message-erreur';
import { ETAT_IMPORT_ABANDONNE } from '../commun/import-abandonne';
import { BasculeSelection } from '../commun/selection/case-selection';
import { echapDeSaisieOuMenu } from '../commun/selection/echap';
import { Selection } from '../commun/selection/selection';
import { Squelette } from '../commun/squelette/squelette';
import { nomPreparation } from '../preparations/nom-preparation';
import {
  CarteVerification,
  ConflitCarte,
  nomPaire,
  paireBloquante,
  SignauxValidation,
} from './carte-verification';
import { ACTIONS_LOT, ActionLot, EnvoiLot, PanneauLot } from './panneau-lot';

/** Champs de classement d'une paire, écrits seulement par un lot (story 5.3). */
type ClassementPaire = Pick<
  ImportPaireDto,
  'album' | 'module' | 'themes' | 'sections' | 'typeImage' | 'source' | 'licence' | 'albumRequis'
>;

function classement(paire: ImportPaireDto): ClassementPaire {
  return {
    album: paire.album,
    module: paire.module,
    themes: paire.themes,
    sections: paire.sections,
    typeImage: paire.typeImage,
    source: paire.source,
    licence: paire.licence,
    albumRequis: paire.albumRequis,
  };
}

/** « Aucune paire sélectionnée », « 1 paire sélectionnée », « 4 paires sélectionnées ». */
export function libelleSelectionPaires(nombre: number): string {
  if (nombre === 0) {
    return 'Aucune paire sélectionnée';
  }
  return nombre === 1 ? '1 paire sélectionnée' : `${nombre} paires sélectionnées`;
}

/** « 2 paires demandent leur album d'origine. », après un lot qui crée des paires « Album d'origine requis ». */
function messageAlbumsRequis(nombre: number): string {
  return nombre === 1
    ? "1 paire demande son album d'origine."
    : `${nombre} paires demandent leur album d'origine.`;
}

/** « 12 paires écartées. », « 1 paire écartée. » */
function messageEcartLot(nombre: number): string {
  return nombre === 1 ? '1 paire écartée.' : `${nombre} paires écartées.`;
}

/** 20 Mo par fichier, comme Caddy et Quarkus : un fichier plus lourd n'est pas envoyé. */
export const TAILLE_MAX_FICHIER_IMPORT = 20 * 1024 * 1024;
/** 100 Mo pour un Import, comptés côté front sur les fichiers envoyés et la sélection en cours. */
export const TAILLE_MAX_IMPORT = 100 * 1024 * 1024;

/** Extensions proposées par « Choisir des fichiers » ; .doc et .ppt reçoivent une carte de problème du back. */
export const EXTENSIONS_IMPORT = '.docx,.pptx,.doc,.ppt';

/** Phrases des cartes de problème d'un fichier. */
export const problemes = {
  formatAncien: (nom: string) =>
    `Ancien format Word ou PowerPoint : enregistrez « ${nom} » en .docx ou .pptx, puis déposez-le à nouveau.`,
  illisible: (nom: string) => `« ${nom} » n'a pas pu être lu : déposez un fichier .docx ou .pptx.`,
  imagesIgnorees: (nombre: number) =>
    nombre === 1
      ? '1 image non reprise : format non pris en charge.'
      : `${nombre} images non reprises : format non pris en charge.`,
  aucuneImage: (nom: string) => `Aucune image trouvée dans « ${nom} ».`,
  tropLourd: (nom: string) => `« ${nom} » dépasse 20 Mo.`,
  plafond: (nom: string) => `« ${nom} » ferait dépasser 100 Mo pour cet import.`,
} as const;

/** Dialogue de confirmation de « Abandonner l'import ». */
export const CONFIRMATION_ABANDON = {
  titre: "Abandonner l'import ?",
  phrase: 'Les paires non validées seront perdues. Les images déjà créées restent dans Mes mots.',
  libelleConfirmer: 'Abandonner',
} as const;

/** « 1 fichier sur 2 », « 2 fichiers sur 5 ». */
export function compteurFichiers(traites: number, total: number): string {
  return `${traites} ${traites > 1 ? 'fichiers' : 'fichier'} sur ${total}`;
}

/** « 1 paire », « 4 paires », « Aucune paire ». */
function libellePaires(nombre: number): string {
  if (nombre === 0) {
    return 'Aucune paire';
  }
  return nombre === 1 ? '1 paire' : `${nombre} paires`;
}

/** « 0 paire sur 2 », « 12 paires sur 80 » : paires traitées par la validation. */
export function compteurPaires(faites: number, total: number): string {
  return `${faites} ${faites > 1 ? 'paires' : 'paire'} sur ${total}`;
}

/** « Valider 1 paire », « Valider 3 paires ». */
export function libelleValider(nombre: number): string {
  return nombre === 1 ? 'Valider 1 paire' : `Valider ${nombre} paires`;
}

/** « 1 carte à compléter avant de valider », « 3 cartes à compléter avant de valider ». */
export function motifCartesACompleter(nombre: number): string {
  return nombre === 1
    ? '1 carte à compléter avant de valider'
    : `${nombre} cartes à compléter avant de valider`;
}

/** Lignes du récapitulatif de fin de validation. */
export const recapitulatif = {
  images: (nombre: number) =>
    nombre === 1 ? '1 image créée dans Mes mots' : `${nombre} images créées dans Mes mots`,
  motsExistants: (nombre: number) =>
    nombre === 1
      ? 'dont 1 rattachée à un Mot existant'
      : `dont ${nombre} rattachées à un Mot existant`,
  nonLiees: (nombre: number) =>
    nombre === 1 ? '1 non liée à la préparation' : `${nombre} non liées à la préparation`,
} as const;

/** « 1 paire à compléter », annoncé à la fin d'une validation qui a eu des refus. */
function annonceRefus(nombre: number): string {
  return nombre === 1
    ? '1 paire refusée : à compléter.'
    : `${nombre} paires refusées : à compléter.`;
}

/** « 3 paires à vérifier », annoncé à l'arrivée de la vérification. */
function annonceVerification(nombre: number): string {
  if (nombre === 0) {
    return 'Vérification : aucune paire à vérifier.';
  }
  return `Vérification : ${nombre === 1 ? '1 paire' : `${nombre} paires`} à vérifier.`;
}

/**
 * État d'un fichier : en attente d'envoi, en cours d'extraction, traité par le back (extrait ou en problème), refusé
 * avant envoi (trop lourd, plafond), ou envoi échoué.
 */
type EtatFichier = 'attente' | 'extraction' | 'traite' | 'refuse' | 'echec';

interface LigneFichier {
  /** Clé locale, unique dans la page. */
  readonly cle: number;
  readonly nom: string;
  readonly etat: EtatFichier;
  /** Fichier à envoyer ; `null` pour un fichier relu dans le brouillon. */
  readonly fichier: File | null;
  /** Réponse du back, pour un fichier traité. */
  readonly resultat?: ImportFichierDto;
  /** Phrase de la carte de problème, pour un fichier refusé avant envoi. */
  readonly refus?: string;
  /** Message et « Réessayer », pour un envoi échoué. */
  readonly erreur?: { readonly message: string; readonly reessayable: boolean };
}

interface CarteProbleme {
  readonly cle: string;
  readonly nom: string;
  readonly phrase: string;
}

interface PaireAffichee {
  readonly paire: ImportPaireDto;
  readonly nomFichier: string;
}

interface ErreurPage {
  readonly message: string;
  readonly reessayable: boolean;
}

/** Issue d'une suite de validation. */
type IssueValidation = 'fin' | 'arret' | 'clos';

/** Échec d'un écart ou d'un rétablissement en lot : « Réessayer » renvoie la même requête. */
interface ErreurLot extends ErreurPage {
  readonly reessayer: () => void;
}

/** Échec d'un écart ou d'un rétablissement : « Réessayer » renvoie la même requête. */
interface ErreurPaire extends ErreurPage {
  /** Paire concernée : un geste sur une autre paire n'efface pas ce Bandeau. */
  readonly paireId: string;
  readonly reessayer: () => void;
}

/** Phrases des cartes de problème d'un fichier traité ou refusé (aucune pour un fichier sans souci). */
function phrasesProbleme(ligne: LigneFichier): string[] {
  if (ligne.etat === 'refuse' && ligne.refus) {
    return [ligne.refus];
  }
  const resultat = ligne.resultat;
  if (ligne.etat !== 'traite' || resultat === undefined) {
    return [];
  }
  if (resultat.statut === 'probleme') {
    return [
      resultat.codeProbleme === 'importation.format_ancien'
        ? problemes.formatAncien(ligne.nom)
        : problemes.illisible(ligne.nom),
    ];
  }
  if (resultat.imagesIgnorees > 0) {
    return [problemes.imagesIgnorees(resultat.imagesIgnorees)];
  }
  return resultat.paires.length === 0 ? [problemes.aucuneImage(ligne.nom)] : [];
}

let numeroLigne = 0;

/**
 * Page d'Import (story 5.1, FR-23, UX-DR-32), ouverte par « + › Importer des fichiers ». Sans brouillon, la Zone de
 * dépôt : glisser-déposer ou « Choisir des fichiers », plusieurs fichiers à la fois. Au premier dépôt, le brouillon est
 * créé et l'adresse devient `?brouillon=<id>` ; les fichiers partent un par un, dans l'ordre, chacun avec sa ligne
 * (en attente, extraction, nombre de paires, problème) et un compteur annoncé. Un fichier de plus de 20 Mo, ou qui
 * ferait dépasser 100 Mo à l'Import, n'est pas envoyé. L'extraction finie, l'écran de vérification : une carte de
 * problème par fichier qui en a, puis la grille des Cartes de vérification. Rechargée, la page relit le brouillon et
 * affiche directement la vérification. Quittée, elle n'envoie plus rien et n'écrit plus rien.
 *
 * Vérification (story 5.2) : la page garde les paires et remplace chacune par la réponse du back à une correction ou
 * à un choix de Sens (fait par la carte). « Écarter » envoie `ecarterPaireImport`, sans confirmation : la carte quitte
 * la grille et le Bandeau « Annuler » (8 s) propose `retablirPaireImport`, après quoi la carte revient à sa place. Les
 * paires écartées ne s'affichent pas, au rechargement non plus. Un écart ou un rétablissement en échec s'affiche dans
 * un Bandeau d'erreur, avec « Réessayer » pour une erreur passagère.
 *
 * Lot (story 5.3) : même sélection que la Préparation et la Banque (Case de sélection, Maj+clic pour une plage dans
 * l'ordre de la grille, « Tout sélectionner », « Désélectionner », Échap). Dès qu'une paire est sélectionnée, la Barre
 * d'actions en lot propose un bouton par champ de classement, qui déplie son panneau (un seul à la fois) sous la Barre,
 * et « Écarter ». « Appliquer » envoie `completerPairesImport` avec la sélection, figée pendant la requête : chaque
 * paire renvoyée remplace ses champs de classement (le Mot et le Sens restent ceux de la page, qu'une carte corrige),
 * le panneau se replie, la sélection reste et le résultat est annoncé. « Écarter » envoie `ecarterPairesImport`, sans
 * confirmation : les cartes partent, la sélection se vide et le Bandeau « Annuler », sans minuterie, rétablit les mêmes
 * paires en une requête. Une paire écartée sort de la sélection.
 *
 * Validation (story 5.4, FR-25) : sous la grille, la zone de validation. « Lier à une préparation » ouvre le Dialogue de
 * choix ; la Préparation choisie s'affiche avec « Retirer » et part avec chaque paire. « Valider N paires » est
 * indisponible tant qu'une carte bloque (mot manquant ou trop long, Sens à choisir, Album d'origine requis), avec le
 * motif à côté et « Voir la première », qui porte le focus sur cette carte. La suite attend la fin des requêtes de
 * carte en cours, puis envoie `validerPaireImport` pour chaque paire non écartée et sans Image, une à la fois, dans
 * l'ordre de la grille ; la Préparation est fixée au début. Pendant la suite : barre de progression (« 12 paires sur
 * 80 »), annonce polie au début, toutes les 10 paires et à la fin ; sélection, Barre, corrections et Écarter
 * indisponibles. Chaque paire validée passe en lecture seule (« Image créée », « Mot existant », « Déjà illustré dans la
 * préparation ») et sort de la sélection. Un refus `importation.paire_bloquante` s'écrit sur la carte, la suite
 * continue, puis ces paires sont relues ; une autre erreur arrête la suite (Bandeau, « Réessayer » reprend aux paires
 * restantes). Le brouillon `valide` (dernière réponse, ou relu) remplace la zone par un récapitulatif et « Ouvrir Mes
 * mots », sans redirection. Un 409 `importation.brouillon_clos` (dépôt, carte, lot, validation) ou un brouillon relu
 * `abandonne` arrête la file d'envoi, passe la page en lecture seule et propose « Nouvel import » ; un 409
 * `importation.paire_validee` relit la paire, qui passe en lecture seule.
 *
 * Reprise (story 5.5, FR-25) : l'enseignant n'a qu'un brouillon en cours. Arrivée sans brouillon dans l'adresse, la
 * page le cherche (`lireImportEnCours`) et, s'il existe, l'ouvre comme « Reprendre » (`?brouillon=<id>`, relu) ; de
 * même si `creerImport` rend au premier dépôt un brouillon déjà ouvert (200). « Abandonner l'import » (zone de
 * validation, et message d'une vérification sans paire à afficher), pour un brouillon en cours, indisponible pendant la
 * validation, un lot, un envoi de fichiers ou une requête de carte : après le Dialogue de confirmation, `abandonnerImport`, puis retour à l'accueil, qui annonce « Import
 * abandonné. ». « Annuler » n'envoie rien ; un échec s'affiche dans un Bandeau d'erreur dont « Réessayer » renvoie
 * l'abandon, page inchangée ; la page quittée pendant la requête ne navigue plus. Un 409 `importation.brouillon_clos`
 * (validé ailleurs) passe la page en lecture seule.
 */
@Component({
  selector: 'app-importation',
  imports: [
    BandeauErreur,
    BarreActionsLot,
    CarteVerification,
    MatButtonModule,
    MatIconModule,
    MatProgressBarModule,
    PanneauLot,
    RouterLink,
    Squelette,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../commun/page-rubrique.scss', './importation.scss'],
  host: {
    // Un fichier lâché à côté de la Zone de dépôt n'est pas ouvert par le navigateur.
    '(dragover)': '$event.preventDefault()',
    '(drop)': '$event.preventDefault()',
    '(keydown.escape)': 'echap($event)',
  },
  template: `
    <div class="page">
      <h1 #titre class="page__titre" tabindex="-1">Importer des fichiers</h1>
      <!-- Présente dès l'arrivée, vide : état de chaque fichier, refus avant envoi, arrivée de la vérification. -->
      <p class="importation__annonce cm-visuellement-masque" aria-live="polite">{{ annonce() }}</p>
      @if (erreur(); as affichee) {
        <app-bandeau-erreur
          [message]="affichee.message"
          [reessayable]="affichee.reessayable"
          (reessayer)="reessayerPage()"
          (fermer)="fermerErreur()"
        />
      }
      @if (erreurPaire(); as affichee) {
        <app-bandeau-erreur
          [message]="affichee.message"
          [reessayable]="affichee.reessayable"
          (reessayer)="reessayerPaire()"
          (fermer)="erreurPaire.set(null)"
        />
      }
      @if (erreurLot(); as affichee) {
        <app-bandeau-erreur
          class="importation__erreur-lot"
          [message]="affichee.message"
          [reessayable]="affichee.reessayable"
          (reessayer)="reessayerLot()"
          (fermer)="erreurLot.set(null)"
        />
      }
      @if (erreurAbandon(); as affichee) {
        <app-bandeau-erreur
          class="importation__erreur-abandon"
          [message]="affichee.message"
          [reessayable]="affichee.reessayable"
          (reessayer)="reessayerAbandon()"
          (fermer)="erreurAbandon.set(null)"
        />
      }
      @if (brouillonClos()) {
        <p class="importation__clos" role="alert">{{ messageClos }}</p>
      }
      @if (lectureEchouee() || brouillonClos()) {
        <p class="importation__nouvel">
          <a matButton="tonal" routerLink="/importation">Nouvel import</a>
        </p>
      }
      @if (chargement()) {
        <div aria-busy="true">
          <app-squelette forme="carte" [nombre]="4" />
        </div>
      }
      @if (enDepot() && cartesProbleme().length > 0) {
        <ul class="importation__problemes" aria-label="Fichiers non envoyés">
          @for (carte of cartesProbleme(); track carte.cle) {
            <li class="probleme">
              <mat-icon class="probleme__icone" svgIcon="alerte" aria-hidden="true" />
              <p class="probleme__phrase">{{ carte.phrase }}</p>
            </li>
          }
        </ul>
      }
      @if (enDepot()) {
        <section
          class="depot"
          [class.depot--survol]="survol()"
          aria-labelledby="importation-depot-titre"
          aria-describedby="importation-depot-aide"
          (dragover)="survoler($event)"
          (dragleave)="quitter($event)"
          (drop)="deposer($event)"
        >
          <mat-icon class="depot__icone" svgIcon="importer" aria-hidden="true" />
          <h2 id="importation-depot-titre" class="depot__titre">
            Déposer des fichiers .docx ou .pptx
          </h2>
          <p class="depot__etat" aria-hidden="true">
            {{ survol() ? 'Relâchez pour déposer les fichiers' : 'Glissez-les ici, ou :' }}
          </p>
          <button matButton="tonal" type="button" (click)="selecteur.click()">
            Choisir des fichiers
          </button>
          <input
            #selecteur
            class="cm-visuellement-masque"
            type="file"
            multiple
            [accept]="extensions"
            tabindex="-1"
            aria-hidden="true"
            (change)="choisirDepuis(selecteur)"
          />
          <p id="importation-depot-aide" class="depot__aide">
            Plusieurs fichiers à la fois, 20 Mo au plus chacun, 100 Mo en tout.
          </p>
        </section>
      }
      @if (!enDepot() && lignes().length > 0) {
        <section class="fichiers" aria-labelledby="importation-fichiers-titre">
          <h2 id="importation-fichiers-titre" class="fichiers__titre">Fichiers</h2>
          <p class="fichiers__compteur">{{ compteur() }}</p>
          <ul class="fichiers__liste">
            @for (ligne of lignes(); track ligne.cle) {
              <li class="ligne-fichier" [class.ligne-fichier--souci]="ligneEnSouci(ligne)">
                <span class="ligne-fichier__nom">{{ ligne.nom }}</span>
                <span class="ligne-fichier__etat">{{ libelleEtat(ligne) }}</span>
                @if (ligne.etat === 'extraction') {
                  <mat-progress-bar
                    class="ligne-fichier__progression"
                    mode="indeterminate"
                    [attr.aria-label]="'Extraction de « ' + ligne.nom + ' »'"
                  />
                }
                @if (ligne.etat === 'echec' && ligne.erreur; as erreurLigne) {
                  <span class="ligne-fichier__erreur">{{ erreurLigne.message }}</span>
                  @if (erreurLigne.reessayable) {
                    <button
                      matButton
                      class="ligne-fichier__reessayer"
                      type="button"
                      [attr.aria-label]="nomReessayer(ligne)"
                      (click)="reessayerFichier(ligne.cle)"
                    >
                      Réessayer
                    </button>
                  }
                }
              </li>
            }
          </ul>
        </section>
      }
      @if (verification()) {
        <section class="verification" aria-labelledby="importation-verification-titre">
          <h2
            #titreVerification
            id="importation-verification-titre"
            class="verification__titre"
            tabindex="-1"
          >
            Vérification
          </h2>
          @if (cartesProbleme().length > 0) {
            <ul class="importation__problemes" aria-label="Fichiers à problème">
              @for (carte of cartesProbleme(); track carte.cle) {
                <li class="probleme">
                  <mat-icon class="probleme__icone" svgIcon="alerte" aria-hidden="true" />
                  <span class="probleme__corps">
                    <span class="probleme__nom"
                      >{{ carte.nom }}<span class="cm-visuellement-masque"> : </span></span
                    >
                    <span class="probleme__phrase">{{ carte.phrase }}</span>
                  </span>
                </li>
              }
            </ul>
          }
          @if (barreDisponible()) {
            <app-barre-actions-lot
              class="verification__barre-lot"
              [nombre]="selection.nombre()"
              [libelleNombre]="libelleSelectionPaires"
              [figee]="selection.figee()"
              [annoncer]="annonceBarre() && !lotEnCours() && !validationEnCours()"
              (toutSelectionner)="toutSelectionner()"
              (deselectionner)="deselectionner()"
            >
              @if (selection.nombre() > 0) {
                @for (action of actions; track action.cle) {
                  <button
                    matButton="tonal"
                    class="verification__action"
                    type="button"
                    disabledInteractive
                    [attr.data-action]="action.cle"
                    [attr.aria-expanded]="panneau() === action.cle"
                    [attr.aria-controls]="panneau() === action.cle ? idPanneau : null"
                    [disabled]="lotEnCours() || validationEnCours()"
                    (click)="basculerPanneau(action.cle)"
                  >
                    {{ action.libelle }}
                  </button>
                }
                <button
                  matButton
                  class="verification__ecarter-lot"
                  type="button"
                  disabledInteractive
                  [disabled]="lotEnCours() || validationEnCours()"
                  (click)="ecarterSelection()"
                >
                  Écarter
                </button>
              }
              <div barreActionsLotSuite>
                @for (action of panneauOuvert(); track action) {
                  <app-panneau-lot
                    [attr.id]="idPanneau"
                    [action]="action"
                    [nombre]="selection.nombre()"
                    [envoyer]="appliquer"
                    [enCours]="lotEnCours()"
                    [selectionCle]="selectionCle()"
                    (fermer)="fermerPanneau()"
                  />
                }
              </div>
            </app-barre-actions-lot>
          }
          @if (paires().length > 0 && brouillonId(); as id) {
            <ul #grille class="verification__grille" aria-label="Paires extraites">
              @for (element of paires(); track element.paire.id) {
                <li
                  [attr.data-paire]="element.paire.id"
                  [class.verification__carte--reperee]="paireRepereeActive() === element.paire.id"
                >
                  <app-carte-verification
                    [brouillonId]="id"
                    [paire]="element.paire"
                    [nomFichier]="element.nomFichier"
                    [cochee]="selection.estSelectionne(element.paire.id)"
                    [figee]="selection.figee()"
                    [selectionActive]="selection.active()"
                    [ecartIndisponible]="lotEnCours()"
                    [lectureSeule]="lectureSeule()"
                    [signaux]="signauxValidation().get(element.paire.id) ?? null"
                    [refus]="refus().get(element.paire.id) ?? null"
                    (basculer)="basculerSelection(element.paire.id, $event)"
                    (modifiee)="remplacerPaire($event)"
                    (ecarter)="ecarter(element.paire.id)"
                    (occupee)="noterOccupation(element.paire.id, $event)"
                    (conflit)="traiterConflit($event, [element.paire.id])"
                  />
                </li>
              }
            </ul>
          } @else if (pairesEcartees()) {
            <p class="verification__vide">Toutes les paires sont écartées.</p>
          } @else {
            <p class="verification__vide">Aucune paire image + mot extraite.</p>
          }
          @if (paires().length === 0 && abandonDisponible()) {
            <p class="verification__abandon">
              <button
                matButton
                class="importation__abandonner"
                type="button"
                disabledInteractive
                [disabled]="abandonIndisponible()"
                (click)="abandonner()"
              >
                Abandonner l'import
              </button>
            </p>
          }
          @if (zoneValidation()) {
            <section class="validation" aria-labelledby="importation-validation-titre">
              @if (recapitulatifFin(); as recap) {
                <h3 id="importation-validation-titre" class="validation__titre" tabindex="-1">
                  Import terminé
                </h3>
                <ul class="validation__recapitulatif">
                  <li>{{ recap.images }}</li>
                  @if (recap.motsExistants; as ligne) {
                    <li>{{ ligne }}</li>
                  }
                  @if (recap.nonLiees; as ligne) {
                    <li>{{ ligne }}</li>
                  }
                </ul>
                <p class="validation__actions">
                  <a matButton="filled" class="validation__mes-mots" routerLink="/banque"
                    >Ouvrir Mes mots</a
                  >
                </p>
              } @else {
                <h3 id="importation-validation-titre" class="validation__titre" tabindex="-1">
                  Validation
                </h3>
                @if (erreurValidation(); as affichee) {
                  <app-bandeau-erreur
                    class="validation__erreur"
                    [message]="affichee.message"
                    [reessayable]="affichee.reessayable"
                    (reessayer)="reessayerValidation()"
                    (fermer)="erreurValidation.set(null)"
                  />
                }
                <div class="validation__preparation">
                  @if (preparation(); as choisie) {
                    <p class="validation__preparation-choisie">
                      Préparation : <strong>{{ nomPreparationChoisie() }}</strong>
                    </p>
                    <button
                      matButton
                      class="validation__retirer"
                      type="button"
                      disabledInteractive
                      [attr.aria-label]="
                        'Retirer la préparation « ' + nomPreparationChoisie() + ' »'
                      "
                      [disabled]="validationEnCours()"
                      (click)="retirerPreparation()"
                    >
                      Retirer
                    </button>
                  } @else {
                    <button
                      matButton="tonal"
                      class="validation__lier"
                      type="button"
                      disabledInteractive
                      aria-describedby="importation-validation-aide-preparation"
                      [disabled]="validationEnCours()"
                      (click)="lierPreparation()"
                    >
                      Lier à une préparation
                    </button>
                    <p id="importation-validation-aide-preparation" class="validation__aide">
                      Facultatif : les images créées sont aussi ajoutées à la préparation.
                    </p>
                  }
                </div>
                @if (progression(); as etape) {
                  <div class="validation__progression">
                    <p class="validation__compteur">
                      {{ compteurPaires(etape.faites, etape.total) }}
                    </p>
                    <mat-progress-bar
                      mode="determinate"
                      aria-label="Validation des paires"
                      [value]="(etape.faites / etape.total) * 100"
                    />
                  </div>
                } @else {
                  <div class="validation__actions">
                    <button
                      matButton="filled"
                      class="validation__valider"
                      type="button"
                      disabledInteractive
                      [disabled]="
                        motifIndisponible() !== null || lotEnCours() || validationEnCours()
                      "
                      [attr.aria-describedby]="
                        motifIndisponible() !== null ? 'importation-validation-motif' : null
                      "
                      (click)="valider()"
                    >
                      {{ libelleValider(aValider().length) }}
                    </button>
                    @if (motifIndisponible(); as motif) {
                      <p id="importation-validation-motif" class="validation__motif">
                        <mat-icon class="validation__alerte" svgIcon="alerte" aria-hidden="true" />
                        {{ motif }}
                      </p>
                      <button
                        matButton
                        class="validation__voir"
                        type="button"
                        (click)="voirPremiere()"
                      >
                        Voir la première
                      </button>
                    }
                  </div>
                }
                @if (abandonDisponible()) {
                  <p class="validation__abandon">
                    <button
                      matButton
                      class="importation__abandonner"
                      type="button"
                      disabledInteractive
                      [disabled]="abandonIndisponible()"
                      (click)="abandonner()"
                    >
                      Abandonner l'import
                    </button>
                  </p>
                }
              }
            </section>
          }
        </section>
      }
    </div>
  `,
})
export class Importation {
  /** Brouillon lu dans l'adresse (`?brouillon=<id>`). */
  readonly brouillon = input<string>();

  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly injecteur = inject(Injector);
  private readonly destruction = inject(DestroyRef);
  private readonly bandeauAnnuler = inject(BandeauAnnuler);
  private readonly choixPreparation = inject(DialogueChoixPreparation);
  private readonly confirmation = inject(DialogueConfirmation);
  private readonly titre = viewChild.required<ElementRef<HTMLElement>>('titre');
  private readonly titreVerification = viewChild<ElementRef<HTMLElement>>('titreVerification');
  private readonly grille = viewChild<ElementRef<HTMLElement>>('grille');

  protected readonly extensions = EXTENSIONS_IMPORT;

  /** Brouillon de la page : créé au premier dépôt, ou lu dans l'adresse. */
  protected readonly brouillonId = signal<string | null>(null);
  protected readonly lignes = signal<readonly LigneFichier[]>([]);
  /** Vrai une fois la file d'envoi vidée, ou le brouillon relu : l'écran de vérification reste ensuite affiché. */
  protected readonly verification = signal(false);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<ErreurPage | null>(null);
  /** Échec d'un écart ou d'un rétablissement de paire. */
  protected readonly erreurPaire = signal<ErreurPaire | null>(null);
  /** Vrai si la lecture du brouillon a échoué : « Nouvel import » est proposé. */
  protected readonly lectureEchouee = signal(false);
  protected readonly survol = signal(false);
  /** Texte de la région `aria-live` de la page. */
  protected readonly annonce = signal('');

  /** État du brouillon, lu à la relecture ; `valide` aussi après la dernière paire validée. */
  protected readonly etatBrouillon = signal<ImportBrouillonDto['etat']>('en_cours');
  /** Vrai après un 409 `importation.brouillon_clos` ou un brouillon relu `abandonne` : « Nouvel import ». */
  protected readonly brouillonClos = signal(false);
  protected readonly messageClos = MESSAGES_PAR_CODE['importation.brouillon_clos'];

  /** Zone de dépôt affichée tant qu'aucun fichier n'est parti et qu'aucun brouillon relu n'a de fichier. */
  protected readonly enDepot = computed(
    () =>
      !this.chargement() &&
      !this.lectureEchouee() &&
      !this.brouillonClos() &&
      this.etatBrouillon() === 'en_cours' &&
      !this.verification() &&
      this.lignes().every((ligne) => ligne.etat === 'refuse'),
  );

  protected readonly compteur = computed(() => {
    const lignes = this.lignes();
    const traites = lignes.filter(
      (ligne) => ligne.etat !== 'attente' && ligne.etat !== 'extraction',
    ).length;
    return compteurFichiers(traites, lignes.length);
  });

  /**
   * Fichiers traités dans l'ordre que leur donne le back (rang de dépôt, un fichier relancé passe après les autres),
   * comme à la relecture du brouillon ; puis les fichiers refusés avant envoi, dans l'ordre de dépôt.
   */
  private readonly lignesOrdonnees = computed(() => {
    const lignes = this.lignes();
    const traitees = lignes
      .filter((ligne) => ligne.resultat !== undefined)
      .sort((a, b) => a.resultat!.ordre - b.resultat!.ordre);
    return [...traitees, ...lignes.filter((ligne) => ligne.resultat === undefined)];
  });

  protected readonly cartesProbleme = computed<readonly CarteProbleme[]>(() =>
    this.lignesOrdonnees().flatMap((ligne) =>
      phrasesProbleme(ligne).map((phrase, index) => ({
        cle: `${ligne.cle}-${index}`,
        nom: ligne.nom,
        phrase,
      })),
    ),
  );

  /** Paires non écartées, dans l'ordre de dépôt des fichiers, puis dans l'ordre du document. */
  protected readonly paires = computed<readonly PaireAffichee[]>(() =>
    this.lignesOrdonnees().flatMap((ligne) =>
      ligne.etat === 'traite' && ligne.resultat
        ? [...ligne.resultat.paires]
            .filter((paire) => !paire.ecartee)
            .sort((a, b) => a.ordre - b.ordre)
            .map((paire) => ({ paire, nomFichier: ligne.nom }))
        : [],
    ),
  );

  /** Vrai si au moins une paire du brouillon est écartée. */
  protected readonly pairesEcartees = computed(() =>
    this.lignes().some((ligne) => ligne.resultat?.paires.some((paire) => paire.ecartee)),
  );

  /** Incrémenté à chaque changement de brouillon et à la sortie de la page : une suite dépassée n'écrit plus rien. */
  private generation = 0;
  /** Vrai pendant la création du brouillon : un double « Réessayer » ne crée qu'un brouillon. */
  private creationEnCours = false;
  /** Vrai pendant la file d'envoi : une seule à la fois. */
  private fileEnCours = false;
  /** Faux jusqu'au premier passage de l'adresse : l'arrivée sans brouillon cherche le brouillon en cours. */
  private adresseSuivie = false;
  /**
   * Vrai pendant un envoi de fichiers, une requête de carte ou un écart ou rétablissement unitaire : « Abandonner
   * l'import » attend la fin (voir `noterActivite`).
   */
  protected readonly activiteEnVol = signal(false);
  /** Octets déjà acceptés pour l'Import (envoyés ou en attente), pour le plafond de 100 Mo. */
  private octetsAcceptes = 0;
  /** Paires dont l'écart ou le rétablissement est en cours : un double clic n'envoie qu'une requête. */
  private readonly gestesEnCours = new Set<string>();

  // Lot (story 5.3).
  protected readonly actions = ACTIONS_LOT;
  protected readonly libelleSelectionPaires = libelleSelectionPaires;
  protected readonly idPanneau = 'importation-panneau-lot';
  /** Sélection des paires affichées et non validées, dans l'ordre de la grille. */
  protected readonly selection = new Selection(() =>
    this.aValider().map((element) => element.paire.id),
  );
  /** Panneau déplié sous la Barre, un seul à la fois. */
  protected readonly panneau = signal<ActionLot | null>(null);
  /** Vrai pendant une requête de lot (compléter, écarter, rétablir) : une seule à la fois. */
  protected readonly lotEnCours = signal(false);
  /** Échec d'un écart ou d'un rétablissement en lot. */
  protected readonly erreurLot = signal<ErreurLot | null>(null);
  /** Faux après un écart en lot : le retour à « Aucune paire sélectionnée » n'est pas annoncé par-dessus le Bandeau. */
  protected readonly annonceBarre = signal(true);
  /** Résolue à la fin du lot en cours : un « Annuler » cliqué pendant un lot l'attend. */
  private finLot: Promise<void> = Promise.resolve();
  private signalerFinLot: (() => void) | null = null;
  /** Paires sélectionnées, jointes : le panneau efface sa tentative en échec quand elles changent. */
  protected readonly selectionCle = computed(() => this.selection.identifiants().join(','));
  /** Action du panneau déplié, en liste : un panneau neuf est créé à chaque action. */
  protected readonly panneauOuvert = computed(() => {
    const action = this.panneau();
    return action === null ? [] : [action];
  });

  // Validation (story 5.4).
  protected readonly compteurPaires = compteurPaires;
  protected readonly libelleValider = libelleValider;
  /** Préparation où lier les Images, facultative. */
  protected readonly preparation = signal<CartePreparationDto | null>(null);
  protected readonly nomPreparationChoisie = computed(() => {
    const choisie = this.preparation();
    return choisie === null ? '' : nomPreparation(choisie);
  });
  /** Vrai pendant une suite de validation : une seule à la fois. */
  protected readonly validationEnCours = signal(false);
  /** Paires traitées (validées ou refusées) sur le nombre de paires de la suite. */
  protected readonly progression = signal<{
    readonly faites: number;
    readonly total: number;
  } | null>(null);
  /** Arrêt de la suite sur une erreur autre qu'un refus de paire. */
  protected readonly erreurValidation = signal<ErreurPage | null>(null);
  /** Sort des paires validées pendant la visite : signaux des cartes et récapitulatif. */
  protected readonly signauxValidation = signal<ReadonlyMap<string, SignauxValidation>>(new Map());
  /** Raison du refus de chaque paire refusée par la validation, jusqu'à sa prochaine modification. */
  protected readonly refus = signal<ReadonlyMap<string, string>>(new Map());
  /** Corrections, lot, écart et validation impossibles : suite en cours, brouillon clos ou validé. */
  protected readonly lectureSeule = computed(
    () => this.validationEnCours() || this.brouillonClos() || this.etatBrouillon() !== 'en_cours',
  );
  /** Paires affichées sans Image, dans l'ordre de la grille : à valider, et seules sélectionnables. */
  protected readonly aValider = computed(() =>
    this.paires().filter((element) => !element.paire.imageId),
  );
  /** Paires à valider qui bloquent la validation. */
  private readonly bloquantes = computed(() => {
    const refus = this.refus();
    // Le front ne recalcule pas la normalisation du back : un refus `mot_invalide` bloque jusqu'à la correction.
    return this.aValider().filter(
      (element) => paireBloquante(element.paire) || refus.get(element.paire.id) === 'mot_invalide',
    );
  });
  /** Carte portée au focus par « Voir la première », repérée tant qu'elle bloque. */
  private readonly paireReperee = signal<string | null>(null);
  protected readonly paireRepereeActive = computed(() => {
    const id = this.paireReperee();
    return id !== null && this.bloquantes().some((element) => element.paire.id === id) ? id : null;
  });
  protected readonly motifIndisponible = computed(() => {
    const nombre = this.bloquantes().length;
    return nombre === 0 ? null : motifCartesACompleter(nombre);
  });
  /** Barre d'actions en lot : tant qu'il reste des paires à valider dans un brouillon en cours. */
  protected readonly barreDisponible = computed(
    () =>
      !this.brouillonClos() &&
      this.etatBrouillon() === 'en_cours' &&
      (this.aValider().length > 0 || this.validationEnCours()),
  );
  protected readonly zoneValidation = computed(
    () =>
      !this.brouillonClos() &&
      (this.recapitulatifFin() !== null ||
        (this.etatBrouillon() === 'en_cours' &&
          (this.aValider().length > 0 || this.validationEnCours()))),
  );
  /**
   * Récapitulatif d'un brouillon validé, ou en cours sans paire à valider mais avec des Images. « dont … » et « non
   * liées » ne s'affichent que si toutes les Images ont été créées pendant la visite (sinon elles sous-compteraient).
   */
  protected readonly recapitulatifFin = computed(() => {
    const avecImage = this.paires().filter((element) => !!element.paire.imageId);
    const etat = this.etatBrouillon();
    const termine =
      etat === 'valide' ||
      (etat === 'en_cours' &&
        !this.validationEnCours() &&
        this.aValider().length === 0 &&
        avecImage.length > 0);
    if (!termine) {
      return null;
    }
    const signauxConnus = this.signauxValidation();
    const complets = avecImage.every((element) => signauxConnus.has(element.paire.id));
    const signaux = [...signauxConnus.values()];
    const motsExistants = signaux.filter((signal) => signal.motExistant).length;
    const nonLiees = signaux.filter((signal) => signal.preparation === 'non_liee').length;
    return {
      images: recapitulatif.images(avecImage.length),
      motsExistants:
        complets && motsExistants > 0 ? recapitulatif.motsExistants(motsExistants) : null,
      nonLiees: complets && nonLiees > 0 ? recapitulatif.nonLiees(nonLiees) : null,
    };
  });
  // Abandon (story 5.5).
  /** « Abandonner l'import » : brouillon de la page en cours, ni clos ni validé. */
  protected readonly abandonDisponible = computed(
    () =>
      this.brouillonId() !== null && !this.brouillonClos() && this.etatBrouillon() === 'en_cours',
  );
  /** Vrai du clic sur « Abandonner l'import » à la fin de la requête : un seul abandon à la fois. */
  protected readonly abandonEnCours = signal(false);
  /** « Abandonner l'import » indisponible : validation, lot, envoi de fichiers ou requête de carte en vol, abandon. */
  protected readonly abandonIndisponible = computed(
    () =>
      this.validationEnCours() ||
      this.lotEnCours() ||
      this.activiteEnVol() ||
      this.abandonEnCours(),
  );
  /** Échec de l'abandon : « Réessayer » le renvoie, sans nouvelle confirmation. */
  protected readonly erreurAbandon = signal<ErreurPage | null>(null);
  /** Vrai pendant l'ouverture du Dialogue de choix : un double clic ne l'ouvre qu'une fois. */
  private choixEnCours = false;
  /** Paires dont la carte a une requête en cours : la suite de validation attend qu'il n'y en ait plus. */
  private readonly cartesOccupees = new Set<string>();
  /** Message d'une Préparation choisie qui n'existe plus (404 pendant la validation). */
  private static readonly PREPARATION_DISPARUE = "La préparation choisie n'existe plus.";
  private attentesCartes: (() => void)[] = [];
  /** Résolue à la fin de la suite en cours : un « Annuler » cliqué pendant la suite l'attend. */
  private finValidation: Promise<void> = Promise.resolve();
  private signalerFinValidation: (() => void) | null = null;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.generation++);
    // Une paire qui quitte la grille (écartée, validée, brouillon changé) sort de la sélection.
    effect(() => {
      const affichees = this.aValider().map((element) => element.paire.id);
      untracked(() => this.selection.garderSeulement(affichees));
    });
    // Une carte sortie de la grille pendant une requête (écart en lot, relecture) n'est plus attendue.
    effect(() => {
      const affichees = new Set(this.paires().map((element) => element.paire.id));
      untracked(() => {
        for (const paireId of [...this.cartesOccupees]) {
          if (!affichees.has(paireId)) {
            this.cartesOccupees.delete(paireId);
          }
        }
        this.libererSiLibre();
      });
    });
    // Sans sélection, la Barre disparaît et son panneau avec.
    effect(() => {
      if (this.selection.nombre() === 0) {
        untracked(() => this.panneau.set(null));
      }
    });
    // Le brouillon de l'adresse change par une navigation (rechargement, « Nouvel import ») : l'état repart de zéro.
    // L'adresse posée après la création du brouillon de la page ne change rien.
    effect(() => {
      // `?brouillon=` sans valeur vaut absence de brouillon.
      const id = this.brouillon() || null;
      untracked(() => this.suivreAdresse(id));
    });
    afterNextRender(() => this.titre().nativeElement.focus());
  }

  protected libelleEtat(ligne: LigneFichier): string {
    switch (ligne.etat) {
      case 'attente':
        return 'En attente';
      case 'extraction':
        return 'Extraction…';
      case 'refuse':
        return 'Non envoyé';
      case 'echec':
        return "Échec de l'envoi";
      case 'traite':
        return ligne.resultat?.statut === 'probleme'
          ? 'Problème'
          : libellePaires(ligne.resultat?.paires.length ?? 0);
    }
  }

  /** Nom accessible du « Réessayer » d'une ligne : « Réessayer l'envoi de « Loup.pptx » ». */
  protected nomReessayer(ligne: LigneFichier): string {
    return `Réessayer l'envoi de « ${ligne.nom} »`;
  }

  protected ligneEnSouci(ligne: LigneFichier): boolean {
    return phrasesProbleme(ligne).length > 0 || ligne.etat === 'echec';
  }

  protected choisirDepuis(selecteur: HTMLInputElement): void {
    const choisis = [...(selecteur.files ?? [])];
    // Les mêmes fichiers, choisis de nouveau, redéclenchent `change`.
    selecteur.value = '';
    this.recevoir(choisis);
  }

  protected survoler(evenement: DragEvent): void {
    evenement.preventDefault();
    this.survol.set(true);
  }

  /** Sortie de la zone : ignorée quand le pointeur passe sur un de ses éléments (sinon la surbrillance clignote). */
  protected quitter(evenement: DragEvent): void {
    const zone = evenement.currentTarget as HTMLElement;
    const vers = evenement.relatedTarget;
    if (vers instanceof Node && zone.contains(vers)) {
      return;
    }
    this.survol.set(false);
  }

  protected deposer(evenement: DragEvent): void {
    evenement.preventDefault();
    this.survol.set(false);
    this.recevoir([...(evenement.dataTransfer?.files ?? [])]);
  }

  /**
   * Fichiers déposés ou choisis : ceux de plus de 20 Mo, ou qui feraient dépasser 100 Mo, sont refusés sans envoi ;
   * s'il en reste, la Zone de dépôt disparaît, le brouillon est créé (s'il n'existe pas) et la file d'envoi part.
   */
  private recevoir(fichiers: readonly File[]): void {
    if (!this.enDepot() || fichiers.length === 0) {
      return;
    }
    let octets = this.octetsAcceptes;
    const lignes = fichiers.map<LigneFichier>((fichier) => {
      const ligne = { cle: ++numeroLigne, nom: fichier.name, fichier };
      if (fichier.size > TAILLE_MAX_FICHIER_IMPORT) {
        return { ...ligne, etat: 'refuse', refus: problemes.tropLourd(fichier.name) };
      }
      if (octets + fichier.size > TAILLE_MAX_IMPORT) {
        return { ...ligne, etat: 'refuse', refus: problemes.plafond(fichier.name) };
      }
      octets += fichier.size;
      return { ...ligne, etat: 'attente' };
    });
    this.lignes.set(lignes);
    if (lignes.every((ligne) => ligne.etat === 'refuse')) {
      this.annonce.set(lignes.map((ligne) => ligne.refus).join(' '));
      return;
    }
    this.octetsAcceptes = octets;
    // Le bouton « Choisir des fichiers » disparaît avec la Zone de dépôt : le focus va au titre de la page.
    afterNextRender(() => this.titre().nativeElement.focus(), { injector: this.injecteur });
    void this.demarrer();
  }

  /** Crée le brouillon s'il le faut (adresse `?brouillon=<id>`, sans nouvelle entrée d'historique), puis envoie. */
  private async demarrer(): Promise<void> {
    if (this.brouillonId() === null) {
      if (this.creationEnCours) {
        return;
      }
      const generation = this.generation;
      this.creationEnCours = true;
      this.erreur.set(null);
      try {
        const reponse = await this.api.invoke$Response(creerImport);
        if (generation !== this.generation) {
          return;
        }
        const brouillon = reponse.body;
        if (reponse.status === 200) {
          // Brouillon déjà ouvert (autre onglet) : relu comme par « Reprendre », les fichiers choisis ne partent pas.
          this.ouvrirBrouillonEnCours(brouillon.id);
          return;
        }
        this.brouillonId.set(brouillon.id);
        void this.router.navigate([], {
          relativeTo: this.route,
          queryParams: { brouillon: brouillon.id },
          replaceUrl: true,
        });
      } catch (erreur) {
        if (generation === this.generation) {
          this.erreur.set({ message: messageErreur(erreur), reessayable: true });
        }
        return;
      } finally {
        this.creationEnCours = false;
      }
    }
    await this.envoyerFile();
  }

  /** Brouillon en cours de l'enseignant : l'adresse devient `?brouillon=<id>`, sans entrée d'historique, et il est relu. */
  private ouvrirBrouillonEnCours(id: string): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: { brouillon: id },
      replaceUrl: true,
    });
  }

  /**
   * Arrivée sans brouillon dans l'adresse (« + », Encart Import, Banque) : le brouillon en cours de l'enseignant, s'il en
   * a un, est rouvert ; sinon (204, ou lecture en échec), la Zone de dépôt.
   */
  private async chercherEnCours(): Promise<void> {
    const generation = this.generation;
    this.chargement.set(true);
    try {
      const reponse = await this.api.invoke$Response(lireImportEnCours);
      if (generation === this.generation && reponse.status !== 204 && reponse.body) {
        this.ouvrirBrouillonEnCours(reponse.body.id);
      }
    } catch {
      // Zone de dépôt, comme sans brouillon en cours.
    } finally {
      if (generation === this.generation) {
        this.chargement.set(false);
      }
    }
  }

  /**
   * « Abandonner l'import », après confirmation : le brouillon passe à `abandonne`, puis l'accueil. Indisponible pendant
   * la validation ou un autre abandon ; « Annuler » n'envoie rien.
   */
  protected async abandonner(): Promise<void> {
    const id = this.brouillonId();
    if (id === null || !this.abandonDisponible() || this.abandonIndisponible()) {
      return;
    }
    const generation = this.generation;
    this.abandonEnCours.set(true);
    try {
      const confirme = await this.confirmation.confirmer(CONFIRMATION_ABANDON);
      // Le brouillon a pu se clore, ou une requête partir, pendant le dialogue.
      if (!confirme || generation !== this.generation || !this.abandonPossible()) {
        return;
      }
      await this.envoyerAbandon(id, generation);
    } finally {
      if (generation === this.generation) {
        this.abandonEnCours.set(false);
      }
    }
  }

  /** Brouillon encore en cours, sans validation, lot ni requête en vol (l'abandon en cours lui-même mis à part). */
  private abandonPossible(): boolean {
    return (
      this.abandonDisponible() &&
      !this.validationEnCours() &&
      !this.lotEnCours() &&
      !this.activiteEnVol()
    );
  }

  /** « Réessayer » du Bandeau d'abandon : renvoie l'abandon déjà confirmé, une fois. */
  protected async reessayerAbandon(): Promise<void> {
    const id = this.brouillonId();
    if (id === null || this.abandonEnCours() || !this.abandonPossible()) {
      return;
    }
    const generation = this.generation;
    this.abandonEnCours.set(true);
    try {
      await this.envoyerAbandon(id, generation);
    } finally {
      if (generation === this.generation) {
        this.abandonEnCours.set(false);
      }
    }
  }

  /**
   * Envoie l'abandon : réussi, l'accueil, qui l'annonce ; en échec, Bandeau d'erreur et page inchangée. La page quittée
   * ou passée à un autre brouillon pendant la requête ne fait plus rien.
   */
  private async envoyerAbandon(id: string, generation: number): Promise<void> {
    this.erreurAbandon.set(null);
    try {
      await this.api.invoke(abandonnerImport, { id });
    } catch (erreur) {
      if (generation !== this.generation) {
        return;
      }
      if (codeErreur(erreur) === 'importation.brouillon_clos') {
        // Validé entre-temps (autre onglet) : rien à abandonner, la page passe en lecture seule.
        this.marquerClos();
        return;
      }
      this.erreurAbandon.set({
        message: messageErreur(erreur),
        reessayable: erreurPassagere(erreur),
      });
      return;
    }
    if (generation !== this.generation) {
      return;
    }
    void this.router.navigate(['/preparations'], { state: { [ETAT_IMPORT_ABANDONNE]: true } });
  }

  /** Envoie les fichiers en attente un par un, dans l'ordre ; s'arrête si la page est quittée ou change de brouillon. */
  private async envoyerFile(): Promise<void> {
    const id = this.brouillonId();
    if (this.fileEnCours || id === null) {
      return;
    }
    const generation = this.generation;
    this.fileEnCours = true;
    this.noterActivite();
    try {
      for (;;) {
        const suivante = this.lignes().find((ligne) => ligne.etat === 'attente');
        if (generation !== this.generation || suivante === undefined || !suivante.fichier) {
          break;
        }
        this.modifierLigne(suivante.cle, { etat: 'extraction', erreur: undefined });
        try {
          const resultat = await this.api.invoke(deposerFichierImport, {
            id,
            body: { fichier: suivante.fichier },
          });
          if (generation !== this.generation) {
            return;
          }
          this.modifierLigne(suivante.cle, { etat: 'traite', resultat });
          this.annoncerFichier(suivante.cle);
        } catch (erreur) {
          if (generation !== this.generation) {
            return;
          }
          const erreurLigne = {
            message: messageErreur(erreur),
            reessayable: erreurPassagere(erreur),
          };
          this.modifierLigne(suivante.cle, { etat: 'echec', erreur: erreurLigne });
          this.annoncerFichier(suivante.cle);
          if (codeErreur(erreur) === 'importation.brouillon_clos') {
            // Le brouillon est clos ailleurs : les fichiers en attente ne partiront pas.
            this.lignes.update((lignes) =>
              lignes.map((ligne) =>
                ligne.etat === 'attente' ? { ...ligne, etat: 'echec', erreur: erreurLigne } : ligne,
              ),
            );
            this.marquerClos();
            break;
          }
        }
      }
      if (generation === this.generation && !this.verification()) {
        this.verification.set(true);
        this.annonce.update((annonce) =>
          `${annonce} ${annonceVerification(this.paires().length)}`.trim(),
        );
      }
    } finally {
      if (generation === this.generation) {
        this.fileEnCours = false;
        this.noterActivite();
      }
    }
  }

  /** « Réessayer » d'un fichier dont l'envoi a échoué : il repart seul, une fois. */
  protected reessayerFichier(cle: number): void {
    const ligne = this.lignes().find((autre) => autre.cle === cle);
    if (ligne?.etat !== 'echec' || this.brouillonClos()) {
      return;
    }
    this.modifierLigne(cle, { etat: 'attente', erreur: undefined });
    void this.envoyerFile();
  }

  /**
   * Fermeture du Bandeau d'erreur. Sans brouillon (création échouée), les fichiers en attente ne partiront plus : ils
   * sont oubliés et la Zone de dépôt revient.
   */
  protected fermerErreur(): void {
    this.erreur.set(null);
    if (this.brouillonId() === null) {
      this.lignes.set([]);
      this.octetsAcceptes = 0;
    }
  }

  /** Annonce l'état d'un fichier et le compteur : « « Loup.pptx » : 4 paires. 2 fichiers sur 2. » */
  private annoncerFichier(cle: number): void {
    const ligne = this.lignes().find((autre) => autre.cle === cle);
    if (ligne !== undefined) {
      this.annonce.set(`« ${ligne.nom} » : ${this.libelleEtat(ligne)}. ${this.compteur()}.`);
    }
  }

  /** « Réessayer » du Bandeau d'erreur : relit le brouillon, ou relance la création et les envois. */
  protected reessayerPage(): void {
    const id = this.brouillon();
    if (this.lectureEchouee() && id) {
      void this.lire(id);
    } else {
      void this.demarrer();
    }
  }

  private suivreAdresse(id: string | null): void {
    if (this.adresseSuivie && id === this.brouillonId()) {
      return;
    }
    this.adresseSuivie = true;
    this.generation++;
    this.creationEnCours = false;
    this.fileEnCours = false;
    this.octetsAcceptes = 0;
    this.brouillonId.set(id);
    this.lignes.set([]);
    this.verification.set(false);
    this.erreur.set(null);
    this.erreurPaire.set(null);
    this.gestesEnCours.clear();
    this.selection.reinitialiser();
    this.panneau.set(null);
    this.terminerLot();
    this.erreurLot.set(null);
    this.lectureEchouee.set(false);
    this.survol.set(false);
    this.annonce.set('');
    this.etatBrouillon.set('en_cours');
    this.brouillonClos.set(false);
    this.preparation.set(null);
    this.validationEnCours.set(false);
    this.progression.set(null);
    this.erreurValidation.set(null);
    this.signauxValidation.set(new Map());
    this.refus.set(new Map());
    this.paireReperee.set(null);
    this.abandonEnCours.set(false);
    this.erreurAbandon.set(null);
    this.cartesOccupees.clear();
    this.libererAttentesCartes();
    this.signalerFinValidation?.();
    this.signalerFinValidation = null;
    this.noterActivite();
    if (id !== null) {
      void this.lire(id);
    } else {
      void this.chercherEnCours();
    }
  }

  /** Relit le brouillon : la vérification s'affiche directement, cartes de problème comprises. */
  private async lire(id: string): Promise<void> {
    const generation = this.generation;
    this.chargement.set(true);
    this.erreur.set(null);
    this.lectureEchouee.set(false);
    try {
      const brouillon = await this.api.invoke(lireImport, { id });
      if (generation !== this.generation) {
        return;
      }
      const fichiers = [...brouillon.fichiers].sort((a, b) => a.ordre - b.ordre);
      this.lignes.set(
        fichiers.map((resultat) => ({
          cle: ++numeroLigne,
          nom: resultat.nom,
          etat: 'traite',
          fichier: null,
          resultat,
        })),
      );
      this.etatBrouillon.set(brouillon.etat);
      if (brouillon.etat === 'abandonne') {
        this.brouillonClos.set(true);
      }
      // Un brouillon encore vide garde la Zone de dépôt ; ses fichiers y seront déposés.
      this.verification.set(fichiers.length > 0);
      const recap = this.recapitulatifFin();
      if (recap !== null) {
        this.annonce.set(`Import terminé : ${recap.images}.`);
      } else if (fichiers.length > 0 && brouillon.etat === 'en_cours') {
        this.annonce.set(annonceVerification(this.paires().length));
      }
    } catch (erreur) {
      if (generation === this.generation) {
        this.lectureEchouee.set(true);
        this.erreur.set({ message: messageErreur(erreur), reessayable: erreurPassagere(erreur) });
      }
    } finally {
      if (generation === this.generation) {
        this.chargement.set(false);
      }
    }
  }

  /**
   * Réponse du back à une correction ou à un choix de Sens : remplace la paire de même identifiant, sauf ses champs de
   * classement, que seul un lot écrit (un lot arrivé avant cette réponse n'est pas défait).
   */
  protected remplacerPaire(paire: ImportPaireDto): void {
    this.retirerRefus(paire.id);
    this.modifierPaire(paire.id, (actuelle) => ({ ...paire, ...classement(actuelle) }));
  }

  /** Case de sélection d'une carte : bascule, ou plage (Maj+clic) dans l'ordre de la grille. */
  protected basculerSelection(paireId: string, geste: BasculeSelection): void {
    if (this.selection.figee()) {
      return;
    }
    this.annonceBarre.set(true);
    if (geste.plage) {
      this.selection.selectionnerPlage(paireId);
    } else {
      this.selection.basculer(paireId);
    }
  }

  protected toutSelectionner(): void {
    if (this.selection.figee()) {
      return;
    }
    this.annonceBarre.set(true);
    this.selection.toutSelectionner();
  }

  /** « Désélectionner » ou Échap : la Barre disparaît ; le focus, s'il y était, va au titre de la vérification. */
  protected deselectionner(): void {
    if (this.selection.figee()) {
      return;
    }
    this.annonceBarre.set(true);
    const focusDansBarre = this.focusDansBarre();
    this.selection.toutDeselectionner();
    if (focusDansBarre) {
      afterNextRender(() => this.titreVerification()?.nativeElement.focus(), {
        injector: this.injecteur,
      });
    }
  }

  /**
   * Échap dans la page. Venu d'un champ ou d'une liste (cartes, panneau), il ne fait rien ici : le panneau traite le
   * sien. Sinon, le panneau ouvert se replie d'abord, puis la sélection se vide, sauf pendant un lot.
   */
  protected echap(evenement: Event): void {
    if (
      evenement.defaultPrevented ||
      echapDeSaisieOuMenu(evenement.target, ['mat-form-field', '.mat-mdc-select', '.panneau-lot'])
    ) {
      return;
    }
    if (this.panneau() !== null) {
      this.fermerPanneau();
      return;
    }
    if (this.selection.active() && !this.selection.figee()) {
      this.deselectionner();
    }
  }

  /** Bouton d'action de la Barre : déplie son panneau (en repliant l'autre), ou le replie s'il est déplié. */
  protected basculerPanneau(action: ActionLot): void {
    if (this.lotEnCours() || this.validationEnCours()) {
      return;
    }
    if (this.panneau() === action) {
      this.fermerPanneau();
    } else {
      this.panneau.set(action);
    }
  }

  /** Replie le panneau ; le focus revient à son bouton dans la Barre. */
  protected fermerPanneau(): void {
    const action = this.panneau();
    if (action === null) {
      return;
    }
    this.panneau.set(null);
    afterNextRender(() => this.boutonAction(action)?.focus(), { injector: this.injecteur });
  }

  /**
   * Envoi d'un panneau : `completerPairesImport` avec les paires sélectionnées, sélection figée. Chaque paire renvoyée
   * remplace ses champs de classement (le Mot et le Sens restent ceux de la page), le panneau se replie, la sélection
   * reste et le résultat est annoncé. Rejette en échec (message dans le panneau) ; un double envoi est ignoré. Une
   * sélection changée efface la tentative en échec du panneau : « Réessayer » renvoie donc les mêmes paires.
   */
  protected readonly appliquer = async (envoi: EnvoiLot): Promise<void> => {
    const id = this.brouillonId();
    const paireIds = this.selection.identifiants();
    if (id === null || this.lotEnCours() || this.lectureSeule() || paireIds.length === 0) {
      return;
    }
    const generation = this.generation;
    this.commencerLot();
    try {
      const renvoyees = await this.api.invoke(completerPairesImport, {
        id,
        body: { ...envoi.corps, paireIds: [...paireIds] },
      });
      if (generation !== this.generation) {
        return;
      }
      const requisAvant = new Set(
        this.paires()
          .filter((element) => element.paire.albumRequis)
          .map((element) => element.paire.id),
      );
      for (const renvoyee of renvoyees) {
        this.retirerRefus(renvoyee.id);
        this.modifierPaire(renvoyee.id, (actuelle) => ({ ...actuelle, ...classement(renvoyee) }));
      }
      const requises = renvoyees.filter(
        (renvoyee) => renvoyee.albumRequis && !requisAvant.has(renvoyee.id),
      ).length;
      this.erreurLot.set(null);
      this.fermerPanneau();
      this.annoncer(
        [envoi.annonce(renvoyees.length), requises > 0 ? messageAlbumsRequis(requises) : null]
          .filter((phrase) => phrase !== null)
          .join(' '),
        generation,
      );
    } catch (erreur) {
      if (generation === this.generation) {
        this.conflitDe(erreur, paireIds);
      }
      throw erreur;
    } finally {
      if (generation === this.generation) {
        this.terminerLot();
      }
    }
  };

  /**
   * « Écarter » de la Barre : sans confirmation. Après succès, les cartes quittent la grille, la sélection se vide et
   * le Bandeau « Annuler », sans minuterie, propose de rétablir les mêmes paires. « Réessayer » d'un échec renvoie les
   * paires de la requête échouée (`captures`), même si la sélection a changé depuis.
   */
  protected async ecarterSelection(captures?: readonly string[]): Promise<void> {
    const id = this.brouillonId();
    const paireIds = captures ?? this.selection.identifiants();
    if (id === null || this.lotEnCours() || this.lectureSeule() || paireIds.length === 0) {
      return;
    }
    const generation = this.generation;
    this.commencerLot();
    this.erreurLot.set(null);
    try {
      await this.api.invoke(ecarterPairesImport, {
        id,
        body: { paireIds: [...paireIds], ecartee: true },
      });
      if (generation !== this.generation) {
        return;
      }
      const position = this.paires().findIndex((element) => paireIds.includes(element.paire.id));
      const focusDansBarre = this.focusDansBarre();
      this.selection.figer(false);
      this.selection.reinitialiser();
      this.annonceBarre.set(false);
      this.panneau.set(null);
      for (const paireId of paireIds) {
        this.modifierPaire(paireId, (actuelle) => ({ ...actuelle, ecartee: true }));
      }
      this.focaliserApresEcart(Math.max(position, 0), focusDansBarre);
      this.bandeauAnnuler.afficher(
        messageEcartLot(paireIds.length),
        () => void this.retablirLot(paireIds, generation),
        this.destruction,
        { lot: true },
      );
    } catch (erreur) {
      if (generation === this.generation) {
        this.conflitDe(erreur, paireIds);
        this.erreurLot.set({
          message: messageErreur(erreur),
          reessayable: erreurPassagere(erreur),
          reessayer: () => void this.ecarterSelection(paireIds),
        });
      }
    } finally {
      if (generation === this.generation) {
        this.terminerLot();
      }
    }
  }

  /**
   * « Annuler » d'un écart en lot : attend la fin d'un lot en cours, puis rétablit les mêmes paires en une requête ; les
   * cartes reviennent après succès. Le brouillon est ensuite relu pour reprendre ces paires telles que le back les a
   * (une correction de carte arrivée après l'écart y est), sans message si la lecture échoue.
   */
  private async retablirLot(paireIds: readonly string[], generation: number): Promise<void> {
    while ((this.lotEnCours() || this.validationEnCours()) && generation === this.generation) {
      await (this.validationEnCours() ? this.finValidation : this.finLot);
    }
    const id = this.brouillonId();
    // Brouillon validé ou clos pendant l'attente : plus rien à rétablir.
    if (id === null || generation !== this.generation || this.lectureSeule()) {
      return;
    }
    this.commencerLot();
    this.erreurLot.set(null);
    try {
      await this.api.invoke(ecarterPairesImport, {
        id,
        body: { paireIds: [...paireIds], ecartee: false },
      });
      if (generation !== this.generation) {
        return;
      }
      for (const paireId of paireIds) {
        this.modifierPaire(paireId, (actuelle) => ({ ...actuelle, ecartee: false }));
      }
      this.annoncer(
        paireIds.length === 1 ? '1 paire rétablie.' : `${paireIds.length} paires rétablies.`,
        generation,
      );
      afterNextRender(
        () => {
          if (this.focusLibre()) {
            this.boutonEcarter(paireIds[0])?.focus();
          }
        },
        { injector: this.injecteur },
      );
      void this.relirePaires(id, paireIds, generation);
    } catch (erreur) {
      if (generation === this.generation) {
        this.conflitDe(erreur, paireIds);
        this.erreurLot.set({
          message: messageErreur(erreur),
          reessayable: erreurPassagere(erreur),
          reessayer: () => void this.retablirLot(paireIds, generation),
        });
      }
    } finally {
      if (generation === this.generation) {
        this.terminerLot();
      }
    }
  }

  /** Relit le brouillon et remplace les paires `paireIds` par leur état dans le back ; un échec est silencieux. */
  private async relirePaires(
    id: string,
    paireIds: readonly string[],
    generation: number,
  ): Promise<void> {
    try {
      const brouillon = await this.api.invoke(lireImport, { id });
      if (generation !== this.generation) {
        return;
      }
      const voulues = new Set(paireIds);
      for (const fichier of brouillon.fichiers) {
        for (const lue of fichier.paires) {
          if (voulues.has(lue.id)) {
            this.modifierPaire(lue.id, () => lue);
            const raison = this.refus().get(lue.id);
            // Le refus reste tant que le back bloque la paire ; `mot_invalide` reste jusqu'à la correction du Mot.
            if (
              raison !== undefined &&
              (!!lue.imageId || lue.ecartee || (raison !== 'mot_invalide' && !paireBloquante(lue)))
            ) {
              this.retirerRefus(lue.id);
            }
          }
        }
      }
      if (brouillon.etat !== 'en_cours' && this.etatBrouillon() === 'en_cours') {
        this.etatBrouillon.set(brouillon.etat);
        if (brouillon.etat === 'abandonne') {
          this.marquerClos();
        }
      }
    } catch {
      // Les paires rétablies gardent l'état connu de la page.
    }
  }

  /** Début d'un lot : un seul à la fois, sélection figée. */
  private commencerLot(): void {
    this.lotEnCours.set(true);
    this.selection.figer(true);
    this.finLot = new Promise((fin) => (this.signalerFinLot = fin));
  }

  /** Fin d'un lot : la sélection se libère et un « Annuler » en attente part. */
  private terminerLot(): void {
    this.lotEnCours.set(false);
    this.selection.figer(false);
    this.signalerFinLot?.();
    this.signalerFinLot = null;
  }

  /** « Réessayer » du Bandeau d'erreur d'un lot : renvoie l'écart ou le rétablissement, une fois. */
  protected reessayerLot(): void {
    const reessai = this.erreurLot()?.reessayer;
    this.erreurLot.set(null);
    reessai?.();
  }

  private focusDansBarre(): boolean {
    const actif = document.activeElement;
    return actif !== null && actif.closest('app-barre-actions-lot') !== null;
  }

  private boutonAction(action: ActionLot): HTMLElement | null {
    return (
      this.titreVerification()
        ?.nativeElement.closest('section')
        ?.querySelector<HTMLElement>(`.verification__action[data-action="${action}"]`) ?? null
    );
  }

  /**
   * « Écarter » : sans confirmation. Après succès, la carte quitte la grille, le focus passe au « Écarter » de la carte
   * suivante (sinon de la précédente, sinon au titre de la vérification), et le Bandeau « Annuler » propose de rétablir.
   * La paire est nommée d'après son état courant.
   */
  protected async ecarter(paireId: string): Promise<void> {
    const id = this.brouillonId();
    // Pendant un lot, l'écart unitaire ne croise pas l'écart ou la complétion en lot.
    if (
      id === null ||
      this.lotEnCours() ||
      this.lectureSeule() ||
      this.gestesEnCours.has(paireId)
    ) {
      return;
    }
    const generation = this.generation;
    this.gestesEnCours.add(paireId);
    this.noterActivite();
    this.effacerErreurPaire(paireId);
    try {
      await this.api.invoke(ecarterPaireImport, { id, paireId });
      if (generation !== this.generation) {
        return;
      }
      const position = this.paires().findIndex((element) => element.paire.id === paireId);
      const focusDansCarte = this.carte(paireId)?.contains(document.activeElement) ?? false;
      this.modifierPaire(paireId, (actuelle) => ({ ...actuelle, ecartee: true }));
      this.focaliserApresEcart(position, focusDansCarte);
      this.bandeauAnnuler.afficher(
        `Paire ${this.nomPaireCourante(paireId)} écartée.`,
        () => void this.retablir(paireId, generation),
        this.destruction,
      );
    } catch (erreur) {
      if (generation === this.generation) {
        this.conflitDe(erreur, [paireId]);
        this.erreurPaire.set({
          paireId,
          message: messageErreur(erreur),
          reessayable: erreurPassagere(erreur),
          reessayer: () => void this.ecarter(paireId),
        });
      }
    } finally {
      if (generation === this.generation) {
        this.gestesEnCours.delete(paireId);
        this.libererSiLibre();
      }
    }
  }

  /** « Annuler » du Bandeau : rétablit la paire ; sa carte ne revient à sa place qu'après succès. */
  private async retablir(paireId: string, generation: number): Promise<void> {
    while (this.validationEnCours() && generation === this.generation) {
      await this.finValidation;
    }
    const id = this.brouillonId();
    if (
      id === null ||
      generation !== this.generation ||
      this.lectureSeule() ||
      this.gestesEnCours.has(paireId)
    ) {
      return;
    }
    this.gestesEnCours.add(paireId);
    this.noterActivite();
    this.effacerErreurPaire(paireId);
    try {
      await this.api.invoke(retablirPaireImport, { id, paireId });
      if (generation !== this.generation) {
        return;
      }
      this.modifierPaire(paireId, (actuelle) => ({ ...actuelle, ecartee: false }));
      this.annoncer(`Paire ${this.nomPaireCourante(paireId)} rétablie.`, generation);
      afterNextRender(
        () => {
          if (this.focusLibre()) {
            this.boutonEcarter(paireId)?.focus();
          }
        },
        { injector: this.injecteur },
      );
    } catch (erreur) {
      if (generation === this.generation) {
        this.conflitDe(erreur, [paireId]);
        this.erreurPaire.set({
          paireId,
          message: messageErreur(erreur),
          reessayable: erreurPassagere(erreur),
          reessayer: () => void this.retablir(paireId, generation),
        });
      }
    } finally {
      if (generation === this.generation) {
        this.gestesEnCours.delete(paireId);
        this.libererSiLibre();
      }
    }
  }

  /** « Réessayer » du Bandeau d'erreur d'une paire : renvoie l'écart ou le rétablissement, une fois. */
  protected reessayerPaire(): void {
    const reessai = this.erreurPaire()?.reessayer;
    this.erreurPaire.set(null);
    reessai?.();
  }

  /** Efface le Bandeau d'erreur s'il concerne cette paire ; celui d'une autre paire reste. */
  private effacerErreurPaire(paireId: string): void {
    if (this.erreurPaire()?.paireId === paireId) {
      this.erreurPaire.set(null);
    }
  }

  /**
   * Vide la région `aria-live`, puis l'écrit après le rendu : un même message (deuxième rétablissement de la même
   * paire) est annoncé de nouveau.
   */
  private annoncer(message: string, generation: number): void {
    this.annonce.set('');
    afterNextRender(
      () => {
        if (generation === this.generation) {
          this.annonce.set(message);
        }
      },
      { injector: this.injecteur },
    );
  }

  /** Vrai si l'enseignante n'a pas mis le focus ailleurs : il est absent, sur `body` ou dans le Bandeau « Annuler ». */
  private focusLibre(): boolean {
    const actif = document.activeElement;
    return (
      actif === null ||
      actif === document.body ||
      actif.closest('.mat-mdc-snack-bar-container, mat-snack-bar-container') !== null
    );
  }

  /**
   * Après un écart, le « Écarter » de la carte venue à `position`, sinon de la précédente, sinon le titre ; seulement si
   * le focus était dans la carte retirée ou n'est nulle part (l'enseignante est peut-être passée à autre chose).
   */
  private focaliserApresEcart(position: number, focusDansCarte: boolean): void {
    afterNextRender(
      () => {
        if (!focusDansCarte && !this.focusLibre()) {
          return;
        }
        const boutons = [
          ...(this.grille()?.nativeElement.querySelectorAll<HTMLElement>(
            '.carte-verification__ecarter',
          ) ?? []),
        ];
        const cible = boutons[Math.min(position, boutons.length - 1)];
        (cible ?? this.titreVerification()?.nativeElement)?.focus();
      },
      { injector: this.injecteur },
    );
  }

  /** « « loup » » d'après l'état courant de la paire (corrections comprises), ou « sans mot ». */
  private nomPaireCourante(paireId: string): string {
    for (const ligne of this.lignes()) {
      const paire = ligne.resultat?.paires.find((autre) => autre.id === paireId);
      if (paire) {
        return nomPaire(paire);
      }
    }
    return 'sans mot';
  }

  private carte(paireId: string): HTMLElement | null {
    return (
      this.grille()?.nativeElement.querySelector<HTMLElement>(`[data-paire="${paireId}"]`) ?? null
    );
  }

  private boutonEcarter(paireId: string): HTMLElement | null {
    return (
      this.grille()?.nativeElement.querySelector<HTMLElement>(
        `[data-paire="${paireId}"] .carte-verification__ecarter`,
      ) ?? null
    );
  }

  /** « Lier à une préparation » : le Dialogue de choix ; la Préparation choisie s'affiche, « Retirer » reçoit le focus. */
  protected async lierPreparation(): Promise<void> {
    if (this.validationEnCours() || this.choixEnCours) {
      return;
    }
    const generation = this.generation;
    this.choixEnCours = true;
    try {
      const choisie = await this.choixPreparation.choisir();
      if (choisie === undefined || generation !== this.generation || this.validationEnCours()) {
        return;
      }
      this.preparation.set(choisie);
      this.focaliserDansZone('.validation__retirer');
    } finally {
      this.choixEnCours = false;
    }
  }

  /** « Retirer » : plus de Préparation ; « Lier à une préparation » reçoit le focus. Indisponible pendant la suite. */
  protected retirerPreparation(): void {
    if (this.validationEnCours()) {
      return;
    }
    this.preparation.set(null);
    this.focaliserDansZone('.validation__lier');
  }

  /** « Voir la première » : le focus va à la première carte qui bloque la validation. */
  protected voirPremiere(): void {
    const premiere = this.bloquantes()[0];
    if (premiere === undefined) {
      return;
    }
    this.paireReperee.set(premiere.paire.id);
    const article = this.carte(premiere.paire.id)?.querySelector<HTMLElement>('article');
    article?.focus({ preventScroll: true });
    // Absent de jsdom.
    article?.scrollIntoView?.({ block: 'center' });
  }

  /** « Réessayer » du Bandeau de la validation : la suite reprend aux paires restantes. */
  protected reessayerValidation(): void {
    this.erreurValidation.set(null);
    void this.valider();
  }

  /**
   * « Valider N paires » : attend la fin des requêtes de carte en cours, puis valide une à une, dans l'ordre de la
   * grille, les paires non écartées et sans Image, avec la Préparation fixée au début. Un refus de paire s'écrit sur sa
   * carte et la suite continue ; un brouillon clos l'arrête et passe la page en lecture seule ; toute autre erreur
   * l'arrête avec un Bandeau. Rien n'est écrit ni annoncé une fois la page quittée ou le brouillon changé.
   */
  protected async valider(): Promise<void> {
    const id = this.brouillonId();
    if (
      id === null ||
      this.lectureSeule() ||
      this.lotEnCours() ||
      this.bloquantes().length > 0 ||
      this.aValider().length === 0
    ) {
      return;
    }
    const generation = this.generation;
    const preparationId = this.preparation()?.id ?? null;
    this.validationEnCours.set(true);
    this.selection.figer(true);
    this.panneau.set(null);
    this.erreurValidation.set(null);
    this.finValidation = new Promise((fin) => (this.signalerFinValidation = fin));
    this.focaliserDansZone('.validation__titre');
    let issue: IssueValidation | null = null;
    let validees = 0;
    const refusees: string[] = [];
    /** Paires à relire à la fin : refusées, ou validées ailleurs (`paire_validee`). */
    const aRelire: string[] = [];
    try {
      await this.attendreRequetesLibres(generation);
      if (generation !== this.generation) {
        return;
      }
      // Une réponse arrivée pendant l'attente a pu rendre une paire bloquante : le motif revient, annoncé.
      if (this.bloquantes().length > 0) {
        this.annoncer(`${this.motifIndisponible() ?? ''}.`, generation);
        this.focaliserDansZone('.validation__voir');
        return;
      }
      const paireIds = this.aValider().map((element) => element.paire.id);
      const total = paireIds.length;
      this.progression.set({ faites: 0, total });
      this.annoncer(
        `Validation de ${total === 1 ? '1 paire' : `${total} paires`} commencée.`,
        generation,
      );
      issue = 'fin';
      for (const [index, paireId] of paireIds.entries()) {
        this.retirerRefus(paireId);
        try {
          const resultat = await this.api.invoke(validerPaireImport, {
            id,
            paireId,
            body: preparationId === null ? {} : { preparationId },
          });
          if (generation !== this.generation) {
            return;
          }
          this.modifierPaire(paireId, (actuelle) => ({ ...actuelle, imageId: resultat.imageId }));
          this.signauxValidation.update((signaux) =>
            new Map(signaux).set(paireId, {
              motExistant: resultat.motExistant,
              preparation: resultat.preparation,
            }),
          );
          validees++;
          if (resultat.brouillonValide) {
            // Plus aucune paire à valider pour le back : la suite s'arrête là.
            this.etatBrouillon.set('valide');
            break;
          }
        } catch (erreur) {
          if (generation !== this.generation) {
            return;
          }
          const code = codeErreur(erreur);
          if (code === 'importation.paire_bloquante') {
            this.refus.update((refus) => new Map(refus).set(paireId, raisonErreur(erreur) ?? ''));
            refusees.push(paireId);
            aRelire.push(paireId);
          } else if (code === 'importation.paire_validee') {
            // Validée ailleurs : relue à la fin, la suite continue.
            aRelire.push(paireId);
          } else if (code === 'importation.brouillon_clos') {
            issue = 'clos';
            this.marquerClos();
            break;
          } else if (code === 'ressource.introuvable' && preparationId !== null) {
            // La Préparation choisie a été supprimée : « Réessayer » repart sans elle.
            issue = 'arret';
            this.preparation.set(null);
            this.erreurValidation.set({
              message: Importation.PREPARATION_DISPARUE,
              reessayable: true,
            });
            break;
          } else {
            issue = 'arret';
            if (code === 'importation.paire_modifiee') {
              await this.relirePaires(id, [paireId], generation);
              if (generation !== this.generation) {
                return;
              }
            }
            this.erreurValidation.set({
              message: messageErreur(erreur),
              reessayable: erreurPassagere(erreur) || code === 'importation.paire_modifiee',
            });
            break;
          }
        }
        const faites = index + 1;
        this.progression.set({ faites, total });
        // Au plus une annonce toutes les 10 paires, en plus du début et de la fin.
        if (faites % 10 === 0 && faites < total) {
          this.annoncer(`${compteurPaires(faites, total)}.`, generation);
        }
      }
    } finally {
      if (generation === this.generation) {
        this.validationEnCours.set(false);
        this.selection.figer(false);
        this.progression.set(null);
        this.signalerFinValidation?.();
        this.signalerFinValidation = null;
      }
    }
    if (generation !== this.generation || issue === null || issue === 'clos') {
      return;
    }
    if (aRelire.length > 0) {
      // L'état du back explique le refus (Sens apparu, paire écartée ou validée ailleurs…) : la carte le reprend.
      void this.relirePaires(id, aRelire, generation);
    }
    const recap = this.recapitulatifFin();
    if (recap !== null) {
      this.annoncer(
        [recap.images, recap.motsExistants, recap.nonLiees]
          .filter((ligne) => ligne !== null)
          .join(', ') + '.',
        generation,
      );
      this.focaliserDansZone('.validation__titre');
    } else if (issue === 'fin') {
      this.annoncer(
        `${recapitulatif.images(validees)}. ${refusees.length > 0 ? annonceRefus(refusees.length) : ''}`.trim(),
        generation,
      );
      this.focaliserDansZone('.validation__valider');
    } else {
      this.focaliserDansZone('.validation__valider');
    }
  }

  /** Requête d'une carte commencée ou finie : la suite de validation attend qu'il n'y en ait plus. */
  protected noterOccupation(paireId: string, occupee: boolean): void {
    if (occupee) {
      this.cartesOccupees.add(paireId);
      this.noterActivite();
      return;
    }
    this.cartesOccupees.delete(paireId);
    this.libererSiLibre();
  }

  /** Attend la fin des requêtes de carte et des écarts ou rétablissements unitaires en cours. */
  private async attendreRequetesLibres(generation: number): Promise<void> {
    while (
      (this.cartesOccupees.size > 0 || this.gestesEnCours.size > 0) &&
      generation === this.generation
    ) {
      await new Promise<void>((fin) => this.attentesCartes.push(fin));
    }
  }

  /** Met à jour `activiteEnVol` après un changement de la file, des gestes unitaires ou des cartes occupées. */
  private noterActivite(): void {
    this.activiteEnVol.set(
      this.fileEnCours || this.gestesEnCours.size > 0 || this.cartesOccupees.size > 0,
    );
  }

  private libererSiLibre(): void {
    this.noterActivite();
    if (this.cartesOccupees.size === 0 && this.gestesEnCours.size === 0) {
      this.libererAttentesCartes();
    }
  }

  private libererAttentesCartes(): void {
    const attentes = this.attentesCartes;
    this.attentesCartes = [];
    attentes.forEach((fin) => fin());
  }

  /** Refus d'une carte qui concerne la page : brouillon clos, ou paires validées ailleurs (relues). */
  protected traiterConflit(code: ConflitCarte, paireIds: readonly string[]): void {
    const id = this.brouillonId();
    if (code === 'importation.brouillon_clos') {
      this.marquerClos();
    } else if (id !== null) {
      void this.relirePaires(id, paireIds, this.generation);
    }
  }

  /** Erreur d'une écriture de la page : traite un brouillon clos ou une paire validée ailleurs. */
  private conflitDe(erreur: unknown, paireIds: readonly string[]): void {
    const code = codeErreur(erreur);
    if (code === 'importation.brouillon_clos' || code === 'importation.paire_validee') {
      this.traiterConflit(code, paireIds);
    }
  }

  /** Brouillon clos ailleurs : page en lecture seule, sélection et panneau vidés, « Nouvel import » proposé. */
  private marquerClos(): void {
    this.brouillonClos.set(true);
    this.selection.reinitialiser();
    this.panneau.set(null);
  }

  private retirerRefus(paireId: string): void {
    if (this.refus().has(paireId)) {
      this.refus.update((refus) => {
        const suite = new Map(refus);
        suite.delete(paireId);
        return suite;
      });
    }
  }

  /**
   * Après le rendu, focus sur l'élément `selecteur` de la zone de validation (titre, « Valider », « Retirer »…), si le
   * focus est libre ou déjà dans la zone (le bouton qui l'avait a pu disparaître) : il ne quitte pas une carte.
   */
  private focaliserDansZone(selecteur: string): void {
    afterNextRender(
      () => {
        const actif = document.activeElement;
        const zone = this.titreVerification()
          ?.nativeElement.closest('section')
          ?.querySelector<HTMLElement>('.validation');
        if (!this.focusLibre() && !(actif !== null && zone?.contains(actif))) {
          return;
        }
        zone?.querySelector<HTMLElement>(selecteur)?.focus();
      },
      { injector: this.injecteur },
    );
  }

  private modifierPaire(
    paireId: string,
    modifier: (paire: ImportPaireDto) => ImportPaireDto,
  ): void {
    this.lignes.update((lignes) =>
      lignes.map((ligne) =>
        ligne.resultat?.paires.some((paire) => paire.id === paireId)
          ? {
              ...ligne,
              resultat: {
                ...ligne.resultat,
                paires: ligne.resultat.paires.map((paire) =>
                  paire.id === paireId ? modifier(paire) : paire,
                ),
              },
            }
          : ligne,
      ),
    );
  }

  private modifierLigne(cle: number, modification: Partial<LigneFichier>): void {
    this.lignes.update((lignes) =>
      lignes.map((ligne) => (ligne.cle === cle ? { ...ligne, ...modification } : ligne)),
    );
  }
}
