import {
  ChangeDetectionStrategy,
  Component,
  computed,
  ElementRef,
  inject,
  viewChild,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { Router, RouterLink } from '@angular/router';
import { Authentification } from '../commun/authentification/authentification';
import { CompteCourant } from '../commun/compte-courant';
import { AjouterImage } from '../preparations/ajouter-image';
import { NouvellePreparation } from '../preparations/nouvelle-preparation';

/*
 * Menus de la barre supérieure, chargés à part par la coquille (comme la cloche des Notifications) : `mat-menu`,
 * la surcouche et le portail du CDK restent hors du paquet de démarrage.
 */

/** Bouton « + » et son menu ; le focus revient au « + » quand le dialogue choisi se ferme. */
@Component({
  selector: 'app-menu-ajouter',
  imports: [MatButtonModule, MatIconModule, MatMenuModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './menus.scss',
  template: `
    <button
      #plus
      matButton="filled"
      class="coquille__plus"
      type="button"
      aria-label="Ajouter"
      [matMenuTriggerFor]="menuAjouter"
    >
      <mat-icon svgIcon="plus" aria-hidden="true" />
    </button>
    <mat-menu #menuAjouter="matMenu" xPosition="before">
      <button mat-menu-item type="button" (click)="ouvrirNouvellePreparation()">
        <mat-icon svgIcon="preparation" aria-hidden="true" />
        Nouvelle préparation
      </button>
      <button mat-menu-item type="button" (click)="ouvrirAjouterImage()">
        <mat-icon svgIcon="image" aria-hidden="true" />
        Ajouter une image
      </button>
      <button mat-menu-item type="button" (click)="ouvrirImportation()">
        <mat-icon svgIcon="importer" aria-hidden="true" />
        Importer des fichiers
      </button>
    </mat-menu>
  `,
})
export class MenuAjouter {
  private readonly nouvellePreparation = inject(NouvellePreparation);
  private readonly ajouterImage = inject(AjouterImage);
  private readonly router = inject(Router);
  private readonly boutonPlus = viewChild('plus', { read: ElementRef<HTMLElement> });

  /** Choix « Nouvelle préparation » du Bouton « + » : le focus revient au « + » quand le dialogue se ferme. */
  protected ouvrirNouvellePreparation(): void {
    void this.nouvellePreparation.ouvrir(this.boutonPlus()?.nativeElement);
  }

  /** Choix « Ajouter une image » du Bouton « + » : le focus revient au « + » quand le dialogue se ferme. */
  protected ouvrirAjouterImage(): void {
    void this.ajouterImage.ouvrir(this.boutonPlus()?.nativeElement);
  }

  /** Choix « Importer des fichiers » du Bouton « + » : page d'Import, sans brouillon (Zone de dépôt). */
  protected ouvrirImportation(): void {
    void this.router.navigate(['/importation']);
  }
}

/** Avatar et Menu de profil ; « Administration » pour un administrateur seulement. */
@Component({
  selector: 'app-menu-profil',
  imports: [MatButtonModule, MatMenuModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './menus.scss',
  template: `
    <button
      matIconButton
      type="button"
      class="coquille__profil"
      [attr.aria-label]="'Menu de profil, ' + nomAffiche()"
      [matMenuTriggerFor]="menuProfil"
    >
      <span class="coquille__avatar" aria-hidden="true">{{ initiale() }}</span>
    </button>
    <mat-menu #menuProfil="matMenu" xPosition="before">
      <p class="coquille__menu-nom" aria-hidden="true">{{ nomAffiche() }}</p>
      <a mat-menu-item routerLink="/mon-compte">Mon compte</a>
      <a mat-menu-item routerLink="/mes-donnees">Mes données</a>
      @if (compteCourant.administrateur()) {
        <a mat-menu-item routerLink="/administration">Administration</a>
      }
      <button mat-menu-item type="button" (click)="deconnecter()">Se déconnecter</button>
    </mat-menu>
  `,
})
export class MenuProfil {
  protected readonly compteCourant = inject(CompteCourant);
  private readonly authentification = inject(Authentification);

  protected readonly nomAffiche = computed(() => this.compteCourant.compte()?.nomAffiche ?? '');
  protected readonly initiale = computed(() =>
    this.nomAffiche().trim().charAt(0).toLocaleUpperCase('fr'),
  );

  protected deconnecter(): void {
    void this.authentification.deconnecter();
  }
}
