import { LiveAnnouncer } from '@angular/cdk/a11y';
import {
  afterNextRender,
  ElementRef,
  inject,
  Injector,
  OutputEmitterRef,
  Signal,
  signal,
  WritableSignal,
} from '@angular/core';
import { Api } from '../../api/api';
import { nePlusVerserImage } from '../../api/fn/images-resource/ne-plus-verser-image';
import { supprimerImage } from '../../api/fn/images-resource/supprimer-image';
import { verserImage } from '../../api/fn/images-resource/verser-image';
import { CarteIdentiteImageDto } from '../../api/models/carte-identite-image-dto';
import { BandeauAnnuler } from '../bandeau-annuler/bandeau-annuler';
import { DialogueConfirmation } from '../dialogue-confirmation/dialogue-confirmation';
import { codeErreur, messageErreur } from '../erreurs/message-erreur';
import {
  CONFIRMATION_NE_PLUS_VERSER,
  estRefusVersement,
  MESSAGE_NE_PLUS_VERSEE,
  phraseVersementIndisponible,
} from '../versement/raisons-versement';
import type { ErreurAffichee } from './carte-identite';
import { VersementImage } from './versement-image';

/** Dialogue de confirmation de « Supprimer l'image », pour son propriétaire (story 3.6). */
export const CONFIRMATION_SUPPRIMER_IMAGE = {
  titre: 'Supprimer cette image ?',
  phrase:
    "Elle sera effacée de vos préparations, où ses mots redeviendront « à illustrer ». Les collègues qui l'utilisent la garderont, marquée « image retirée de la banque ».",
  libelleConfirmer: "Supprimer l'image",
} as const;

/** Refus d'une écriture concurrente (`@Version`) : la Carte a changé ailleurs. */
const CODE_MODIFIEE_ENTRE_TEMPS = 'ressource.modifiee_entre_temps';
/** Refus de « Ne plus verser » une Image que des collègues utilisent, sans confirmation. */
const CODE_VERSEMENT_REUTILISE = 'image.versement.reutilisee';

/** Ce que la Carte d'identité partage avec les actions de son propriétaire. */
export interface HoteActionsProprietaire {
  /** Carte affichée, remplacée par celle que renvoie une action réussie. */
  readonly carte: WritableSignal<CarteIdentiteImageDto | null>;
  /** Vrai pour le propriétaire de l'Image affichée. */
  readonly modifiable: Signal<boolean>;
  /** Bandeau d'erreur du panneau. */
  readonly erreurEnregistrement: WritableSignal<ErreurAffichee | null>;
  /** Section « Verser » de la Carte, pour y rendre le focus. */
  readonly versement: Signal<VersementImage | undefined>;
  readonly panneau: Signal<ElementRef<HTMLElement>>;
  /** Sortie de la Carte qui émet l'Image supprimée. */
  readonly supprimee: OutputEmitterRef<string>;
  /** Numéro de la dernière lecture : la réponse d'une Image remplacée depuis n'écrit rien. */
  lecture(): number;
  /** Vrai une fois le panneau fermé : il n'émet plus rien. */
  detruit(): boolean;
  /** Met `envoi` dans la file des enregistrements de la Carte, puis `fin`, réussi ou non. */
  enfiler(envoi: () => Promise<void>, fin: () => void): void;
  /** Relit la Carte (voir `CarteIdentite.relire`). */
  relire(id: string, numero: number): Promise<CarteIdentiteImageDto | null>;
  /** Passe la Carte à `appliquer`. */
  transmettre(carte: CarteIdentiteImageDto): void;
  /** Bandeau d'erreur ; `reprendre` est l'action de « Réessayer ». */
  afficherErreur(erreur: unknown, reprendre?: () => void): void;
  /** Donne le focus au panneau. */
  focus(): void;
}

/**
 * Actions du propriétaire de la Carte d'identité : « Verser dans la banque de l'école » (story 3.2), « Ne plus verser »
 * et son « Annuler » (story 3.5), « Supprimer l'image » (story 3.6). Chaque envoi part dans la file des
 * enregistrements de la Carte ; une réponse arrivée après une autre lecture n'écrit rien dans le panneau. À créer dans
 * un contexte d'injection.
 */
export class ActionsProprietaire {
  /** Vrai pendant l'envoi du versement de l'Image affichée, ou de « Ne plus verser ». */
  readonly versementEnCours = signal(false);
  /** Vrai de la confirmation de « Supprimer l'image » à la réponse. */
  readonly suppressionEnCours = signal(false);

  private readonly api = inject(Api);
  private readonly confirmation = inject(DialogueConfirmation);
  private readonly bandeauAnnuler = inject(BandeauAnnuler);
  private readonly injecteur = inject(Injector);
  private readonly annonceur = inject(LiveAnnouncer);

  constructor(private readonly hote: HoteActionsProprietaire) {}

  /** « Verser dans la banque de l'école » : le versement part dans la file des enregistrements. */
  verser(): void {
    const carte = this.hote.carte();
    if (
      carte === null ||
      !this.hote.modifiable() ||
      carte.versabilite !== 'versable' ||
      this.versementEnCours() ||
      this.suppressionEnCours()
    ) {
      return;
    }
    const numero = this.hote.lecture();
    this.versementEnCours.set(true);
    this.hote.enfiler(
      () => this.envoyerVersement(carte.id, numero),
      () => {
        if (numero === this.hote.lecture()) {
          this.versementEnCours.set(false);
        }
      },
    );
  }

  private async envoyerVersement(id: string, numero: number): Promise<void> {
    // Les enregistrements passés avant lui ont pu rendre l'Image non versable : rien n'est envoyé.
    const actuelle = this.hote.carte();
    if (numero !== this.hote.lecture() || actuelle?.id !== id) {
      return;
    }
    if (actuelle.versabilite !== 'versable') {
      this.annoncerRefus(actuelle);
      return;
    }
    let maj: CarteIdentiteImageDto;
    try {
      maj = await this.api.invoke(verserImage, { id });
    } catch (erreur) {
      await this.echecVersement(erreur, id, numero);
      return;
    }
    // La page reçoit la Carte même si le panneau a été fermé ou remplacé entre-temps.
    this.hote.transmettre(maj);
    if (numero !== this.hote.lecture()) {
      return;
    }
    this.hote.carte.set(maj);
    this.versementEnCours.set(false);
    if (this.hote.erreurEnregistrement()?.reprendre !== undefined) {
      this.hote.erreurEnregistrement.set(null);
    }
    // Le bouton disparaît : le focus passe au message de partage.
    afterNextRender(() => this.hote.versement()?.focusMessage(), { injector: this.injecteur });
  }

  /**
   * « Ne plus verser » : l'envoi part dans la file des enregistrements, sans confirmation d'abord ; `confirme` est
   * vrai pour « Réessayer » après l'échec d'un envoi déjà confirmé.
   */
  nePlusVerser(confirme = false): void {
    const carte = this.hote.carte();
    if (
      carte === null ||
      !this.hote.modifiable() ||
      carte.etat !== 'versee' ||
      this.versementEnCours() ||
      this.suppressionEnCours()
    ) {
      return;
    }
    const numero = this.hote.lecture();
    this.versementEnCours.set(true);
    this.hote.enfiler(
      () => this.envoyerNePlusVerser(carte.id, numero, confirme),
      () => {
        if (numero === this.hote.lecture()) {
          this.versementEnCours.set(false);
        }
      },
    );
  }

  /**
   * Envoie « Ne plus verser » ; sans confirmation, un refus `409 image.versement.reutilisee` demande la confirmation
   * puis renvoie avec `confirme=true`. Réussi sans confirmation, le Bandeau « Annuler » propose de verser à nouveau.
   */
  private async envoyerNePlusVerser(id: string, numero: number, confirme: boolean): Promise<void> {
    const actuelle = this.hote.carte();
    if (numero !== this.hote.lecture() || actuelle?.id !== id || actuelle.etat !== 'versee') {
      return;
    }
    let maj: CarteIdentiteImageDto;
    try {
      maj = await this.api.invoke(nePlusVerserImage, confirme ? { id, confirme } : { id });
    } catch (erreur) {
      if (confirme || codeErreur(erreur) !== CODE_VERSEMENT_REUTILISE) {
        if (numero === this.hote.lecture()) {
          this.hote.afficherErreur(erreur, () => this.nePlusVerser(confirme));
        }
      } else if (
        numero === this.hote.lecture() &&
        (await this.confirmation.confirmer(CONFIRMATION_NE_PLUS_VERSER))
      ) {
        await this.envoyerNePlusVerser(id, numero, true);
      }
      return;
    }
    // La page reçoit la Carte même si le panneau a été fermé ou remplacé entre-temps.
    this.hote.transmettre(maj);
    if (!confirme) {
      // Pas de DestroyRef : fermer le panneau laisse le Bandeau, dont « Annuler » passe encore par `appliquer`.
      this.bandeauAnnuler.afficher(MESSAGE_NE_PLUS_VERSEE, () =>
        this.annulerNePlusVerser(id, numero),
      );
    }
    if (numero !== this.hote.lecture()) {
      return;
    }
    this.hote.carte.set(maj);
    this.versementEnCours.set(false);
    if (this.hote.erreurEnregistrement()?.reprendre !== undefined) {
      this.hote.erreurEnregistrement.set(null);
    }
    // Le bouton « Ne plus verser » disparaît : le focus passe au bouton « Verser ».
    afterNextRender(
      () => {
        this.hote.versement()?.focusBouton();
        if (!this.hote.panneau().nativeElement.contains(document.activeElement)) {
          this.hote.focus();
        }
      },
      { injector: this.injecteur },
    );
  }

  /**
   * « Supprimer l'image » (story 3.6) : le Dialogue de confirmation d'abord, « Annuler » par défaut, sans requête s'il
   * est refusé ; puis l'envoi, dans la file des enregistrements. Réussie, la suppression est émise par `supprimee`, sans
   * Bandeau « Annuler » ; en échec, un Bandeau d'erreur propose de réessayer.
   */
  async supprimer(): Promise<void> {
    const carte = this.hote.carte();
    if (
      carte === null ||
      !this.hote.modifiable() ||
      this.suppressionEnCours() ||
      this.versementEnCours()
    ) {
      return;
    }
    const numero = this.hote.lecture();
    this.suppressionEnCours.set(true);
    const confirmee = await this.confirmation.confirmer(CONFIRMATION_SUPPRIMER_IMAGE);
    if (!confirmee || numero !== this.hote.lecture()) {
      if (numero === this.hote.lecture()) {
        this.suppressionEnCours.set(false);
      }
      return;
    }
    this.hote.enfiler(
      () => this.envoyerSuppression(carte.id, numero),
      () => {
        if (numero === this.hote.lecture()) {
          this.suppressionEnCours.set(false);
        }
      },
    );
  }

  /** Envoie la suppression ; réussie, l'émet par `supprimee` tant que le panneau est ouvert. */
  private async envoyerSuppression(id: string, numero: number): Promise<void> {
    try {
      await this.api.invoke(supprimerImage, { id });
    } catch (erreur) {
      if (numero === this.hote.lecture()) {
        this.hote.afficherErreur(erreur, () => void this.reessayerSuppression(id, numero));
      }
      return;
    }
    if (!this.hote.detruit()) {
      this.hote.supprimee.emit(id);
    }
  }

  /** « Réessayer » après l'échec d'une suppression déjà confirmée : renvoie sans redemander confirmation. */
  private reessayerSuppression(id: string, numero: number): void {
    if (
      numero !== this.hote.lecture() ||
      this.hote.carte()?.id !== id ||
      this.suppressionEnCours()
    ) {
      return;
    }
    this.hote.erreurEnregistrement.set(null);
    this.suppressionEnCours.set(true);
    this.hote.enfiler(
      () => this.envoyerSuppression(id, numero),
      () => {
        if (numero === this.hote.lecture()) {
          this.suppressionEnCours.set(false);
        }
      },
    );
  }

  /**
   * « Annuler » du Bandeau après « Ne plus verser » : verse l'Image à nouveau, dans la file des enregistrements, comme
   * « Verser ». La Carte renvoyée passe par `appliquer` ; si le panneau montre encore cette Image (lecture `numero`),
   * elle la remplace et le message de partage prend le focus. Un échec suit `echecVersement` ; panneau fermé ou sur
   * une autre Image, il est en outre annoncé aux lecteurs d'écran.
   */
  private annulerNePlusVerser(id: string, numero: number): void {
    const affichee = () => numero === this.hote.lecture() && this.hote.carte()?.id === id;
    if (affichee()) {
      this.versementEnCours.set(true);
    }
    this.hote.enfiler(
      async () => {
        let maj: CarteIdentiteImageDto;
        try {
          maj = await this.api.invoke(verserImage, { id });
        } catch (erreur) {
          if (!affichee()) {
            const code = codeErreur(erreur);
            void this.annonceur.announce(
              estRefusVersement(code)
                ? phraseVersementIndisponible(code, null)
                : messageErreur(erreur),
              'assertive',
            );
          }
          await this.echecVersement(erreur, id, numero);
          return;
        }
        this.hote.transmettre(maj);
        if (!affichee()) {
          return;
        }
        this.hote.carte.set(maj);
        this.versementEnCours.set(false);
        afterNextRender(() => this.hote.versement()?.focusMessage(), { injector: this.injecteur });
      },
      () => {
        if (affichee()) {
          this.versementEnCours.set(false);
        }
      },
    );
  }

  /**
   * Échec du versement. Refus de versabilité (`400`) ou conflit (`409`) : la Carte a changé ailleurs, elle est relue
   * (et passée à `appliquer`, même panneau fermé ou remplacé) ; le refus est annoncé, le conflit affiché dans le
   * Bandeau. Toute autre erreur s'affiche dans le Bandeau, dont « Réessayer » relance le versement.
   */
  private async echecVersement(erreur: unknown, id: string, numero: number): Promise<void> {
    const code = codeErreur(erreur);
    const conflit = code === CODE_MODIFIEE_ENTRE_TEMPS;
    if (!estRefusVersement(code) && !conflit) {
      if (numero === this.hote.lecture()) {
        this.hote.afficherErreur(erreur, () => this.verser());
      }
      return;
    }
    const relue = await this.hote.relire(id, numero);
    if (relue === null) {
      return;
    }
    if (conflit) {
      this.hote.afficherErreur(erreur);
    } else if (estRefusVersement(code) && relue.versabilite === 'versable') {
      // Refus que la Carte relue ne montre pas : la raison reçue va dans le Bandeau.
      this.hote.erreurEnregistrement.set({
        message: phraseVersementIndisponible(code, relue.licence),
        reessayable: false,
      });
    } else {
      this.annoncerRefus(relue);
    }
  }

  /** Annonce poliment la raison qui empêche de verser l'Image. */
  private annoncerRefus(carte: CarteIdentiteImageDto): void {
    const versabilite = carte.versabilite;
    if (estRefusVersement(versabilite)) {
      void this.annonceur.announce(
        phraseVersementIndisponible(versabilite, carte.licence),
        'polite',
      );
    }
  }
}
