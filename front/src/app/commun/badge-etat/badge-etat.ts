import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { Icone } from '../icones';
import { LIBELLE_IMAGE_RETIREE } from '../versement/raisons-versement';

/** États affichés par le Badge d'état ; l'Epic 6 y ajoutera « supprimée ». */
export type EtatBadge = 'versee' | 'retiree' | 'a-illustrer';

const ICONES_ETAT: Readonly<Record<EtatBadge, Icone>> = {
  versee: 'coche',
  retiree: 'alerte',
  'a-illustrer': 'crayon',
};

const LIBELLES_ETAT: Readonly<Record<EtatBadge, string>> = {
  versee: 'versée',
  retiree: LIBELLE_IMAGE_RETIREE,
  'a-illustrer': 'à illustrer',
};

/**
 * Badge d'état (DESIGN.md › badge-etat, UX-DR-10) : badge de 22 px, icône de 14 px et libellé aux couleurs de l'état :
 * coche et « versée », triangle d'alerte et « image retirée de la banque », crayon et « à illustrer ». L'état n'est
 * jamais porté par la couleur seule : l'icône et le libellé le disent aussi.
 */
@Component({
  selector: 'app-badge-etat',
  imports: [MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './badge-etat.scss',
  template: `
    <span class="badge-etat" [class]="'badge-etat--' + etat()">
      <mat-icon class="badge-etat__icone" [svgIcon]="icone()" aria-hidden="true" />
      {{ libelle() }}
    </span>
  `,
})
export class BadgeEtat {
  readonly etat = input.required<EtatBadge>();

  protected readonly libelle = computed(() => LIBELLES_ETAT[this.etat()]);
  protected readonly icone = computed(() => ICONES_ETAT[this.etat()]);
}
