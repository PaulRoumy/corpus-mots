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

/** Choix du tri, dans l'ordre des puces. */
export const CHOIX_TRI: readonly { valeur: TriFiche; libelle: string }[] = [
  { valeur: 'saisie', libelle: 'Ordre de saisie' },
  { valeur: 'alphabetique', libelle: 'Ordre alphabétique' },
  { valeur: 'categorie', libelle: 'Catégorie grammaticale' },
];

/** Nombres de cartes par page proposés. */
export const CHOIX_CARTES_PAR_PAGE: readonly number[] = [1, 2, 4, 6, 8];

/** Mot coché ou décoché dans la liste des Mots. */
export interface SelectionMotFiche {
  motPreparationId: string;
  selectionne: boolean;
}

/**
 * Réglages de Fiche (story 4.1, UX-DR-33), à gauche de la Génération de Fiche : titre, Écritures en puces de choix
 * multiple avec « Sans texte » et l'interrupteur « Afficher l'article » (story 4.2), tri et cartes par page en puces
 * de choix unique, une case par Mot. « Sans texte » rend les autres Écritures et l'interrupteur indisponibles.
 * En tête, « Exporter en Word » (story 4.3) : indisponible sans carte ou pendant un export, qu'une barre de progression
 * indéterminée accompagne (Réglages `aria-busy`). Le bouton reste focalisable (`disabledInteractive`), son état exposé
 * par `aria-disabled`. Entrées et sorties seulement, sans appel HTTP : la page relance l'Aperçu et exporte.
 */
@Component({
  selector: 'app-reglages-fiche',
  imports: [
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
      [attr.aria-busy]="exportEnCours() ? 'true' : null"
    >
      <h2 id="reglages-titre" class="cm-visuellement-masque">Réglages</h2>
      <div class="reglages__export">
        <button
          matButton="filled"
          type="button"
          disabledInteractive
          [disabled]="exportIndisponible()"
          (click)="demanderExport()"
        >
          Exporter en Word
        </button>
        @if (exportEnCours()) {
          <mat-progress-bar mode="indeterminate" aria-label="Export Word en cours" />
        }
      </div>
      <mat-form-field class="reglages__titre" subscriptSizing="dynamic">
        <mat-label>Titre</mat-label>
        <input
          matInput
          type="text"
          autocomplete="off"
          [value]="titre()"
          (input)="titre.set($any($event.target).value)"
        />
      </mat-form-field>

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
  readonly exportEnCours = input(false);
  /** Clic sur « Exporter en Word » disponible. */
  readonly exporter = output<void>();

  protected readonly choixTri = CHOIX_TRI;
  protected readonly choixCartesParPage = CHOIX_CARTES_PAR_PAGE;
  protected readonly ordreEcritures = ORDRE_ECRITURES;
  protected readonly libellesEcritures = LIBELLES_ECRITURES;
  protected readonly libelleSansTexte = LIBELLE_SANS_TEXTE;

  protected readonly sansTexte = computed(() => this.ecritures().length === 0);
  protected readonly exportIndisponible = computed(
    () => !this.exportable() || this.exportEnCours(),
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

  /** Un bouton `disabledInteractive` reçoit encore les clics : indisponible, il n'émet rien. */
  protected demanderExport(): void {
    if (!this.exportIndisponible()) {
      this.exporter.emit();
    }
  }

  protected basculerSansTexte(): EcritureFiche[] {
    return basculerSansTexte(this.ecritures());
  }
}
