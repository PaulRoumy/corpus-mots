import {
  ChangeDetectionStrategy,
  Component,
  computed,
  input,
  linkedSignal,
  output,
} from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { CarteFicheDto } from '../../api/models/carte-fiche-dto';
import { FicheImageDto } from '../../api/models/fiche-image-dto';
import { ECRITURES_PAR_DEFAUT, EcritureFiche, texteEcriture } from './ecritures-fiche';
import { ImageCarteFiche } from './image-carte-fiche';

/** Légende du cadre vide d'une Image supprimée ; un Mot « à illustrer » n'en a pas (place pour coller ou dessiner). */
export const LEGENDE_IMAGE_SUPPRIMEE = 'image supprimée';

/** Images au plus dans une rangée de planche de catégorisation, comme le .docx et le .pptx. */
export const IMAGES_PAR_RANGEE_PLANCHE = 4;

/**
 * Disposition d'une carte : en carte (Image au-dessus, Mot dessous), en ligne de liste illustrée ou en rangée de planche
 * de catégorisation (story 4.5).
 */
export type DispositionCarte = 'carte' | 'ligne' | 'rangee';

/** Ligne de texte d'une carte : son Écriture (qui fixe la police) et son texte. */
interface LigneCarte {
  ecriture: EcritureFiche;
  texte: string;
}

/**
 * Carte d'une Fiche de cartes (story 4.1, UX-DR-34) : l'Image grande et seule, le Mot dessous, rien d'autre. Une ligne
 * par Écriture cochée (story 4.2), dans l'ordre capitales, script, cursive, Arial, l'article devant si demandé ; aucune
 * ligne avec « Sans texte ». Sans Image (`a_illustrer`, `image_supprimee`) ou si son fichier ne se charge pas, un
 * cadre vide au trait fin ; seule l'Image supprimée est légendée. Une Image retirée de la Banque s'affiche normalement,
 * sans badge. Le bouton « Retirer « loup » de la fiche », discret, paraît au survol et au focus ; un second clic avant
 * la nouvelle carte n'émet rien.
 * En `disposition` « ligne » (liste illustrée, story 4.5), la carte passe en rangée : la zone de l'Image, carrée et de
 * la hauteur de la ligne, dans une colonne de 30 % à gauche ; les Écritures à droite, alignées à gauche, réduites selon
 * leur nombre (classe `carte-fiche--lignes-<n>`) pour tenir dans la ligne, comme le .docx ; « Retirer » sur l'Image.
 * Le reste ne change pas.
 * En `disposition` « rangee » (planche de catégorisation, story 4.5) : d'abord le Mot dans ses Écritures, dans une
 * colonne de 25 % alignée à gauche, puis l'Image liée et les `autresImages`, 4 au plus, chacune dans sa case carrée, sans
 * texte dessous. Le cadre vide habituel (légendé s'il y a lieu) ne paraît que si la rangée n'a aucune Image : une
 * rangée `image_supprimee` qui porte des `autresImages` les montre, sans cadre ni légende « image supprimée ». Un fichier
 * illisible devient un cadre vide sans légende, dans sa seule case. « Retirer » se place au coin de la première case.
 */
@Component({
  selector: 'app-carte-fiche',
  imports: [ImageCarteFiche, MatButtonModule, MatIconModule, NgTemplateOutlet],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './carte-fiche.scss',
  template: `
    <figure
      class="carte-fiche"
      [class.carte-fiche--ligne]="disposition() === 'ligne'"
      [class.carte-fiche--rangee]="disposition() === 'rangee'"
      [class]="'carte-fiche--lignes-' + lignes().length"
    >
      @if (disposition() === 'rangee') {
        @if (lignes().length > 0) {
          <ng-container [ngTemplateOutlet]="mot" />
        }
        <div class="carte-fiche__cases">
          @for (image of imagesRangee(); track image.id) {
            <app-image-carte-fiche
              class="carte-fiche__case"
              [image]="image"
              [alt]="carte().forme"
            />
          } @empty {
            <span class="carte-fiche__case">
              <ng-container [ngTemplateOutlet]="cadreVide" />
            </span>
          }
        </div>
      } @else {
        <div class="carte-fiche__zone">
          @if (carte().image; as image) {
            <app-image-carte-fiche
              class="carte-fiche__image"
              [image]="image"
              [alt]="carte().forme"
            />
          } @else {
            <ng-container [ngTemplateOutlet]="cadreVide" />
          }
        </div>
        @if (lignes().length > 0) {
          <ng-container [ngTemplateOutlet]="mot" />
        }
      }
      <ng-template #cadreVide>
        <span class="carte-fiche__cadre">
          @if (carte().cadreVide === 'image_supprimee') {
            <span class="carte-fiche__legende">{{ legendeImageSupprimee }}</span>
          }
        </span>
      </ng-template>
      <ng-template #mot>
        <figcaption class="carte-fiche__mot">
          @for (ligne of lignes(); track ligne.ecriture) {
            <span class="carte-fiche__ligne" [class]="'carte-fiche__ligne--' + ligne.ecriture">{{
              ligne.texte
            }}</span
            >&ngsp;
          }
        </figcaption>
      </ng-template>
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
  readonly carte = input.required<CarteFicheDto>();
  /** Vrai si le Mot est déjà retiré de la Fiche (la carte reste affichée jusqu'au nouvel Aperçu). */
  readonly retire = input(false);
  /** Écritures cochées, dans l'ordre fixe ; `[]` pour « Sans texte ». */
  readonly ecritures = input<readonly EcritureFiche[]>(ECRITURES_PAR_DEFAUT);
  /** « Afficher l'article » : l'article connu du Mot précède la forme. */
  readonly afficherArticle = input(false);
  /** `carte` (Modèle « cartes »), `ligne` (« liste illustrée ») ou `rangee` (« planche de catégorisation »). */
  readonly disposition = input<DispositionCarte>('carte');
  /** Le Mot de la carte est à retirer de la Fiche. */
  readonly retirer = output<CarteFicheDto>();

  protected readonly legendeImageSupprimee = LEGENDE_IMAGE_SUPPRIMEE;

  /** Lignes sous l'Image : une par Écriture cochée. */
  protected readonly lignes = computed<LigneCarte[]>(() => {
    const { forme, article } = this.carte();
    const afficherArticle = this.afficherArticle();
    return this.ecritures().map((ecriture) => ({
      ecriture,
      texte: texteEcriture(forme, article, ecriture, afficherArticle),
    }));
  });

  /**
   * Images d'une rangée de planche : l'Image liée, s'il y en a une, puis les autres, chacune une seule fois (un id
   * répété est ignoré, la première occurrence gardée), 4 au plus.
   */
  protected readonly imagesRangee = computed<FicheImageDto[]>(() => {
    const { image, autresImages } = this.carte();
    const vues = new Set<string>();
    return [...(image ? [image] : []), ...autresImages]
      .filter((candidate) => !vues.has(candidate.id) && vues.add(candidate.id))
      .slice(0, IMAGES_PAR_RANGEE_PLANCHE);
  });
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
