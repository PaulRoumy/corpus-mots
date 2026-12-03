import { ChangeDetectionStrategy, Component, model, output, input } from '@angular/core';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { ApercuFicheDto } from '../../api/models/apercu-fiche-dto';
import { MotFicheDto } from '../../api/models/mot-fiche-dto';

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
 * Réglages de Fiche (story 4.1, UX-DR-33), à gauche de la Génération de Fiche : titre, tri et cartes par page en puces
 * de choix unique, une case par Mot. Entrées et sorties seulement, sans appel HTTP : la page relance l'Aperçu.
 */
@Component({
  selector: 'app-reglages-fiche',
  imports: [MatCheckboxModule, MatFormFieldModule, MatIconModule, MatInputModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './reglages-fiche.scss',
  template: `
    <section class="reglages" aria-labelledby="reglages-titre">
      <h2 id="reglages-titre" class="cm-visuellement-masque">Réglages</h2>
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
  /** Tous les Mots de la Préparation, dans l'ordre de saisie ; `selectionne` coche la case. */
  readonly mots = input<readonly MotFicheDto[]>([]);
  readonly selectionChange = output<SelectionMotFiche>();

  protected readonly choixTri = CHOIX_TRI;
  protected readonly choixCartesParPage = CHOIX_CARTES_PAR_PAGE;
}
