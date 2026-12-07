import { ChangeDetectionStrategy, Component } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';
import { EtatVide } from '../commun/etat-vide/etat-vide';

/**
 * Rubrique Fiches : État vide, avec « Fiche thématique » (story 4.6, UX-DR-33), qui ouvre la Génération de Fiche sur
 * `/fiches/generer?source=thematique`.
 */
@Component({
  selector: 'app-fiches',
  imports: [EtatVide, MatButtonModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: '../commun/page-rubrique.scss',
  template: `
    <div class="page">
      <h1 class="page__titre">Fiches</h1>
      <app-etat-vide icone="fiche" phrase="Pas encore de fiche.">
        <a matButton="filled" routerLink="/fiches/generer" [queryParams]="{ source: 'thematique' }">
          Fiche thématique
        </a>
      </app-etat-vide>
    </div>
  `,
})
export class Fiches {}
