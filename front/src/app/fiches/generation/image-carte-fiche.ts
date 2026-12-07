import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  input,
  linkedSignal,
} from '@angular/core';
import { Api } from '../../api/api';
import { fichierImage } from '../../api/fn/images-resource/fichier-image';
import { FicheImageDto } from '../../api/models/fiche-image-dto';
import { ChargementImage, ImageSecurisee } from '../../commun/image-securisee/image-securisee';

/**
 * Image d'une carte ou d'une case de rangée de Fiche (stories 4.1 et 4.5) : le grand fichier, chargé par l'API, qui ne se
 * recharge que si l'Image change. Si le fichier ne se charge pas, un cadre vide au trait fin, sans légende, à sa place
 * seulement ; chaque Image garde son propre état d'échec. L'élément hôte occupe la place que lui donne la carte.
 */
@Component({
  selector: 'app-image-carte-fiche',
  imports: [ImageSecurisee],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './image-carte-fiche.scss',
  template: `
    @if (!echec()) {
      <img
        class="image-carte-fiche__image"
        [appImageSecurisee]="charger()"
        [alt]="alt()"
        (echec)="echec.set(true)"
      />
    } @else {
      <span class="image-carte-fiche__cadre"></span>
    }
  `,
})
export class ImageCarteFiche {
  private readonly api = inject(Api);

  readonly image = input.required<FicheImageDto>();
  /** Alternative de l'Image : la forme du Mot. */
  readonly alt = input.required<string>();

  /** Image par son seul identifiant : l'image ne se recharge que si elle change. */
  private readonly imageId = computed(() => this.image().id);
  /** Chargement du grand fichier, d'identité stable tant que l'Image ne change pas. */
  protected readonly charger = computed<ChargementImage>(() => {
    const id = this.imageId();
    return () => this.api.invoke(fichierImage, { id, taille: 'grande' });
  });
  /** Vrai si le fichier n'a pas pu être chargé : cadre vide sans légende ; revient à faux quand l'Image change. */
  protected readonly echec = linkedSignal({ source: this.imageId, computation: () => false });
}
