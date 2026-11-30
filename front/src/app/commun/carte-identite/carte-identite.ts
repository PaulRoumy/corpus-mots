import { LiveAnnouncer } from '@angular/cdk/a11y';
import {
  afterNextRender,
  booleanAttribute,
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  ElementRef,
  inject,
  Injector,
  input,
  linkedSignal,
  output,
  signal,
  untracked,
  viewChild,
  viewChildren,
} from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormControl,
  ReactiveFormsModule,
  ValidationErrors,
} from '@angular/forms';
import { MatAutocompleteModule, MatAutocompleteTrigger } from '@angular/material/autocomplete';
import { MatButtonModule } from '@angular/material/button';
import { MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelect, MatSelectModule } from '@angular/material/select';
import { debounceTime, distinctUntilChanged, filter, from, map, of, switchMap } from 'rxjs';
import { Api } from '../../api/api';
import { listerModulesDeLAlbum } from '../../api/fn/albums-resource/lister-modules-de-l-album';
import { rechercherAlbums } from '../../api/fn/albums-resource/rechercher-albums';
import { carteIdentiteImage } from '../../api/fn/images-resource/carte-identite-image';
import { changerSensImage } from '../../api/fn/images-resource/changer-sens-image';
import { creerSensImage } from '../../api/fn/images-resource/creer-sens-image';
import { classerImage } from '../../api/fn/images-resource/classer-image';
import { fichierImage } from '../../api/fn/images-resource/fichier-image';
import { listerSensImage } from '../../api/fn/images-resource/lister-sens-image';
import { modifierDescriptionImage } from '../../api/fn/images-resource/modifier-description-image';
import { nePlusVerserImage } from '../../api/fn/images-resource/ne-plus-verser-image';
import { supprimerImage } from '../../api/fn/images-resource/supprimer-image';
import { verserImage } from '../../api/fn/images-resource/verser-image';
import { creerTheme } from '../../api/fn/themes-resource/creer-theme';
import { listerThemes } from '../../api/fn/themes-resource/lister-themes';
import { AlbumDto } from '../../api/models/album-dto';
import { CarteIdentiteImageDto } from '../../api/models/carte-identite-image-dto';
import { ClassementImageDto } from '../../api/models/classement-image-dto';
import { DescriptionImageDto } from '../../api/models/description-image-dto';
import { SensProposeImageDto } from '../../api/models/sens-propose-image-dto';
import { ThemeDto } from '../../api/models/theme-dto';
import {
  DELAI_RECHERCHE_ALBUMS_MS,
  LONGUEUR_MIN_RECHERCHE,
  MESSAGE_AUCUN_ALBUM,
} from '../../preparations/recherche-albums';
import { Annuaire } from '../annuaire';
import { BadgeTypeImage } from '../badge-type-image/badge-type-image';
import { BandeauAnnuler } from '../bandeau-annuler/bandeau-annuler';
import { BandeauErreur } from '../bandeau-erreur/bandeau-erreur';
import { ChampThemes, themesParNom } from '../champ-themes/champ-themes';
import { CompteCourant } from '../compte-courant';
import { CreationSens, NouveauSens } from '../creation-sens/creation-sens';
import { DialogueConfirmation } from '../dialogue-confirmation/dialogue-confirmation';
import {
  codeErreur,
  erreurPassagere,
  MESSAGES_PAR_CODE,
  messageErreur,
} from '../erreurs/message-erreur';
import { ChargementImage, ImageSecurisee } from '../image-securisee/image-securisee';
import {
  Licence,
  LIBELLES_LICENCE,
  LIBELLES_TYPE_IMAGE,
  LICENCES_CHOISIES,
  LICENCES_IMPOSEES,
  LicenceChoisie,
  TYPES_IMAGE,
  TypeImage,
} from '../libelles-images';
import {
  LIBELLES_SECTION,
  RepereSection,
  Section,
  SECTIONS,
} from '../repere-section/repere-section';
import { Squelette } from '../squelette/squelette';
import {
  CONFIRMATION_NE_PLUS_VERSER,
  estRefusVersement,
  LIBELLE_IMAGE_RETIREE,
  MESSAGE_NE_PLUS_VERSEE,
  phraseRetireeDeLaBanque,
  phraseVersementIndisponible,
} from '../versement/raisons-versement';
import { UtiliserDansPreparation } from './utiliser-dans-preparation';
import { VersementImage } from './versement-image';

/** Valeur affichée d'un champ vide. */
export const CHAMP_VIDE = '—';

/** Propriétaire absent de l'annuaire (compte supprimé). */
export const PROPRIETAIRE_INCONNU = "un ancien membre de l'équipe";

/** Dialogue de confirmation de « Supprimer l'image », pour son propriétaire (story 3.6). */
export const CONFIRMATION_SUPPRIMER_IMAGE = {
  titre: 'Supprimer cette image ?',
  phrase:
    "Elle sera effacée de vos préparations, où ses mots redeviendront « à illustrer ». Les collègues qui l'utilisent la garderont, marquée « image retirée de la banque ».",
  libelleConfirmer: "Supprimer l'image",
} as const;

/** Texte du Dialogue de confirmation avant de passer une Image en image d'album. */
export const CONFIRMATION_IMAGE_ALBUM = {
  titre: "Réduire l'image à 400 × 400 px ?",
  phrase: 'Cette réduction est définitive.',
  libelleConfirmer: 'Réduire',
} as const;

/** Sous un champ dont l'enregistrement a échoué ; le message traduit est dans le Bandeau d'erreur. */
export const MESSAGE_NON_ENREGISTRE = 'Non enregistré';

/** Sous le Sens d'une Image déjà liée, dans le panneau du propriétaire. */
export const MESSAGE_SENS_FIGE =
  'Cette image est utilisée dans une préparation : son sens ne peut plus changer. Pour un autre sens, ajoutez une nouvelle image.';

/** Refus du changement de Sens d'une Image liée entre l'ouverture du panneau et le choix. */
const CODE_SENS_NON_MODIFIABLE = 'image.sens_non_modifiable';

/** Refus d'un Sens qui n'est plus proposé (liste lue périmée). */
const CODE_SENS_INVALIDE = 'image.sens_invalide';

/** Refus d'une écriture concurrente (`@Version`) : la Carte a changé ailleurs. */
const CODE_MODIFIEE_ENTRE_TEMPS = 'ressource.modifiee_entre_temps';
/** Refus de « Ne plus verser » une Image que des collègues utilisent, sans confirmation. */
const CODE_VERSEMENT_REUTILISE = 'image.versement.reutilisee';

/** Nombre de suggestions d'Albums demandées. */
const NOMBRE_SUGGESTIONS = 20;

interface ErreurAffichee {
  readonly message: string;
  readonly reessayable: boolean;
  /** Action de « Réessayer » (versement, relecture) ; sans elle, le champ signalé est renvoyé. */
  readonly reprendre?: () => void;
}

/** Choix « Aucun module » de la liste des Modules. */
export const LIBELLE_AUCUN_MODULE = 'Aucun module';

/** Champ de la description (`PUT /images/{id}/description`). */
type ChampDescription = 'type' | 'source' | 'licence' | 'auteur' | 'album';
/** Champ du classement (`PUT /images/{id}/classement`). */
type ChampClassement = 'sections' | 'module' | 'themes';
/** Champ modifiable de la Carte d'identité ; `sens` part par `PUT /images/{id}/sens`. */
type Champ = ChampDescription | ChampClassement | 'sens';

const CHAMPS_CLASSEMENT: ReadonlySet<Champ> = new Set<Champ>(['sections', 'module', 'themes']);

/** Album choisi (d'origine ou du Module) : celui de la Carte, ou une suggestion de la recherche. */
interface AlbumChoisi {
  readonly id: string;
  readonly titre: string;
  readonly auteur?: string;
}

/** Module proposé dans la liste des Modules d'un Album. */
interface ModuleChoix {
  readonly id: string;
  readonly nom: string;
}

/** Modification prête à partir : sa requête, puis la reprise de la Carte renvoyée dans les champs. */
interface Modification {
  readonly envoyer: () => Promise<CarteIdentiteImageDto>;
  readonly reprendre: (maj: CarteIdentiteImageDto) => void;
}

/**
 * Recherche d'Album par titre pendant la frappe dans `controle` (réglages de `recherche-albums.ts`) : suggestions,
 * « Aucun album trouvé », et message d'échec propre à cette recherche. À créer dans un contexte d'injection.
 */
class RechercheAlbums {
  readonly suggestions = signal<AlbumDto[]>([]);
  /** Vrai quand la dernière recherche lancée (2 caractères au moins) n'a rien trouvé. */
  readonly aucunAlbum = signal(false);
  /** Message de l'échec de la dernière recherche, effacé par la recherche réussie suivante. */
  readonly erreur = signal<string | null>(null);

  constructor(
    private readonly controle: FormControl<string | AlbumChoisi>,
    private readonly api: Api,
  ) {
    controle.valueChanges
      .pipe(
        map((valeur) => (typeof valeur === 'string' ? valeur.trim() : null)),
        filter((texte) => texte !== null),
        debounceTime(DELAI_RECHERCHE_ALBUMS_MS),
        distinctUntilChanged(),
        switchMap((texte) =>
          texte.length < LONGUEUR_MIN_RECHERCHE ? of(null) : from(this.chercher(texte)),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((albums) => {
        this.suggestions.set(albums ?? []);
        this.aucunAlbum.set(albums !== null && albums.length === 0);
      });
  }

  /** « Réessayer » du Bandeau de la recherche : relance la recherche du texte tapé et rouvre les suggestions. */
  async relancer(declencheur: MatAutocompleteTrigger | undefined): Promise<void> {
    const saisie = this.controle.value;
    if (typeof saisie !== 'string' || saisie.trim().length < LONGUEUR_MIN_RECHERCHE) {
      this.erreur.set(null);
      return;
    }
    const albums = await this.chercher(saisie.trim());
    if (albums !== null) {
      this.suggestions.set(albums);
      this.aucunAlbum.set(albums.length === 0);
      declencheur?.openPanel();
    }
  }

  /** Albums trouvés pour `texte`, ou `null` en échec (message dans `erreur`). */
  private async chercher(texte: string): Promise<AlbumDto[] | null> {
    try {
      const page = await this.api.invoke(rechercherAlbums, {
        recherche: texte,
        taille: NOMBRE_SUGGESTIONS,
      });
      this.erreur.set(null);
      return page.elements;
    } catch (erreur) {
      this.erreur.set(messageErreur(erreur));
      return null;
    }
  }
}

/** Album choisi dans les suggestions (un texte tapé sans choix ne suffit pas). */
function albumChoisi(controle: AbstractControl<string | AlbumChoisi>): ValidationErrors | null {
  return typeof controle.value === 'object' && controle.value !== null
    ? null
    : { albumRequis: true };
}

/** Sens proposé tiré du Sens de la Carte, avant la lecture des Sens du Mot. */
function sensDeLaCarte(carte: CarteIdentiteImageDto): SensProposeImageDto {
  return {
    id: carte.sens.id,
    libelle: carte.sens.libelle,
    categorie: carte.sens.categorie ?? null,
    aCompleter: carte.sens.aCompleter,
  };
}

/** Licence de la Carte, si elle se choisit dans le Sélecteur ; `null` sinon. */
function licenceChoisie(licence: Licence | null | undefined): LicenceChoisie | null {
  return LICENCES_CHOISIES.find((choix) => choix.valeur === licence)?.valeur ?? null;
}

/** Texte rogné, `null` s'il est vide. */
function texte(saisie: string): string | null {
  const rogne = saisie.trim();
  return rogne === '' ? null : rogne;
}

/**
 * Panneau Carte d'identité d'une Image (story 2.6, partie 1 ; key-banque.html › `.cid`, `dl.ro`), en lecture seule
 * pour tous. `aside` nommé « Carte d'identité » : titre, bouton « Fermer », grande vignette (`?taille=grande`, chargée
 * en `blob`), Badge de type d'image, « basse résolution » pour une image d'album, « lecture seule » pour un
 * non-propriétaire, « à compléter » pour une image libre sans source ou sans licence ; puis les douze champs dans
 * l'ordre du Glossaire : Mot (cursive), Sens, catégorie, Sections, album d'origine (titre puis auteur), Module,
 * Thèmes, type, source, licence, auteur, propriétaire. Un champ vide affiche « — ». Les Sections s'affichent en
 * Repères de Section, le Module en « Module 1 · *Roule galette* », les Thèmes par nom. Un Sens « à compléter » est mis
 * en avant par la couleur, l'icône crayon et le libellé.
 *
 * Le propriétaire est lu dans l'Annuaire, suivi de « (vous) » pour l'enseignant connecté ; absent de l'annuaire
 * chargé, il devient « un ancien membre de l'équipe ».
 *
 * La Carte est lue par `GET /images/{id}` à chaque nouvel `imageId` : squelette pendant la lecture, puis le panneau
 * prend le focus. En échec, le message traduit s'affiche dans un Bandeau d'erreur du panneau, avec « Réessayer » pour
 * une erreur réseau ou serveur. « Fermer » et Échap émettent `fermer` ; la page rend le focus à la vignette.
 *
 * Propriétaire (story 2.6, partie 2 ; key-banque.html › section 1) : type, Album d'origine (image d'album seulement),
 * source, licence et auteur deviennent des champs Material, les autres restent en lecture. Chaque champ est enregistré
 * par `PUT /images/{id}/description` dès qu'il est quitté (saisie quittée, choix fait dans une liste), sans bouton ;
 * rien n'est envoyé si rien n'a changé. La licence suit le type, comme au téléversement (`libelles-images.ts`). Choisir
 * « image d'album » fait apparaître le champ Album (recherche d'Album de `recherche-albums.ts`) : rien n'est envoyé
 * sans Album (« Album d'origine requis »), puis le Dialogue de confirmation demande la réduction à 400 × 400 px ;
 * « Annuler » remet le type précédent. En échec, la saisie reste, le champ est signalé et un Bandeau d'erreur s'affiche
 * dans le panneau. Chaque Carte renvoyée est passée à `appliquer`, même après la fermeture du panneau.
 *
 * Classement du propriétaire (story 2.6, partie 3), enregistré par `PUT /images/{id}/classement` à chaque changement :
 * Sections en puces à cocher (Repère de Section : forme, couleur, libellé) ; Module choisi en cherchant un Album (au
 * départ celui du Module, ou l'Album d'origine d'une image d'album sans Module), puis dans « Aucun module » et les
 * Modules de cet Album ; Thèmes dans le Champ à étiquettes, « Créer le thème « … » » créant le Thème pour toute l'école
 * avant de l'ajouter. Les Thèmes de l'école sont lus à la première entrée dans le Champ, les Modules d'un Album au
 * choix de l'Album (ou à la première entrée dans la liste). Même file d'enregistrement et mêmes échecs que la
 * description : la valeur choisie reste, le champ est signalé, Bandeau d'erreur dans le panneau.
 *
 * Sens du propriétaire (story 2.6, partie 4) : tant que l'Image n'a aucun lien (`sensModifiable`), le Sens est choisi
 * dans la liste des Sens du Mot qui lui sont visibles (« libellé · catégorie », « à compléter » mis en avant), lue par
 * `GET /images/{id}/sens` à la première entrée dans le champ, et enregistré aussitôt par `PUT /images/{id}/sens`, dans
 * la même file. La catégorie appartient au Sens : elle suit le Sens enregistré et reste en lecture. Image déjà liée :
 * Sens en lecture, avec l'explication dessous, sans aucune lecture des Sens. Un refus `409` (lien créé entre
 * l'ouverture et le choix) remet le Sens précédent, signale le champ et affiche le message dans le Bandeau.
 *
 * Création de Sens du propriétaire (story 2.8, partie 2) : sous le champ Sens, et seulement tant qu'il est modifiable,
 * « Nouveau sens » déplie la Création de Sens partagée (`CreationSens`), catégorie préremplie avec celle du Sens de
 * l'Image. Le Sens créé ou réutilisé (`POST /images/{id}/sens`, dans la même file) devient le Sens de l'Image et le
 * focus va au champ Sens.
 *
 * Versement du propriétaire (story 3.3, partie 2) : un repère « versée » s'ajoute aux repères d'une Image versée, pour
 * tous. Pour le propriétaire d'une Image privée (`versabilite` non nulle), la section `VersementImage` propose « Verser
 * dans la banque de l'école », ou le montre indisponible avec la raison exacte ; chaque Carte renvoyée met
 * `versabilite` à jour. Le versement (`POST /images/{id}/versement`) part dans la file des enregistrements ; la Carte
 * renvoyée est passée à `appliquer` puis affichée, le message de partage remplace le bouton et prend le focus, tant
 * que l'Image reste versée. Un refus de versabilité (`400`) ou un conflit (`409`) fait relire la Carte,
 * même panneau fermé (pour `appliquer`), sans toucher aux saisies non enregistrées ; le refus est annoncé, le conflit
 * affiché dans le Bandeau d'erreur. Toute autre erreur s'affiche dans le Bandeau ; « Réessayer » reprend l'action
 * échouée (versement, relecture ou champ).
 *
 * « Ne plus verser » (story 3.5, partie 1) : une Image versée du propriétaire montre le message de partage et le
 * bouton « Ne plus verser ». Le premier envoi (`DELETE /images/{id}/versement`, dans la file des enregistrements) part
 * sans confirmation ; réussi, le Bandeau « Annuler » affiche « L'image n'est plus dans la banque. » pendant 8 s, et
 * « Annuler » la verse à nouveau. Un refus `409 image.versement.reutilisee` ouvre le Dialogue de confirmation : « Ne
 * plus verser » renvoie la requête avec `confirme=true`, sans Bandeau « Annuler » ensuite ; « Annuler » ne change rien.
 * La Carte renvoyée passe par `appliquer` et le focus va au bouton « Verser ». Une Image liée que son propriétaire ne
 * verse plus (`aRemplacer = retiree`) porte le badge « image retirée de la banque ».
 *
 * Dans la Banque seulement (`utilisable`, story 3.4), la section `UtiliserDansPreparation` propose « Utiliser dans
 * une préparation » pour toute Image affichée, au propriétaire comme en lecture seule.
 */
@Component({
  selector: 'app-carte-identite',
  imports: [
    BadgeTypeImage,
    BandeauErreur,
    ChampThemes,
    CreationSens,
    ImageSecurisee,
    MatAutocompleteModule,
    MatButtonModule,
    MatChipsModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatSelectModule,
    NgTemplateOutlet,
    ReactiveFormsModule,
    RepereSection,
    Squelette,
    UtiliserDansPreparation,
    VersementImage,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './carte-identite.scss',
  host: {
    '(keydown.escape)': 'fermerParEchap($event)',
    '(focusout)': 'quitterPanneau($event)',
  },
  template: `
    <aside #panneau class="carte-identite" tabindex="-1" aria-labelledby="carte-identite-titre">
      <div class="carte-identite__entete">
        <h2 id="carte-identite-titre" class="carte-identite__titre">Carte d'identité</h2>
        <button
          matIconButton
          class="carte-identite__fermer"
          type="button"
          aria-label="Fermer"
          (click)="fermer.emit()"
        >
          <mat-icon svgIcon="fermer" aria-hidden="true" />
        </button>
      </div>
      @if (carte(); as carte) {
        <div class="carte-identite__vignette">
          @if (echecVignette()) {
            <mat-icon class="carte-identite__repli" svgIcon="image" aria-hidden="true" />
            <span class="cm-visuellement-masque">{{ alternative() }}</span>
          } @else if (chargerVignette(); as charger) {
            <img
              class="carte-identite__image"
              [appImageSecurisee]="charger"
              [alt]="alternative()"
              (echec)="echecVignette.set(true)"
            />
          }
        </div>
        <div class="carte-identite__reperes">
          <app-badge-type-image [type]="carte.typeImage" />
          @if (carte.etat === 'versee') {
            <span class="carte-identite__versee">
              <mat-icon svgIcon="coche" aria-hidden="true" />
              versée
            </span>
          }
          @if (carte.aRemplacer === 'retiree') {
            <span class="carte-identite__retiree">
              <mat-icon svgIcon="alerte" aria-hidden="true" />
              {{ libelleRetiree }}
            </span>
          }
          @if (carte.typeImage === 'image_album') {
            <span class="carte-identite__repere carte-identite__basse-resolution"
              >basse résolution</span
            >
          }
          @if (lectureSeule()) {
            <span class="carte-identite__repere carte-identite__lecture-seule">lecture seule</span>
          }
          @if (carte.aCompleter) {
            <span class="carte-identite__a-completer carte-identite__image-a-completer">
              <mat-icon svgIcon="crayon" aria-hidden="true" />
              à compléter
            </span>
          }
        </div>
        @if (modifiable()) {
          @if (erreurEnregistrement(); as affichee) {
            <app-bandeau-erreur
              class="carte-identite__erreur"
              [message]="affichee.message"
              [reessayable]="affichee.reessayable"
              (reessayer)="reessayerEnregistrement()"
              (fermer)="erreurEnregistrement.set(null)"
            />
          }
          <div class="carte-identite__formulaire">
            <dl class="carte-identite__champs">
              <ng-container *ngTemplateOutlet="motAffiche; context: { $implicit: carte }" />
              @if (!carte.sensModifiable) {
                <ng-container *ngTemplateOutlet="sensAffiche; context: { $implicit: carte }" />
              }
            </dl>
            @if (carte.sensModifiable) {
              <div class="carte-identite__sens">
                @if (erreurSens(); as message) {
                  <app-bandeau-erreur
                    class="carte-identite__erreur carte-identite__erreur-sens"
                    [message]="message"
                    (reessayer)="chargerSens()"
                    (fermer)="erreurSens.set(null)"
                  />
                }
                <mat-form-field
                  class="carte-identite__champ"
                  subscriptSizing="dynamic"
                  (focusin)="chargerSens()"
                >
                  <mat-label>Sens</mat-label>
                  <mat-select
                    #selectSens
                    class="carte-identite__sens-choix"
                    [formControl]="sens"
                    (selectionChange)="choisirSens($event.value)"
                    (openedChange)="$event && chargerSens()"
                  >
                    <mat-select-trigger>
                      @if (sensChoisi(); as choisi) {
                        @if (choisi.aCompleter) {
                          <span class="carte-identite__a-completer carte-identite__sens-a-completer">
                            <mat-icon svgIcon="crayon" aria-hidden="true" />
                            à compléter
                          </span>
                        } @else {
                          {{ choisi.libelle }}
                        }
                      }
                    </mat-select-trigger>
                    @for (choix of sensProposes(); track choix.id) {
                      <mat-option [value]="choix.id">
                        @if (choix.aCompleter) {
                          <span class="carte-identite__a-completer">
                            <mat-icon svgIcon="crayon" aria-hidden="true" />
                            à compléter
                          </span>
                        } @else {
                          {{ libelleSens(choix) }}
                        }
                      </mat-option>
                    }
                  </mat-select>
                  @if (sens.hasError('enregistrement')) {
                    <mat-error>{{ messageNonEnregistre }}</mat-error>
                  }
                </mat-form-field>
                <app-creation-sens
                  class="carte-identite__creation-sens"
                  [categorieInitiale]="carte.sens.categorie"
                  [desactive]="sensEnAttente() > 0"
                  [envoyer]="creerSens"
                  (creee)="sensCree()"
                />
              </div>
            } @else {
              <p #sensFige class="carte-identite__sens-fige" tabindex="-1">{{ messageSensFige }}</p>
            }
            <dl class="carte-identite__champs">
              <ng-container *ngTemplateOutlet="categorieAffichee; context: { $implicit: carte }" />
              <dt id="carte-identite-sections">Sections</dt>
              <dd>
                <mat-chip-listbox
                  class="carte-identite__sections-choix"
                  aria-labelledby="carte-identite-sections"
                  [multiple]="true"
                  [value]="sections()"
                  (change)="changerSections($event.value)"
                >
                  @for (section of toutesSections; track section) {
                    <mat-chip-option
                      class="carte-identite__section carte-identite__section--{{ section }}"
                      [value]="section"
                    >
                      <span
                        class="forme-section forme-section--{{ section }}"
                        aria-hidden="true"
                      ></span>
                      <span class="cm-visuellement-masque">Section </span
                      >{{ libellesSection[section] }}
                    </mat-chip-option>
                  }
                </mat-chip-listbox>
                @if (champEnErreur() === 'sections') {
                  <span class="carte-identite__non-enregistre">{{ messageNonEnregistre }}</span>
                }
              </dd>
            </dl>
            @if (typeChoisi() === 'image_album') {
              @if (rechercheOrigine.erreur(); as message) {
                <app-bandeau-erreur
                  class="carte-identite__erreur carte-identite__erreur-recherche"
                  [message]="message"
                  (reessayer)="rechercheOrigine.relancer(declencheurOrigine)"
                  (fermer)="rechercheOrigine.erreur.set(null)"
                />
              }
              <mat-form-field class="carte-identite__champ" subscriptSizing="dynamic">
                <mat-label>Album d'origine</mat-label>
                <mat-icon matPrefix svgIcon="recherche" aria-hidden="true" />
                <input
                  matInput
                  class="carte-identite__album-saisie"
                  type="text"
                  autocomplete="off"
                  required
                  #declencheurOrigine="matAutocompleteTrigger"
                  [formControl]="album"
                  [matAutocomplete]="suggestionsAlbums"
                  (blur)="quitterAlbum()"
                />
                @if (album.hasError('albumRequis') && album.touched) {
                  <mat-error>{{ messageAlbumRequis }}</mat-error>
                } @else if (album.hasError('enregistrement')) {
                  <mat-error>{{ messageNonEnregistre }}</mat-error>
                } @else if (auteurAlbum(); as auteur) {
                  <mat-hint class="carte-identite__album-auteur">{{ auteur }}</mat-hint>
                } @else {
                  <mat-hint>Tapez au moins 2 lettres du titre</mat-hint>
                }
                <mat-autocomplete
                  #suggestionsAlbums="matAutocomplete"
                  [displayWith]="titreAlbum"
                  (optionSelected)="choisirAlbum()"
                >
                  @for (suggestion of rechercheOrigine.suggestions(); track suggestion.id) {
                    <mat-option [value]="suggestion">{{ suggestion.titre }}</mat-option>
                  }
                  @if (rechercheOrigine.aucunAlbum()) {
                    <mat-option disabled>{{ messageAucunAlbum }}</mat-option>
                  }
                </mat-autocomplete>
              </mat-form-field>
            }
            <dl class="carte-identite__champs">
              <dt>Module</dt>
              <dd>
                <ng-container *ngTemplateOutlet="moduleAffiche; context: { $implicit: carte }" />
              </dd>
            </dl>
            <div class="carte-identite__module" (focusin)="chargerModules()">
              @if (rechercheModule.erreur(); as message) {
                <app-bandeau-erreur
                  class="carte-identite__erreur carte-identite__erreur-recherche-module"
                  [message]="message"
                  (reessayer)="rechercheModule.relancer(declencheurModule)"
                  (fermer)="rechercheModule.erreur.set(null)"
                />
              }
              @if (erreurModules(); as message) {
                <app-bandeau-erreur
                  class="carte-identite__erreur carte-identite__erreur-modules"
                  [message]="message"
                  (reessayer)="relancerModules()"
                  (fermer)="erreurModules.set(null)"
                />
              }
              <mat-form-field class="carte-identite__champ" subscriptSizing="dynamic">
                <mat-label>Album du module</mat-label>
                <mat-icon matPrefix svgIcon="recherche" aria-hidden="true" />
                <input
                  matInput
                  class="carte-identite__album-module"
                  type="text"
                  autocomplete="off"
                  #declencheurModule="matAutocompleteTrigger"
                  [formControl]="albumModule"
                  [matAutocomplete]="suggestionsAlbumsModule"
                />
                <mat-hint>Tapez au moins 2 lettres du titre</mat-hint>
                <mat-autocomplete
                  #suggestionsAlbumsModule="matAutocomplete"
                  [displayWith]="titreAlbum"
                  (optionSelected)="choisirAlbumModule()"
                >
                  @for (suggestion of rechercheModule.suggestions(); track suggestion.id) {
                    <mat-option [value]="suggestion">{{ suggestion.titre }}</mat-option>
                  }
                  @if (rechercheModule.aucunAlbum()) {
                    <mat-option disabled>{{ messageAucunAlbum }}</mat-option>
                  }
                </mat-autocomplete>
              </mat-form-field>
              @if (albumDuModule() !== null) {
                <mat-form-field class="carte-identite__champ" subscriptSizing="dynamic">
                  <mat-label>Module de cet album</mat-label>
                  <mat-select
                    class="carte-identite__module-choix"
                    [formControl]="module"
                    (selectionChange)="enregistrer('module')"
                  >
                    <mat-option [value]="null">{{ libelleAucunModule }}</mat-option>
                    @for (choix of modulesAlbum(); track choix.id) {
                      <mat-option [value]="choix.id">{{ choix.nom }}</mat-option>
                    }
                  </mat-select>
                  @if (module.hasError('enregistrement')) {
                    <mat-error>{{ messageNonEnregistre }}</mat-error>
                  }
                </mat-form-field>
              }
            </div>
            <div class="carte-identite__champ carte-identite__themes" (focusin)="chargerThemes()">
              <app-champ-themes
                etiquette="Thèmes"
                [themes]="themesProposes()"
                [choisis]="themesChoisis()"
                [enCours]="creationThemeEnCours()"
                [erreur]="erreurThemes()"
                (choisisChange)="choisirThemes($event)"
                (creer)="creerTheme($event)"
              />
              @if (champEnErreur() === 'themes') {
                <span class="carte-identite__non-enregistre">{{ messageNonEnregistre }}</span>
              }
            </div>
            <mat-form-field class="carte-identite__champ" subscriptSizing="dynamic">
              <mat-label>Type d'image</mat-label>
              <mat-select
                class="carte-identite__type"
                [formControl]="typeImage"
                (selectionChange)="changerType($event.value)"
              >
                @for (valeur of types; track valeur) {
                  <mat-option [value]="valeur">{{ libellesTypes[valeur] }}</mat-option>
                }
              </mat-select>
              @if (typeImage.hasError('enregistrement')) {
                <mat-error>{{ messageNonEnregistre }}</mat-error>
              }
            </mat-form-field>
            <mat-form-field class="carte-identite__champ" subscriptSizing="dynamic">
              <mat-label>Source</mat-label>
              <input
                matInput
                class="carte-identite__source"
                autocomplete="off"
                maxlength="500"
                [formControl]="source"
                (blur)="enregistrer('source')"
              />
              @if (source.hasError('enregistrement')) {
                <mat-error>{{ messageNonEnregistre }}</mat-error>
              }
            </mat-form-field>
            @if (licenceImposee(); as imposee) {
              <mat-form-field class="carte-identite__champ" subscriptSizing="dynamic">
                <mat-label>Licence</mat-label>
                <input
                  matInput
                  class="carte-identite__licence-imposee"
                  readonly
                  [value]="imposee"
                />
              </mat-form-field>
            } @else {
              <mat-form-field class="carte-identite__champ" subscriptSizing="dynamic">
                <mat-label>Licence</mat-label>
                <mat-select
                  class="carte-identite__licence"
                  [formControl]="licence"
                  (selectionChange)="enregistrer('licence')"
                >
                  <mat-option [value]="null">Non renseignée</mat-option>
                  @for (choix of licences; track choix.valeur) {
                    <mat-option [value]="choix.valeur">
                      {{ choix.libelle }}
                      @if (!choix.partageable) {
                        <span class="carte-identite__non-partageable">· non partageable</span>
                      }
                    </mat-option>
                  }
                </mat-select>
                @if (licence.hasError('enregistrement')) {
                  <mat-error>{{ messageNonEnregistre }}</mat-error>
                }
              </mat-form-field>
            }
            <mat-form-field class="carte-identite__champ" subscriptSizing="dynamic">
              <mat-label>Auteur</mat-label>
              <input
                matInput
                class="carte-identite__auteur"
                autocomplete="off"
                maxlength="500"
                [formControl]="auteur"
                (blur)="enregistrer('auteur')"
              />
              @if (auteur.hasError('enregistrement')) {
                <mat-error>{{ messageNonEnregistre }}</mat-error>
              }
            </mat-form-field>
            <dl class="carte-identite__champs">
              <dt>Propriétaire</dt>
              <dd class="carte-identite__proprietaire">{{ proprietaire() }}</dd>
            </dl>
          </div>
          @if (carte.versabilite || carte.etat === 'versee') {
            <app-versement-image
              class="carte-identite__versement"
              [versabilite]="carte.versabilite ?? null"
              [licence]="carte.licence ?? null"
              [enCours]="versementEnCours() || suppressionEnCours()"
              [versee]="carte.etat === 'versee'"
              (verser)="verser()"
              (nePlusVerser)="nePlusVerser()"
            />
          }
          <button
            matButton
            class="carte-identite__supprimer"
            type="button"
            [disabled]="suppressionEnCours() || versementEnCours()"
            (click)="supprimer()"
          >
            {{ libelleSupprimer }}
          </button>
        } @else {
          <dl class="carte-identite__champs">
            <ng-container *ngTemplateOutlet="debutChamps; context: { $implicit: carte }" />
            <dt>Sections</dt>
            <dd>
              @if (carte.sections.length > 0) {
                <span class="carte-identite__sections">
                  @for (section of carte.sections; track section) {
                    <app-repere-section [section]="section" />
                  }
                </span>
              } @else {
                {{ vide }}
              }
            </dd>
            <dt>Album d'origine</dt>
            <dd>
              @if (carte.albumOrigine; as album) {
                <span class="carte-identite__album">
                  <span>{{ album.titre }}</span
                  ><span class="cm-visuellement-masque">, </span>
                  <span class="carte-identite__album-auteur">{{ album.auteur }}</span>
                </span>
              } @else {
                {{ vide }}
              }
            </dd>
            <dt>Module</dt>
            <dd>
              <ng-container *ngTemplateOutlet="moduleAffiche; context: { $implicit: carte }" />
            </dd>
            <dt>Thèmes</dt>
            <dd class="carte-identite__themes-lus">{{ nomsThemes() || vide }}</dd>
            <dt>Type</dt>
            <dd>{{ libellesTypes[carte.typeImage] }}</dd>
            <dt>Source</dt>
            <dd>{{ carte.source || vide }}</dd>
            <dt>Licence</dt>
            <dd>{{ carte.licence ? libellesLicences[carte.licence] : vide }}</dd>
            <dt>Auteur</dt>
            <dd>{{ carte.auteur || vide }}</dd>
            <dt>Propriétaire</dt>
            <dd class="carte-identite__proprietaire">{{ proprietaire() }}</dd>
          </dl>
        }
        @if (utilisable()) {
          <app-utiliser-dans-preparation
            class="carte-identite__utiliser"
            [imageId]="carte.id"
            [forme]="carte.forme"
          />
        }
      } @else if (erreur(); as affichee) {
        <app-bandeau-erreur
          class="carte-identite__erreur"
          [message]="affichee.message"
          [reessayable]="affichee.reessayable"
          (reessayer)="lire(imageId())"
          (fermer)="fermer.emit()"
        />
      } @else {
        <app-squelette class="carte-identite__squelette" forme="texte" [nombre]="6" />
      }
    </aside>
    <ng-template #debutChamps let-carte>
      <ng-container *ngTemplateOutlet="motAffiche; context: { $implicit: carte }" />
      <ng-container *ngTemplateOutlet="sensAffiche; context: { $implicit: carte }" />
      <ng-container *ngTemplateOutlet="categorieAffichee; context: { $implicit: carte }" />
    </ng-template>
    <ng-template #motAffiche let-carte>
      <dt>Mot</dt>
      <dd>
        <span class="carte-identite__mot">{{ carte.forme }}</span>
      </dd>
    </ng-template>
    <ng-template #sensAffiche let-carte>
      <dt>Sens</dt>
      <dd>
        @if (carte.sens.aCompleter) {
          <span class="carte-identite__a-completer carte-identite__sens-a-completer">
            <mat-icon svgIcon="crayon" aria-hidden="true" />
            à compléter
          </span>
        } @else {
          {{ carte.sens.libelle }}
        }
      </dd>
    </ng-template>
    <ng-template #categorieAffichee let-carte>
      <dt>Catégorie</dt>
      <dd class="carte-identite__categorie">{{ carte.sens.categorie || vide }}</dd>
    </ng-template>
    <ng-template #moduleAffiche let-carte>
      @if (carte.module; as module) {
        <span class="carte-identite__module-lu"
          >{{ module.nom }} · <cite class="carte-identite__titre-album">{{ module.titreAlbum }}</cite></span
        >
      } @else {
        {{ vide }}
      }
    </ng-template>
  `,
})
export class CarteIdentite {
  /** Image dont la Carte d'identité est affichée ; en changer relit la Carte. */
  readonly imageId = input.required<string>();
  readonly fermer = output<void>();
  /**
   * Image supprimée par son propriétaire (story 3.6) : émis avec son identifiant, même si le panneau montre déjà une
   * autre Image, tant qu'il n'est pas fermé ; la page la retire et ferme le panneau.
   */
  readonly supprimee = output<string>();
  /**
   * Reçoit la Carte d'identité renvoyée par chaque modification enregistrée, pour que la page la reporte sur ses
   * Cartes de Mot ; appelée même si le panneau a été fermé ou remplacé pendant la requête.
   */
  readonly appliquer = input<(carte: CarteIdentiteImageDto) => void>();
  /** Vrai dans la Banque : « Utiliser dans une préparation » est proposé ; jamais dans une Préparation. */
  readonly utilisable = input(false, { transform: booleanAttribute });

  private readonly api = inject(Api);
  private readonly annuaire = inject(Annuaire);
  private readonly compteCourant = inject(CompteCourant);
  private readonly confirmation = inject(DialogueConfirmation);
  private readonly bandeauAnnuler = inject(BandeauAnnuler);
  private readonly injecteur = inject(Injector);
  private readonly annonceur = inject(LiveAnnouncer);

  protected readonly vide = CHAMP_VIDE;
  protected readonly libellesTypes = LIBELLES_TYPE_IMAGE;
  protected readonly libellesLicences = LIBELLES_LICENCE;
  protected readonly types = TYPES_IMAGE;
  protected readonly licences = LICENCES_CHOISIES;
  protected readonly messageAlbumRequis = MESSAGES_PAR_CODE['image.album_requis'];
  protected readonly messageAucunAlbum = MESSAGE_AUCUN_ALBUM;
  protected readonly messageNonEnregistre = MESSAGE_NON_ENREGISTRE;
  protected readonly messageSensFige = MESSAGE_SENS_FIGE;
  protected readonly libelleRetiree = LIBELLE_IMAGE_RETIREE;

  /** Vue du propriétaire : type, Album d'origine, source, licence et auteur modifiables. */
  protected readonly typeImage = new FormControl<TypeImage>('inconnu', { nonNullable: true });
  /** Type choisi dans le champ, qui peut précéder l'enregistrement (image d'album en attente de son Album). */
  protected readonly typeChoisi = signal<TypeImage>('inconnu');
  protected readonly licence = new FormControl<LicenceChoisie | null>(null);
  protected readonly source = new FormControl('', { nonNullable: true });
  protected readonly auteur = new FormControl('', { nonNullable: true });
  /** Texte tapé, ou l'Album choisi (celui de la Carte ou une suggestion). */
  protected readonly album = new FormControl<string | AlbumChoisi>('', {
    nonNullable: true,
    validators: albumChoisi,
  });
  /** Album choisi, pour son auteur affiché sous le champ. */
  private readonly albumAffiche = signal<string | AlbumChoisi>('');
  protected readonly rechercheOrigine = new RechercheAlbums(this.album, this.api);
  protected readonly erreurEnregistrement = signal<ErreurAffichee | null>(null);
  /** Champ dont le dernier enregistrement a échoué, signalé jusqu'au prochain enregistrement réussi. */
  protected readonly champEnErreur = signal<Champ | null>(null);

  /** Classement du propriétaire : Sections cochées, Module choisi, Thèmes choisis. */
  protected readonly toutesSections = SECTIONS;
  protected readonly libellesSection = LIBELLES_SECTION;
  protected readonly libelleAucunModule = LIBELLE_AUCUN_MODULE;
  protected readonly sections = signal<Section[]>([]);
  protected readonly module = new FormControl<string | null>(null);
  /** Album dont les Modules sont proposés : texte tapé, ou l'Album choisi. */
  protected readonly albumModule = new FormControl<string | AlbumChoisi>('', { nonNullable: true });
  protected readonly rechercheModule = new RechercheAlbums(this.albumModule, this.api);
  /** Album choisi dont les Modules sont proposés, `null` tant qu'aucun n'est choisi. */
  protected readonly albumDuModule = signal<AlbumChoisi | null>(null);
  /** Modules de `albumDuModule`, au départ le seul Module de la Carte s'il est de cet Album. */
  protected readonly modulesAlbum = signal<readonly ModuleChoix[]>([]);
  /** Album dont les Modules ont été demandés, pour ne pas les redemander. */
  private modulesDemandesPour: string | null = null;
  protected readonly themesChoisis = signal<string[]>([]);
  /** Thèmes de l'école, lus à la première entrée dans le Champ à étiquettes. */
  private readonly themesEcole = signal<ThemeDto[] | null>(null);
  private lectureThemes: Promise<void> | null = null;
  protected readonly creationThemeEnCours = signal(false);
  /** Échec de la lecture des Thèmes de l'école ou de la création d'un Thème, sous le Champ à étiquettes. */
  protected readonly erreurThemes = signal<string | null>(null);
  /** Échec de la lecture des Modules de l'Album choisi, dans son propre Bandeau (« Réessayer » les relit). */
  protected readonly erreurModules = signal<string | null>(null);

  /** Sens du propriétaire : identifiant du Sens choisi, en contrôle de formulaire et en signal pour l'affichage. */
  protected readonly sens = new FormControl<string | null>(null);
  private readonly sensChoisiId = signal<string | null>(null);
  /** Sens du Mot visibles du propriétaire, lus à la première entrée dans le champ ; `null` avant. */
  private readonly sensDuMot = signal<readonly SensProposeImageDto[] | null>(null);
  /** Image dont les Sens ont été demandés, pour ne pas les redemander. */
  private sensDemandesPour: string | null = null;
  /** Échec de la lecture des Sens du Mot, dans son propre Bandeau (« Réessayer » les relit). */
  protected readonly erreurSens = signal<string | null>(null);

  private readonly selecteurs = viewChildren(MatSelect);
  private readonly selectSens = viewChild('selectSens', { read: MatSelect });
  private readonly sensFige = viewChild<ElementRef<HTMLElement>>('sensFige');
  /** Nombre de changements de Sens en file ou en cours : la Création de Sens attend qu'ils soient enregistrés. */
  protected readonly sensEnAttente = signal(0);
  private readonly declencheurs = viewChildren(MatAutocompleteTrigger);
  private readonly champThemes = viewChild(ChampThemes);

  protected readonly carte = signal<CarteIdentiteImageDto | null>(null);
  protected readonly erreur = signal<ErreurAffichee | null>(null);

  /** Vrai pendant l'envoi du versement de l'Image affichée, ou de « Ne plus verser ». */
  protected readonly versementEnCours = signal(false);
  /** Vrai de la confirmation de « Supprimer l'image » à la réponse. */
  protected readonly suppressionEnCours = signal(false);
  protected readonly libelleSupprimer = CONFIRMATION_SUPPRIMER_IMAGE.libelleConfirmer;
  /** Vrai une fois le panneau fermé : il n'émet plus rien. */
  private detruit = false;
  private readonly versement = viewChild(VersementImage);

  private readonly panneau = viewChild.required<ElementRef<HTMLElement>>('panneau');

  /** Grande taille de l'Image, d'identité stable tant que l'Image affichée ne change pas. */
  private readonly idAffiche = computed(() => this.carte()?.id ?? null);
  protected readonly chargerVignette = computed<ChargementImage | null>(() => {
    const id = this.idAffiche();
    return id === null ? null : () => this.api.invoke(fichierImage, { id, taille: 'grande' });
  });
  protected readonly echecVignette = linkedSignal({
    source: this.idAffiche,
    computation: () => false,
  });

  /** Alternative de la vignette : « citrouille, légume ». */
  protected readonly alternative = computed(() => {
    const carte = this.carte();
    return carte === null ? '' : `${carte.forme}, ${carte.sens.libelle}`;
  });

  /** Vue modifiable : l'enseignant connecté est le propriétaire de l'Image (l'administrateur ne l'est pas). */
  protected readonly modifiable = computed(() => {
    const carte = this.carte();
    const compte = this.compteCourant.compte();
    return carte !== null && compte !== null && compte.id === carte.proprietaireId;
  });

  /** Licence imposée par le type choisi (photo personnelle, image d'album), sinon `null`. */
  protected readonly licenceImposee = computed(() => LICENCES_IMPOSEES[this.typeChoisi()] ?? null);

  /** Auteur de l'Album d'origine choisi, sous le champ. */
  protected readonly auteurAlbum = computed(() => {
    const album = this.albumAffiche();
    return typeof album === 'object' ? (album.auteur ?? null) : null;
  });

  protected readonly titreAlbum = (valeur: string | AlbumChoisi | null): string =>
    typeof valeur === 'string' ? valeur : (valeur?.titre ?? '');

  /** Thèmes de la Carte, par nom, séparés par des virgules ; vide sans Thème. */
  protected readonly nomsThemes = computed(() =>
    (this.carte()?.themes ?? []).map((theme) => theme.nom).join(', '),
  );

  /** Thèmes proposés dans le Champ à étiquettes : ceux de l'école, et ceux de la Carte avant leur lecture. */
  protected readonly themesProposes = computed<readonly ThemeDto[]>(() => {
    const ecole = this.themesEcole() ?? [];
    const connus = new Set(ecole.map((theme) => theme.id));
    const deLaCarte = (this.carte()?.themes ?? []).filter((theme) => !connus.has(theme.id));
    return deLaCarte.length === 0 ? ecole : themesParNom([...ecole, ...deLaCarte]);
  });

  /** Sens proposés : ceux du Mot une fois lus, sinon le seul Sens de la Carte ; le Sens de la Carte toujours compris. */
  protected readonly sensProposes = computed<readonly SensProposeImageDto[]>(() => {
    const carte = this.carte();
    const lus = this.sensDuMot() ?? [];
    if (carte === null || lus.some((choix) => choix.id === carte.sens.id)) {
      return lus;
    }
    return [sensDeLaCarte(carte), ...lus];
  });

  /** Sens choisi dans le champ, pour le déclencheur de la liste (« à compléter » mis en avant). */
  protected readonly sensChoisi = computed(() => {
    const id = this.sensChoisiId();
    return this.sensProposes().find((choix) => choix.id === id) ?? null;
  });

  /** « libellé · catégorie », le libellé seul sans catégorie. */
  protected readonly libelleSens = (choix: SensProposeImageDto): string =>
    choix.categorie ? `${choix.libelle} · ${choix.categorie}` : choix.libelle;

  /** « lecture seule » pour un non-propriétaire, une fois le compte connu. */
  protected readonly lectureSeule = computed(() => {
    const carte = this.carte();
    const compte = this.compteCourant.compte();
    return carte !== null && compte !== null && compte.id !== carte.proprietaireId;
  });

  /** Nom affiché du propriétaire, « (vous) » pour l'enseignant connecté. */
  protected readonly proprietaire = computed(() => {
    const carte = this.carte();
    if (carte === null) {
      return CHAMP_VIDE;
    }
    const compte = this.compteCourant.compte();
    const moi = compte !== null && compte.id === carte.proprietaireId;
    const nom =
      this.annuaire.enseignant(carte.proprietaireId)?.nomAffiche ??
      (moi ? compte.nomAffiche : null);
    if (nom !== null) {
      return moi ? `${nom} (vous)` : nom;
    }
    return this.annuaire.etat().statut === 'charge' ? PROPRIETAIRE_INCONNU : CHAMP_VIDE;
  });

  /** Numéro de la dernière lecture : la réponse d'une Image remplacée depuis n'écrit rien. */
  private derniereLecture = 0;

  /** Enregistrements en file : un seul à la fois, chacun comparé à la Carte renvoyée par le précédent. */
  private fileEnregistrements: Promise<void> = Promise.resolve();

  constructor() {
    // Fermé, le panneau n'écrit plus rien : les réponses tardives ne passent plus que par `appliquer`.
    inject(DestroyRef).onDestroy(() => {
      this.derniereLecture++;
      this.detruit = true;
    });
    void this.annuaire.charger();
    this.album.valueChanges.pipe(takeUntilDestroyed()).subscribe((valeur) => {
      this.albumAffiche.set(valeur);
    });
    // Un nouveau texte tapé masque la liste des Modules, jusqu'au choix d'un autre Album.
    this.albumModule.valueChanges.pipe(takeUntilDestroyed()).subscribe((valeur) => {
      if (typeof valeur === 'string') {
        this.albumDuModule.set(null);
      }
    });
    effect(() => {
      const id = this.imageId();
      untracked(() => {
        void this.lire(id);
        afterNextRender(() => this.focus(), { injector: this.injecteur });
      });
    });
  }

  /** Donne le focus au panneau. */
  focus(): void {
    this.panneau().nativeElement.focus();
  }

  /**
   * Relit la Carte affichée après un changement fait ailleurs (versement en lot, story 3.3), à la suite des
   * enregistrements en cours ; les saisies non enregistrées restent et la Carte relue passe par `[appliquer]`.
   * Carte encore en lecture : elle est lue à nouveau.
   */
  actualiser(): void {
    const id = this.imageId();
    if (this.carte() === null) {
      void this.lire(id);
      return;
    }
    const numero = this.derniereLecture;
    this.fileEnregistrements = this.fileEnregistrements
      .then(async () => {
        if (numero === this.derniereLecture) {
          await this.relire(id, numero);
        }
      })
      .catch(() => undefined);
  }

  protected async lire(id: string): Promise<void> {
    const numero = ++this.derniereLecture;
    this.carte.set(null);
    this.erreur.set(null);
    this.versementEnCours.set(false);
    this.suppressionEnCours.set(false);
    try {
      const carte = await this.api.invoke(carteIdentiteImage, { id });
      if (numero === this.derniereLecture) {
        this.carte.set(carte);
        this.remplir(carte);
      }
    } catch (erreur) {
      if (numero === this.derniereLecture) {
        this.erreur.set({ message: messageErreur(erreur), reessayable: erreurPassagere(erreur) });
      }
    }
  }

  protected fermerParEchap(evenement: Event): void {
    evenement.stopPropagation();
    // Échap ferme d'abord la liste ouverte d'un champ, pas le panneau.
    if (
      this.selecteurs().some((selecteur) => selecteur.panelOpen) ||
      this.champThemes()?.listeOuverte()
    ) {
      return;
    }
    const declencheur = this.declencheurs().find((candidat) => candidat.panelOpen);
    if (declencheur !== undefined) {
      declencheur.closePanel();
      return;
    }
    // Le champ texte quitté par Échap ne reçoit pas de blur : sa saisie est enregistrée avant la fermeture.
    const champ = this.champTexteModifie();
    if (champ !== null) {
      void this.enregistrer(champ);
    }
    this.fermer.emit();
  }

  /** Source ou Auteur dont la saisie diffère de la Carte enregistrée, sinon `null`. */
  private champTexteModifie(): 'source' | 'auteur' | null {
    const carte = this.carte();
    if (carte === null || !this.modifiable()) {
      return null;
    }
    if (texte(this.source.value) !== (carte.source ?? null)) {
      return 'source';
    }
    return texte(this.auteur.value) !== (carte.auteur ?? null) ? 'auteur' : null;
  }

  /** Remplit les champs modifiables avec la Carte lue, sans erreur signalée. */
  private remplir(carte: CarteIdentiteImageDto): void {
    this.typeImage.setValue(carte.typeImage);
    this.typeChoisi.set(carte.typeImage);
    this.licence.setValue(licenceChoisie(carte.licence));
    this.source.setValue(carte.source ?? '');
    this.auteur.setValue(carte.auteur ?? '');
    this.album.setValue(carte.albumOrigine ?? '', { emitEvent: false });
    this.albumAffiche.set(carte.albumOrigine ?? '');
    this.sections.set([...carte.sections]);
    this.module.setValue(carte.module?.id ?? null);
    this.themesChoisis.set(carte.themes.map((theme) => theme.id));
    this.sens.setValue(carte.sens.id);
    this.sensChoisiId.set(carte.sens.id);
    this.oublierSensLus();
    // La recherche du Module part de l'Album du Module, sinon de l'Album d'origine d'une image d'album.
    const albumDepart: AlbumChoisi | null = carte.module
      ? { id: carte.module.albumId, titre: carte.module.titreAlbum }
      : (carte.albumOrigine ?? null);
    this.albumModule.setValue(albumDepart ?? '', { emitEvent: false });
    this.albumDuModule.set(albumDepart);
    this.modulesAlbum.set(carte.module ? [{ id: carte.module.id, nom: carte.module.nom }] : []);
    this.modulesDemandesPour = null;
    for (const controle of [
      this.typeImage,
      this.licence,
      this.source,
      this.auteur,
      this.album,
      this.module,
      this.albumModule,
      this.sens,
    ]) {
      controle.markAsUntouched();
    }
    this.champEnErreur.set(null);
    this.erreurEnregistrement.set(null);
    this.rechercheOrigine.erreur.set(null);
    this.rechercheModule.erreur.set(null);
    this.erreurModules.set(null);
    this.erreurThemes.set(null);
    this.erreurSens.set(null);
  }

  /**
   * Type choisi : enregistré aussitôt, sauf le passage en image d'album, qui attend son Album d'origine (le champ
   * apparaît) puis la confirmation de la réduction.
   */
  protected changerType(type: TypeImage): void {
    this.typeChoisi.set(type);
    if (type === 'image_album' && this.carte()?.typeImage !== 'image_album') {
      this.album.setValue('');
      this.album.markAsUntouched();
      return;
    }
    void this.enregistrer('type');
  }

  /**
   * Album choisi dans les suggestions : enregistré ; pour un passage en image d'album, après confirmation de la
   * réduction. « Annuler » remet le type enregistré, sans requête.
   */
  protected async choisirAlbum(): Promise<void> {
    const carte = this.carte();
    if (carte === null) {
      return;
    }
    if (this.typeChoisi() === 'image_album' && carte.typeImage !== 'image_album') {
      const reduire = await this.confirmation.confirmer(CONFIRMATION_IMAGE_ALBUM);
      if (this.carte() !== carte) {
        return;
      }
      if (!reduire) {
        this.typeImage.setValue(carte.typeImage);
        this.typeChoisi.set(carte.typeImage);
        this.album.setValue('', { emitEvent: false });
        this.albumAffiche.set('');
        // Source ou Auteur quittés pendant l'attente de l'Album n'avaient pas pu partir.
        const champ = this.champTexteModifie();
        if (champ !== null) {
          await this.enregistrer(champ);
        }
        return;
      }
    }
    await this.enregistrer('album');
  }

  /** Sortie du champ Album sans Album choisi : « Album d'origine requis », rien n'est envoyé. */
  protected quitterAlbum(): void {
    this.album.markAsTouched();
  }

  /** Sortie du panneau avec une image d'album sans Album choisi : l'erreur s'affiche sous le champ. */
  protected quitterPanneau(evenement: FocusEvent): void {
    const vers = evenement.relatedTarget;
    if (vers instanceof Node && this.panneau().nativeElement.contains(vers)) {
      return;
    }
    if (this.typeChoisi() === 'image_album' && typeof this.album.value === 'string') {
      this.album.markAsTouched();
    }
  }

  /** Puce de Section cochée ou décochée : enregistrée aussitôt. */
  protected changerSections(valeur: Section[] | Section | null): void {
    const choisies = new Set(Array.isArray(valeur) ? valeur : valeur === null ? [] : [valeur]);
    this.sections.set(SECTIONS.filter((section) => choisies.has(section)));
    void this.enregistrer('sections');
  }

  /** Album choisi pour le Module : ses Modules sont proposés dans la liste. */
  protected choisirAlbumModule(): void {
    const album = this.albumModule.value;
    if (typeof album !== 'object') {
      return;
    }
    this.albumDuModule.set(album);
    const carte = this.carte();
    this.modulesAlbum.set(
      carte?.module?.albumId === album.id ? [{ id: carte.module.id, nom: carte.module.nom }] : [],
    );
    this.modulesDemandesPour = null;
    void this.chargerModules();
  }

  /** Modules de l'Album choisi pour le Module, demandés une seule fois par Album. */
  protected async chargerModules(): Promise<void> {
    const album = this.albumDuModule();
    if (album === null || this.modulesDemandesPour === album.id) {
      return;
    }
    this.modulesDemandesPour = album.id;
    try {
      const modules = await this.api.invoke(listerModulesDeLAlbum, { id: album.id });
      if (this.albumDuModule()?.id === album.id) {
        this.modulesAlbum.set(modules.map((module) => ({ id: module.id, nom: module.nom })));
        this.erreurModules.set(null);
      }
    } catch (erreur) {
      if (this.albumDuModule()?.id === album.id) {
        // Redemandés par « Réessayer » ou à la prochaine entrée dans la zone du Module.
        this.modulesDemandesPour = null;
        this.erreurModules.set(messageErreur(erreur));
      }
    }
  }

  /**
   * « Réessayer » du Bandeau des Modules : les relit. L'échec a déjà oublié la demande ; si le clic, entrée dans la
   * zone, l'a déjà relancée, aucune seconde demande ne part.
   */
  protected relancerModules(): void {
    void this.chargerModules();
  }

  /**
   * Sens du Mot visibles du propriétaire, demandés une seule fois par Image, jamais pour une Image liée ; un échec est
   * affiché dans le Bandeau du Sens et relu par « Réessayer » ou à la prochaine entrée dans le champ.
   */
  protected async chargerSens(): Promise<void> {
    const carte = this.carte();
    if (carte === null || !carte.sensModifiable || this.sensDemandesPour === carte.id) {
      return;
    }
    const numero = this.derniereLecture;
    this.sensDemandesPour = carte.id;
    try {
      const lus = await this.api.invoke(listerSensImage, { id: carte.id });
      if (numero === this.derniereLecture) {
        this.sensDuMot.set(lus);
        this.erreurSens.set(null);
      }
    } catch (erreur) {
      if (numero === this.derniereLecture) {
        this.sensDemandesPour = null;
        this.erreurSens.set(messageErreur(erreur));
      }
    }
  }

  /** Sens choisi dans la liste : enregistré aussitôt. */
  protected choisirSens(id: string): void {
    this.sensChoisiId.set(id);
    void this.enregistrer('sens');
  }

  /**
   * Création de Sens (story 2.8, partie 2) : le Sens tapé est créé ou réutilisé et donné à l'Image
   * (`POST /images/{id}/sens`), dans la file des enregistrements. La Carte renvoyée est appliquée comme toute
   * modification et le champ Sens passe sur ce Sens. Un lien créé depuis l'ouverture (`409`) fait passer le Sens en
   * lecture, message dans le Bandeau ; toute autre erreur rejette la promesse et s'affiche dans la Création de Sens.
   */
  protected readonly creerSens = (nouveau: NouveauSens): Promise<void> => {
    const travail = this.fileEnregistrements.then(() => this.envoyerCreationSens(nouveau));
    this.fileEnregistrements = travail.catch(() => undefined);
    return travail;
  };

  private async envoyerCreationSens(nouveau: NouveauSens): Promise<void> {
    const carte = this.carte();
    if (carte === null || !this.modifiable() || !carte.sensModifiable) {
      // Rien n'est créé : la Création de Sens reste ouverte, ou disparaît avec le champ Sens.
      throw new Error("Le sens de cette image ne peut plus changer");
    }
    const numero = this.derniereLecture;
    try {
      const maj = await this.api.invoke(creerSensImage, { id: carte.id, body: nouveau });
      this.appliquer()?.(maj);
      if (numero !== this.derniereLecture) {
        return;
      }
      this.carte.set(maj);
      this.sens.setValue(maj.sens.id);
      this.sensChoisiId.set(maj.sens.id);
      this.oublierSensLus();
      if (this.champEnErreur() === 'sens') {
        this.effacerErreur();
      }
    } catch (erreur) {
      if (numero === this.derniereLecture && codeErreur(erreur) === CODE_SENS_NON_MODIFIABLE) {
        // Lien créé depuis l'ouverture du panneau : le Sens passe en lecture, avec son explication, qui prend le focus.
        this.carte.update((actuelle) => actuelle && { ...actuelle, sensModifiable: false });
        this.oublierSensLus();
        this.erreurEnregistrement.set({
          message: messageErreur(erreur),
          reessayable: erreurPassagere(erreur),
        });
        afterNextRender(() => this.sensFige()?.nativeElement.focus(), {
          injector: this.injecteur,
        });
      }
      throw erreur;
    }
  }

  /** Sens créé : le focus va au champ Sens. */
  protected sensCree(): void {
    afterNextRender(() => this.selectSens()?.focus(), { injector: this.injecteur });
  }

  /** Thèmes de l'école, lus une seule fois ; un échec est affiché sous le Champ et relu à la prochaine entrée. */
  protected chargerThemes(): void {
    if (this.themesEcole() !== null || this.lectureThemes !== null) {
      return;
    }
    this.lectureThemes = (async () => {
      try {
        this.themesEcole.set(themesParNom(await this.api.invoke(listerThemes)));
      } catch (erreur) {
        this.erreurThemes.set(messageErreur(erreur));
      } finally {
        this.lectureThemes = null;
      }
    })();
  }

  /** Thèmes ajoutés ou retirés dans le Champ à étiquettes : enregistrés aussitôt. */
  protected choisirThemes(ids: string[]): void {
    this.themesChoisis.set(ids);
    void this.enregistrer('themes');
  }

  /** « Créer le thème « … » » : le Thème créé, visible de toute l'école, est ajouté à l'Image et enregistré. */
  protected async creerTheme(nom: string): Promise<void> {
    if (this.creationThemeEnCours()) {
      return;
    }
    const numero = this.derniereLecture;
    this.creationThemeEnCours.set(true);
    // Un nouvel échec réaffiche son message, même identique au précédent.
    this.erreurThemes.set(null);
    try {
      const cree = await this.api.invoke(creerTheme, { body: { nom } });
      this.themesEcole.update((themes) =>
        themes === null ? null : themesParNom([...themes, cree]),
      );
      if (numero === this.derniereLecture) {
        this.choisirThemes([...this.themesChoisis(), cree.id]);
      }
    } catch (erreur) {
      if (numero === this.derniereLecture) {
        this.erreurThemes.set(messageErreur(erreur));
      }
    } finally {
      this.creationThemeEnCours.set(false);
    }
  }

  protected reessayerEnregistrement(): void {
    const reprendre = this.erreurEnregistrement()?.reprendre;
    if (reprendre !== undefined) {
      this.erreurEnregistrement.set(null);
      reprendre();
      return;
    }
    void this.enregistrer(this.champEnErreur() ?? 'type');
  }

  /** « Verser dans la banque de l'école » : le versement part dans la file des enregistrements. */
  protected verser(): void {
    const carte = this.carte();
    if (
      carte === null ||
      !this.modifiable() ||
      carte.versabilite !== 'versable' ||
      this.versementEnCours() ||
      this.suppressionEnCours()
    ) {
      return;
    }
    const numero = this.derniereLecture;
    this.versementEnCours.set(true);
    this.fileEnregistrements = this.fileEnregistrements
      .then(() => this.envoyerVersement(carte.id, numero))
      .catch(() => undefined)
      .finally(() => {
        if (numero === this.derniereLecture) {
          this.versementEnCours.set(false);
        }
      });
  }

  private async envoyerVersement(id: string, numero: number): Promise<void> {
    // Les enregistrements passés avant lui ont pu rendre l'Image non versable : rien n'est envoyé.
    const actuelle = this.carte();
    if (numero !== this.derniereLecture || actuelle?.id !== id) {
      return;
    }
    if (actuelle.versabilite !== 'versable') {
      this.annoncerRefus(actuelle);
      return;
    }
    let maj: CarteIdentiteImageDto;
    try {
      maj = await this.api.invoke(verserImage, { id });
    } catch (erreur) {
      await this.echecVersement(erreur, id, numero);
      return;
    }
    // La page reçoit la Carte même si le panneau a été fermé ou remplacé entre-temps.
    this.transmettre(maj);
    if (numero !== this.derniereLecture) {
      return;
    }
    this.carte.set(maj);
    this.versementEnCours.set(false);
    if (this.erreurEnregistrement()?.reprendre !== undefined) {
      this.erreurEnregistrement.set(null);
    }
    // Le bouton disparaît : le focus passe au message de partage.
    afterNextRender(() => this.versement()?.focusMessage(), { injector: this.injecteur });
  }

  /**
   * « Ne plus verser » : l'envoi part dans la file des enregistrements, sans confirmation d'abord ; `confirme` est
   * vrai pour « Réessayer » après l'échec d'un envoi déjà confirmé.
   */
  protected nePlusVerser(confirme = false): void {
    const carte = this.carte();
    if (
      carte === null ||
      !this.modifiable() ||
      carte.etat !== 'versee' ||
      this.versementEnCours() ||
      this.suppressionEnCours()
    ) {
      return;
    }
    const numero = this.derniereLecture;
    this.versementEnCours.set(true);
    this.fileEnregistrements = this.fileEnregistrements
      .then(() => this.envoyerNePlusVerser(carte.id, numero, confirme))
      .catch(() => undefined)
      .finally(() => {
        if (numero === this.derniereLecture) {
          this.versementEnCours.set(false);
        }
      });
  }

  /**
   * Envoie « Ne plus verser » ; sans confirmation, un refus `409 image.versement.reutilisee` demande la confirmation
   * puis renvoie avec `confirme=true`. Réussi sans confirmation, le Bandeau « Annuler » propose de verser à nouveau.
   */
  private async envoyerNePlusVerser(id: string, numero: number, confirme: boolean): Promise<void> {
    const actuelle = this.carte();
    if (numero !== this.derniereLecture || actuelle?.id !== id || actuelle.etat !== 'versee') {
      return;
    }
    let maj: CarteIdentiteImageDto;
    try {
      maj = await this.api.invoke(nePlusVerserImage, confirme ? { id, confirme } : { id });
    } catch (erreur) {
      if (confirme || codeErreur(erreur) !== CODE_VERSEMENT_REUTILISE) {
        if (numero === this.derniereLecture) {
          this.afficherErreur(erreur, () => this.nePlusVerser(confirme));
        }
      } else if (
        numero === this.derniereLecture &&
        (await this.confirmation.confirmer(CONFIRMATION_NE_PLUS_VERSER))
      ) {
        await this.envoyerNePlusVerser(id, numero, true);
      }
      return;
    }
    // La page reçoit la Carte même si le panneau a été fermé ou remplacé entre-temps.
    this.transmettre(maj);
    if (!confirme) {
      // Pas de DestroyRef : fermer le panneau laisse le Bandeau, dont « Annuler » passe encore par `appliquer`.
      this.bandeauAnnuler.afficher(MESSAGE_NE_PLUS_VERSEE, () =>
        this.annulerNePlusVerser(id, numero),
      );
    }
    if (numero !== this.derniereLecture) {
      return;
    }
    this.carte.set(maj);
    this.versementEnCours.set(false);
    if (this.erreurEnregistrement()?.reprendre !== undefined) {
      this.erreurEnregistrement.set(null);
    }
    // Le bouton « Ne plus verser » disparaît : le focus passe au bouton « Verser ».
    afterNextRender(
      () => {
        this.versement()?.focusBouton();
        if (!this.panneau().nativeElement.contains(document.activeElement)) {
          this.focus();
        }
      },
      { injector: this.injecteur },
    );
  }

  /**
   * « Supprimer l'image » (story 3.6) : le Dialogue de confirmation d'abord, « Annuler » par défaut, sans requête s'il
   * est refusé ; puis l'envoi, dans la file des enregistrements. Réussie, la suppression est émise par `supprimee`, sans
   * Bandeau « Annuler » ; en échec, un Bandeau d'erreur propose de réessayer.
   */
  protected async supprimer(): Promise<void> {
    const carte = this.carte();
    if (
      carte === null ||
      !this.modifiable() ||
      this.suppressionEnCours() ||
      this.versementEnCours()
    ) {
      return;
    }
    const numero = this.derniereLecture;
    this.suppressionEnCours.set(true);
    const confirmee = await this.confirmation.confirmer(CONFIRMATION_SUPPRIMER_IMAGE);
    if (!confirmee || numero !== this.derniereLecture) {
      if (numero === this.derniereLecture) {
        this.suppressionEnCours.set(false);
      }
      return;
    }
    this.fileEnregistrements = this.fileEnregistrements
      .then(() => this.envoyerSuppression(carte.id, numero))
      .catch(() => undefined)
      .finally(() => {
        if (numero === this.derniereLecture) {
          this.suppressionEnCours.set(false);
        }
      });
  }

  /** Envoie la suppression ; réussie, l'émet par `supprimee` tant que le panneau est ouvert. */
  private async envoyerSuppression(id: string, numero: number): Promise<void> {
    try {
      await this.api.invoke(supprimerImage, { id });
    } catch (erreur) {
      if (numero === this.derniereLecture) {
        this.afficherErreur(erreur, () => void this.reessayerSuppression(id, numero));
      }
      return;
    }
    if (!this.detruit) {
      this.supprimee.emit(id);
    }
  }

  /** « Réessayer » après l'échec d'une suppression déjà confirmée : renvoie sans redemander confirmation. */
  private reessayerSuppression(id: string, numero: number): void {
    if (numero !== this.derniereLecture || this.carte()?.id !== id || this.suppressionEnCours()) {
      return;
    }
    this.erreurEnregistrement.set(null);
    this.suppressionEnCours.set(true);
    this.fileEnregistrements = this.fileEnregistrements
      .then(() => this.envoyerSuppression(id, numero))
      .catch(() => undefined)
      .finally(() => {
        if (numero === this.derniereLecture) {
          this.suppressionEnCours.set(false);
        }
      });
  }

  /**
   * « Annuler » du Bandeau après « Ne plus verser » : verse l'Image à nouveau, dans la file des enregistrements, comme
   * « Verser ». La Carte renvoyée passe par `appliquer` ; si le panneau montre encore cette Image (lecture `numero`),
   * elle la remplace et le message de partage prend le focus. Un échec suit `echecVersement` ; panneau fermé ou sur
   * une autre Image, il est en outre annoncé aux lecteurs d'écran.
   */
  private annulerNePlusVerser(id: string, numero: number): void {
    const affichee = () => numero === this.derniereLecture && this.carte()?.id === id;
    if (affichee()) {
      this.versementEnCours.set(true);
    }
    this.fileEnregistrements = this.fileEnregistrements
      .then(async () => {
        let maj: CarteIdentiteImageDto;
        try {
          maj = await this.api.invoke(verserImage, { id });
        } catch (erreur) {
          if (!affichee()) {
            const code = codeErreur(erreur);
            void this.annonceur.announce(
              estRefusVersement(code)
                ? phraseVersementIndisponible(code, null)
                : messageErreur(erreur),
              'assertive',
            );
          }
          await this.echecVersement(erreur, id, numero);
          return;
        }
        this.transmettre(maj);
        if (!affichee()) {
          return;
        }
        this.carte.set(maj);
        this.versementEnCours.set(false);
        afterNextRender(() => this.versement()?.focusMessage(), { injector: this.injecteur });
      })
      .catch(() => undefined)
      .finally(() => {
        if (affichee()) {
          this.versementEnCours.set(false);
        }
      });
  }

  /**
   * Échec du versement. Refus de versabilité (`400`) ou conflit (`409`) : la Carte a changé ailleurs, elle est relue
   * (et passée à `appliquer`, même panneau fermé ou remplacé) ; le refus est annoncé, le conflit affiché dans le
   * Bandeau. Toute autre erreur s'affiche dans le Bandeau, dont « Réessayer » relance le versement.
   */
  private async echecVersement(erreur: unknown, id: string, numero: number): Promise<void> {
    const code = codeErreur(erreur);
    const conflit = code === CODE_MODIFIEE_ENTRE_TEMPS;
    if (!estRefusVersement(code) && !conflit) {
      if (numero === this.derniereLecture) {
        this.afficherErreur(erreur, () => this.verser());
      }
      return;
    }
    const relue = await this.relire(id, numero);
    if (relue === null) {
      return;
    }
    if (conflit) {
      this.afficherErreur(erreur);
    } else if (estRefusVersement(code) && relue.versabilite === 'versable') {
      // Refus que la Carte relue ne montre pas : la raison reçue va dans le Bandeau.
      this.erreurEnregistrement.set({
        message: phraseVersementIndisponible(code, relue.licence),
        reessayable: false,
      });
    } else {
      this.annoncerRefus(relue);
    }
  }

  /**
   * Relit la Carte sans repasser par le squelette et la passe à `appliquer`. Panneau toujours sur cette Image : la
   * Carte affichée est remplacée, sans toucher aux saisies non enregistrées ni aux champs signalés, et la Carte relue
   * est renvoyée ; sinon `null`. En échec, l'erreur de lecture s'affiche dans le Bandeau, dont « Réessayer » relit.
   */
  private async relire(id: string, numero: number): Promise<CarteIdentiteImageDto | null> {
    let relue: CarteIdentiteImageDto;
    try {
      relue = await this.api.invoke(carteIdentiteImage, { id });
    } catch (erreur) {
      if (numero === this.derniereLecture) {
        this.afficherErreur(erreur, () => void this.relire(id, numero));
      }
      return null;
    }
    this.transmettre(relue);
    if (numero !== this.derniereLecture) {
      return null;
    }
    const panneau = this.panneau().nativeElement;
    const avaitLeFocus = panneau.contains(document.activeElement);
    const ancienne = this.carte();
    this.carte.set(relue);
    if (ancienne !== null) {
      this.reprendreRelue(ancienne, relue);
    }
    if (avaitLeFocus) {
      // Un élément focalisé disparu (bouton « Verser » d'une Image versée ailleurs) rend le focus au panneau.
      afterNextRender(
        () => {
          if (!panneau.contains(document.activeElement)) {
            panneau.focus();
          }
        },
        { injector: this.injecteur },
      );
    }
    return relue;
  }

  /**
   * Reporte la Carte relue dans les champs que l'enseignant n'a pas modifiés (valeur encore égale à l'ancienne
   * Carte) ; les saisies non enregistrées et le champ signalé restent tels quels.
   */
  private reprendreRelue(ancienne: CarteIdentiteImageDto, relue: CarteIdentiteImageDto): void {
    const signale = this.champEnErreur();
    if (signale !== 'type' && this.typeImage.value === ancienne.typeImage) {
      this.typeImage.setValue(relue.typeImage);
      this.typeChoisi.set(relue.typeImage);
    }
    if (signale !== 'licence' && this.licence.value === licenceChoisie(ancienne.licence)) {
      this.licence.setValue(licenceChoisie(relue.licence));
    }
    if (signale !== 'source' && texte(this.source.value) === (ancienne.source ?? null)) {
      this.source.setValue(relue.source ?? '');
    }
    if (signale !== 'auteur' && texte(this.auteur.value) === (ancienne.auteur ?? null)) {
      this.auteur.setValue(relue.auteur ?? '');
    }
    if (signale !== 'sections' && this.sections().join(',') === ancienne.sections.join(',')) {
      this.sections.set([...relue.sections]);
    }
    if (signale !== 'module' && this.module.value === (ancienne.module?.id ?? null)) {
      this.module.setValue(relue.module?.id ?? null);
    }
    const themesAnciens = ancienne.themes.map((theme) => theme.id).join(',');
    if (signale !== 'themes' && this.themesChoisis().join(',') === themesAnciens) {
      this.themesChoisis.set(relue.themes.map((theme) => theme.id));
    }
    if (signale !== 'sens' && this.sens.value === ancienne.sens.id) {
      this.sens.setValue(relue.sens.id);
      this.sensChoisiId.set(relue.sens.id);
      this.oublierSensLus();
    }
  }

  /**
   * Annonce poliment qu'une modification enregistrée a sorti l'Image de la Banque : versée avant, elle revient
   * `privee` parce qu'elle n'est plus versable, avec la raison de `versabilite`. Rien sans changement d'état.
   * Annoncé même si le panneau a été fermé ou est passé à une autre Image pendant l'enregistrement : c'est le seul
   * signal du retrait.
   */
  private annoncerRetrait(avant: CarteIdentiteImageDto, apres: CarteIdentiteImageDto): void {
    if (avant.etat !== 'versee' || apres.etat !== 'privee') {
      return;
    }
    const versabilite = apres.versabilite;
    if (estRefusVersement(versabilite)) {
      void this.annonceur.announce(phraseRetireeDeLaBanque(versabilite, apres.licence), 'polite');
    }
  }

  /** Annonce poliment la raison qui empêche de verser l'Image. */
  private annoncerRefus(carte: CarteIdentiteImageDto): void {
    const versabilite = carte.versabilite;
    if (estRefusVersement(versabilite)) {
      void this.annonceur.announce(
        phraseVersementIndisponible(versabilite, carte.licence),
        'polite',
      );
    }
  }

  /** Passe la Carte à `appliquer` ; une erreur de la page n'est pas prise pour un échec de l'action. */
  private transmettre(carte: CarteIdentiteImageDto): void {
    try {
      this.appliquer()?.(carte);
    } catch (erreur) {
      console.error(erreur);
    }
  }

  /** Bandeau d'erreur ; `reprendre` est l'action de « Réessayer » (sinon, le champ signalé est renvoyé). */
  private afficherErreur(erreur: unknown, reprendre?: () => void): void {
    this.erreurEnregistrement.set({
      message: messageErreur(erreur),
      reessayable: erreurPassagere(erreur),
      reprendre,
    });
  }

  /**
   * Enregistre la description ou le classement, selon `champ`, s'il diffère de la Carte enregistrée ; rien n'est
   * envoyé sinon, ni pour une description d'image d'album sans Album choisi. En échec, la saisie reste, le champ
   * `champ` est signalé et un Bandeau d'erreur s'affiche dans le panneau.
   */
  protected enregistrer(champ: Champ): Promise<void> {
    const sens = champ === 'sens';
    if (sens) {
      this.sensEnAttente.update((nombre) => nombre + 1);
    }
    this.fileEnregistrements = this.fileEnregistrements
      .then(() => this.envoyer(champ))
      .finally(() => {
        if (sens) {
          this.sensEnAttente.update((nombre) => nombre - 1);
        }
      });
    return this.fileEnregistrements;
  }

  private async envoyer(champ: Champ): Promise<void> {
    const carte = this.carte();
    if (carte === null || !this.modifiable()) {
      return;
    }
    const modification =
      champ === 'sens'
        ? this.modificationSens(carte)
        : CHAMPS_CLASSEMENT.has(champ)
          ? this.modificationClassement(carte)
          : this.modificationDescription(carte);
    if (modification === null) {
      return;
    }
    const numero = this.derniereLecture;
    try {
      const maj = await modification.envoyer();
      // La page reçoit la Carte même si le panneau a été fermé ou remplacé entre-temps.
      this.appliquer()?.(maj);
      this.annoncerRetrait(carte, maj);
      if (numero !== this.derniereLecture) {
        return;
      }
      this.carte.set(maj);
      modification.reprendre(maj);
      this.effacerErreur();
    } catch (erreur) {
      if (numero !== this.derniereLecture) {
        return;
      }
      this.effacerErreur();
      const code = champ === 'sens' ? codeErreur(erreur) : null;
      if (code === CODE_SENS_NON_MODIFIABLE || code === CODE_SENS_INVALIDE) {
        // Le Sens enregistré est remis.
        this.sens.setValue(carte.sens.id);
        this.sensChoisiId.set(carte.sens.id);
      }
      if (code === CODE_SENS_NON_MODIFIABLE) {
        // Lien créé depuis l'ouverture du panneau : le Sens passe en lecture, avec son explication.
        this.carte.update((actuelle) => actuelle && { ...actuelle, sensModifiable: false });
      } else if (code === CODE_SENS_INVALIDE) {
        this.oublierSensLus();
      }
      this.champEnErreur.set(champ);
      const controle = this.controle(champ);
      controle?.setErrors({ enregistrement: true });
      controle?.markAsTouched();
      this.erreurEnregistrement.set({
        message: messageErreur(erreur),
        reessayable: erreurPassagere(erreur),
      });
    }
  }

  /** Description saisie à envoyer, ou `null` si elle ne change rien ou attend l'Album d'une image d'album. */
  private modificationDescription(carte: CarteIdentiteImageDto): Modification | null {
    const description = this.description();
    if (description === null || identique(description, carte)) {
      return null;
    }
    return {
      envoyer: () =>
        this.api.invoke(modifierDescriptionImage, { id: carte.id, body: description }),
      reprendre: (maj) => this.reprendre(maj, description),
    };
  }

  /** Classement choisi à envoyer, ou `null` s'il ne change rien. Les choix restent tels quels après l'envoi. */
  private modificationClassement(carte: CarteIdentiteImageDto): Modification | null {
    const classement = this.classement();
    if (classementIdentique(classement, carte)) {
      return null;
    }
    return {
      envoyer: () => this.api.invoke(classerImage, { id: carte.id, body: classement }),
      reprendre: () => undefined,
    };
  }

  /** Sens choisi à envoyer, ou `null` s'il est celui de la Carte. */
  private modificationSens(carte: CarteIdentiteImageDto): Modification | null {
    const sensId = this.sens.value;
    if (sensId === null || sensId === carte.sens.id) {
      return null;
    }
    return {
      envoyer: () => this.api.invoke(changerSensImage, { id: carte.id, body: { sensId } }),
      // Les Sens proposés dépendent du Sens actuel : relus à la prochaine entrée dans le champ.
      reprendre: () => this.oublierSensLus(),
    };
  }

  /** Oublie les Sens du Mot lus, pour qu'ils soient relus à la prochaine entrée dans le champ. */
  private oublierSensLus(): void {
    this.sensDuMot.set(null);
    this.sensDemandesPour = null;
  }

  /** Description saisie, ou `null` pour une image d'album sans Album choisi (« Album d'origine requis »). */
  private description(): DescriptionImageDto | null {
    const type = this.typeImage.value;
    const album = this.album.value;
    if (type === 'image_album' && typeof album === 'string') {
      this.album.markAsTouched();
      return null;
    }
    return {
      typeImage: type,
      licence: LICENCES_IMPOSEES[type] === undefined ? this.licence.value : null,
      source: texte(this.source.value),
      auteur: texte(this.auteur.value),
      albumId: type === 'image_album' && typeof album === 'object' ? album.id : undefined,
    };
  }

  /** Classement choisi : Sections dans l'ordre PS, MS, GS, Module, Thèmes sans doublon. */
  private classement(): ClassementImageDto {
    const choisies = new Set(this.sections());
    return {
      sections: SECTIONS.filter((section) => choisies.has(section)),
      moduleId: this.module.value ?? null,
      themeIds: [...new Set(this.themesChoisis())],
    };
  }

  /**
   * Reprend dans les champs la Carte renvoyée (licence imposée ou effacée, textes rognés), sauf ceux que
   * l'enseignant a changés depuis l'envoi.
   */
  private reprendre(maj: CarteIdentiteImageDto, envoyee: DescriptionImageDto): void {
    if (this.typeImage.value === envoyee.typeImage) {
      this.typeChoisi.set(maj.typeImage);
    }
    if (
      LICENCES_IMPOSEES[envoyee.typeImage] !== undefined ||
      this.licence.value === (envoyee.licence ?? null)
    ) {
      this.licence.setValue(licenceChoisie(maj.licence));
    }
    if (texte(this.source.value) === (envoyee.source ?? null)) {
      this.source.setValue(maj.source ?? '');
    }
    if (texte(this.auteur.value) === (envoyee.auteur ?? null)) {
      this.auteur.setValue(maj.auteur ?? '');
    }
  }

  private effacerErreur(): void {
    const champ = this.champEnErreur();
    if (champ !== null) {
      const controle = this.controle(champ);
      controle?.setErrors(null);
      controle?.updateValueAndValidity({ emitEvent: false });
    }
    this.champEnErreur.set(null);
    this.erreurEnregistrement.set(null);
  }

  /** Contrôle de formulaire du champ, `null` pour les Sections et les Thèmes (signalés par `champEnErreur`). */
  private controle(champ: Champ): AbstractControl | null {
    switch (champ) {
      case 'type':
        return this.typeImage;
      case 'licence':
        return this.licence;
      case 'source':
        return this.source;
      case 'auteur':
        return this.auteur;
      case 'album':
        return this.album;
      case 'module':
        return this.module;
      case 'sens':
        return this.sens;
      case 'sections':
      case 'themes':
        return null;
    }
  }
}

/** Vrai si la description ne change rien à la Carte enregistrée. */
function identique(description: DescriptionImageDto, carte: CarteIdentiteImageDto): boolean {
  const imposee = LICENCES_IMPOSEES[description.typeImage] !== undefined;
  const album = description.typeImage === 'image_album';
  return (
    description.typeImage === carte.typeImage &&
    (imposee || (description.licence ?? null) === (carte.licence ?? null)) &&
    (description.source ?? null) === (carte.source ?? null) &&
    (description.auteur ?? null) === (carte.auteur ?? null) &&
    (!album || description.albumId === carte.albumOrigine?.id)
  );
}

/** Vrai si le classement ne change rien à la Carte enregistrée (Sections dans l'ordre PS, MS, GS des deux côtés). */
function classementIdentique(
  classement: ClassementImageDto,
  carte: CarteIdentiteImageDto,
): boolean {
  const themes = new Set(carte.themes.map((theme) => theme.id));
  return (
    classement.sections.join(',') === carte.sections.join(',') &&
    (classement.moduleId ?? null) === (carte.module?.id ?? null) &&
    classement.themeIds.length === themes.size &&
    classement.themeIds.every((id) => themes.has(id))
  );
}
