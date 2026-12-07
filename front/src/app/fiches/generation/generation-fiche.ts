import { LiveAnnouncer } from '@angular/cdk/a11y';
import { DOCUMENT } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  afterNextRender,
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  effect,
  ElementRef,
  inject,
  Injector,
  input,
  signal,
  untracked,
  viewChild,
  WritableSignal,
} from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { ActivatedRoute, convertToParamMap, Params, Router, RouterLink } from '@angular/router';
import { Api, ApiFnRequired } from '../../api/api';
import { apercuFiche } from '../../api/fn/fiches-resource/apercu-fiche';
import { exporterFichePowerPoint } from '../../api/fn/fiches-resource/exporter-fiche-power-point';
import { exporterFicheWord } from '../../api/fn/fiches-resource/exporter-fiche-word';
import { historiqueFiches } from '../../api/fn/fiches-resource/historique-fiches';
import { ApercuFicheResultatDto } from '../../api/models/apercu-fiche-resultat-dto';
import { CarteFicheDto } from '../../api/models/carte-fiche-dto';
import { ExportFicheDto } from '../../api/models/export-fiche-dto';
import { FicheHistoriqueDto } from '../../api/models/fiche-historique-dto';
import { SourceFicheDto } from '../../api/models/source-fiche-dto';
import { FiltresFicheDto } from '../../api/models/filtres-fiche-dto';
import {
  INDICATION_FICHE_TROP_GRANDE,
  NOMBRE_MAX_IMAGES_FICHE,
  PROVENANCES,
  Provenance,
} from '../../banque/banque';
import { ChangementFiltres, FiltresBanque, filtresDeLUrl } from '../../banque/filtres-banque';
import { BandeauErreur } from '../../commun/bandeau-erreur/bandeau-erreur';
import { erreurAvecCorpsLu } from '../../commun/erreurs/erreur-blob';
import { erreurPassagere, messageErreur } from '../../commun/erreurs/message-erreur';
import { Squelette } from '../../commun/squelette/squelette';
import { ApercuFiche } from './apercu-fiche';
import { ECRITURES_PAR_DEFAUT, EcritureFiche, ORDRE_ECRITURES } from './ecritures-fiche';
import {
  CHOIX_CARTES_PAR_PAGE,
  CHOIX_MODELE,
  CHOIX_TRI,
  CLES_FILTRES_FICHE,
  FormatExport,
  ModeleFiche,
  ReglagesFiche,
  SelectionMotFiche,
  TriFiche,
} from './reglages-fiche';

/** Page ouverte sans source (ni `preparation`, ni `source=thematique`, ni identifiant valide dans `images`). */
export const MESSAGE_SOURCE_ABSENTE =
  "Aucune source n'est indiquée. Ouvrez la génération de fiche depuis une préparation, depuis « Fiche thématique » dans les fiches ou depuis une sélection de la Banque.";

/** Valeur du paramètre `source` qui ouvre une Fiche thématique (story 4.6). */
export const SOURCE_THEMATIQUE = 'thematique';

/** Provenance d'une Fiche thématique quand l'adresse n'en donne pas (ou une inconnue) : « Tout ». */
export const PROVENANCE_FICHE_PAR_DEFAUT: Provenance = 'tout';

/**
 * Source d'une Fiche, une seule à la fois (story 4.6) : une Préparation, les filtres d'une Fiche thématique ou une
 * sélection d'Images de la Banque, dans l'ordre affiché.
 */
export type SourceFiche =
  | { readonly preparationId: string }
  | { readonly filtres: FiltresFicheDto }
  | { readonly imageIds: readonly string[] };

/** Identifiant sous la forme canonique qu'exige le back (8-4-4-4-12 chiffres hexadécimaux). */
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Provenance lue dans l'adresse : absente ou inconnue, « Tout ». */
export function provenanceFicheDeLUrl(valeur: string | undefined): Provenance {
  return (
    PROVENANCES.find((provenance) => provenance.valeur === valeur)?.valeur ??
    PROVENANCE_FICHE_PAR_DEFAUT
  );
}

/**
 * Identifiants du paramètre `images` (`a,b,c`), dans l'ordre : mal formés écartés, en minuscules, chacun une fois.
 */
export function imagesDeLUrl(valeur: string | undefined): string[] {
  const ids = (valeur ?? '')
    .split(',')
    .map((id) => id.trim().toLowerCase())
    .filter((id) => UUID.test(id));
  return [...new Set(ids)];
}

/** Partie « source » du corps d'un Aperçu ou d'un export : exactement une clé parmi les trois. */
function corpsSource(
  source: SourceFiche,
): Pick<ExportFicheDto, 'preparationId' | 'filtres' | 'imageIds'> {
  if ('preparationId' in source) {
    return { preparationId: source.preparationId };
  }
  if ('filtres' in source) {
    return { filtres: { ...source.filtres } };
  }
  return { imageIds: [...source.imageIds] };
}

/** Deux sources identiques, champ par champ : les mêmes filtres ne relancent pas l'Aperçu. */
function memeSource(a: SourceFiche | null, b: SourceFiche | null): boolean {
  if (a === null || b === null) {
    return a === b;
  }
  if ('preparationId' in a) {
    return 'preparationId' in b && a.preparationId === b.preparationId;
  }
  if ('filtres' in a) {
    return (
      'filtres' in b &&
      a.filtres.provenance === b.filtres.provenance &&
      (a.filtres.section ?? null) === (b.filtres.section ?? null) &&
      (a.filtres.themeId ?? null) === (b.filtres.themeId ?? null) &&
      (a.filtres.categorie ?? null) === (b.filtres.categorie ?? null)
    );
  }
  return (
    'imageIds' in b &&
    a.imageIds.length === b.imageIds.length &&
    a.imageIds.every((id, index) => id === b.imageIds[index])
  );
}

/** Source d'une Fiche de l'historique, sous la forme de la Génération ; `null` si elle est incomplète. */
function sourceHistorique(source: SourceFicheDto): SourceFiche | null {
  if (source.type === 'preparation') {
    return source.preparationId ? { preparationId: source.preparationId } : null;
  }
  if (source.type === 'selection') {
    return source.imageIds ? { imageIds: source.imageIds.map((id) => id.toLowerCase()) } : null;
  }
  return source.filtres ? { filtres: source.filtres } : null;
}

/**
 * Titre refait tenu pour saisi : celui d'une Fiche thématique s'il diffère du libellé de la source (le nom du Thème,
 * qui est le titre prérempli) ; celui d'une Préparation ou d'une sélection s'il n'est pas vide (le titre prérempli d'une
 * Préparation est celui de l'Album, pas le nom de la Préparation que porte le libellé).
 */
function titreRefaitSaisi(fiche: FicheHistoriqueDto): boolean {
  return fiche.source.type === 'filtres'
    ? fiche.titre !== (fiche.source.libelle ?? '')
    : fiche.titre !== '';
}

/** Genre d'une source : un changement de genre repart d'un titre prérempli. */
function genreSource(
  source: SourceFiche | null,
): 'preparation' | 'thematique' | 'selection' | null {
  if (source === null) {
    return null;
  }
  return 'preparationId' in source
    ? 'preparation'
    : 'filtres' in source
      ? 'thematique'
      : 'selection';
}

/** Lien de retour de l'en-tête, selon la source. */
interface LienRetour {
  lien: readonly string[];
  libelle: string;
}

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
 *
 * Sources (story 4.6, FR-26, UJ-4) : une seule, déduite de l'adresse, dans cet ordre : `preparation`, puis
 * `source=thematique` (Fiche thématique), puis `images=<id>,<id>…` (sélection de la Banque, dans l'ordre affiché).
 * Sans aucune, le message de source absente. La Fiche thématique porte sa provenance (« Tout » par défaut) et ses
 * filtres Section, Thème et catégorie dans l'adresse (`provenance`, `section`, `themeId`, `categorie`) : les Réglages
 * les changent par une navigation qui remplace l'entrée d'historique, et chaque changement relance l'Aperçu. Sans
 * résultat, l'État vide de l'Aperçu propose « Effacer les filtres » (la provenance reste). Le titre est prérempli par
 * chaque Aperçu tant que l'enseignant ne l'a pas modifié. En planche, retirer la rangée d'une Fiche thématique ou d'une
 * sélection exclut toutes ses Images. Lien de retour : « Retour à la préparation », « Retour aux fiches » ou « Retour à
 * la Banque ».
 *
 * Historique (story 4.7, FR-29) : à l'ouverture, une lecture de `historiqueFiches` pose les réglages de départ avant le
 * premier Aperçu. « Refaire » (`fiche=<id>`) reprend tous les réglages de cette Fiche, titre et consigne compris ; une
 * nouvelle Fiche reprend Modèle, Écritures, article, tri et cartes par page de la plus récente.
 */
@Component({
  selector: 'app-generation-fiche',
  imports: [ApercuFiche, BandeauErreur, MatButtonModule, ReglagesFiche, RouterLink, Squelette],
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrls: ['../../commun/page-rubrique.scss', './generation-fiche.scss'],
  template: `
    <div class="page">
      <div class="generation__entete">
        @if (lienRetour(); as retour) {
          <a class="generation__retour" [routerLink]="retour.lien">{{ retour.libelle }}</a>
        }
        <h1 #titrePage class="page__titre" tabindex="-1">Générer une fiche</h1>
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
            [titre]="titre()"
            (titreChange)="saisirTitre($event)"
            [consigne]="consigne()"
            (consigneChange)="regler(consigne, $event)"
            [modele]="modele()"
            (modeleChange)="regler(modele, $event)"
            [tri]="tri()"
            (triChange)="regler(tri, $event)"
            [cartesParPage]="cartesParPage()"
            (cartesParPageChange)="regler(cartesParPage, $event)"
            [ecritures]="ecritures()"
            (ecrituresChange)="regler(ecritures, $event)"
            [afficherArticle]="afficherArticle()"
            (afficherArticleChange)="regler(afficherArticle, $event)"
            [mots]="mots()"
            [exportable]="exportable()"
            [exportEnCours]="exportEnCours()"
            [filtres]="filtresBarre()"
            [provenance]="provenanceFiltre()"
            [tronquee]="affiche.resultat.tronquee"
            (selectionChange)="choisirMot($event)"
            (exporter)="exporter($event)"
            (provenanceChange)="choisirProvenance($event)"
            (changerFiltres)="changerFiltres($event)"
            (effacerFiltres)="effacerFiltres()"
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
          >
            @if (filtresEffacables()) {
              <button
                apercuActionVide
                matButton="tonal"
                type="button"
                (click)="effacerFiltres(true)"
              >
                Effacer les filtres
              </button>
            }
          </app-apercu-fiche>
        </div>
      } @else if (chargement() || !reglagesPrets()) {
        <app-squelette forme="carte" [nombre]="2" />
      }
    </div>
  `,
})
export class GenerationFiche {
  private readonly api = inject(Api);
  private readonly annonceur = inject(LiveAnnouncer);
  private readonly document = inject(DOCUMENT);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly injecteur = inject(Injector);
  private readonly titrePage = viewChild.required<ElementRef<HTMLElement>>('titrePage');

  /** Préparation source, du paramètre de requête `preparation`. */
  readonly preparation = input<string>();
  /** `thematique` pour une Fiche thématique (story 4.6). */
  readonly source = input<string>();
  /** Provenance d'une Fiche thématique : `mes-mots`, `banque` ou `tout` (par défaut). */
  readonly provenance = input<string>();
  /** Filtres d'une Fiche thématique, valeurs invalides écartées comme dans la Banque. */
  readonly section = input<string>();
  readonly themeId = input<string>();
  readonly categorie = input<string>();
  /** Sélection de la Banque : identifiants d'Images séparés par des virgules, dans l'ordre affiché. */
  readonly images = input<string>();
  /** Fiche de l'historique refaite (story 4.7) : ses réglages sont appliqués avant le premier Aperçu. */
  readonly fiche = input<string>();

  /** Provenance de la Fiche thématique, lue dans l'adresse. */
  protected readonly provenanceFiltre = computed(() => provenanceFicheDeLUrl(this.provenance()));

  /** Section, Thème et catégorie de l'adresse, lus comme les filtres de la Banque. */
  private readonly filtresUrl = computed<FiltresBanque>(() => {
    const parametres: Record<string, string> = {};
    for (const [cle, valeur] of [
      ['section', this.section()],
      ['themeId', this.themeId()],
      ['categorie', this.categorie()],
    ] as const) {
      if (valeur !== undefined) {
        parametres[cle] = valeur;
      }
    }
    return filtresDeLUrl(convertToParamMap(parametres));
  });

  /** Source de la Fiche, une seule, déduite de l'adresse ; `null` sans source. La même source ne relance rien. */
  protected readonly sourceCourante = computed<SourceFiche | null>(
    () => {
      const preparationId = this.preparation();
      if (preparationId) {
        return { preparationId };
      }
      if (this.source() === SOURCE_THEMATIQUE) {
        const { section, themeId, categorie } = this.filtresUrl();
        const filtres: FiltresFicheDto = { provenance: this.provenanceFiltre() };
        if (section !== undefined) {
          filtres.section = section;
        }
        if (themeId !== undefined) {
          filtres.themeId = themeId;
        }
        if (categorie !== undefined) {
          filtres.categorie = categorie;
        }
        return { filtres };
      }
      const imageIds = imagesDeLUrl(this.images());
      return imageIds.length > 0 ? { imageIds } : null;
    },
    { equal: memeSource },
  );

  /** Filtres de la barre des Réglages : seulement pour une Fiche thématique. */
  protected readonly filtresBarre = computed<FiltresBanque | null>(() => {
    const source = this.sourceCourante();
    return source !== null && 'filtres' in source ? this.filtresUrl() : null;
  });

  /** « Effacer les filtres » dans l'État vide : Fiche thématique avec au moins un filtre posé. */
  protected readonly filtresEffacables = computed(() => {
    const filtres = this.filtresBarre();
    return filtres !== null && CLES_FILTRES_FICHE.some((cle) => filtres[cle] !== undefined);
  });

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

  /**
   * Lien de retour de l'en-tête : « Retour à la préparation » (aucun si elle est introuvable), « Retour aux fiches »
   * pour une Fiche thématique, « Retour à la Banque » pour une sélection ; aucun sans source.
   */
  protected readonly lienRetour = computed<LienRetour | undefined>(() => {
    const source = this.sourceCourante();
    if (source === null) {
      return undefined;
    }
    if ('preparationId' in source) {
      return this.introuvable()
        ? undefined
        : { lien: ['/preparations', source.preparationId], libelle: 'Retour à la préparation' };
    }
    return 'filtres' in source
      ? { lien: ['/fiches'], libelle: 'Retour aux fiches' }
      : { lien: ['/banque'], libelle: 'Retour à la Banque' };
  });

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

  /**
   * Réglages de départ posés (story 4.7) : faux tant que l'historique n'a pas répondu ; le premier Aperçu attend, pour
   * ne pas être demandé deux fois.
   */
  protected readonly reglagesPrets = signal(false);
  /**
   * Un réglage changé par l'enseignant avant la réponse de l'historique : la réponse n'écrase rien. Garde défensive :
   * les Réglages ne s'affichent qu'après le premier Aperçu, qui attend lui-même l'historique.
   */
  private reglageTouche = false;

  /** Numéro de la dernière lecture lancée : la réponse d'une lecture dépassée n'écrit rien. */
  private derniereLecture = 0;
  /** Titre saisi par l'enseignant : les Aperçus suivants ne le préremplissent plus, jusqu'au prochain genre de source. */
  private titreModifie = false;
  /**
   * Rangées de planche retirées d'une Fiche thématique ou d'une sélection : chaque identifiant de la rangée donne tous
   * ceux de la rangée, que rétablir l'un d'eux remet ensemble.
   */
  private rangeesRetirees = new Map<string, readonly string[]>();
  /** Numéro du dernier export lancé, à part de `derniereLecture` : la page quittée l'invalide. */
  private dernierExport = 0;
  private detruite = false;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      this.detruite = true;
      this.derniereLecture++;
      this.dernierExport++;
    });
    // Source changée : hors Préparation à Préparation, les exclusions valaient pour l'ancien résultat et repartent de
    // zéro (l'effet, qui lit `motsExclus`, se relance alors une seule fois) ; un autre genre de source repréremplit le
    // titre.
    let sourcePrecedente: SourceFiche | null | undefined;
    effect(() => {
      const source = this.sourceCourante();
      this.modele();
      this.tri();
      this.cartesParPage();
      this.motsExclus();
      const prets = this.reglagesPrets();
      untracked(() => {
        if (source !== sourcePrecedente) {
          const precedente = sourcePrecedente;
          sourcePrecedente = source;
          if (precedente !== undefined) {
            if (genreSource(precedente) !== genreSource(source)) {
              this.titreModifie = false;
            }
            const entrePreparations =
              genreSource(precedente) === 'preparation' && genreSource(source) === 'preparation';
            if (!entrePreparations) {
              this.rangeesRetirees.clear();
              if (this.motsExclus().length > 0) {
                this.motsExclus.set([]);
                return;
              }
            }
          }
        }
        if (prets) {
          void this.charger();
        }
      });
    });
    // Source changée : l'export en cours et le Bandeau d'export concernaient l'ancienne, ils sont abandonnés.
    effect(() => {
      this.sourceCourante();
      untracked(() => {
        this.dernierExport++;
        this.exportEnCours.set(null);
        this.erreurExport.set(null);
      });
    });
    void this.lireHistorique();
  }

  /**
   * Historique des Fiches, lu une fois à l'ouverture (story 4.7) : avec `fiche`, les réglages de cette Fiche (Modèle,
   * Écritures, article, tri, cartes par page, titre et consigne) ; sans `fiche` ou si elle n'est pas parmi les Fiches
   * rendues, ceux de la plus récente, sans titre ni consigne. Historique vide ou en échec : réglages par défaut, sans
   * Bandeau. Un réglage changé avant la réponse n'est pas écrasé. Le premier Aperçu part ensuite.
   */
  private async lireHistorique(): Promise<void> {
    let fiches: readonly FicheHistoriqueDto[] = [];
    try {
      fiches = await this.api.invoke(historiqueFiches);
    } catch {
      // Sans historique, la Génération part des réglages par défaut.
    }
    if (this.detruite) {
      return;
    }
    if (!this.reglageTouche && fiches.length > 0) {
      this.appliquerReglages(fiches);
    }
    this.reglagesPrets.set(true);
    // `fiche` appliquée ou écartée : retirée de l'adresse, pour qu'un rechargement ou un retour ne la réapplique pas.
    if (this.fiche() !== undefined) {
      this.naviguer({ fiche: null });
    }
  }

  /**
   * Réglages de départ : ceux de la Fiche `fiche` si elle est rendue et que sa source est celle de l'adresse, sinon ceux
   * de la plus récente, sans titre ni consigne. Une valeur que le front ne propose pas garde la valeur par défaut.
   */
  private appliquerReglages(fiches: readonly FicheHistoriqueDto[]): void {
    const id = this.fiche();
    const trouvee = id ? fiches.find((fiche) => fiche.id === id) : undefined;
    const refaite =
      trouvee && memeSource(sourceHistorique(trouvee.source), this.sourceCourante())
        ? trouvee
        : undefined;
    const reference = refaite ?? fiches[0];
    if (CHOIX_MODELE.some((choix) => choix.valeur === reference.modele)) {
      this.modele.set(reference.modele);
    }
    if (CHOIX_TRI.some((choix) => choix.valeur === reference.tri)) {
      this.tri.set(reference.tri);
    }
    if (CHOIX_CARTES_PAR_PAGE.includes(reference.cartesParPage)) {
      this.cartesParPage.set(reference.cartesParPage);
    }
    // Une liste vide est « Sans texte », un réglage valide ; une Écriture inconnue écarte toute la liste.
    if (reference.ecritures.every((ecriture) => ORDRE_ECRITURES.includes(ecriture))) {
      this.ecritures.set(
        ORDRE_ECRITURES.filter((ecriture) => reference.ecritures.includes(ecriture)),
      );
    }
    this.afficherArticle.set(reference.afficherArticle === true);
    if (refaite) {
      this.titre.set(refaite.titre);
      this.consigne.set(refaite.consigne);
      this.titreModifie = titreRefaitSaisi(refaite);
    }
  }

  /** Réglage changé dans les Réglages : il prend la valeur, et la réponse de l'historique ne l'écrasera pas. */
  protected regler<T>(reglage: WritableSignal<T>, valeur: T): void {
    this.reglageTouche = true;
    reglage.set(valeur);
  }

  /** Demande l'Aperçu avec les réglages courants (aussi « Réessayer »). */
  async charger(): Promise<void> {
    const source = this.sourceCourante();
    const lecture = ++this.derniereLecture;
    if (source === null) {
      this.chargement.set(false);
      this.erreur.set({ message: MESSAGE_SOURCE_ABSENTE, reessayable: false });
      this.introuvable.set(true);
      return;
    }
    if ('imageIds' in source && source.imageIds.length > NOMBRE_MAX_IMAGES_FICHE) {
      this.chargement.set(false);
      this.erreur.set({ message: INDICATION_FICHE_TROP_GRANDE, reessayable: false });
      return;
    }
    const modele = this.modele();
    const cartesParPage = this.cartesParPage();
    this.chargement.set(true);
    try {
      const resultat = await this.api.invoke(apercuFiche, {
        body: {
          ...corpsSource(source),
          modele,
          tri: this.tri(),
          cartesParPage,
          motsExclus: [...this.motsExclus()],
        },
      });
      if (lecture !== this.derniereLecture) {
        return;
      }
      if (!this.titreModifie) {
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
      if (
        'preparationId' in source &&
        erreur instanceof HttpErrorResponse &&
        erreur.status === 404
      ) {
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
    const source = this.sourceCourante();
    if (this.exportEnCours() !== null || source === null || !this.exportable()) {
      return;
    }
    const { fonction, nomParDefaut, annonce } = EXPORTS[format];
    const numero = ++this.dernierExport;
    this.exportEnCours.set(format);
    this.erreurExport.set(null);
    try {
      const reponse = await this.api.invoke$Response(fonction, {
        body: {
          ...corpsSource(source),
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
      if (!this.exportToujoursAttendu(numero, source)) {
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
      if (!this.exportToujoursAttendu(numero, source)) {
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

  private exportToujoursAttendu(numero: number, source: SourceFiche): boolean {
    return numero === this.dernierExport && !this.detruite && this.sourceCourante() === source;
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

  /** Titre saisi dans les Réglages : il n'est plus prérempli par les Aperçus suivants. */
  protected saisirTitre(titre: string): void {
    this.reglageTouche = true;
    this.titreModifie = true;
    this.titre.set(titre);
  }

  /** Provenance choisie : l'adresse change, l'Aperçu suit. */
  protected choisirProvenance(provenance: Provenance): void {
    if (provenance !== this.provenanceFiltre()) {
      this.naviguer({ provenance });
    }
  }

  /** Filtre posé, remplacé ou retiré dans la barre : l'adresse change (Section, Thème, catégorie seulement). */
  protected changerFiltres(changement: ChangementFiltres): void {
    const parametres: Params = {};
    for (const cle of CLES_FILTRES_FICHE) {
      if (cle in changement) {
        parametres[cle] = changement[cle];
      }
    }
    if (Object.keys(parametres).length > 0) {
      this.naviguer(parametres);
    }
  }

  /**
   * « Effacer les filtres » : Section, Thème et catégorie retirés, la provenance reste. Depuis l'État vide de l'Aperçu
   * (`focusTitre`), dont le bouton va disparaître, le focus va au titre de la page ; depuis la barre, il reste dans les
   * Réglages.
   */
  protected effacerFiltres(focusTitre = false): void {
    this.naviguer(Object.fromEntries(CLES_FILTRES_FICHE.map((cle) => [cle, null])));
    if (focusTitre) {
      afterNextRender(() => this.titrePage().nativeElement.focus(), { injector: this.injecteur });
    }
  }

  /** Paramètres fusionnés dans l'adresse, sans nouvelle entrée d'historique. */
  private naviguer(queryParams: Params): void {
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams,
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
  }

  /**
   * Bouton « Retirer « loup » de la fiche » d'une carte : un Mot déjà retiré ne l'est pas deux fois. En planche, pour
   * une Fiche thématique ou une sélection, la rangée part entière : son Image et ses autres Images.
   */
  protected retirer(carte: CarteFicheDto): void {
    const source = this.sourceCourante();
    if (source === null || 'preparationId' in source) {
      this.choisirMot(
        { motPreparationId: carte.motPreparationId, selectionne: false },
        carte.forme,
      );
      return;
    }
    const exclus = this.motsExclus();
    const ids = [
      carte.motPreparationId,
      ...(carte.image ? [carte.image.id] : []),
      ...carte.autresImages.map((image) => image.id),
    ];
    const nouveaux = [...new Set(ids)].filter((id) => !exclus.includes(id));
    if (nouveaux.length === 0) {
      return;
    }
    const rangee = [...new Set([...ids, ...nouveaux])];
    for (const id of rangee) {
      this.rangeesRetirees.set(id, rangee);
    }
    this.motsExclus.set([...exclus, ...nouveaux]);
    void this.annonceur.announce(annonceRetrait(carte.forme), 'polite');
  }

  /**
   * Case d'un Mot cochée (rétabli) ou décochée (retiré) : annoncé aussitôt, la case montrant déjà le changement. Rétablir
   * une Image d'une rangée de planche retirée entière rétablit toute la rangée.
   */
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
    if (choix.selectionne) {
      const rangee = this.rangeesRetirees.get(choix.motPreparationId) ?? [choix.motPreparationId];
      for (const id of rangee) {
        this.rangeesRetirees.delete(id);
      }
      const remis = new Set(rangee);
      this.motsExclus.set(exclus.filter((id) => !remis.has(id)));
    } else {
      this.motsExclus.set([...exclus, choix.motPreparationId]);
    }
    void this.annonceur.announce(
      choix.selectionne ? annonceRetablissement(nom) : annonceRetrait(nom),
      'polite',
    );
  }
}
