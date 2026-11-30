import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Component } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MATERIAL_ANIMATIONS } from '@angular/material/core';
import { provideRouter, Router } from '@angular/router';
import { Subscription } from 'rxjs';
import { NotificationDto } from '../api/models/notification-dto';
import { bandeauLotInterceptor } from '../commun/bandeau-annuler/bandeau-lot-interceptor';
import { ecrituresApi, HORS_GESTE } from '../commun/bandeau-annuler/geste-suivant';
import { provideIcones } from '../commun/icones';
import { Notifications } from './notifications';

@Component({ template: '' })
class PageVide {}

/** Année en cours : la date d'une Notification de cette année s'affiche sans l'année. */
const ANNEE = new Date().getFullYear();

const NON_LUE: NotificationDto = {
  id: '0190f0a0-0000-7000-8000-0000000f0001',
  type: 'image_retiree',
  imageId: '0190f0a0-0000-7000-8000-0000000c0001',
  motForme: 'chat',
  sensLibelle: 'animal',
  creeLe: `${ANNEE}-11-27T09:00:00Z`,
  lueLe: null,
};
const LUE: NotificationDto = {
  id: '0190f0a0-0000-7000-8000-0000000f0002',
  type: 'image_retiree',
  imageId: '0190f0a0-0000-7000-8000-0000000c0002',
  motForme: 'toupie',
  sensLibelle: 'à compléter',
  creeLe: `${ANNEE}-11-20T09:00:00Z`,
  lueLe: `${ANNEE}-11-21T09:00:00Z`,
};

describe('Notifications (cloche, story 3.5)', () => {
  let fixture: ComponentFixture<Notifications>;
  let serveur: HttpTestingController;
  let ecritures: ReturnType<typeof vi.fn<() => void>>;
  let abonnement: Subscription;

  const tour = () => new Promise((fin) => setTimeout(fin));
  const cloche = () =>
    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('button')!;
  const pastille = () =>
    (fixture.nativeElement as HTMLElement).querySelector('.notifications__pastille');
  const panneau = () => document.querySelector<HTMLElement>('.mat-mdc-menu-panel');

  async function creer(reponse: NotificationDto[] | 'erreur'): Promise<void> {
    fixture = TestBed.createComponent(Notifications);
    fixture.detectChanges();
    servir(reponse);
    await tour();
    await fixture.whenStable();
  }

  function servir(reponse: NotificationDto[] | 'erreur'): void {
    const requete = serveur.expectOne('/api/notifications');
    if (reponse === 'erreur') {
      requete.flush(null, { status: 500, statusText: 'Server Error' });
    } else {
      requete.flush(reponse);
    }
  }

  async function ouvrirMenu(): Promise<void> {
    cloche().click();
    await fixture.whenStable();
  }

  beforeEach(async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: 'preparations', component: PageVide },
          { path: 'banque', component: PageVide },
        ]),
        provideHttpClient(withInterceptors([bandeauLotInterceptor])),
        provideHttpClientTesting(),
        provideIcones(),
        { provide: MATERIAL_ANIMATIONS, useValue: { animationsDisabled: true } },
      ],
    });
    serveur = TestBed.inject(HttpTestingController);
    ecritures = vi.fn<() => void>();
    abonnement = ecrituresApi.subscribe(() => ecritures());
    await TestBed.inject(Router).navigateByUrl('/preparations');
  });

  afterEach(() => {
    abonnement.unsubscribe();
    serveur.verify();
    document.querySelectorAll('.cdk-overlay-container').forEach((surcouche) => surcouche.remove());
  });

  it('une non lue : pastille ; l’ouverture la marque lue hors geste, retire la pastille et la garde en gras', async () => {
    await creer([NON_LUE, LUE]);

    expect(pastille()).not.toBeNull();
    expect(cloche().getAttribute('aria-label')).toBe('Notifications, 1 non lue');

    await ouvrirMenu();
    const requete = serveur.expectOne('/api/notifications/lues');
    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({ ids: [NON_LUE.id] });
    expect(requete.request.context.get(HORS_GESTE)).toBe(true);
    requete.flush(null, { status: 204, statusText: 'No Content' });
    await fixture.whenStable();

    expect(pastille()).toBeNull();
    expect(cloche().getAttribute('aria-label')).toBe('Notifications');
    const entrees = [...panneau()!.querySelectorAll('.notifications__entree')];
    expect(entrees).toHaveLength(2);
    expect(entrees[0].classList).toContain('notifications__entree--non-lue');
    expect(entrees[0].querySelector('.notifications__point')).not.toBeNull();
    expect(entrees[0].querySelector('.notifications__message')?.textContent?.trim()).toBe(
      "L'image de « chat » (animal) n'est plus dans la banque. Vos préparations l'affichent « image retirée de la banque ».",
    );
    expect(entrees[0].querySelector('.notifications__date')?.textContent?.trim()).toBe(
      '27 novembre',
    );
    expect(entrees[1].classList).not.toContain('notifications__entree--non-lue');
    // Le Sens « à compléter » est omis.
    expect(entrees[1].querySelector('.notifications__message')?.textContent?.trim()).toBe(
      "L'image de « toupie » n'est plus dans la banque. Vos préparations l'affichent « image retirée de la banque ».",
    );
  });

  it('une image supprimée par sa propriétaire a son propre texte, Sens « à compléter » omis (story 3.6)', async () => {
    await creer([
      {
        ...LUE,
        id: '0190f0a0-0000-7000-8000-0000000f0003',
        type: 'image_supprimee',
        sensLibelle: 'animal',
        motForme: 'chat',
      },
      { ...LUE, type: 'image_supprimee' },
    ]);
    await ouvrirMenu();

    const messages = [...panneau()!.querySelectorAll('.notifications__message')].map((message) =>
      message.textContent?.trim(),
    );
    expect(messages).toEqual([
      "L'image de « chat » (animal) a été supprimée de la banque. Vos préparations la gardent, marquée « image retirée de la banque ».",
      "L'image de « toupie » a été supprimée de la banque. Vos préparations la gardent, marquée « image retirée de la banque ».",
    ]);
  });

  it('marquer lues ne ferme pas le Bandeau « Annuler » d’un geste en lot', async () => {
    await creer([NON_LUE]);
    await ouvrirMenu();
    serveur.expectOne('/api/notifications/lues').flush(null);

    expect(ecritures).not.toHaveBeenCalled();
  });

  it('plusieurs non lues : leur nombre dans le libellé de la cloche', async () => {
    await creer([NON_LUE, { ...NON_LUE, id: '0190f0a0-0000-7000-8000-0000000f0003' }]);

    expect(cloche().getAttribute('aria-label')).toBe('Notifications, 2 non lues');
  });

  it('toutes lues : pas de pastille, pas de requête « lues » à l’ouverture', async () => {
    await creer([LUE]);
    await ouvrirMenu();

    expect(pastille()).toBeNull();
    serveur.expectNone('/api/notifications/lues');
    expect(panneau()!.querySelector('.notifications__entree--non-lue')).toBeNull();
  });

  it('aucune : « Aucune notification », pas de requête « lues »', async () => {
    await creer([]);
    await ouvrirMenu();

    expect(pastille()).toBeNull();
    expect(panneau()?.textContent).toContain('Aucune notification');
    serveur.expectNone('/api/notifications/lues');
  });

  it('échec du chargement : message d’erreur dans le menu', async () => {
    await creer('erreur');
    await ouvrirMenu();

    expect(panneau()?.textContent).toContain("Les notifications n'ont pas pu être chargées.");
  });

  it('chargement en cours : « Chargement des notifications… », pas de requête « lues »', async () => {
    fixture = TestBed.createComponent(Notifications);
    fixture.detectChanges();
    await ouvrirMenu();

    expect(panneau()?.textContent).toContain('Chargement des notifications…');
    expect(panneau()?.textContent).not.toContain('Aucune notification');
    servir([]);
    await tour();
    serveur.expectNone('/api/notifications/lues');
  });

  it('rechargement en échec : l’ouverture ne marque pas lues les anciennes non lues', async () => {
    await creer([NON_LUE]);
    await TestBed.inject(Router).navigateByUrl('/banque');
    servir('erreur');
    await tour();
    await fixture.whenStable();
    await ouvrirMenu();

    expect(panneau()?.textContent).toContain("Les notifications n'ont pas pu être chargées.");
    serveur.expectNone('/api/notifications/lues');
  });

  it('un chargement en cours à l’ouverture ne ramène pas la pastille', async () => {
    await creer([NON_LUE]);
    await TestBed.inject(Router).navigateByUrl('/banque');
    await ouvrirMenu();
    serveur.expectOne('/api/notifications/lues').flush(null);

    servir([NON_LUE]);
    await tour();
    await fixture.whenStable();

    expect(pastille()).toBeNull();
  });

  it('réponses dans le désordre : la plus ancienne est ignorée', async () => {
    fixture = TestBed.createComponent(Notifications);
    fixture.detectChanges();
    await TestBed.inject(Router).navigateByUrl('/banque');
    const [ancienne, recente] = serveur.match('/api/notifications');

    recente.flush([NON_LUE]);
    await tour();
    ancienne.flush([]);
    await tour();
    await fixture.whenStable();

    expect(pastille()).not.toBeNull();
  });

  it('une Notification d’une autre année porte son année', async () => {
    await creer([{ ...LUE, creeLe: `${ANNEE - 1}-11-27T09:00:00Z` }]);
    await ouvrirMenu();

    expect(panneau()!.querySelector('.notifications__date')?.textContent?.trim()).toBe(
      `27 novembre ${ANNEE - 1}`,
    );
  });

  it('rechargées à chaque changement de rubrique, pas sur un changement de paramètres', async () => {
    await creer([]);
    const router = TestBed.inject(Router);

    await router.navigateByUrl('/preparations?page=2');
    serveur.expectNone('/api/notifications');

    await router.navigateByUrl('/banque');
    servir([NON_LUE]);
    await tour();
    await fixture.whenStable();

    expect(pastille()).not.toBeNull();
  });

  it('la distinction des non lues tombe à la fermeture du menu', async () => {
    await creer([NON_LUE]);
    await ouvrirMenu();
    serveur.expectOne('/api/notifications/lues').flush(null);

    const echap = new KeyboardEvent('keydown', { key: 'Escape', bubbles: true });
    Object.defineProperty(echap, 'keyCode', { get: () => 27 });
    panneau()!.dispatchEvent(echap);
    await tour();
    await fixture.whenStable();
    await ouvrirMenu();

    expect(panneau()!.querySelector('.notifications__entree--non-lue')).toBeNull();
    serveur.expectNone('/api/notifications/lues');
  });
});
