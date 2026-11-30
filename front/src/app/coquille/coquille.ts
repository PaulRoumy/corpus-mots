import { BreakpointObserver, Breakpoints } from '@angular/cdk/layout';
import {
  ChangeDetectionStrategy,
  Component,
  effect,
  inject,
  InjectionToken,
  signal,
  viewChild,
  ViewContainerRef,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatSidenavModule } from '@angular/material/sidenav';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { map } from 'rxjs';
import { Authentification } from '../commun/authentification/authentification';
import { CompteCourant } from '../commun/compte-courant';
import {
  MESSAGE_COMPTE_INACTIF,
  MESSAGE_COMPTE_NON_CHARGE,
} from '../commun/erreurs/erreurs-demarrage';
import { LONGUEUR_MAX_MOT } from '../commun/longueur-mot';

/**
 * Chargement à part du Bouton « + » et du Menu de profil : `mat-menu`, la surcouche et le portail du CDK restent hors
 * du paquet de démarrage. Jeton remplaçable par les tests (échec du chargement).
 */
export const CHARGER_MENUS = new InjectionToken<() => Promise<typeof import('./menus')>>(
  'CHARGER_MENUS',
  { providedIn: 'root', factory: () => () => import('./menus') },
);

/**
 * Coquille de l'application (UX-DR-3, 5, 6) : barre supérieure fixe (marque, Champ de recherche, Bouton « + »,
 * Notifications, Menu de profil), navigation des rubriques à gauche, contenu de la page. L'ordre du DOM est
 * l'ordre de lecture, donc de tabulation. Sous 600 px, la navigation se replie derrière le bouton « Rubriques ».
 * Un compte inactif ou introuvable voit une page sans coquille.
 */
@Component({
  selector: 'app-coquille',
  imports: [
    MatButtonModule,
    MatIconModule,
    MatSidenavModule,
    RouterLink,
    RouterLinkActive,
    RouterOutlet,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './coquille.scss',
  template: `
    @switch (compteCourant.etat().statut) {
      @case ('compte') {
        <div class="coquille" [class.coquille--mobile]="mobile()">
          <a class="coquille__evitement" href="#contenu" (click)="allerAuContenu($event)"
            >Aller au contenu</a
          >

          <header class="coquille__barre">
            <div class="coquille__entete-marque">
              <a
                class="coquille__marque"
                routerLink="/preparations"
                aria-label="corpus-mots, accueil"
              >
                corpus<span class="coquille__point">·</span>mots
              </a>
              @if (mobile()) {
                <button
                  matButton
                  type="button"
                  aria-controls="rubriques"
                  [attr.aria-expanded]="navigationOuverte()"
                  (click)="navigation.toggle()"
                >
                  Rubriques
                </button>
              }
            </div>

            <div class="coquille__outils">
              <form class="coquille__recherche" role="search" (submit)="chercher($event, champ)">
                <mat-icon svgIcon="recherche" aria-hidden="true" />
                <label class="cm-visuellement-masque" for="coquille-recherche"
                  >Chercher un mot</label
                >
                <input
                  #champ
                  id="coquille-recherche"
                  type="search"
                  name="mot"
                  [maxLength]="longueurMaxMot"
                  autocomplete="off"
                  placeholder="Chercher un mot"
                />
              </form>

              <span class="coquille__espace"></span>

              <!-- Bouton « + », cloche et Menu de profil : chargés aussitôt, mais à part, pour garder mat-menu, la
                   surcouche et le portail du CDK hors du paquet de démarrage. -->
              <ng-container #emplacementAjouter />
              <ng-container #emplacementNotifications />
              <ng-container #emplacementProfil />
            </div>
          </header>

          <mat-sidenav-container class="coquille__corps">
            <mat-sidenav
              #navigation
              class="coquille__navigation"
              [mode]="mobile() ? 'over' : 'side'"
              [opened]="!mobile()"
              (openedChange)="navigationOuverte.set($event)"
            >
              <nav id="rubriques" class="coquille__rubriques" aria-label="Rubriques">
                @for (rubrique of rubriques; track rubrique.lien) {
                  <a
                    class="coquille__rubrique"
                    [routerLink]="rubrique.lien"
                    routerLinkActive="coquille__rubrique--active"
                    ariaCurrentWhenActive="page"
                    (click)="mobile() && navigation.close()"
                  >
                    <mat-icon [svgIcon]="rubrique.icone" aria-hidden="true" />
                    {{ rubrique.libelle }}
                  </a>
                }
              </nav>
            </mat-sidenav>

            <mat-sidenav-content>
              <main id="contenu" class="coquille__contenu" tabindex="-1">
                <router-outlet />
              </main>
            </mat-sidenav-content>
          </mat-sidenav-container>
        </div>
      }
      @case ('inactif') {
        <main class="coquille__refus">
          <p role="alert">{{ messageInactif }}</p>
          <button matButton="filled" type="button" (click)="deconnecter()">Se déconnecter</button>
        </main>
      }
      @case ('erreur') {
        <main class="coquille__refus">
          <p role="alert">{{ messageNonCharge }}</p>
          <button matButton="filled" type="button" (click)="deconnecter()">Se déconnecter</button>
        </main>
      }
      @case ('chargement') {
        <main class="coquille__refus" aria-busy="true"></main>
      }
    }
  `,
})
export class Coquille {
  protected readonly compteCourant = inject(CompteCourant);
  private readonly authentification = inject(Authentification);
  private readonly router = inject(Router);
  private readonly chargerMenus = inject(CHARGER_MENUS);

  protected readonly messageInactif = MESSAGE_COMPTE_INACTIF;
  protected readonly messageNonCharge = MESSAGE_COMPTE_NON_CHARGE;

  protected readonly rubriques = [
    { lien: '/preparations', libelle: 'Préparations', icone: 'preparation' },
    { lien: '/banque', libelle: 'Banque', icone: 'banque' },
    { lien: '/fiches', libelle: 'Fiches', icone: 'fiche' },
  ] as const;

  /** Téléphone (< 600 px) : navigation repliée. */
  protected readonly mobile = toSignal(
    inject(BreakpointObserver)
      .observe(Breakpoints.XSmall)
      .pipe(map((etat) => etat.matches)),
    { initialValue: false },
  );
  protected readonly navigationOuverte = signal(false);

  protected readonly longueurMaxMot = LONGUEUR_MAX_MOT;

  /** Emplacements du Bouton « + », de la cloche et du Menu de profil, présents une fois le compte chargé. */
  private readonly emplacementAjouter = viewChild('emplacementAjouter', { read: ViewContainerRef });
  private readonly emplacementNotifications = viewChild('emplacementNotifications', {
    read: ViewContainerRef,
  });
  private readonly emplacementProfil = viewChild('emplacementProfil', { read: ViewContainerRef });

  constructor() {
    void this.compteCourant.charger();
    // Menus et cloche chargés à part, pour garder mat-menu, la surcouche et le portail du CDK hors du paquet de
    // démarrage ; en cas d'échec du chargement, pas de menu ni de cloche et l'erreur va au journal du
    // navigateur. Emplacements disparus entre-temps (coquille détruite) : rien n'est créé.
    effect((nettoyer) => {
      const ajouter = this.emplacementAjouter();
      const profil = this.emplacementProfil();
      if (ajouter && profil) {
        let abandonne = false;
        nettoyer(() => (abandonne = true));
        this.chargerMenus()
          .then((module) => {
            if (!abandonne) {
              ajouter.createComponent(module.MenuAjouter);
              profil.createComponent(module.MenuProfil);
            }
          })
          .catch((erreur: unknown) =>
            console.error('Menus de la barre supérieure non chargés', erreur),
          );
      }
    });
    effect((nettoyer) => {
      const emplacement = this.emplacementNotifications();
      if (emplacement) {
        let abandonne = false;
        nettoyer(() => (abandonne = true));
        void import('./notifications').then((module) => {
          if (!abandonne) {
            emplacement.createComponent(module.Notifications);
          }
        });
      }
    });
  }

  /**
   * Entrée dans le Champ de recherche : la Banque en Tout, filtrée sur ce Mot seul (les autres filtres sont
   * abandonnés), puis le champ se vide ; champ vide, rien.
   */
  protected chercher(evenement: Event, champ: HTMLInputElement): void {
    evenement.preventDefault();
    const mot = champ.value.trim();
    if (mot) {
      void this.router.navigate(['/banque'], { queryParams: { provenance: 'tout', mot } }).then(
        (faite) => {
          if (faite !== false) {
            champ.value = '';
          }
        },
        // Navigation rejetée : la saisie reste dans le champ.
        () => undefined,
      );
    }
  }

  /** Lien d'évitement : focus sur le contenu sans changer l'URL (`href="#…"` viserait la racine, à cause de `<base>`). */
  protected allerAuContenu(evenement: Event): void {
    evenement.preventDefault();
    document.getElementById('contenu')?.focus();
  }

  protected deconnecter(): void {
    void this.authentification.deconnecter();
  }
}
