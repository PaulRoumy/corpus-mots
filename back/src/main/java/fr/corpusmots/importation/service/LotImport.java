package fr.corpusmots.importation.service;

import fr.corpusmots.commun.api.ErreurMetier;
import fr.corpusmots.commun.service.EnseignantCourant;
import fr.corpusmots.commun.service.Section;
import fr.corpusmots.importation.persistance.ImportBrouillonRepository;
import fr.corpusmots.importation.persistance.ImportPaireRepository;
import fr.corpusmots.referentiels.service.ReferentielsService;
import fr.corpusmots.vocabulaire.service.Images;
import fr.corpusmots.vocabulaire.service.Licence;
import fr.corpusmots.vocabulaire.service.TypeImage;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Lot sur les paires d'un brouillon d'Import (FR-24, UJ-2, story 5.3) : classement complété champ par champ, et écart
 * ou rétablissement de plusieurs paires en une requête. Un champ absent de la commande n'est touché sur aucune paire ;
 * les Thèmes et les Sections s'ajoutent à ceux de chaque paire, ou s'en retirent. Album, Module et Thèmes sont des
 * référentiels de l'école, vérifiés par {@link ReferentielsService} et gardés par UUID (AD-1) ; aucune Image n'est lue
 * (AD-2) ni créée avant la validation (story 5.4).
 *
 * <p>Toute la requête réussit ou échoue : les valeurs sont vérifiées avant toute écriture. Chaque écriture verrouille
 * d'abord le brouillon, qui doit appartenir à l'enseignant connecté ({@code 404}) et être {@code en_cours}
 * ({@code 409}) ; viennent ensuite la liste des paires ({@code 400} si elle est vide ou trop longue), leur appartenance
 * au brouillon ({@code 404}), puis les valeurs ({@code 400}), y compris leur forme (Section, type ou licence inconnus).
 * Un lot fait le même nombre de requêtes SQL, quel que soit le nombre de paires, sans charger leurs octets.
 */
@ApplicationScoped
public class LotImport {

    public static final String CODE_REQUETE_INVALIDE = "requete.invalide";
    public static final String CODE_SOURCE_INVALIDE = "importation.source_invalide";
    public static final String CODE_ALBUM_INTROUVABLE = "importation.album_introuvable";
    public static final String CODE_MODULE_INTROUVABLE = "importation.module_introuvable";
    public static final String CODE_THEME_INTROUVABLE = "importation.theme_introuvable";

    /** Nombre maximal de paires distinctes désignées par un lot : un doublon compte une fois. */
    public static final int NOMBRE_MAX_PAIRES = 1000;

    /** Nombre maximal de Thèmes ajoutés, et de Thèmes retirés, par un lot (une requête SQL par Thème ajouté). */
    public static final int NOMBRE_MAX_THEMES = 100;

    @Inject
    EnseignantCourant enseignantCourant;

    @Inject
    ImportBrouillonRepository brouillons;

    @Inject
    ImportPaireRepository paires;

    @Inject
    ReferentielsService referentiels;

    @Inject
    VerificationImport verification;

    /**
     * Applique {@code commande} à ses paires, chacune une seule fois, et rend leurs vues, dans l'ordre du brouillon.
     *
     * @throws ErreurMetier dans cet ordre : {@code 404 ressource.introuvable} pour le brouillon d'un collègue ou
     *         inconnu ; {@code 409 importation.brouillon_clos} s'il n'est plus {@code en_cours} ;
     *         {@code 400 requete.invalide} pour une liste de paires absente, vide, trop longue ou qui contient
     *         {@code null} ; {@code 404 ressource.introuvable} si une paire n'est pas dans ce brouillon ;
     *         {@code 409 importation.paire_validee} si l'une est déjà validée (toute la requête est refusée) ;
     *         {@code 400 requete.invalide} pour une Section, un type ou une licence inconnus, une licence qui ne se
     *         choisit pas, plus de {@value #NOMBRE_MAX_THEMES} Thèmes ajoutés ou retirés, un Thème {@code null}, une
     *         commande sans aucune valeur ou une même valeur donnée et retirée ; {@code 400 importation.source_invalide}
     *         pour une source de plus de {@value Images#LONGUEUR_MAX_TEXTE} caractères ;
     *         {@code 400 importation.album_introuvable}, {@code importation.module_introuvable} ou
     *         {@code importation.theme_introuvable} pour un référentiel inconnu
     */
    @Transactional
    public List<ImportPaireVue> completer(UUID brouillonId, CompletionPairesImportCommande commande) {
        Set<UUID> ids = pairesOuvertes(brouillonId, commande.paireIds());

        Map<String, Object> champs = new LinkedHashMap<>();
        if (commande.albumId() != null || commande.retirerAlbum()) {
            exclusifs(commande.albumId(), commande.retirerAlbum(), "l'album");
            champs.put("albumId", commande.albumId());
        }
        if (commande.moduleId() != null || commande.retirerModule()) {
            exclusifs(commande.moduleId(), commande.retirerModule(), "le module");
            champs.put("moduleId", commande.moduleId());
        }
        if (commande.typeImage() != null) {
            TypeImage type = TypeImage.deValeur(commande.typeImage())
                    .orElseThrow(() -> invalide("Type d'image inconnu"));
            champs.put("typeImage", type.valeur());
        }
        if (commande.source() != null) {
            champs.put("source", source(commande.source()));
        }
        if (commande.licence() != null) {
            Licence licence = Licence.deValeur(commande.licence())
                    .filter(Licence::choisissable)
                    .orElseThrow(() -> invalide("La licence " + commande.licence() + " ne se choisit pas"));
            champs.put("licence", licence.valeur());
        }
        Set<UUID> themesAjoutes = themes(commande.themeIds());
        Set<UUID> themesRetires = themes(commande.retirerThemeIds());
        Set<Section> sectionsAjoutees = sections(commande.sections());
        Set<Section> sectionsRetirees = sections(commande.retirerSections());
        if (!Collections.disjoint(themesAjoutes, themesRetires)) {
            throw invalide("Un même thème ne peut pas être ajouté et retiré");
        }
        if (!Collections.disjoint(sectionsAjoutees, sectionsRetirees)) {
            throw invalide("Une même section ne peut pas être ajoutée et retirée");
        }
        if (champs.isEmpty() && themesAjoutes.isEmpty() && themesRetires.isEmpty() && sectionsAjoutees.isEmpty()
                && sectionsRetirees.isEmpty()) {
            throw invalide("Aucune valeur à appliquer");
        }
        verifierReferentiels(commande, themesAjoutes);

        paires.classer(ids, champs);
        sectionsAjoutees.forEach(section -> paires.ajouterSection(ids, section));
        if (!sectionsRetirees.isEmpty()) {
            paires.retirerSections(ids, sectionsRetirees);
        }
        themesAjoutes.forEach(theme -> paires.ajouterTheme(ids, theme));
        if (!themesRetires.isEmpty()) {
            paires.retirerThemes(ids, themesRetires);
        }
        return verification.vues(paires.resumesDuBrouillon(brouillonId, ids));
    }

    /**
     * Écarte les paires {@code paireIds} ({@code ecartee} vrai) ou les rétablit, sans effet sur celles qui le sont déjà.
     * Un écart qui laisse le brouillon sans paire à valider, d'autres ayant été validées, le passe à {@code valide}.
     *
     * @throws ErreurMetier comme {@link #completer}, pour le brouillon et les paires ; {@code 400 requete.invalide} si
     *         {@code ecartee} est {@code null}
     */
    @Transactional
    public void ecarter(UUID brouillonId, List<UUID> paireIds, Boolean ecartee) {
        Set<UUID> ids = pairesOuvertes(brouillonId, paireIds);
        if (ecartee == null) {
            throw invalide("Dites s'il faut écarter ou rétablir les paires");
        }
        paires.ecarter(ids, ecartee);
        if (ecartee) {
            verification.validerSiTermine(brouillonId);
        }
    }

    /**
     * Paires {@code paireIds}, sans doublon, du brouillon {@code brouillonId} de l'enseignant connecté, brouillon
     * verrouillé et ouvert.
     */
    private Set<UUID> pairesOuvertes(UUID brouillonId, List<UUID> paireIds) {
        DepotsImport.ouvert(brouillons.verrouille(brouillonId, enseignantCourant.id())
                .orElseThrow(Imports::introuvable));
        if (paireIds == null || paireIds.isEmpty() || paireIds.stream().anyMatch(Objects::isNull)) {
            throw invalide("Donnez de 1 à " + NOMBRE_MAX_PAIRES + " paires");
        }
        Set<UUID> ids = new LinkedHashSet<>(paireIds);
        if (ids.size() > NOMBRE_MAX_PAIRES) {
            throw invalide("Donnez de 1 à " + NOMBRE_MAX_PAIRES + " paires");
        }
        if (paires.nombreDuBrouillon(brouillonId, ids) != ids.size()) {
            throw Imports.introuvable();
        }
        if (paires.contientValidee(ids)) {
            throw VerificationImport.paireValidee();
        }
        brouillons.toucher(brouillonId);
        return ids;
    }

    /**
     * Vérifie Album, Module et Thèmes ; le Module et les Thèmes sont lus en verrou partagé jusqu'à la fin de la
     * transaction, pour qu'aucun ne soit supprimé avant l'écriture (AD-17), comme {@code Images.classer}.
     */
    private void verifierReferentiels(CompletionPairesImportCommande commande, Set<UUID> themesAjoutes) {
        if (commande.albumId() != null && referentiels.album(commande.albumId()).isEmpty()) {
            throw new ErreurMetier(400, CODE_ALBUM_INTROUVABLE, "Aucun album ne porte cet identifiant");
        }
        if (commande.moduleId() != null && referentiels.moduleVerrouille(commande.moduleId()).isEmpty()) {
            throw new ErreurMetier(400, CODE_MODULE_INTROUVABLE, "Aucun module ne porte cet identifiant");
        }
        if (!themesAjoutes.isEmpty() && referentiels.themesVerrouilles(themesAjoutes).size() != themesAjoutes.size()) {
            throw new ErreurMetier(400, CODE_THEME_INTROUVABLE, "Un des thèmes n'existe pas");
        }
    }

    /** Thèmes sans doublon ; vide pour {@code null}. */
    private static Set<UUID> themes(List<UUID> themeIds) {
        if (themeIds == null) {
            return Set.of();
        }
        if (themeIds.size() > NOMBRE_MAX_THEMES || themeIds.stream().anyMatch(Objects::isNull)) {
            throw invalide("Donnez au plus " + NOMBRE_MAX_THEMES + " thèmes, sans valeur vide");
        }
        return new LinkedHashSet<>(themeIds);
    }

    /** Sections de ces valeurs d'API, sans doublon ; vide pour {@code null}. */
    private static Set<Section> sections(List<String> valeurs) {
        Set<Section> sections = EnumSet.noneOf(Section.class);
        if (valeurs != null) {
            valeurs.forEach(valeur -> sections.add(Section.deValeur(valeur)
                    .orElseThrow(() -> invalide("Section absente ou inconnue"))));
        }
        return sections;
    }

    /** Source rognée, {@code null} si elle est vide (retirée). */
    private static String source(String saisie) {
        if (saisie.isBlank()) {
            return null;
        }
        String rognee = saisie.strip();
        if (rognee.length() > Images.LONGUEUR_MAX_TEXTE) {
            throw new ErreurMetier(400, CODE_SOURCE_INVALIDE,
                    "La source doit compter au plus " + Images.LONGUEUR_MAX_TEXTE + " caractères");
        }
        return rognee;
    }

    private static void exclusifs(UUID valeur, boolean retirer, String champ) {
        if (valeur != null && retirer) {
            throw invalide("Donnez " + champ + " ou son retrait, pas les deux");
        }
    }

    private static ErreurMetier invalide(String message) {
        return new ErreurMetier(400, CODE_REQUETE_INVALIDE, message);
    }
}
