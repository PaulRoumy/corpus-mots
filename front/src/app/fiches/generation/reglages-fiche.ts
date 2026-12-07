import {
  ChangeDetectionStrategy,
  Component,
  computed,
  ElementRef,
  input,
  model,
  output,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { ApercuFicheDto } from '../../api/models/apercu-fiche-dto';
import { MotFicheDto } from '../../api/models/mot-fiche-dto';
import { NOMBRE_MAX_IMAGES_FICHE, PROVENANCES, Provenance } from '../../banque/banque';
import { BarreFiltres } from '../../banque/barre-filtres';
import { ChangementFiltres, CleFiltre, FiltresBanque } from '../../banque/filtres-banque';
import {
  basculerEcriture,
  basculerSansTexte,
  ECRITURES_PAR_DEFAUT,
  EcritureFiche,
  LIBELLE_SANS_TEXTE,
  LIBELLES_ECRITURES,
  ORDRE_ECRITURES,
} from './ecritures-fiche';

export type TriFiche = ApercuFicheDto['tri'];

/**
 * Modèle de Fiche : `cartes`, `liste` (liste illustrée), `activite` (fiche d'activité) ou `planche` (planche de
 * catégorisation), story 4.5.
 */
export type ModeleFiche = NonNullable<ApercuFicheDto['modele']>;

/** Choix du tri, dans l'ordre des puces. */
export const CHOIX_TRI: readonly { valeur: TriFiche; libelle: string }[] = [
  { valeur: 'saisie', libelle: 'Ordre de saisie' },
  { valeur: 'alphabetique', libelle: 'Ordre alphabétique' },
  { valeur: 'categorie', libelle: 'Catégorie grammaticale' },
];

/** Choix du Modèle (story 4.5), dans l'ordre des puces. */
export const CHOIX_MODELE: readonly { valeur: ModeleFiche; libelle: string }[] = [
  { valeur: 'cartes', libelle: 'Cartes' },
  { valeur: 'liste', libelle: 'Liste illustrée' },
  { valeur: 'activite', libelle: "Fiche d'activité" },
  { valeur: 'planche', libelle: 'Planche de catégorisation' },
];

/** Longueur maximale de la consigne d'une fiche d'activité, celle que vérifie le back. */
export const LONGUEUR_MAX_CONSIGNE = 200;

/** Aide du champ « Consigne (facultatif) », qui annonce sa limite. */
export const AIDE_CONSIGNE = `${LONGUEUR_MAX_CONSIGNE} caractères au plus`;

/** Nombres de cartes par page proposés. */
export const CHOIX_CARTES_PAR_PAGE: readonly number[] = [1, 2, 4, 6, 8];

/** Format d'export d'une Fiche : .docx (imprimer) ou .pptx (projeter). */
export type FormatExport = 'word' | 'powerpoint';

/** Nom du format, dans les libellés des boutons et de la progression. */
export const LIBELLES_FORMAT_EXPORT: Readonly<Record<FormatExport, string>> = {
  word: 'Word',
  powerpoint: 'PowerPoint',
};

/** Nom de la progression d'un export : « Export PowerPoint en cours ». */
export function libelleProgressionExport(format: FormatExport): string {
  return `Export ${LIBELLES_FORMAT_EXPORT[format]} en cours`;
}

/** Filtres proposés par la Fiche thématique (story 4.6), dans l'ordre de la barre. */
export const CLES_FILTRES_FICHE: readonly CleFiltre[] = ['section', 'themeId', 'categorie'];

/** Fiche thématique tronquée à {@link NOMBRE_MAX_IMAGES_FICHE} Images (`tronquee`). */
export const MESSAGE_FICHE_TRONQUEE = `Seules les ${NOMBRE_MAX_IMAGES_FICHE} premières images sont retenues. Précisez les filtres.`;

/** Mot coché ou décoché dans la liste des Mots. */
export interface SelectionMotFiche {
  motPreparationId: string;
  selectionne: boolean;
}

/**
 * Réglages de Fiche (story 4.1, UX-DR-33), à gauche de la Génération de Fiche : titre, Écritures en puces de choix
 * multiple avec « Sans texte » et l'interrupteur « Afficher l'article » (story 4.2), tri et cartes par page en puces
 * de choix unique, une case par Mot. « Sans texte » rend les autres Écritures et l'interrupteur indisponibles.
 * En tête, « Exporter en Word » (story 4.3, bouton plein) et « Exporter en PowerPoint » (story 4.4, bouton tonal), côte
 * à côte : tous deux indisponibles sans carte ou pendant un export, quel qu'en soit le format, qu'une barre de
 * progression indéterminée nommée d'après ce format accompagne (Réglages `aria-busy`). Les boutons restent focalisables
 * (`disabledInteractive`), leur état exposé par `aria-disabled`. Entrées et sorties seulement, sans appel HTTP : la
 * page relance l'Aperçu et exporte.
 * Le Modèle (story 4.5), en puces de choix unique avant les Écritures : « Cartes », « Liste illustrée », « Fiche
 * d'activité » ou « Planche de catégorisation ». Pour la liste et la planche, « Cartes par page » est masqué, sa valeur
 * gardée pour le retour aux cartes. Pour la fiche d'activité seulement, le champ « Consigne (facultatif) »
 * (200 caractères au plus, annoncés par son aide) suit « Titre » ; masqué, il garde sa valeur.
 * Fiche thématique (story 4.6, entrée `filtres` renseignée) : sous « Titre » et « Consigne », les puces de choix unique
 * « Provenance » (Mes mots, Banque de l'école, Tout), puis la barre de filtres de la Banque réduite à Section, Thème et
 * catégorie, puis, si l'Aperçu est tronqué, « Seules les 100 premières images sont retenues. Précisez les filtres. »
 * (`role="status"`). Les filtres ne font qu'émettre leurs changements : la page les porte dans l'adresse.
 */
@Component({
  selector: 'app-reglages-fiche',
  imports: [
    BarreFiltres,
    MatButtonModule,
    MatCheckboxModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressBarModule,
    MatSlideToggleModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './reglages-fiche.scss',
  template: `
    <section
      class="reglages"
      aria-labelledby="reglages-titre"
      [attr.aria-busy]="exportEnCours() !== null ? 'true' : null"
    >
      <h2 id="reglages-titre" class="cm-visuellement-masque">Réglages</h2>
      <div class="reglages__export">
        <div class="reglages__boutons-export">
          <button
            matButton="filled"
            type="button"
            disabledInteractive
            [disabled]="exportIndisponible()"
            (click)="demanderExport('word')"
          >
            Exporter en Word
          </button>
          <button
            matButton="tonal"
            type="button"
            disabledInteractive
            [disabled]="exportIndisponible()"
            (click)="demanderExport('powerpoint')"
          >
            Exporter en PowerPoint
          </button>
        </div>
        @if (exportEnCours(); as format) {
          <mat-progress-bar mode="indeterminate" [attr.aria-label]="libelleProgression(format)" />
        }
      </div>
      <mat-form-field class="reglages__champ" subscriptSizing="dynamic">
        <mat-label>Titre</mat-label>
        <input
          matInput
          type="text"
          autocomplete="off"
          [value]="titre()"
          (input)="titre.set($any($event.target).value)"
        />
      </mat-form-field>
      @if (modele() === 'activite') {
        <mat-form-field class="reglages__champ" subscriptSizing="dynamic">
          <mat-label>Consigne (facultatif)</mat-label>
          <input
            matInput
            type="text"
            autocomplete="off"
            [attr.maxlength]="longueurMaxConsigne"
            [value]="consigne()"
            (input)="saisirConsigne($any($event.target))"
          />
          <mat-hint>{{ aideConsigne }}</mat-hint>
        </mat-form-field>
      }

      @if (filtres(); as filtresCourants) {
        <div class="reglages__groupe" role="group" aria-labelledby="reglages-provenance">
          <p id="reglages-provenance" class="reglages__intitule">Provenance</p>
          <div class="reglages__puces">
            @for (choix of provenances; track choix.valeur) {
              <span class="puce" [class.puce--choisie]="provenance() === choix.valeur">
                <button
                  class="puce__bouton"
                  type="button"
                  [attr.aria-pressed]="provenance() === choix.valeur"
                  (click)="provenance.set(choix.valeur)"
                >
                  @if (provenance() === choix.valeur) {
                    <mat-icon class="puce__coche" svgIcon="coche" aria-hidden="true" />
                  }
                  {{ choix.libelle }}
                </button>
              </span>
            }
          </div>
        </div>
        <div class="reglages__filtres">
          <app-barre-filtres
            [filtres]="filtresCourants"
            [cles]="clesFiltres"
            (changer)="changerFiltres.emit($event)"
            (effacer)="effacerFiltres.emit()"
          />
          <p class="reglages__tronquee" role="status">
            @if (tronquee()) {
              {{ messageTronquee }}
            }
          </p>
        </div>
      }

      <div class="reglages__groupe" role="group" aria-labelledby="reglages-modele">
        <p id="reglages-modele" class="reglages__intitule">Modèle</p>
        <div class="reglages__puces">
          @for (choix of choixModele; track choix.valeur) {
            <span class="puce" [class.puce--choisie]="modele() === choix.valeur">
              <button
                class="puce__bouton"
                type="button"
                [attr.aria-pressed]="modele() === choix.valeur"
                (click)="modele.set(choix.valeur)"
              >
                @if (modele() === choix.valeur) {
                  <mat-icon class="puce__coche" svgIcon="coche" aria-hidden="true" />
                }
                {{ choix.libelle }}
              </button>
            </span>
          }
        </div>
      </div>

      <div class="reglages__groupe" role="group" aria-labelledby="reglages-ecritures">
        <p id="reglages-ecritures" class="reglages__intitule">Écritures</p>
        <div class="reglages__puces">
          @for (ecriture of ordreEcritures; track ecriture) {
            <span class="puce" [class.puce--choisie]="ecritures().includes(ecriture)">
              <button
                class="puce__bouton"
                type="button"
                [attr.aria-pressed]="ecritures().includes(ecriture)"
                [disabled]="sansTexte()"
                (click)="choisirEcriture(ecriture)"
              >
                @if (ecritures().includes(ecriture)) {
                  <mat-icon class="puce__coche" svgIcon="coche" aria-hidden="true" />
                }
                {{ libellesEcritures[ecriture] }}
              </button>
            </span>
          }
          <span class="puce" [class.puce--choisie]="sansTexte()">
            <button
              #boutonSansTexte
              class="puce__bouton"
              type="button"
              [attr.aria-pressed]="sansTexte()"
              (click)="ecritures.set(basculerSansTexte())"
            >
              @if (sansTexte()) {
                <mat-icon class="puce__coche" svgIcon="coche" aria-hidden="true" />
              }
              {{ libelleSansTexte }}
            </button>
          </span>
        </div>
        <mat-slide-toggle
          class="reglages__article"
          [checked]="afficherArticle()"
          [disabled]="sansTexte()"
          (change)="afficherArticle.set($event.checked)"
          >Afficher l'article</mat-slide-toggle
        >
      </div>

      <div class="reglages__groupe" role="group" aria-labelledby="reglages-tri">
        <p id="reglages-tri" class="reglages__intitule">Tri</p>
        <div class="reglages__puces">
          @for (choix of choixTri; track choix.valeur) {
            <span class="puce" [class.puce--choisie]="tri() === choix.valeur">
              <button
                class="puce__bouton"
                type="button"
                [attr.aria-pressed]="tri() === choix.valeur"
                (click)="tri.set(choix.valeur)"
              >
                @if (tri() === choix.valeur) {
                  <mat-icon class="puce__coche" svgIcon="coche" aria-hidden="true" />
                }
                {{ choix.libelle }}
              </button>
            </span>
          }
        </div>
      </div>

      @if (modele() !== 'liste' && modele() !== 'planche') {
        <div class="reglages__groupe" role="group" aria-labelledby="reglages-cartes">
          <p id="reglages-cartes" class="reglages__intitule">Cartes par page</p>
          <div class="reglages__puces">
            @for (nombre of choixCartesParPage; track nombre) {
              <span class="puce" [class.puce--choisie]="cartesParPage() === nombre">
                <button
                  class="puce__bouton"
                  type="button"
                  [attr.aria-pressed]="cartesParPage() === nombre"
                  (click)="cartesParPage.set(nombre)"
                >
                  @if (cartesParPage() === nombre) {
                    <mat-icon class="puce__coche" svgIcon="coche" aria-hidden="true" />
                  }
                  {{ nombre }}
                </button>
              </span>
            }
          </div>
        </div>
      }

      <div class="reglages__groupe" role="group" aria-labelledby="reglages-mots">
        <p id="reglages-mots" class="reglages__intitule">Mots</p>
        <ul class="reglages__mots">
          @for (mot of mots(); track mot.motPreparationId) {
            <li>
              <mat-checkbox
                [checked]="mot.selectionne"
                (change)="
                  selectionChange.emit({
                    motPreparationId: mot.motPreparationId,
                    selectionne: $event.checked,
                  })
                "
                >{{ mot.forme }}</mat-checkbox
              >
            </li>
          }
        </ul>
      </div>
    </section>
  `,
})
export class ReglagesFiche {
  readonly titre = model('');
  /** Consigne de la fiche d'activité, gardée quand on change de Modèle. */
  readonly consigne = model('');
  readonly modele = model<ModeleFiche>('cartes');
  readonly tri = model<TriFiche>('saisie');
  readonly cartesParPage = model(4);
  /** Écritures cochées, dans l'ordre fixe ; `[]` pour « Sans texte ». */
  readonly ecritures = model<readonly EcritureFiche[]>(ECRITURES_PAR_DEFAUT);
  readonly afficherArticle = model(false);
  /** Tous les Mots de la Préparation, dans l'ordre de saisie ; `selectionne` coche la case. */
  readonly mots = input<readonly MotFicheDto[]>([]);
  readonly selectionChange = output<SelectionMotFiche>();
  /** Faux sans carte à exporter (aucune page, ou tous les Mots décochés). */
  readonly exportable = input(false);
  /** Format de l'export en cours, `null` sans export : il nomme la progression. */
  readonly exportEnCours = input<FormatExport | null>(null);
  /** Clic sur un bouton d'export disponible, avec son format. */
  readonly exporter = output<FormatExport>();
  /** Filtres d'une Fiche thématique (story 4.6) ; `null` pour une autre source : ni provenance ni filtres. */
  readonly filtres = input<FiltresBanque | null>(null);
  /** Provenance d'une Fiche thématique. */
  readonly provenance = model<Provenance>('tout');
  /** Aperçu affiché tronqué à 100 Images : la phrase d'avertissement paraît. */
  readonly tronquee = input(false);
  /** Filtre posé, remplacé ou retiré dans la barre. */
  readonly changerFiltres = output<ChangementFiltres>();
  /** « Effacer les filtres » de la barre. */
  readonly effacerFiltres = output<void>();

  protected readonly provenances = PROVENANCES;
  protected readonly clesFiltres = CLES_FILTRES_FICHE;
  protected readonly messageTronquee = MESSAGE_FICHE_TRONQUEE;
  protected readonly choixModele = CHOIX_MODELE;
  protected readonly longueurMaxConsigne = LONGUEUR_MAX_CONSIGNE;
  protected readonly aideConsigne = AIDE_CONSIGNE;
  protected readonly choixTri = CHOIX_TRI;
  protected readonly choixCartesParPage = CHOIX_CARTES_PAR_PAGE;
  protected readonly ordreEcritures = ORDRE_ECRITURES;
  protected readonly libellesEcritures = LIBELLES_ECRITURES;
  protected readonly libelleSansTexte = LIBELLE_SANS_TEXTE;

  protected readonly sansTexte = computed(() => this.ecritures().length === 0);
  protected readonly exportIndisponible = computed(
    () => !this.exportable() || this.exportEnCours() !== null,
  );

  private readonly boutonSansTexte =
    viewChild.required<ElementRef<HTMLButtonElement>>('boutonSansTexte');

  /**
   * Clic sur une puce d'Écriture, lu au moment du clic (un double clic coche puis décoche). Décocher la dernière passe
   * à « Sans texte » et bloque la puce : le focus va sur « Sans texte » plutôt que de tomber sur la page.
   */
  protected choisirEcriture(ecriture: EcritureFiche): void {
    const ecritures = basculerEcriture(this.ecritures(), ecriture);
    this.ecritures.set(ecritures);
    if (ecritures.length === 0) {
      this.boutonSansTexte().nativeElement.focus();
    }
  }

  /**
   * Saisie de la consigne : `maxlength` coupe la frappe et le collage ; une valeur plus longue (posée par script) est
   * aussi ramenée à {@link LONGUEUR_MAX_CONSIGNE} unités UTF-16, dans le champ comme dans le modèle, sans couper une
   * paire de substitution (émoji) : une moitié haute laissée en fin est retirée.
   */
  protected saisirConsigne(champ: HTMLInputElement): void {
    if (champ.value.length > LONGUEUR_MAX_CONSIGNE) {
      champ.value = champ.value.slice(0, LONGUEUR_MAX_CONSIGNE).replace(/[\uD800-\uDBFF]$/, '');
    }
    this.consigne.set(champ.value);
  }

  /** Un bouton `disabledInteractive` reçoit encore les clics : indisponible, il n'émet rien. */
  protected demanderExport(format: FormatExport): void {
    if (!this.exportIndisponible()) {
      this.exporter.emit(format);
    }
  }

  protected libelleProgression(format: FormatExport): string {
    return libelleProgressionExport(format);
  }

  protected basculerSansTexte(): EcritureFiche[] {
    return basculerSansTexte(this.ecritures());
  }
}
