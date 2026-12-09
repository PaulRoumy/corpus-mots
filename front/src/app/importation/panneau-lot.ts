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
  OnInit,
  output,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { MatAutocompleteModule, MatAutocompleteTrigger } from '@angular/material/autocomplete';
import { MatButtonModule } from '@angular/material/button';
import { MatChipListbox, MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelect, MatSelectModule } from '@angular/material/select';
import { debounceTime, distinctUntilChanged, filter, from, map, of, switchMap, tap } from 'rxjs';
import { Api } from '../api/api';
import { creerAlbum } from '../api/fn/albums-resource/creer-album';
import { listerModulesDeLAlbum } from '../api/fn/albums-resource/lister-modules-de-l-album';
import { listerTitresProches } from '../api/fn/albums-resource/lister-titres-proches';
import { rechercherAlbums } from '../api/fn/albums-resource/rechercher-albums';
import { creerTheme } from '../api/fn/themes-resource/creer-theme';
import { listerThemes } from '../api/fn/themes-resource/lister-themes';
import { AlbumDto } from '../api/models/album-dto';
import { ImportCompletionPairesDto } from '../api/models/import-completion-paires-dto';
import { ModuleDto } from '../api/models/module-dto';
import { ThemeDto } from '../api/models/theme-dto';
import { BandeauErreur } from '../commun/bandeau-erreur/bandeau-erreur';
import { ChampThemes, themesParNom } from '../commun/champ-themes/champ-themes';
import { codeErreur, erreurPassagere, messageErreur } from '../commun/erreurs/message-erreur';
import {
  LIBELLES_TYPE_IMAGE,
  LicenceChoisie,
  LICENCES_CHOISIES,
  TypeImage,
  TYPES_IMAGE,
} from '../commun/libelles-images';
import { LIBELLES_SECTION, Section, SECTIONS } from '../commun/repere-section/repere-section';
import {
  DELAI_RECHERCHE_ALBUMS_MS,
  LONGUEUR_MIN_RECHERCHE,
  MESSAGE_AUCUN_ALBUM,
} from '../preparations/recherche-albums';

/** Action de la Barre d'actions en lot de l'Import : chacune déplie son panneau. */
export type ActionLot = 'album' | 'themes' | 'sections' | 'type' | 'source' | 'licence';

/** Boutons de la Barre, dans l'ordre d'UX-DR-32. */
export const ACTIONS_LOT: readonly { readonly cle: ActionLot; readonly libelle: string }[] = [
  { cle: 'album', libelle: 'Album et module' },
  { cle: 'themes', libelle: 'Thèmes' },
  { cle: 'sections', libelle: 'Sections' },
  { cle: 'type', libelle: "Type d'image" },
  { cle: 'source', libelle: 'Source' },
  { cle: 'licence', libelle: 'Licence' },
];

/** Corps d'un lot, sans les paires (la page y met la sélection), et son annonce une fois appliqué. */
export interface EnvoiLot {
  readonly corps: Omit<ImportCompletionPairesDto, 'paireIds'>;
  /** « Album appliqué à 12 paires. » */
  readonly annonce: (nombre: number) => string;
}

/** Longueur maximale de la source (le back applique la même, après rognage). */
export const LONGUEUR_MAX_SOURCE = 500;
/** Longueur maximale du titre, de l'auteur et de l'éditeur d'un Album (le back applique la même). */
const LONGUEUR_MAX_CHAMP_ALBUM = 200;
/** Nombre de suggestions d'Albums demandées. */
const NOMBRE_SUGGESTIONS = 20;

/** « 1 paire », « 4 paires ». */
export function nombrePaires(nombre: number): string {
  return nombre === 1 ? '1 paire' : `${nombre} paires`;
}

/** Valeur de l'option « Créer l'album « … » » de l'autocomplete, distincte de tout Album. */
const OPTION_CREER_ALBUM = Symbol('creer-album');
type ValeurAlbum = string | AlbumDto | typeof OPTION_CREER_ALBUM;

interface ErreurPanneau {
  readonly message: string;
  /** Renvoie la même requête, une fois ; absent pour un refus du back. */
  readonly reessayer?: () => void;
}

interface ErreurSource {
  readonly message: string;
  readonly reessayer: () => void;
}

let numeroPanneau = 0;

/**
 * Panneau d'une action en lot de l'Import (story 5.3, UX-DR-32), déplié sous la Barre d'actions en lot : le champ de
 * l'action et « Appliquer à N paires » (« Ajouter » et « Retirer » pour les Thèmes et les Sections ; « Retirer l'album »
 * et « Retirer le module » pour l'Album). Il reçoit le focus à l'ouverture ; Échap le replie (`fermer`), sauf quand une
 * liste déroulante ouverte le consomme.
 *
 * - Album : recherche par titre (comme la Carte d'identité), puis Module facultatif parmi ceux de l'Album choisi.
 *   « Créer l'album « … » » déplie sur place la création (comme le Dialogue « Nouvelle préparation ») : titres
 *   proches signalés, que l'enseignante peut choisir, puis `creerAlbum` ; l'Album créé est choisi dans le panneau.
 * - Thèmes : Champ à étiquettes, création de Thème comprise (le Thème créé est ajouté aux étiquettes).
 * - Sections : puces PS, MS, GS. Type d'image : les 4 types. Source : 500 caractères au plus, vide = retirée.
 *   Licence : Sélecteur de licence.
 *
 * Le panneau ne garde que des valeurs de formulaire : la page envoie (`envoyer`), remplace les paires et le replie
 * après succès. Un échec s'annonce dans le panneau (`role="alert"`) ; une erreur passagère propose « Réessayer », qui
 * renvoie la même requête, et toute valeur changée dans le panneau remplace la tentative. Rien n'est écrit une fois le
 * panneau détruit.
 */
@Component({
  selector: 'app-panneau-lot',
  imports: [
    BandeauErreur,
    ChampThemes,
    MatAutocompleteModule,
    MatButtonModule,
    MatChipsModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatSelectModule,
    ReactiveFormsModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './panneau-lot.scss',
  host: {
    class: 'panneau-lot',
    role: 'region',
    '[attr.aria-labelledby]': 'idTitre',
    '(keydown.escape)': 'echap($event)',
  },
  template: `
    <h3 #titre class="panneau-lot__titre" tabindex="-1" [id]="idTitre">{{ titrePanneau() }}</h3>
    @switch (action()) {
      @case ('album') {
        @if (voletOuvert()) {
          <div class="panneau-lot__volet" role="group" [attr.aria-labelledby]="idTitre + '-volet'">
            <h4 class="panneau-lot__sous-titre" [id]="idTitre + '-volet'">Créer l'album</h4>
            @if (erreurTitresProches(); as affichee) {
              <app-bandeau-erreur
                class="panneau-lot__erreur-titres-proches"
                [message]="affichee.message"
                (reessayer)="affichee.reessayer()"
                (fermer)="erreurTitresProches.set(null)"
              />
            }
            @if (erreurAlbum(); as affichee) {
              <app-bandeau-erreur
                class="panneau-lot__erreur-album"
                [message]="affichee.message"
                (reessayer)="affichee.reessayer()"
                (fermer)="erreurAlbum.set(null)"
              />
            }
            <mat-form-field class="panneau-lot__champ" subscriptSizing="dynamic">
              <mat-label>Titre</mat-label>
              <input
                #champTitre
                matInput
                class="panneau-lot__titre-album"
                type="text"
                autocomplete="off"
                [maxlength]="longueurMaxAlbum"
                [formControl]="titreNouvelAlbum"
              />
            </mat-form-field>
            <mat-form-field class="panneau-lot__champ" subscriptSizing="dynamic">
              <mat-label>Auteur</mat-label>
              <input
                matInput
                class="panneau-lot__auteur-album"
                type="text"
                autocomplete="off"
                [maxlength]="longueurMaxAlbum"
                [formControl]="auteurNouvelAlbum"
              />
            </mat-form-field>
            <mat-form-field class="panneau-lot__champ" subscriptSizing="dynamic">
              <mat-label>Éditeur (facultatif)</mat-label>
              <input
                matInput
                type="text"
                autocomplete="off"
                [maxlength]="longueurMaxAlbum"
                [formControl]="editeurNouvelAlbum"
              />
            </mat-form-field>
            @if (titresProches().length > 0) {
              <div class="panneau-lot__proches">
                <h5 class="panneau-lot__sous-titre" [id]="idTitre + '-proches'">
                  Albums au titre proche
                </h5>
                <ul [attr.aria-labelledby]="idTitre + '-proches'">
                  @for (proche of titresProches(); track proche.id) {
                    <li class="panneau-lot__proche">
                      <span [id]="idTitre + '-proche-' + proche.id">
                        <cite>{{ proche.titre }}</cite>
                        <span class="panneau-lot__auteur">{{ proche.auteur }}</span>
                      </span>
                      <button
                        matButton
                        type="button"
                        [attr.aria-describedby]="idTitre + '-proche-' + proche.id"
                        [disabled]="creationAlbumEnCours()"
                        (click)="choisirAlbumProche(proche)"
                      >
                        Choisir cet album
                      </button>
                    </li>
                  }
                </ul>
              </div>
            }
            <div class="panneau-lot__actions">
              <button
                matButton
                type="button"
                [disabled]="creationAlbumEnCours()"
                (click)="fermerVolet()"
              >
                Annuler
              </button>
              <button
                matButton="tonal"
                class="panneau-lot__creer-album"
                type="button"
                [disabled]="!albumComplet() || creationAlbumEnCours()"
                (click)="creerAlbum()"
              >
                Créer l'album
              </button>
            </div>
          </div>
        } @else {
          @if (erreurRecherche(); as affichee) {
            <app-bandeau-erreur
              class="panneau-lot__erreur-recherche"
              [message]="affichee.message"
              (reessayer)="affichee.reessayer()"
              (fermer)="erreurRecherche.set(null)"
            />
          }
          <mat-form-field class="panneau-lot__champ" subscriptSizing="dynamic">
            <mat-label>Album</mat-label>
            <mat-icon matPrefix svgIcon="recherche" aria-hidden="true" />
            <input
              #champAlbum
              matInput
              class="panneau-lot__album"
              type="text"
              autocomplete="off"
              [formControl]="rechercheAlbum"
              [matAutocomplete]="suggestionsAlbums"
            />
            <mat-hint>Tapez au moins 2 lettres du titre</mat-hint>
            <mat-autocomplete
              #suggestionsAlbums="matAutocomplete"
              [displayWith]="titreAlbum"
              (optionSelected)="choisirOption($event.option.value)"
            >
              @for (suggestion of suggestions(); track suggestion.id) {
                <mat-option [value]="suggestion">{{ suggestion.titre }}</mat-option>
              }
              @if (aucunAlbum()) {
                <mat-option disabled>{{ messageAucunAlbum }}</mat-option>
              }
              @if (texteCherche().length >= longueurMin) {
                <mat-option class="panneau-lot__option-creer" [value]="optionCreerAlbum">
                  <mat-icon svgIcon="plus" aria-hidden="true" />
                  Créer l'album « {{ texteCherche() }} »
                </mat-option>
              }
            </mat-autocomplete>
          </mat-form-field>
          @if (erreurModules(); as affichee) {
            <app-bandeau-erreur
              class="panneau-lot__erreur-modules"
              [message]="affichee.message"
              (reessayer)="affichee.reessayer()"
              (fermer)="erreurModules.set(null)"
            />
          }
          @if (albumChoisi() !== null && modulesCharges()) {
            <mat-form-field class="panneau-lot__champ" subscriptSizing="dynamic">
              <mat-label>Module (facultatif)</mat-label>
              <mat-select
                class="panneau-lot__module"
                [value]="moduleChoisi()"
                (selectionChange)="choisirModule($event.value)"
              >
                <mat-option [value]="null">Aucun module</mat-option>
                @for (choix of modules(); track choix.id) {
                  <mat-option [value]="choix.id">{{ choix.nom }}</mat-option>
                }
              </mat-select>
            </mat-form-field>
          }
          <div class="panneau-lot__actions">
            <button
              matButton="filled"
              class="panneau-lot__appliquer"
              type="button"
              disabledInteractive
              [disabled]="albumChoisi() === null || modulesEnChargement() || enCours()"
              (click)="appliquerAlbum()"
            >
              {{ libelleAppliquer() }}
            </button>
            <button
              matButton
              class="panneau-lot__retirer-album"
              type="button"
              disabledInteractive
              [disabled]="enCours()"
              (click)="retirerAlbum()"
            >
              Retirer l'album
            </button>
            <button
              matButton
              class="panneau-lot__retirer-module"
              type="button"
              disabledInteractive
              [disabled]="enCours()"
              (click)="retirerModule()"
            >
              Retirer le module
            </button>
          </div>
        }
      }
      @case ('themes') {
        @if (erreurLectureThemes(); as affichee) {
          <app-bandeau-erreur
            class="panneau-lot__erreur-themes"
            [message]="affichee.message"
            (reessayer)="affichee.reessayer()"
            (fermer)="erreurLectureThemes.set(null)"
          />
        }
        @if (themes(); as liste) {
          <app-champ-themes
            class="panneau-lot__champ"
            etiquette="Thèmes"
            [themes]="liste"
            [choisis]="themesChoisis()"
            [enCours]="creationThemeEnCours()"
            [erreur]="erreurCreationTheme()"
            (choisisChange)="choisirThemes($event)"
            (creer)="creerTheme($event)"
          />
        }
        <div class="panneau-lot__actions">
          <button
            matButton="filled"
            class="panneau-lot__ajouter"
            type="button"
            disabledInteractive
            [disabled]="themesChoisis().length === 0 || enCours()"
            (click)="ajouterThemes()"
          >
            Ajouter à {{ nombreLibelle() }}
          </button>
          <button
            matButton
            class="panneau-lot__retirer"
            type="button"
            disabledInteractive
            [disabled]="themesChoisis().length === 0 || enCours()"
            (click)="retirerThemes()"
          >
            Retirer de {{ nombreLibelle() }}
          </button>
        </div>
      }
      @case ('sections') {
        <mat-chip-listbox
          class="panneau-lot__sections"
          [attr.aria-labelledby]="idTitre"
          [multiple]="true"
          [value]="sectionsChoisies()"
          (change)="choisirSections($event.value)"
        >
          @for (section of toutesSections; track section) {
            <mat-chip-option
              class="panneau-lot__section panneau-lot__section--{{ section }}"
              [value]="section"
            >
              <span class="forme-section forme-section--{{ section }}" aria-hidden="true"></span>
              <span class="cm-visuellement-masque">Section </span>{{ libellesSection[section] }}
            </mat-chip-option>
          }
        </mat-chip-listbox>
        <div class="panneau-lot__actions">
          <button
            matButton="filled"
            class="panneau-lot__ajouter"
            type="button"
            disabledInteractive
            [disabled]="sectionsChoisies().length === 0 || enCours()"
            (click)="ajouterSections()"
          >
            Ajouter à {{ nombreLibelle() }}
          </button>
          <button
            matButton
            class="panneau-lot__retirer"
            type="button"
            disabledInteractive
            [disabled]="sectionsChoisies().length === 0 || enCours()"
            (click)="retirerSections()"
          >
            Retirer de {{ nombreLibelle() }}
          </button>
        </div>
      }
      @case ('type') {
        <mat-form-field class="panneau-lot__champ" subscriptSizing="dynamic">
          <mat-label>Type d'image</mat-label>
          <mat-select
            class="panneau-lot__type"
            [value]="typeChoisi()"
            (selectionChange)="choisirType($event.value)"
          >
            @for (valeur of types; track valeur) {
              <mat-option [value]="valeur">{{ libellesTypes[valeur] }}</mat-option>
            }
          </mat-select>
        </mat-form-field>
        <div class="panneau-lot__actions">
          <button
            matButton="filled"
            class="panneau-lot__appliquer"
            type="button"
            disabledInteractive
            [disabled]="typeChoisi() === null || enCours()"
            (click)="appliquerType()"
          >
            {{ libelleAppliquer() }}
          </button>
        </div>
      }
      @case ('source') {
        <mat-form-field class="panneau-lot__champ" subscriptSizing="dynamic">
          <mat-label>Source</mat-label>
          <input
            #champSource
            matInput
            class="panneau-lot__source"
            type="text"
            autocomplete="off"
            [maxLength]="longueurMaxSource"
            [value]="source()"
            (input)="saisirSource($event)"
            (keydown.enter)="entreeSource()"
          />
          <mat-hint>Laissée vide, la source est retirée.</mat-hint>
        </mat-form-field>
        <div class="panneau-lot__actions">
          <button
            matButton="filled"
            class="panneau-lot__appliquer"
            type="button"
            disabledInteractive
            [disabled]="enCours()"
            (click)="appliquerSource()"
          >
            {{ sourceVide() ? 'Retirer la source de ' + nombreLibelle() : libelleAppliquer() }}
          </button>
        </div>
      }
      @case ('licence') {
        <mat-form-field class="panneau-lot__champ" subscriptSizing="dynamic">
          <mat-label>Licence</mat-label>
          <mat-select
            class="panneau-lot__licence"
            [value]="licenceChoisie()"
            (selectionChange)="choisirLicence($event.value)"
          >
            @for (choix of licences; track choix.valeur) {
              <mat-option [value]="choix.valeur">
                {{ choix.libelle }}
                @if (!choix.partageable) {
                  <span class="panneau-lot__non-partageable">· non partageable</span>
                }
              </mat-option>
            }
          </mat-select>
        </mat-form-field>
        <div class="panneau-lot__actions">
          <button
            matButton="filled"
            class="panneau-lot__appliquer"
            type="button"
            disabledInteractive
            [disabled]="licenceChoisie() === null || enCours()"
            (click)="appliquerLicence()"
          >
            {{ libelleAppliquer() }}
          </button>
        </div>
      }
    }
    @if (erreur(); as affichee) {
      <p class="panneau-lot__erreur" role="alert">
        {{ affichee.message }}
        @if (affichee.reessayer) {
          <button matButton class="panneau-lot__reessayer" type="button" (click)="reessayer()">
            Réessayer
          </button>
        }
      </p>
    }
  `,
})
export class PanneauLot implements OnInit {
  readonly action = input.required<ActionLot>();
  /** Nombre de paires sélectionnées. */
  readonly nombre = input.required<number>();
  /** Envoie le lot ; rejette en échec. La page replie le panneau après succès. */
  readonly envoyer = input.required<(envoi: EnvoiLot) => Promise<void>>();
  /** Vrai pendant une requête de lot de la page : les boutons d'envoi attendent. */
  readonly enCours = input(false);
  /** Paires sélectionnées, jointes : une sélection changée remplace la tentative en échec. */
  readonly selectionCle = input('');
  /** Échap : la page replie le panneau et rend le focus à son bouton. */
  readonly fermer = output<void>();

  private readonly api = inject(Api);
  private readonly injecteur = inject(Injector);
  private readonly destruction = inject(DestroyRef);
  private readonly titre = viewChild.required<ElementRef<HTMLElement>>('titre');
  private readonly champAlbum = viewChild<ElementRef<HTMLInputElement>>('champAlbum');
  private readonly champTitre = viewChild<ElementRef<HTMLInputElement>>('champTitre');
  private readonly champSource = viewChild<ElementRef<HTMLInputElement>>('champSource');
  private readonly declencheurAlbum = viewChild(MatAutocompleteTrigger);
  private readonly listeSections = viewChild(MatChipListbox);
  private readonly liste = viewChild(MatSelect);
  private readonly champThemes = viewChild(ChampThemes);

  protected readonly idTitre = `panneau-lot-${++numeroPanneau}`;
  protected readonly messageAucunAlbum = MESSAGE_AUCUN_ALBUM;
  protected readonly longueurMin = LONGUEUR_MIN_RECHERCHE;
  protected readonly longueurMaxAlbum = LONGUEUR_MAX_CHAMP_ALBUM;
  protected readonly longueurMaxSource = LONGUEUR_MAX_SOURCE;
  protected readonly optionCreerAlbum = OPTION_CREER_ALBUM;
  protected readonly toutesSections = SECTIONS;
  protected readonly libellesSection = LIBELLES_SECTION;
  protected readonly types = TYPES_IMAGE;
  protected readonly libellesTypes = LIBELLES_TYPE_IMAGE;
  protected readonly licences = LICENCES_CHOISIES;

  protected readonly erreur = signal<ErreurPanneau | null>(null);
  protected readonly titrePanneau = computed(
    () => ACTIONS_LOT.find((action) => action.cle === this.action())?.libelle ?? '',
  );
  protected readonly nombreLibelle = computed(() => nombrePaires(this.nombre()));
  protected readonly libelleAppliquer = computed(() => `Appliquer à ${this.nombreLibelle()}`);

  // Album et Module.
  protected readonly rechercheAlbum = new FormControl<ValeurAlbum>('', { nonNullable: true });
  /** Texte saisi dans le champ Album, rogné ; vide quand un Album est choisi. */
  protected readonly texteCherche = signal('');
  protected readonly suggestions = signal<AlbumDto[]>([]);
  protected readonly aucunAlbum = signal(false);
  protected readonly albumChoisi = signal<AlbumDto | null>(null);
  protected readonly modules = signal<ModuleDto[]>([]);
  protected readonly modulesCharges = signal(false);
  /** Vrai pendant la lecture des Modules de l'Album choisi : « Appliquer » attend la réponse. */
  protected readonly modulesEnChargement = signal(false);
  protected readonly moduleChoisi = signal<string | null>(null);
  protected readonly erreurRecherche = signal<ErreurSource | null>(null);
  protected readonly erreurModules = signal<ErreurSource | null>(null);
  /** Numéro du dernier chargement de Modules : une réponse pour un Album quitté n'écrit rien. */
  private dernierChargementModules = 0;

  // Création d'Album.
  protected readonly voletOuvert = signal(false);
  protected readonly titreNouvelAlbum = new FormControl('', { nonNullable: true });
  protected readonly auteurNouvelAlbum = new FormControl('', { nonNullable: true });
  protected readonly editeurNouvelAlbum = new FormControl('', { nonNullable: true });
  private readonly titreSaisi = signal('');
  private readonly auteurSaisi = toSignal(this.auteurNouvelAlbum.valueChanges, {
    initialValue: '',
  });
  protected readonly albumComplet = computed(
    () => this.titreSaisi().trim() !== '' && this.auteurSaisi().trim() !== '',
  );
  protected readonly titresProches = signal<AlbumDto[]>([]);
  protected readonly creationAlbumEnCours = signal(false);
  protected readonly erreurAlbum = signal<ErreurSource | null>(null);
  protected readonly erreurTitresProches = signal<ErreurSource | null>(null);
  private dernierChargementProches = 0;
  private titreDesProches: string | null = null;

  // Thèmes.
  protected readonly themes = signal<ThemeDto[] | null>(null);
  protected readonly themesChoisis = signal<string[]>([]);
  protected readonly creationThemeEnCours = signal(false);
  protected readonly erreurCreationTheme = signal<string | null>(null);
  protected readonly erreurLectureThemes = signal<ErreurSource | null>(null);

  // Sections, type, source, licence.
  protected readonly sectionsChoisies = signal<Section[]>([]);
  protected readonly typeChoisi = signal<TypeImage | null>(null);
  protected readonly source = signal('');
  protected readonly sourceVide = computed(() => this.source().trim() === '');
  protected readonly licenceChoisie = signal<LicenceChoisie | null>(null);

  private detruit = false;

  protected readonly titreAlbum = (valeur: ValeurAlbum | null): string =>
    typeof valeur === 'string'
      ? valeur
      : valeur === OPTION_CREER_ALBUM
        ? ''
        : (valeur?.titre ?? '');

  constructor() {
    this.destruction.onDestroy(() => (this.detruit = true));
    // Une sélection changée remplace la tentative en échec, comme une valeur changée.
    effect(() => {
      this.selectionCle();
      untracked(() => this.changer());
    });
  }

  ngOnInit(): void {
    this.rechercheAlbum.valueChanges
      .pipe(
        map((valeur) => (typeof valeur === 'string' ? valeur.trim() : null)),
        filter((texte) => texte !== null),
        // Toute frappe défait l'Album choisi et remplace la tentative en échec.
        tap((texte) => {
          this.texteCherche.set(texte);
          this.quitterAlbum();
          this.changer();
        }),
        debounceTime(DELAI_RECHERCHE_ALBUMS_MS),
        distinctUntilChanged(),
        switchMap((texte) =>
          texte.length < LONGUEUR_MIN_RECHERCHE ? of(null) : from(this.chercher(texte)),
        ),
        takeUntilDestroyed(this.destruction),
      )
      .subscribe((albums) => {
        this.suggestions.set(albums ?? []);
        this.aucunAlbum.set(albums !== null && albums.length === 0);
      });
    this.titreNouvelAlbum.valueChanges
      .pipe(
        tap((titre) => {
          this.titreSaisi.set(titre);
          this.erreurAlbum.set(null);
        }),
        map((titre) => titre.trim()),
        debounceTime(DELAI_RECHERCHE_ALBUMS_MS),
        takeUntilDestroyed(this.destruction),
      )
      .subscribe((titre) => {
        if (this.voletOuvert() && titre !== this.titreDesProches) {
          void this.chargerTitresProches(titre);
        }
      });
    this.auteurNouvelAlbum.valueChanges
      .pipe(takeUntilDestroyed(this.destruction))
      .subscribe(() => this.erreurAlbum.set(null));
    if (this.action() === 'themes') {
      void this.chargerThemes();
    }
    afterNextRender(() => this.focaliserChamp(), { injector: this.injecteur });
  }

  /** Donne le focus au champ du panneau, ou à son titre tant que le champ n'est pas affiché. */
  private focaliserChamp(): void {
    const champ: { focus(): void } | undefined = {
      album: this.champAlbum()?.nativeElement,
      themes: this.champThemes(),
      sections: this.listeSections(),
      type: this.liste(),
      licence: this.liste(),
      source: this.champSource()?.nativeElement,
    }[this.action()];
    (champ ?? this.titre().nativeElement).focus();
  }

  /**
   * Échap dans le panneau : une liste ouverte (autocomplete, liste déroulante, menu) le consomme ; le volet de
   * création se replie d'abord ; sinon le panneau se replie.
   */
  protected echap(evenement: Event): void {
    const cible = evenement.target;
    if (
      evenement.defaultPrevented ||
      (cible instanceof Element && cible.closest('[aria-expanded="true"]') !== null)
    ) {
      return;
    }
    evenement.preventDefault();
    evenement.stopPropagation();
    if (this.voletOuvert()) {
      if (!this.creationAlbumEnCours()) {
        this.fermerVolet();
      }
      return;
    }
    this.fermer.emit();
  }

  /** Une valeur changée dans le panneau remplace la tentative en échec : son message et « Réessayer » disparaissent. */
  private changer(): void {
    this.erreur.set(null);
  }

  protected reessayer(): void {
    const reessai = this.erreur()?.reessayer;
    this.erreur.set(null);
    reessai?.();
  }

  private async soumettre(envoi: EnvoiLot): Promise<void> {
    if (this.enCours()) {
      return;
    }
    this.erreur.set(null);
    try {
      await this.envoyer()(envoi);
    } catch (erreur) {
      if (!this.detruit) {
        this.erreur.set({
          message: messageErreur(erreur),
          reessayer: erreurPassagere(erreur) ? () => void this.soumettre(envoi) : undefined,
        });
      }
    }
  }

  // Album et Module.

  /** Albums trouvés pour `texte`, ou `null` en échec (Bandeau, « Réessayer » relance la même recherche). */
  private async chercher(texte: string): Promise<AlbumDto[] | null> {
    try {
      const page = await this.api.invoke(rechercherAlbums, {
        recherche: texte,
        taille: NOMBRE_SUGGESTIONS,
      });
      this.erreurRecherche.set(null);
      return page.elements;
    } catch (erreur) {
      if (!this.detruit) {
        this.erreurRecherche.set({
          message: messageErreur(erreur),
          reessayer: () =>
            this.texteCourant() === texte
              ? void this.relancerRecherche(texte)
              : this.erreurRecherche.set(null),
        });
      }
      return null;
    }
  }

  private async relancerRecherche(texte: string): Promise<void> {
    const albums = await this.chercher(texte);
    if (albums !== null && !this.detruit && this.texteCourant() === texte) {
      this.suggestions.set(albums);
      this.aucunAlbum.set(albums.length === 0);
      this.declencheurAlbum()?.openPanel();
    }
  }

  private texteCourant(): string | null {
    const valeur = this.rechercheAlbum.value;
    return typeof valeur === 'string' ? valeur.trim() : null;
  }

  protected choisirOption(valeur: ValeurAlbum): void {
    if (valeur === OPTION_CREER_ALBUM) {
      this.ouvrirVolet();
    } else if (typeof valeur === 'object') {
      this.choisirAlbum(valeur);
    }
  }

  private choisirAlbum(album: AlbumDto): void {
    this.albumChoisi.set(album);
    this.texteCherche.set('');
    this.erreurModules.set(null);
    this.changer();
    void this.chargerModules(album);
  }

  private quitterAlbum(): void {
    if (this.albumChoisi() !== null) {
      this.albumChoisi.set(null);
      this.dernierChargementModules++;
      this.modules.set([]);
      this.moduleChoisi.set(null);
      this.modulesCharges.set(false);
      this.modulesEnChargement.set(false);
    }
  }

  private async chargerModules(album: AlbumDto): Promise<void> {
    const numero = ++this.dernierChargementModules;
    this.modules.set([]);
    this.moduleChoisi.set(null);
    this.modulesCharges.set(false);
    this.modulesEnChargement.set(true);
    try {
      const modules = await this.api.invoke(listerModulesDeLAlbum, { id: album.id });
      if (!this.detruit && numero === this.dernierChargementModules) {
        this.modules.set(modules);
        this.modulesCharges.set(true);
        this.erreurModules.set(null);
      }
    } catch (erreur) {
      if (!this.detruit && numero === this.dernierChargementModules) {
        this.erreurModules.set({
          message: messageErreur(erreur),
          reessayer: () =>
            this.albumChoisi()?.id === album.id
              ? void this.chargerModules(album)
              : this.erreurModules.set(null),
        });
      }
    } finally {
      if (!this.detruit && numero === this.dernierChargementModules) {
        this.modulesEnChargement.set(false);
      }
    }
  }

  protected choisirModule(id: string | null): void {
    this.moduleChoisi.set(id);
    this.changer();
  }

  protected appliquerAlbum(): void {
    const album = this.albumChoisi();
    if (album === null || this.modulesEnChargement()) {
      return;
    }
    const moduleId = this.moduleChoisi() ?? undefined;
    void this.soumettre({
      corps: { albumId: album.id, moduleId },
      annonce: (nombre) =>
        moduleId
          ? `Album et module appliqués à ${nombrePaires(nombre)}.`
          : `Album appliqué à ${nombrePaires(nombre)}.`,
    });
  }

  protected retirerAlbum(): void {
    void this.soumettre({
      corps: { retirerAlbum: true },
      annonce: (nombre) => `Album retiré de ${nombrePaires(nombre)}.`,
    });
  }

  protected retirerModule(): void {
    void this.soumettre({
      corps: { retirerModule: true },
      annonce: (nombre) => `Module retiré de ${nombrePaires(nombre)}.`,
    });
  }

  // Création d'Album, comme dans le Dialogue « Nouvelle préparation ».

  /** Déplie la création, Titre prérempli avec le texte cherché, et y met le focus. */
  private ouvrirVolet(): void {
    const texte = this.texteCherche();
    // L'autocomplete a écrit son option dans le champ : on y remet le texte, sans relancer de recherche.
    this.rechercheAlbum.setValue(texte, { emitEvent: false });
    this.titreNouvelAlbum.setValue(texte, { emitEvent: false });
    this.auteurNouvelAlbum.setValue('');
    this.editeurNouvelAlbum.setValue('');
    this.titreSaisi.set(texte);
    this.titresProches.set([]);
    this.erreurAlbum.set(null);
    this.erreurTitresProches.set(null);
    this.voletOuvert.set(true);
    void this.chargerTitresProches(texte.trim());
    afterNextRender(() => this.champTitre()?.nativeElement.focus(), { injector: this.injecteur });
  }

  /** Replie la création sans rien créer ; le focus revient au champ Album. */
  protected fermerVolet(): void {
    this.voletOuvert.set(false);
    this.dernierChargementProches++;
    this.titreDesProches = null;
    this.titresProches.set([]);
    this.erreurAlbum.set(null);
    this.erreurTitresProches.set(null);
    afterNextRender(() => this.champAlbum()?.nativeElement.focus(), { injector: this.injecteur });
  }

  private async chargerTitresProches(titre: string): Promise<void> {
    const numero = ++this.dernierChargementProches;
    this.titreDesProches = titre;
    if (titre.length < LONGUEUR_MIN_RECHERCHE) {
      this.titresProches.set([]);
      this.erreurTitresProches.set(null);
      return;
    }
    try {
      const proches = await this.api.invoke(listerTitresProches, { titre });
      if (!this.detruit && numero === this.dernierChargementProches) {
        this.titresProches.set(proches);
        this.erreurTitresProches.set(null);
      }
    } catch (erreur) {
      if (!this.detruit && numero === this.dernierChargementProches) {
        this.erreurTitresProches.set({
          message: messageErreur(erreur),
          reessayer: () =>
            this.titreNouvelAlbum.value.trim() === titre && this.voletOuvert()
              ? void this.chargerTitresProches(titre)
              : this.erreurTitresProches.set(null),
        });
      }
    }
  }

  /** Choisit un Album au titre proche, ou l'Album créé : la création se replie, l'Album est choisi dans le panneau. */
  protected choisirAlbumProche(album: AlbumDto): void {
    this.fermerVolet();
    this.rechercheAlbum.setValue(album, { emitEvent: false });
    this.choisirAlbum(album);
    // Après le focus que `fermerVolet` rend au champ, qui ouvre l'autocomplete.
    afterNextRender(() => this.declencheurAlbum()?.closePanel(), { injector: this.injecteur });
  }

  /** Crée l'Album et le choisit ; un doublon (409) affiche le message et recharge les titres proches. */
  protected async creerAlbum(): Promise<void> {
    if (!this.albumComplet() || this.creationAlbumEnCours()) {
      return;
    }
    const titre = this.titreNouvelAlbum.value.trim();
    const editeur = this.editeurNouvelAlbum.value.trim();
    this.creationAlbumEnCours.set(true);
    try {
      const album = await this.api.invoke(creerAlbum, {
        body: {
          titre,
          auteur: this.auteurNouvelAlbum.value.trim(),
          editeur: editeur === '' ? undefined : editeur,
        },
      });
      if (this.detruit) {
        return;
      }
      this.erreurAlbum.set(null);
      this.choisirAlbumProche(album);
    } catch (erreur) {
      if (this.detruit) {
        return;
      }
      const dejaExistant = codeErreur(erreur) === 'album.deja_existant';
      this.erreurAlbum.set({
        message: messageErreur(erreur),
        // Un doublon échouerait à l'identique : « Réessayer » efface seulement le message.
        reessayer: () => (dejaExistant ? this.erreurAlbum.set(null) : void this.creerAlbum()),
      });
      if (dejaExistant) {
        void this.chargerTitresProches(titre);
      }
    } finally {
      if (!this.detruit) {
        this.creationAlbumEnCours.set(false);
      }
    }
  }

  // Thèmes.

  private async chargerThemes(): Promise<void> {
    try {
      const themes = themesParNom(await this.api.invoke(listerThemes));
      if (this.detruit) {
        return;
      }
      this.themes.set(themes);
      this.erreurLectureThemes.set(null);
      // Le titre tenait le focus en attendant le Champ à étiquettes.
      afterNextRender(
        () => {
          if (document.activeElement === this.titre().nativeElement) {
            this.champThemes()?.focus();
          }
        },
        { injector: this.injecteur },
      );
    } catch (erreur) {
      if (!this.detruit) {
        this.erreurLectureThemes.set({
          message: messageErreur(erreur),
          reessayer: () => {
            this.erreurLectureThemes.set(null);
            void this.chargerThemes();
          },
        });
      }
    }
  }

  protected choisirThemes(ids: string[]): void {
    this.themesChoisis.set(ids);
    this.changer();
  }

  /** « Créer le thème « … » » : le Thème créé, visible de toute l'école, rejoint les étiquettes. */
  protected async creerTheme(nom: string): Promise<void> {
    if (this.creationThemeEnCours()) {
      return;
    }
    this.creationThemeEnCours.set(true);
    // Un nouvel échec réaffiche son message, même identique au précédent.
    this.erreurCreationTheme.set(null);
    try {
      const cree = await this.api.invoke(creerTheme, { body: { nom } });
      if (this.detruit) {
        return;
      }
      this.themes.update((themes) => themesParNom([...(themes ?? []), cree]));
      this.choisirThemes([...this.themesChoisis(), cree.id]);
    } catch (erreur) {
      if (!this.detruit) {
        this.erreurCreationTheme.set(messageErreur(erreur));
      }
    } finally {
      if (!this.detruit) {
        this.creationThemeEnCours.set(false);
      }
    }
  }

  protected ajouterThemes(): void {
    const ids = this.themesChoisis();
    if (ids.length === 0) {
      return;
    }
    void this.soumettre({
      corps: { themeIds: [...ids] },
      annonce: (nombre) =>
        `${ids.length === 1 ? 'Thème ajouté' : 'Thèmes ajoutés'} à ${nombrePaires(nombre)}.`,
    });
  }

  protected retirerThemes(): void {
    const ids = this.themesChoisis();
    if (ids.length === 0) {
      return;
    }
    void this.soumettre({
      corps: { retirerThemeIds: [...ids] },
      annonce: (nombre) =>
        `${ids.length === 1 ? 'Thème retiré' : 'Thèmes retirés'} de ${nombrePaires(nombre)}.`,
    });
  }

  // Sections.

  protected choisirSections(valeur: readonly Section[] | null): void {
    const choisies = new Set(valeur ?? []);
    this.sectionsChoisies.set(SECTIONS.filter((section) => choisies.has(section)));
    this.changer();
  }

  protected ajouterSections(): void {
    const sections = this.sectionsChoisies();
    if (sections.length === 0) {
      return;
    }
    void this.soumettre({
      corps: { sections: [...sections] },
      annonce: (nombre) =>
        `${sections.length === 1 ? 'Section ajoutée' : 'Sections ajoutées'} à ${nombrePaires(nombre)}.`,
    });
  }

  protected retirerSections(): void {
    const sections = this.sectionsChoisies();
    if (sections.length === 0) {
      return;
    }
    void this.soumettre({
      corps: { retirerSections: [...sections] },
      annonce: (nombre) =>
        `${sections.length === 1 ? 'Section retirée' : 'Sections retirées'} de ${nombrePaires(nombre)}.`,
    });
  }

  // Type, source, licence.

  protected choisirType(type: TypeImage): void {
    this.typeChoisi.set(type);
    this.changer();
  }

  protected appliquerType(): void {
    const typeImage = this.typeChoisi();
    if (typeImage === null) {
      return;
    }
    void this.soumettre({
      corps: { typeImage },
      annonce: (nombre) => `Type d'image appliqué à ${nombrePaires(nombre)}.`,
    });
  }

  protected saisirSource(evenement: Event): void {
    this.source.set((evenement.target as HTMLInputElement).value);
    this.changer();
  }

  /** Entrée dans le champ Source : applique la source saisie ; un champ vide ne retire rien au clavier. */
  protected entreeSource(): void {
    if (!this.sourceVide()) {
      this.appliquerSource();
    }
  }

  protected appliquerSource(): void {
    const source = this.source().trim();
    void this.soumettre({
      corps: { source },
      annonce: (nombre) =>
        source === ''
          ? `Source retirée de ${nombrePaires(nombre)}.`
          : `Source appliquée à ${nombrePaires(nombre)}.`,
    });
  }

  protected choisirLicence(licence: LicenceChoisie): void {
    this.licenceChoisie.set(licence);
    this.changer();
  }

  protected appliquerLicence(): void {
    const licence = this.licenceChoisie();
    if (licence === null) {
      return;
    }
    void this.soumettre({
      corps: { licence },
      annonce: (nombre) => `Licence appliquée à ${nombrePaires(nombre)}.`,
    });
  }
}
