import { LiveAnnouncer } from '@angular/cdk/a11y';
import { DOCUMENT } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { RouterLink } from '@angular/router';
import { Api, ApiFnRequired } from '../../api/api';
import { apercuFiche } from '../../api/fn/fiches-resource/apercu-fiche';
import { exporterFichePowerPoint } from '../../api/fn/fiches-resource/exporter-fiche-power-point';
import { exporterFicheWord } from '../../api/fn/fiches-resource/exporter-fiche-word';
import { ApercuFicheResultatDto } from '../../api/models/apercu-fiche-resultat-dto';
import { CarteFicheDto } from '../../api/models/carte-fiche-dto';
import { ExportFicheDto } from '../../api/models/export-fiche-dto';
import { BandeauErreur } from '../../commun/bandeau-erreur/bandeau-erreur';
import { erreurAvecCorpsLu } from '../../commun/erreurs/erreur-blob';
import { erreurPassagere, messageErreur } from '../../commun/erreurs/message-erreur';
import { Squelette } from '../../commun/squelette/squelette';
import { ApercuFiche } from './apercu-fiche';
import { ECRITURES_PAR_DEFAUT, EcritureFiche } from './ecritures-fiche';
import {
  FormatExport,
  ModeleFiche,
  ReglagesFiche,
  SelectionMotFiche,
  TriFiche,
} from './reglages-fiche';

/** Page ouverte sans Préparation (paramètre `preparation` absent). */
export const MESSAGE_PREPARATION_ABSENTE =
  "Aucune préparation n'est indiquée. Ouvrez la génération de fiche depuis une préparation.";

/** Annonce d'un Mot retiré de la Fiche : « « loup » retiré de la fiche. ». */
export function annonceRetrait(forme: string): string {
  return `« ${forme} » retiré de la fiche.`;
}

/** Annonce d'un Mot remis dans la Fiche : « « loup » remis dans la fiche. ». */
export function annonceRetablissement(forme: string): string {
  return `« ${forme} » remis dans la fiche.`;
}

/** Annonce polie d'un export Word réussi. */
export const ANNONCE_EXPORT_WORD = 'Fiche Word téléchargée.';

/** Délai avant de révoquer l'URL du fichier téléchargé : la révoquer aussitôt peut annuler le téléchargement. */
export const DELAI_REVOCATION_URL_EXPORT_MS = 10_000;

/** Nom du fichier Word exporté quand l'en-tête `Content-Disposition` n'en donne pas. */
export const NOM_FICHIER_EXPORT_PAR_DEFAUT = 'fiche.docx';

/** Annonce polie d'un export PowerPoint réussi. */
export const ANNONCE_EXPORT_POWERPOINT = 'Fiche PowerPoint téléchargée.';

/** Nom du fichier PowerPoint exporté quand l'en-tête `Content-Disposition` n'en donne pas. */
export const NOM_FICHIER_POWERPOINT_PAR_DEFAUT = 'fiche.pptx';

/** Fonction générée d'un export, quel qu'en soit le format : les réglages en corps, le fichier en `Blob`. */
type FonctionExport = ApiFnRequired<{ body: ExportFicheDto }, Blob>;

/** Ce qui distingue un format d'export : la fonction générée, le nom de fichier par défaut et l'annonce du succès. */
const EXPORTS: Readonly<
  Record<FormatExport, { fonction: FonctionExport; nomParDefaut: string; annonce: string }>
> = {
  word: {
    fonction: exporterFicheWord,
    nomParDefaut: NOM_FICHIER_EXPORT_PAR_DEFAUT,
    annonce: ANNONCE_EXPORT_WORD,
  },
  powerpoint: {
    fonction: exporterFichePowerPoint,
    nomParDefaut: NOM_FICHIER_POWERPOINT_PAR_DEFAUT,
    annonce: ANNONCE_EXPORT_POWERPOINT,
  },
};

/**
 * Nom de fichier d'un en-tête `Content-Disposition` (RFC 6266) : `filename*=UTF-8''…` décodé (accents compris), sinon
 * `filename`, sinon `defaut`.
 */
export function nomFichierExport(
  contentDisposition: string | null,
  defaut = NOM_FICHIER_EXPORT_PAR_DEFAUT,
): string {
  if (!contentDisposition) {
    return defaut;
  }
  const etendu = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(contentDisposition)?.[1]?.trim();
  if (etendu) {
    try {
      const decode = decodeURIComponent(etendu).trim();
      if (decode) {
        return decode;
      }
    } catch {
      // Encodage invalide : on retombe sur `filename`.
    }
  }
  const simple = /filename\s*=\s*(?:"([^"]*)"|([^;]+))/i.exec(contentDisposition);
  return (simple?.[1] ?? simple?.[2])?.trim() || defaut;
}

/** Aperçu reçu, avec le Modèle et le nombre de cartes par page qui l'ont calculé (la grille suit l'Aperçu affiché). */
interface ApercuAffiche {
  resultat: ApercuFicheResultatDto;
  modele: ModeleFiche;
  cartesParPage: number;
}

/** Erreur affichée : message, et « Réessayer » pour une erreur passagère. */
interface ErreurAffichee {
  message: string;
  reessayable: boolean;
}

/** Échec d'un export : son format, que « Réessayer » relance. */
interface ErreurExport extends ErreurAffichee {
  format: FormatExport;
}

/**
 * Génération de Fiche (story 4.1, FR-26, FR-27, UX-DR-33) : ouverte depuis une Préparation
 * (`/fiches/generer?preparation=<id>`), Réglages à gauche et Aperçu à droite. Chaque changement de Modèle (story 4.5),
 * de tri, de cartes par page ou de sélection relance `apercuFiche` ; l'Aperçu précédent reste affiché pendant la
 * requête (`aria-busy`), un squelette au premier chargement. Écritures et article changent les lignes des cartes sans
 * requête. Retraits et rétablissements sont annoncés aussitôt. Le titre et la consigne de la fiche d'activité modifiés
 * ne s'affichent que dans l'Aperçu, sans le relancer : rien n'est enregistré. Le compteur `derniereLecture` écarte les
 * réponses périmées, et la page quittée n'écrit ni n'annonce plus rien.
 *
 * « Exporter en Word » (story 4.3, FR-29) et « Exporter en PowerPoint » (story 4.4) envoient les réglages du clic et
 * téléchargent le .docx ou le .pptx sous le nom du `Content-Disposition`. Un seul export à la fois, tous formats
 * confondus ; un échec ouvre un second Bandeau, celui d'export, dont « Réessayer » relance le format qui a échoué avec
 * les réglages du moment. Export et Aperçu ne se relancent jamais l'un l'autre. Page quittée ou Préparation
 * changée pendant l'export : ni téléchargement, ni annonce, ni Bandeau.
 */
@Component({
  selector: 'app-generation-fiche',
  imports: [ApercuFiche, BandeauErreur, ReglagesFiche, RouterLink, Squelette],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../../commun/page-rubrique.scss', './generation-fiche.scss'],
  template: `
    <div class="page">
      <div class="generation__entete">
        @if (lienPreparation(); as id) {
          <a class="generation__retour" [routerLink]="['/preparations', id]">
            Retour à la préparation
          </a>
        }
        <h1 class="page__titre">Générer une fiche</h1>
      </div>
      @if (erreur(); as affichee) {
        <app-bandeau-erreur
          [message]="affichee.message"
          [reessayable]="affichee.reessayable"
          (reessayer)="charger()"
          (fermer)="fermerErreur()"
        />
      }
      @if (erreurExport(); as affichee) {
        <app-bandeau-erreur
          [message]="affichee.message"
          [reessayable]="affichee.reessayable && exportable()"
          (reessayer)="exporter(affichee.format)"
          (fermer)="erreurExport.set(null)"
        />
      }
      @if (introuvable()) {
        <a class="generation__retour" routerLink="/preparations">Retour aux préparations</a>
      }
      @if (apercu(); as affiche) {
        <div class="generation">
          <app-reglages-fiche
            class="generation__reglages"
            [(titre)]="titre"
            [(consigne)]="consigne"
            [(modele)]="modele"
            [(tri)]="tri"
            [(cartesParPage)]="cartesParPage"
            [(ecritures)]="ecritures"
            [(afficherArticle)]="afficherArticle"
            [mots]="mots()"
            [exportable]="exportable()"
            [exportEnCours]="exportEnCours()"
            (selectionChange)="choisirMot($event)"
            (exporter)="exporter($event)"
          />
          <app-apercu-fiche
            class="generation__apercu"
            [titre]="titre()"
            [consigne]="consigne()"
            [pages]="affiche.resultat.pages"
            [credits]="affiche.resultat.credits"
            [modele]="affiche.modele"
            [cartesParPage]="affiche.cartesParPage"
            [motsExclus]="motsExclus()"
            [ecritures]="ecritures()"
            [afficherArticle]="afficherArticle()"
            [occupe]="chargement()"
            (retirer)="retirer($event)"
          />
        </div>
      } @else if (chargement()) {
        <app-squelette forme="carte" [nombre]="2" />
      }
    </div>
  `,
})
export class GenerationFiche {
  private readonly api = inject(Api);
  private readonly annonceur = inject(LiveAnnouncer);
  private readonly document = inject(DOCUMENT);

  /** Préparation source, du paramètre de requête `preparation`. */
  readonly preparation = input<string>();

  protected readonly titre = signal('');
  /**
   * Consigne de la fiche d'activité (story 4.5) : comme le titre, affichée par l'Aperçu sans le relancer (l'`effect` ne
   * la lit pas), envoyée avec les exports, gardée quand on change de Modèle.
   */
  protected readonly consigne = signal('');
  /** Modèle (story 4.5) : relance l'Aperçu, et part avec les deux exports. */
  protected readonly modele = signal<ModeleFiche>('cartes');
  protected readonly tri = signal<TriFiche>('saisie');
  protected readonly cartesParPage = signal(4);
  /**
   * Écritures et article (story 4.2) : appliqués à l'Aperçu affiché, sans le relancer ; seuls les exports les
   * envoient au back (stories 4.3 et 4.4). Ni l'`effect` ni `charger()` ne les lisent ; « Réessayer » les conserve.
   */
  protected readonly ecritures = signal<readonly EcritureFiche[]>(ECRITURES_PAR_DEFAUT);
  protected readonly afficherArticle = signal(false);
  /** Mots retirés de la Fiche, dans l'ordre des retraits. */
  protected readonly motsExclus = signal<readonly string[]>([]);

  protected readonly apercu = signal<ApercuAffiche | null>(null);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<ErreurAffichee | null>(null);
  /**
   * Préparation absente ou introuvable (404) : lien « Retour aux préparations » à la place de « Retour à la
   * préparation ». Fermer le Bandeau n'y change rien ; seul un Aperçu reçu l'efface.
   */
  protected readonly introuvable = signal(false);
  /** Format de l'export demandé, réponse en attente : boutons indisponibles, progression affichée ; `null` sinon. */
  protected readonly exportEnCours = signal<FormatExport | null>(null);
  /** Échec du dernier export, avec son format : Bandeau d'export, indépendant de celui de l'Aperçu. */
  protected readonly erreurExport = signal<ErreurExport | null>(null);

  /** Préparation du lien « Retour à la préparation » : aucune si elle est absente ou introuvable. */
  protected readonly lienPreparation = computed(() =>
    this.introuvable() ? undefined : this.preparation(),
  );

  /** Mots de la Préparation, cochés selon la sélection courante (avant même la réponse du nouvel Aperçu). */
  protected readonly mots = computed(() => {
    const exclus = new Set(this.motsExclus());
    return (this.apercu()?.resultat.mots ?? []).map((mot) => ({
      ...mot,
      selectionne: !exclus.has(mot.motPreparationId),
    }));
  });

  /** Au moins une carte à exporter : une page reçue, et un Mot encore coché. */
  protected readonly exportable = computed(
    () =>
      (this.apercu()?.resultat.pages.length ?? 0) > 0 && this.mots().some((mot) => mot.selectionne),
  );

  /** Numéro de la dernière lecture lancée : la réponse d'une lecture dépassée n'écrit rien. */
  private derniereLecture = 0;
  /** Le titre n'est prérempli qu'une fois, avec celui du premier Aperçu reçu. */
  private titrePrerempli = false;
  /** Numéro du dernier export lancé, à part de `derniereLecture` : la page quittée l'invalide. */
  private dernierExport = 0;
  private detruite = false;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.detruite = true;
      this.derniereLecture++;
      this.dernierExport++;
    });
    effect(() => {
      this.preparation();
      this.modele();
      this.tri();
      this.cartesParPage();
      this.motsExclus();
      untracked(() => void this.charger());
    });
    // Préparation changée : l'export en cours et le Bandeau d'export concernaient l'ancienne, ils sont abandonnés.
    effect(() => {
      this.preparation();
      untracked(() => {
        this.dernierExport++;
        this.exportEnCours.set(null);
        this.erreurExport.set(null);
      });
    });
  }

  /** Demande l'Aperçu avec les réglages courants (aussi « Réessayer »). */
  async charger(): Promise<void> {
    const preparationId = this.preparation();
    const lecture = ++this.derniereLecture;
    if (!preparationId) {
      this.chargement.set(false);
      this.erreur.set({ message: MESSAGE_PREPARATION_ABSENTE, reessayable: false });
      this.introuvable.set(true);
      return;
    }
    const modele = this.modele();
    const cartesParPage = this.cartesParPage();
    this.chargement.set(true);
    try {
      const resultat = await this.api.invoke(apercuFiche, {
        body: {
          preparationId,
          modele,
          tri: this.tri(),
          cartesParPage,
          motsExclus: [...this.motsExclus()],
        },
      });
      if (lecture !== this.derniereLecture) {
        return;
      }
      if (!this.titrePrerempli) {
        this.titrePrerempli = true;
        this.titre.set(resultat.titre);
      }
      this.apercu.set({ resultat, modele, cartesParPage });
      this.erreur.set(null);
      this.introuvable.set(false);
      this.chargement.set(false);
    } catch (erreur) {
      if (lecture !== this.derniereLecture || this.detruite) {
        return;
      }
      this.chargement.set(false);
      this.erreur.set({
        message: messageErreur(erreur),
        reessayable: erreurPassagere(erreur),
      });
      if (erreur instanceof HttpErrorResponse && erreur.status === 404) {
        this.introuvable.set(true);
      }
    }
  }

  /**
   * « Exporter en Word » ou « Exporter en PowerPoint » (aussi « Réessayer » du Bandeau d'export, avec le format qui a
   * échoué) : réglages lus au moment du clic, un seul export à la fois, tous formats confondus. Le fichier reçu est
   * téléchargé même si un réglage a changé depuis le clic ; il ne l'est pas si la page a été quittée ou la Préparation
   * changée.
   */
  async exporter(format: FormatExport): Promise<void> {
    const preparationId = this.preparation();
    if (this.exportEnCours() !== null || !preparationId || !this.exportable()) {
      return;
    }
    const { fonction, nomParDefaut, annonce } = EXPORTS[format];
    const numero = ++this.dernierExport;
    this.exportEnCours.set(format);
    this.erreurExport.set(null);
    try {
      const reponse = await this.api.invoke$Response(fonction, {
        body: {
          preparationId,
          modele: this.modele(),
          tri: this.tri(),
          cartesParPage: this.cartesParPage(),
          motsExclus: [...this.motsExclus()],
          titre: this.titre(),
          consigne: this.consigne(),
          ecritures: [...this.ecritures()],
          afficherArticle: this.afficherArticle(),
        },
      });
      if (!this.exportToujoursAttendu(numero, preparationId)) {
        return;
      }
      this.telecharger(
        reponse.body,
        nomFichierExport(reponse.headers.get('Content-Disposition'), nomParDefaut),
      );
      this.erreurExport.set(null);
      void this.annonceur.announce(annonce, 'polite');
    } catch (erreur) {
      const lue = await erreurAvecCorpsLu(erreur);
      if (!this.exportToujoursAttendu(numero, preparationId)) {
        return;
      }
      this.erreurExport.set({
        message: messageErreur(lue),
        reessayable: erreurPassagere(lue),
        format,
      });
    } finally {
      if (numero === this.dernierExport) {
        this.exportEnCours.set(null);
      }
    }
  }

  private exportToujoursAttendu(numero: number, preparationId: string): boolean {
    return numero === this.dernierExport && !this.detruite && this.preparation() === preparationId;
  }

  /** Téléchargement par un lien `download` sur une URL de `Blob`, révoquée après `DELAI_REVOCATION_URL_EXPORT_MS`. */
  private telecharger(fichier: Blob, nom: string): void {
    const url = URL.createObjectURL(fichier);
    const lien = this.document.createElement('a');
    lien.href = url;
    lien.download = nom;
    lien.hidden = true;
    this.document.body.appendChild(lien);
    try {
      lien.click();
    } finally {
      lien.remove();
      setTimeout(() => URL.revokeObjectURL(url), DELAI_REVOCATION_URL_EXPORT_MS);
    }
  }

  /**
   * « Fermer » du Bandeau : sans Aperçu reçu (et Préparation trouvée), le Bandeau reste, pour que « Réessayer » demeure
   * la seule issue ; le lien « Retour aux préparations » d'une Préparation introuvable reste après la fermeture.
   */
  protected fermerErreur(): void {
    if (this.apercu() === null && !this.introuvable()) {
      return;
    }
    this.erreur.set(null);
  }

  /** Bouton « Retirer « loup » de la fiche » d'une carte : un Mot déjà retiré ne l'est pas deux fois. */
  protected retirer(carte: CarteFicheDto): void {
    this.choisirMot({ motPreparationId: carte.motPreparationId, selectionne: false }, carte.forme);
  }

  /** Case d'un Mot cochée (rétabli) ou décochée (retiré) : annoncé aussitôt, la case montrant déjà le changement. */
  protected choisirMot(choix: SelectionMotFiche, forme?: string): void {
    const exclus = this.motsExclus();
    const dejaExclu = exclus.includes(choix.motPreparationId);
    if (choix.selectionne !== dejaExclu) {
      return;
    }
    const nom =
      forme ??
      this.apercu()?.resultat.mots.find((mot) => mot.motPreparationId === choix.motPreparationId)
        ?.forme ??
      '';
    this.motsExclus.set(
      choix.selectionne
        ? exclus.filter((id) => id !== choix.motPreparationId)
        : [...exclus, choix.motPreparationId],
    );
    void this.annonceur.announce(
      choix.selectionne ? annonceRetablissement(nom) : annonceRetrait(nom),
      'polite',
    );
  }
}
