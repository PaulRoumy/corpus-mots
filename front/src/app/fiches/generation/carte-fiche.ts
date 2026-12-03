import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  linkedSignal,
  output,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { Api } from '../../api/api';
import { fichierImage } from '../../api/fn/images-resource/fichier-image';
import { CarteFicheDto } from '../../api/models/carte-fiche-dto';
import { ChargementImage, ImageSecurisee } from '../../commun/image-securisee/image-securisee';

/** Légende du cadre vide d'une Image supprimée ; un Mot « à illustrer » n'en a pas (place pour coller ou dessiner). */
export const LEGENDE_IMAGE_SUPPRIMEE = 'image supprimée';

/**
 * Carte d'une Fiche de cartes (story 4.1, UX-DR-34) : l'Image grande et seule, le Mot dessous, rien d'autre. Sans Image
 * (`a_illustrer`, `image_supprimee`) ou si son fichier ne se charge pas, un cadre vide au trait fin ; seule l'Image
 * supprimée est légendée. Une Image retirée de la Banque s'affiche normalement, sans badge. Le bouton « Retirer « loup »
 * de la fiche », discret, paraît au survol et au focus ; un second clic avant la nouvelle carte n'émet rien.
 */
@Component({
  selector: 'app-carte-fiche',
  imports: [ImageSecurisee, MatButtonModule, MatIconModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './carte-fiche.scss',
  template: `
    <figure class="carte-fiche">
      <div class="carte-fiche__zone">
        @if (chargerImage(); as charger) {
          @if (!echecImage()) {
            <img
              class="carte-fiche__image"
              [appImageSecurisee]="charger"
              [alt]="carte().forme"
              (echec)="echecImage.set(true)"
            />
          } @else {
            <span class="carte-fiche__cadre"></span>
          }
        } @else {
          <span class="carte-fiche__cadre">
            @if (carte().cadreVide === 'image_supprimee') {
              <span class="carte-fiche__legende">{{ legendeImageSupprimee }}</span>
            }
          </span>
        }
      </div>
      <figcaption class="carte-fiche__mot">{{ carte().forme }}</figcaption>
      <button
        matIconButton
        class="carte-fiche__retirer"
        type="button"
        [attr.aria-label]="libelleRetirer()"
        (click)="demanderRetrait()"
      >
        <mat-icon svgIcon="fermer" aria-hidden="true" />
      </button>
    </figure>
  `,
})
export class CarteFiche {
  private readonly api = inject(Api);

  readonly carte = input.required<CarteFicheDto>();
  /** Vrai si le Mot est déjà retiré de la Fiche (la carte reste affichée jusqu'au nouvel Aperçu). */
  readonly retire = input(false);
  /** Le Mot de la carte est à retirer de la Fiche. */
  readonly retirer = output<CarteFicheDto>();

  protected readonly legendeImageSupprimee = LEGENDE_IMAGE_SUPPRIMEE;

  /** Image de la carte, par son seul identifiant : l'image ne se recharge que si elle change. */
  private readonly imageId = computed(() => this.carte().image?.id ?? null);
  /** Chargement du grand fichier, d'identité stable tant que l'Image ne change pas ; `null` pour un cadre vide. */
  protected readonly chargerImage = computed<ChargementImage | null>(() => {
    const id = this.imageId();
    return id === null ? null : () => this.api.invoke(fichierImage, { id, taille: 'grande' });
  });
  /** Vrai si le fichier n'a pas pu être chargé : cadre vide sans légende ; revient à faux quand l'Image change. */
  protected readonly echecImage = linkedSignal({ source: this.imageId, computation: () => false });
  /** Retrait demandé pour ce Mot : le second clic d'un double clic n'émet rien ; un Mot rétabli redevient retirable. */
  private readonly retraitDemande = linkedSignal({
    source: this.retire,
    computation: (retire) => retire,
  });

  protected readonly libelleRetirer = computed(
    () => `Retirer « ${this.carte().forme} » de la fiche`,
  );

  protected demanderRetrait(): void {
    if (this.retraitDemande()) {
      return;
    }
    this.retraitDemande.set(true);
    this.retirer.emit(this.carte());
  }
}
