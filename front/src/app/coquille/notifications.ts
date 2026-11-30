import { HttpContext } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { NavigationEnd, Router } from '@angular/router';
import { filter } from 'rxjs';
import { Api } from '../api/api';
import { listerNotifications } from '../api/fn/notifications-resource/lister-notifications';
import { marquerNotificationsLues } from '../api/fn/notifications-resource/marquer-notifications-lues';
import { NotificationDto } from '../api/models/notification-dto';
import { HORS_GESTE } from '../commun/bandeau-annuler/geste-suivant';

/** Libellé du Sens par défaut, omis du texte d'une Notification. */
const SENS_A_COMPLETER = 'à compléter';

const FORMAT_DATE = new Intl.DateTimeFormat('fr-FR', { day: 'numeric', month: 'long' });
const FORMAT_DATE_ANNEE = new Intl.DateTimeFormat('fr-FR', {
  day: 'numeric',
  month: 'long',
  year: 'numeric',
});

type EtatNotifications = 'chargement' | 'pret' | 'erreur';

/**
 * Cloche de la barre supérieure (FR-33, UX-DR-7) : Notifications de l'enseignant, chargées au démarrage de la
 * coquille et à chaque changement de rubrique (chemin de l'URL, pas ses paramètres). Pastille `error` tant qu'il y a
 * des non lues. À l'ouverture du menu, les non lues affichées sont marquées lues (la pastille disparaît) mais restent
 * distinguées jusqu'à sa fermeture. Les entrées ne mènent nulle part : l'instantané ne porte aucune Préparation.
 */
@Component({
  selector: 'app-notifications',
  imports: [MatButtonModule, MatIconModule, MatMenuModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './notifications.scss',
  template: `
    <button
      matIconButton
      type="button"
      class="notifications__cloche"
      [attr.aria-label]="libelle()"
      [matMenuTriggerFor]="menuNotifications"
      (menuOpened)="ouvrir()"
      (menuClosed)="fermer()"
    >
      <mat-icon svgIcon="cloche" aria-hidden="true" />
      @if (nombreNonLues() > 0) {
        <span class="notifications__pastille" aria-hidden="true"></span>
      }
    </button>
    <mat-menu #menuNotifications="matMenu" xPosition="before">
      @switch (etat()) {
        @case ('chargement') {
          <button mat-menu-item type="button" disabled>Chargement des notifications…</button>
        }
        @case ('erreur') {
          <button mat-menu-item type="button" disabled>
            Les notifications n'ont pas pu être chargées.
          </button>
        }
        @default {
          @for (notification of notifications(); track notification.id) {
            <div
              mat-menu-item
              class="notifications__entree"
              [class.notifications__entree--non-lue]="distinguees().has(notification.id)"
            >
              @if (distinguees().has(notification.id)) {
                <span class="notifications__point" aria-hidden="true"></span>
                <span class="cm-visuellement-masque">Non lue : </span>
              }
              <span class="notifications__texte">
                <span class="notifications__message">{{ texte(notification) }}</span>
                <span class="notifications__date">{{ date(notification) }}</span>
              </span>
            </div>
          } @empty {
            <button mat-menu-item type="button" disabled>Aucune notification</button>
          }
        }
      }
    </mat-menu>
  `,
})
export class Notifications {
  private readonly api = inject(Api);
  private readonly router = inject(Router);

  protected readonly etat = signal<EtatNotifications>('chargement');
  protected readonly notifications = signal<NotificationDto[]>([]);
  /** Non lues au moment de l'ouverture du menu : distinguées tant qu'il reste ouvert. */
  protected readonly distinguees = signal<ReadonlySet<string>>(new Set());

  protected readonly nombreNonLues = computed(
    () => this.notifications().filter((notification) => !notification.lueLe).length,
  );
  protected readonly libelle = computed(() => {
    const nombre = this.nombreNonLues();
    if (nombre === 0) {
      return 'Notifications';
    }
    return `Notifications, ${nombre} ${nombre === 1 ? 'non lue' : 'non lues'}`;
  });

  private dernierChemin = chemin(this.router.url);
  /** Rang du dernier chargement lancé : une réponse plus ancienne est ignorée. */
  private rangChargement = 0;

  constructor() {
    void this.charger();
    this.router.events
      .pipe(
        filter((evenement): evenement is NavigationEnd => evenement instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe((evenement) => {
        const nouveau = chemin(evenement.urlAfterRedirects);
        if (nouveau !== this.dernierChemin) {
          this.dernierChemin = nouveau;
          void this.charger();
        }
      });
  }

  /**
   * Ouverture du menu : les non lues affichées sont marquées lues, sans fermer le Bandeau « Annuler » d'un geste en
   * lot (`HORS_GESTE`). Sans non lue, ou si la liste affichée n'est pas chargée (chargement, échec), aucune requête.
   */
  protected ouvrir(): void {
    if (this.etat() !== 'pret') {
      this.distinguees.set(new Set());
      return;
    }
    const ids = this.notifications()
      .filter((notification) => !notification.lueLe)
      .map((notification) => notification.id);
    this.distinguees.set(new Set(ids));
    if (ids.length === 0) {
      return;
    }
    // Un chargement en cours, lancé avant ce marquage, rendrait ces Notifications de nouveau non lues : ignoré.
    this.rangChargement++;
    const lueLe = new Date().toISOString();
    this.notifications.update((liste) =>
      liste.map((notification) =>
        ids.includes(notification.id) ? { ...notification, lueLe } : notification,
      ),
    );
    this.api
      .invoke(marquerNotificationsLues, { body: { ids } }, new HttpContext().set(HORS_GESTE, true))
      // Échec : rien à afficher ; le prochain chargement les rendra de nouveau non lues.
      .catch(() => undefined);
  }

  protected fermer(): void {
    this.distinguees.set(new Set());
  }

  /**
   * Texte selon le type : « L'image de « chat » (animal) n'est plus dans la banque. … » (`image_retiree`) ou « … a été
   * supprimée de la banque. … » (`image_supprimee`) ; le Sens « à compléter » est omis.
   */
  protected texte(notification: NotificationDto): string {
    const sens =
      notification.sensLibelle === SENS_A_COMPLETER ? '' : ` (${notification.sensLibelle})`;
    const image = `L'image de « ${notification.motForme} »${sens}`;
    if (notification.type === 'image_supprimee') {
      return (
        `${image} a été supprimée de la banque. ` +
        'Vos préparations la gardent, marquée « image retirée de la banque ».'
      );
    }
    return (
      `${image} n'est plus dans la banque. ` +
      "Vos préparations l'affichent « image retirée de la banque »."
    );
  }

  /** « 27 novembre », avec l'année seulement si elle diffère de l'année en cours (« 27 novembre 2025 »). */
  protected date(notification: NotificationDto): string {
    const date = new Date(notification.creeLe);
    const format =
      date.getFullYear() === new Date().getFullYear() ? FORMAT_DATE : FORMAT_DATE_ANNEE;
    return format.format(date);
  }

  private async charger(): Promise<void> {
    const rang = ++this.rangChargement;
    try {
      const liste = await this.api.invoke(listerNotifications);
      if (rang === this.rangChargement) {
        this.notifications.set(liste);
        this.etat.set('pret');
      }
    } catch {
      if (rang === this.rangChargement) {
        this.etat.set('erreur');
      }
    }
  }
}

/** Chemin de l'URL, sans paramètres ni fragment. */
function chemin(url: string): string {
  return url.split(/[?#]/)[0];
}
