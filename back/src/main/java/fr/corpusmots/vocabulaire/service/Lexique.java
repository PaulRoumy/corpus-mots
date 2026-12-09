package fr.corpusmots.vocabulaire.service;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.vocabulaire.persistance.Mot;
import fr.corpusmots.vocabulaire.persistance.MotRepository;
import fr.corpusmots.vocabulaire.persistance.Sens;
import fr.corpusmots.vocabulaire.persistance.SensRepository;
import fr.corpusmots.vocabulaire.persistance.SensRetenuRepository;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.text.Normalizer;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Lexique de l'école (AD-10, AD-19) : seule normalisation des Mots, et seule porte de création des Mots et des Sens.
 *
 * <p>{@link #normaliser} sert à la saisie, à l'import et à la recherche : espaces réduites et rognées, apostrophe
 * {@code ’} unifiée en {@code '}, forme NFC, article initial ({@code le|la|les|un|une|des} suivi d'une espace, ou
 * {@code l'}) retiré, sans tenir compte de la casse ; un article seul est gardé. La clé d'un Mot est sa forme normalisée
 * en minuscules, accents gardés : « côte » et « côté » sont deux Mots, « Lapin » et « lapin » un seul.
 *
 * <p>L'article retiré n'est pas perdu : {@link #article} le donne, en minuscules ({@code le}, {@code l'}…), et le Mot
 * le garde ({@code mot.article}, story 4.2). Il est enregistré à la création du Mot, ou par la première saisie qui en
 * porte un si le Mot n'en avait pas ({@code update … where article is null}, puis relecture de l'entité, qui a pu être
 * lue plus tôt dans la transaction ou complétée par une transaction concurrente) ; il n'est jamais remplacé.
 * {@link #completerArticle} fait de même pour un Mot choisi par son identifiant (Mot détecté).
 *
 * <p>{@link #obtenirOuCreerMot} et {@link #obtenirOuCreerSens} sont idempotentes ({@code INSERT … ON CONFLICT DO
 * NOTHING} puis relecture) : elles ne lèvent jamais d'erreur de doublon, même appelées en parallèle. Elles rejoignent la
 * transaction de l'appelant (AD-17).
 */
@ApplicationScoped
public class Lexique {

    /** Longueur maximale de la forme d'un Mot, une fois normalisée. */
    public static final int LONGUEUR_MAX_FORME = 100;

    /** Longueur maximale du libellé d'un Sens créé par un enseignant, une fois nettoyé. */
    public static final int LONGUEUR_MAX_LIBELLE_SENS = 40;

    static final String CODE_LIBELLE_SENS_INVALIDE = "sens.libelle_invalide";

    private static final Pattern ESPACES = Pattern.compile("[\\s\\p{Z}\\x{FEFF}]+");
    /** Article initial, seule règle de {@link #normaliser} et de {@link #article}. */
    private static final Pattern ARTICLE_INITIAL = Pattern.compile("^(?:(?:le|la|les|un|une|des) |l')",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    /**
     * Articles que garde un Mot ({@code mot_article_valide}) : {@link #ARTICLE_INITIAL}, sans tenir compte de la casse
     * Unicode, reconnaît aussi « leſ » (s long), retiré par {@link #normaliser} mais jamais enregistré.
     */
    private static final Set<String> ARTICLES = Set.of("le", "la", "l'", "les", "un", "une", "des");

    @Inject
    MotRepository mots;

    @Inject
    SensRepository sens;

    @Inject
    SensRetenuRepository sensRetenus;

    /** Forme normalisée de {@code saisie} (voir la classe) ; chaîne vide pour {@code null} ou une saisie blanche. */
    public static String normaliser(String saisie) {
        return decouper(nettoyer(saisie)).forme();
    }

    /**
     * Article initial de {@code saisie}, celui que {@link #normaliser} retire, en minuscules ({@code le}, {@code l'}…) ;
     * vide si {@code normaliser} n'en retire aucun (pas d'article, ou article seul).
     */
    static Optional<String> article(String saisie) {
        return Optional.ofNullable(decouper(nettoyer(saisie)).article());
    }

    /**
     * Forme et article retiré d'un texte déjà nettoyé ; un article seul est gardé comme forme, sans article. Un article
     * retiré qui n'est pas l'un des {@link #ARTICLES} une fois en minuscules donne un article nul, la forme inchangée.
     */
    private static Decoupe decouper(String texte) {
        Matcher matcher = ARTICLE_INITIAL.matcher(texte);
        if (!matcher.find()) {
            return new Decoupe(texte, null);
        }
        String sansArticle = texte.substring(matcher.end()).strip();
        if (sansArticle.isEmpty()) {
            return new Decoupe(texte, null);
        }
        String article = matcher.group().strip().toLowerCase(Locale.ROOT);
        return new Decoupe(sansArticle, ARTICLES.contains(article) ? article : null);
    }

    /** Résultat de {@link #decouper} : {@code article} nul si aucun n'a été retiré. */
    private record Decoupe(String forme, String article) {
    }

    /**
     * Clé d'une saisie de recherche (filtre Mot de la Banque, FR-15) : {@link #cle} de {@code normaliser(saisie)},
     * à comparer à {@code mot.forme_recherche} par {@code unaccent}, comme la détection. Vide si la saisie est vide ou
     * réduite à un article seul ({@code la}, {@code l'}…), même après retrait d'un article initial ({@code les la}) :
     * elle ne cherche alors aucun Mot.
     */
    static Optional<String> cleDeRecherche(String saisie) {
        String texte = nettoyer(saisie);
        if (texte.isEmpty() || articleSeul(texte)) {
            return Optional.empty();
        }
        String forme = normaliser(texte);
        return articleSeul(forme) ? Optional.empty() : Optional.of(cle(forme));
    }

    /** Vrai si {@code texte}, déjà nettoyé, n'est qu'un article ({@code la}, {@code l'}…). */
    private static boolean articleSeul(String texte) {
        return ARTICLE_INITIAL.matcher(texte + " ").replaceFirst("").isBlank();
    }

    /** Clé d'unicité d'une forme déjà normalisée : minuscules NFC, accents gardés ({@code mot.forme_cle}). */
    static String cle(String forme) {
        return Normalizer.normalize(forme.toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
    }

    /** Espaces réduites et rognées, apostrophe unifiée, forme NFC ; chaîne vide pour {@code null}. */
    private static String nettoyer(String texte) {
        if (texte == null) {
            return "";
        }
        String nettoye = ESPACES.matcher(texte.replace('’', '\'')).replaceAll(" ").strip();
        return Normalizer.normalize(nettoye, Normalizer.Form.NFC);
    }

    /**
     * Mot de forme {@code normaliser(saisie)}, créé s'il n'existe pas encore. Un Mot existant garde sa première forme :
     * « Lapin » saisi après « lapin » renvoie le Mot « lapin ». L'article retiré de la saisie ({@link #article}) est
     * enregistré à la création, ou complète un Mot qui n'en avait pas ; il ne remplace jamais un article enregistré.
     *
     * @throws IllegalArgumentException si la forme normalisée est vide ou dépasse {@link #LONGUEUR_MAX_FORME}
     *         caractères : l'appelant vérifie la saisie avant
     */
    @Transactional
    public MotVue obtenirOuCreerMot(String saisie) {
        String forme = normaliser(saisie);
        if (forme.isEmpty() || forme.length() > LONGUEUR_MAX_FORME) {
            throw new IllegalArgumentException("Forme de Mot vide ou de plus de " + LONGUEUR_MAX_FORME + " caractères");
        }
        String cle = cle(forme);
        String article = article(saisie).orElse(null);
        mots.insererSiAbsent(forme, cle, article);
        Mot mot = mots.parCle(cle)
                .orElseThrow(() -> new IllegalStateException("Mot « " + cle + " » introuvable après son insertion"));
        if (article != null && mot.article() == null) {
            // Entité lue plus tôt dans cette transaction, avant que son article soit complété par cette transaction
            // ou par une transaction concurrente validée entre-temps : la base fait foi.
            mots.getEntityManager().refresh(mot);
        }
        return vue(mot);
    }

    /**
     * Vrai si le Mot de forme {@code normaliser(saisie)} existe déjà (même {@code forme_cle}, accents comptés, AD-10) :
     * celui qu'obtiendrait {@link #obtenirOuCreerMot}, quel que soit l'enseignant qui l'a créé. Lecture seule ; faux pour
     * une saisie vide ou trop longue.
     */
    @Transactional
    public boolean motExiste(String saisie) {
        String forme = normaliser(saisie);
        return !forme.isEmpty() && forme.length() <= LONGUEUR_MAX_FORME && mots.parCle(cle(forme)).isPresent();
    }

    /**
     * Mot {@code motId}, dont l'article nul est complété par celui de {@code saisie} quand cette saisie désigne bien ce
     * Mot (même clé une fois normalisée) et porte un article : cas d'un Mot détecté, choisi par son identifiant, dont
     * l'enseignant a tapé la saisie (« le four » pour le Mot « four »). Sinon le Mot est rendu tel quel ; un article
     * enregistré n'est jamais remplacé. Rejoint la transaction de l'appelant.
     *
     * @throws IllegalArgumentException si le Mot n'existe pas : l'appelant l'a vérifié avant
     */
    @Transactional
    public MotVue completerArticle(UUID motId, String saisie) {
        Mot mot = mots.findByIdOptional(motId)
                .orElseThrow(() -> new IllegalArgumentException("Mot " + motId + " introuvable"));
        Decoupe decoupe = decouper(nettoyer(saisie));
        if (mot.article() != null || decoupe.article() == null || !cle(decoupe.forme()).equals(mot.formeCle())) {
            return vue(mot);
        }
        mots.completerArticle(motId, decoupe.article());
        mots.getEntityManager().refresh(mot);
        return vue(mot);
    }

    /**
     * Sens de libellé {@code libelle} du Mot {@code motId}, créé s'il n'existe pas encore ; un Sens dont le libellé
     * normalisé est le même est réutilisé en silence, avec sa catégorie.
     *
     * @param categorie catégorie grammaticale, {@code null} pour un Sens « à compléter »
     * @throws IllegalArgumentException si le libellé est vide
     */
    @Transactional
    public SensVue obtenirOuCreerSens(UUID motId, String libelle, String categorie) {
        String nettoye = nettoyer(libelle);
        if (nettoye.isEmpty()) {
            throw new IllegalArgumentException("Libellé de Sens vide");
        }
        String cle = cle(nettoye);
        sens.insererSiAbsent(motId, nettoye, cle, categorie);
        return vue(sens.parCle(motId, cle)
                .orElseThrow(() -> new IllegalStateException("Sens « " + cle + " » introuvable après son insertion")));
    }

    /**
     * Sens que l'enseignant vient de taper dans la Création de Sens (story 2.8) : libellé nettoyé de 1 à
     * {@value #LONGUEUR_MAX_LIBELLE_SENS} caractères, autre que « à compléter » (réservé au Sens par défaut), puis
     * {@link #obtenirOuCreerSens}. Un libellé déjà connu pour ce Mot (même forme normalisée) réutilise ce Sens, avec sa
     * catégorie (AD-19).
     *
     * @throws ErreurMetier {@code 400 sens.libelle_invalide} si le libellé est vide, trop long ou réservé
     * @throws IllegalArgumentException si la catégorie manque : l'appelant la vérifie avant
     */
    @Transactional
    public SensVue obtenirOuCreerSensSaisi(UUID motId, String libelle, CategorieGrammaticale categorie) {
        if (categorie == null) {
            throw new IllegalArgumentException("Catégorie grammaticale absente");
        }
        return obtenirOuCreerSens(motId, libelleSensSaisi(libelle), categorie.valeur());
    }

    /**
     * Libellé d'un Sens tapé dans la Création de Sens, nettoyé, sans rien créer : la règle de
     * {@link #obtenirOuCreerSensSaisi}, aussi appliquée au nouveau Sens d'une paire d'Import, créé seulement à la
     * validation (AD-19).
     *
     * @throws ErreurMetier {@code 400 sens.libelle_invalide} si le libellé est vide, de plus de
     *         {@value #LONGUEUR_MAX_LIBELLE_SENS} caractères une fois nettoyé, ou vaut « à compléter »
     */
    public static String libelleSensSaisi(String libelle) {
        String nettoye = nettoyer(libelle);
        if (nettoye.isEmpty() || nettoye.length() > LONGUEUR_MAX_LIBELLE_SENS
                || cle(nettoye).equals(cle(Usages.LIBELLE_A_COMPLETER))) {
            throw new ErreurMetier(400, CODE_LIBELLE_SENS_INVALIDE, "Le libellé du sens doit compter de 1 à "
                    + LONGUEUR_MAX_LIBELLE_SENS + " caractères et ne pas valoir « " + Usages.LIBELLE_A_COMPLETER
                    + " »");
        }
        return nettoye;
    }

    /** Mots de ces identifiants, par identifiant ; les identifiants inconnus sont absents. */
    @Transactional
    public Map<UUID, MotVue> mots(Collection<UUID> ids) {
        return mots.lire(ids).stream().map(Lexique::vue)
                .collect(Collectors.toMap(MotVue::id, Function.identity()));
    }

    /**
     * Sens retenu de chacun de ces Mots de Préparation ({@code preparation_mot.id}), par identifiant ; ceux qui n'en ont
     * pas sont absents. L'appelant a vérifié que ces Mots sont ceux d'une Préparation de l'enseignant courant.
     */
    @Transactional
    public Map<UUID, SensVue> sensRetenus(Collection<UUID> preparationMotIds) {
        return sensRetenus.sensDe(preparationMotIds).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entree -> vue(entree.getValue())));
    }

    /** Sens {@code sensId}, vide s'il n'existe pas. */
    @Transactional
    public Optional<SensVue> sens(UUID sensId) {
        return sensId == null ? Optional.empty() : sens.findByIdOptional(sensId).map(Lexique::vue);
    }

    /** Sens de ces identifiants, par identifiant, en une requête ; les identifiants inconnus sont absents. */
    @Transactional
    public Map<UUID, SensVue> sensParId(Collection<UUID> ids) {
        return sens.lire(ids).stream().map(Lexique::vue)
                .collect(Collectors.toMap(SensVue::id, Function.identity()));
    }

    /** Sens {@code sensId} s'il est un Sens du Mot {@code motId} ; vide s'il n'existe pas ou appartient à un autre Mot. */
    @Transactional
    public Optional<SensVue> sensDuMot(UUID motId, UUID sensId) {
        if (motId == null || sensId == null) {
            return Optional.empty();
        }
        return sens.findByIdOptional(sensId).filter(trouve -> trouve.motId().equals(motId)).map(Lexique::vue);
    }

    /**
     * Tous les Sens du Mot {@code motId}, de tous les enseignants : l'appelant ne révèle que ceux qui sont visibles de
     * l'enseignant courant (AD-2).
     */
    @Transactional
    public List<SensVue> sensDe(UUID motId) {
        return motId == null ? List.of() : sens.duMot(motId).stream().map(Lexique::vue).toList();
    }

    private static MotVue vue(Mot mot) {
        return new MotVue(mot.id(), mot.forme(), mot.article());
    }

    static SensVue vue(Sens sens) {
        return new SensVue(sens.id(), sens.motId(), sens.libelle(), sens.categorie());
    }
}
