import { TestBed } from '@angular/core/testing';
import { provideIcones } from '../icones';
import { LIBELLE_IMAGE_RETIREE } from '../versement/raisons-versement';
import { BadgeEtat, EtatBadge } from './badge-etat';

describe('BadgeEtat', () => {
  async function rendre(etat: EtatBadge): Promise<HTMLElement> {
    TestBed.configureTestingModule({ providers: [provideIcones()] });
    const fixture = TestBed.createComponent(BadgeEtat);
    fixture.componentRef.setInput('etat', etat);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it.each([
    ['versee', 'coche', 'versée'],
    ['retiree', 'alerte', LIBELLE_IMAGE_RETIREE],
    ['a-illustrer', 'crayon', 'à illustrer'],
  ] as const)(
    '%s : icône « %s » masquée aux lecteurs d’écran et libellé « %s », jamais la couleur seule',
    async (etat, icone, libelle) => {
      const racine = await rendre(etat);
      const badge = racine.querySelector('.badge-etat')!;

      expect(badge.classList).toContain(`badge-etat--${etat}`);
      expect(
        badge.querySelector(`mat-icon[data-mat-icon-name="${icone}"]`)?.getAttribute('aria-hidden'),
      ).toBe('true');
      expect(badge.textContent?.trim()).toBe(libelle);
    },
  );
});
