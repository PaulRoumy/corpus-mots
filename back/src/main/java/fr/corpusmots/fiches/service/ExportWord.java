package fr.corpusmots.fiches.service;

import fr.corpusmots.vocabulaire.service.FichierImageVue;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.apache.poi.common.usermodel.PictureType;
import org.apache.poi.openxml4j.exceptions.InvalidFormatException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackagePart;
import org.apache.poi.openxml4j.opc.PackagePartName;
import org.apache.poi.openxml4j.opc.PackageRelationship;
import org.apache.poi.openxml4j.opc.PackagingURIHelper;
import org.apache.poi.openxml4j.opc.TargetMode;
import org.apache.poi.util.Units;
import org.apache.poi.wp.usermodel.HeaderFooterType;
import org.apache.poi.xwpf.usermodel.LineSpacingRule;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.TableRowHeightRule;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFFooter;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRelation;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageMar;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSettings;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblGrid;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblWidth;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcBorders;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblLayoutType;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblWidth;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STVerticalJc;

/**
 * Export Word d'une Fiche de cartes (story 4.3, AD-12) par Apache POI : un .docx éditable, généré en mémoire et jamais
 * stocké. A4 portrait, marges de 12 mm ; le titre en tête de la première page ; pour chaque page de l'Aperçu, une grille
 * de cartes (un tableau éditable) sous un saut de page. Chaque carte : l'Image (fichier {@code GRANDE}, réduit pour tenir
 * dans sa cellule, proportions gardées), puis une ligne par Écriture, dans la police et au texte de l'Aperçu
 * ({@link EcrituresFiche}). Le cadre vide est une cellule bordée, légendée « image supprimée » pour une Image supprimée.
 * Les crédits ({@link CreditsFiche}) vont en pied de page.
 *
 * <p>Polices (décision 2a de Paul) : Andika et Playwrite FR Moderne (OFL), lues dans {@code polices/} du classpath, sont
 * intégrées sous forme de polices TrueType masquées (ECMA-376 Partie 1, § 17.8.1 : partie {@code word/fonts/fontN.odttf},
 * 32 premiers octets combinés par XOR à une clé GUID, {@code w:embedRegular} et {@code w:fontKey} dans
 * {@code fontTable.xml}, {@code w:embedTrueTypeFonts} dans {@code settings.xml}). Arial est nommée sans être intégrée.
 * Aucune ressource réseau.
 */
final class ExportWord {

    static final String POLICE_SCRIPT = "Andika";
    static final String POLICE_CURSIVE = "Playwrite FR Moderne";
    static final String POLICE_ARIAL = "Arial";

    /** Légende du cadre vide d'une Image supprimée, comme dans l'Aperçu. */
    static final String LEGENDE_IMAGE_SUPPRIMEE = "image supprimée";

    private static final String LANGUE = "fr-FR";
    private static final String TRAIT = "707070";

    // Mesures en vingtièmes de point (twips) : 1 mm ≈ 56,7.
    private static final int LARGEUR_PAGE = 11906;
    private static final int HAUTEUR_PAGE = 16838;
    private static final int MARGE = 680;
    private static final int DISTANCE_PIED = 340;
    private static final int LARGEUR_UTILE = LARGEUR_PAGE - 2 * MARGE;
    private static final int HAUTEUR_UTILE = HAUTEUR_PAGE - 2 * MARGE;
    /** Espacement des cellules ({@code w:tblCellSpacing}) : sépare les cartes et les cadres bordés. */
    private static final int ESPACEMENT_CELLULES = 57;
    private static final int MARGE_CELLULE = 40;

    // Tailles des jetons de l'Aperçu : titre de 24 pt, lignes de 20 pt, légende de 10 pt, crédits de 8 pt, interligne 1,2.
    private static final int TAILLE_TITRE = 24;
    private static final int TAILLE_LIGNE = 20;
    private static final int TAILLE_LEGENDE = 10;
    private static final int TAILLE_CREDITS = 8;
    private static final double INTERLIGNE = 1.2;
    private static final int HAUTEUR_LIGNE = (int) Math.ceil(TAILLE_LIGNE * INTERLIGNE * 20);
    private static final int HAUTEUR_LIGNE_CREDITS = (int) Math.ceil(TAILLE_CREDITS * 1.25 * 20);
    /** Paragraphe minuscule (1 pt) : saut de page entre deux grilles, et fin obligatoire du corps du document. */
    private static final int HAUTEUR_SEPARATEUR = 20;

    /** Place réservée en tête de page sans titre (séparateur) ; avec un titre, voir {@link #reserveTitre}. */
    private static final int RESERVE_SANS_TITRE = 200;
    /** Estimation prudente du nombre de caractères d'une ligne de titre de 24 pt sur 186 mm. */
    private static final int CARACTERES_PAR_LIGNE_TITRE = 35;
    /** Taille native d'une Image : un pixel à 96 ppp vaut 15 twips ; une Image n'est jamais agrandie au-delà. */
    private static final int TWIPS_PAR_PIXEL = 15;
    /** Caractères de contrôle interdits en XML 1.0. */
    private static final String CONTROLES_INTERDITS = "[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]";
    /** Marge de sécurité sous la grille : rien ne doit déborder sur une page de plus. */
    private static final int RESERVE_SECURITE = 300;
    /** Paragraphe d'une Image : l'image, plus la hauteur de ligne de son paragraphe. */
    private static final int RESERVE_PARAGRAPHE_IMAGE = 160;
    /** Estimation prudente du nombre de caractères d'une ligne de crédits de 8 pt sur 186 mm. */
    private static final int CARACTERES_PAR_LIGNE_CREDITS = 100;

    private static final String TYPE_POLICE_MASQUEE = "application/vnd.openxmlformats-officedocument.obfuscatedFont";
    private static final String TYPE_TABLE_POLICES =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.fontTable+xml";
    private static final String RELATION_POLICE =
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/font";

    /** Polices OFL intégrées : nom de famille, ressource du classpath, famille OOXML. */
    private record PoliceIntegree(String nom, String ressource, String famille) {
    }

    private static final List<PoliceIntegree> POLICES_INTEGREES = List.of(
            new PoliceIntegree(POLICE_SCRIPT, "polices/andika/Andika-Regular.ttf", "swiss"),
            new PoliceIntegree(POLICE_CURSIVE, "polices/playwrite-fr-moderne/PlaywriteFRModerne-wght.ttf", "script"));

    private ExportWord() {
    }

    /** Ce que l'export écrit, déjà composé et lu par le service. */
    record Contenu(String titre, List<PageFicheVue> pages, int cartesParPage, List<EcritureFiche> ecritures,
            boolean afficherArticle, Map<UUID, FichierImageVue> fichiers, List<String> credits) {
    }

    /** Octets du .docx de cette Fiche. */
    static byte[] generer(Contenu contenu) {
        try (XWPFDocument document = new XWPFDocument()) {
            Mise mise = mise(contenu);
            XWPFFooter pied = document.createFooter(HeaderFooterType.DEFAULT);
            ecrirePied(pied, contenu.credits());
            mettreEnPage(document);
            if (!contenu.titre().isEmpty()) {
                XWPFParagraph titre = document.createParagraph();
                titre.setAlignment(ParagraphAlignment.CENTER);
                titre.setSpacingBefore(0);
                titre.setSpacingAfter(120);
                titre.setSpacingBetween(TAILLE_TITRE * INTERLIGNE, LineSpacingRule.EXACT);
                texte(titre.createRun(), contenu.titre().replaceAll("[\\r\\n\\t]", " "), POLICE_SCRIPT,
                        TAILLE_TITRE);
            }
            for (int index = 0; index < contenu.pages().size(); index++) {
                if (index > 0) {
                    separateur(document.createParagraph()).setPageBreak(true);
                }
                grille(document, contenu, contenu.pages().get(index), mise);
            }
            // Le corps d'un document Word finit par un paragraphe : minuscule, il ne crée pas de page de plus.
            separateur(document.createParagraph());
            integrerPolices(document, contenu.ecritures());
            ByteArrayOutputStream sortie = new ByteArrayOutputStream();
            document.write(sortie);
            return sortie.toByteArray();
        } catch (IOException | InvalidFormatException erreur) {
            throw new IllegalStateException("Export Word impossible", erreur);
        }
    }

    /** Dimensions d'une grille, communes à toutes les pages de la Fiche. */
    private record Mise(int colonnes, int rangees, int largeurColonne, int hauteurImage, int hauteurTexte) {
    }

    private static Mise mise(Contenu contenu) {
        int colonnes = contenu.cartesParPage() <= 2 ? 1 : 2;
        int rangees = Math.max(1, (contenu.cartesParPage() + colonnes - 1) / colonnes);
        int lignes = contenu.ecritures().size();
        int rangeesTableau = rangees * (lignes > 0 ? 2 : 1);
        int largeurColonne = (LARGEUR_UTILE - (colonnes + 1) * 2 * ESPACEMENT_CELLULES) / colonnes;
        int disponible = HAUTEUR_UTILE - reserveTitre(contenu.titre()) - reservePied(contenu.credits()) - RESERVE_SECURITE
                - (rangeesTableau + 1) * 2 * ESPACEMENT_CELLULES;
        int hauteurTexte = lignes > 0 ? lignes * HAUTEUR_LIGNE + 2 * MARGE_CELLULE + 40 : 0;
        int hauteurImage = Math.max(400, disponible / rangees - hauteurTexte);
        return new Mise(colonnes, rangees, largeurColonne, hauteurImage, hauteurTexte);
    }

    /**
     * Place réservée en tête de chaque page, pour des grilles identiques : le titre sur la première (ses lignes
     * estimées d'après sa longueur, plus l'espace après), le séparateur sur les suivantes.
     */
    private static int reserveTitre(String titre) {
        if (titre.isEmpty()) {
            return RESERVE_SANS_TITRE;
        }
        int lignes = Math.max(1, (titre.codePointCount(0, titre.length()) + CARACTERES_PAR_LIGNE_TITRE - 1)
                / CARACTERES_PAR_LIGNE_TITRE);
        return lignes * (int) Math.ceil(TAILLE_TITRE * INTERLIGNE * 20) + 120 + 104;
    }

    /** Hauteur que le pied de page prend au corps de la page, au-delà de la marge du bas. */
    private static int reservePied(List<String> credits) {
        int lignes = credits.stream()
                .mapToInt(mention -> Math.max(1, (mention.length() + CARACTERES_PAR_LIGNE_CREDITS - 1)
                        / CARACTERES_PAR_LIGNE_CREDITS))
                .sum();
        return Math.max(0, DISTANCE_PIED + lignes * HAUTEUR_LIGNE_CREDITS + 120 - MARGE);
    }

    private static void mettreEnPage(XWPFDocument document) {
        var corps = document.getDocument().getBody();
        CTSectPr section = corps.isSetSectPr() ? corps.getSectPr() : corps.addNewSectPr();
        CTPageSz taille = section.isSetPgSz() ? section.getPgSz() : section.addNewPgSz();
        taille.setW(BigInteger.valueOf(LARGEUR_PAGE));
        taille.setH(BigInteger.valueOf(HAUTEUR_PAGE));
        taille.setOrient(STPageOrientation.PORTRAIT);
        CTPageMar marges = section.isSetPgMar() ? section.getPgMar() : section.addNewPgMar();
        marges.setTop(BigInteger.valueOf(MARGE));
        marges.setBottom(BigInteger.valueOf(MARGE));
        marges.setLeft(BigInteger.valueOf(MARGE));
        marges.setRight(BigInteger.valueOf(MARGE));
        marges.setHeader(BigInteger.valueOf(DISTANCE_PIED));
        marges.setFooter(BigInteger.valueOf(DISTANCE_PIED));
        marges.setGutter(BigInteger.ZERO);
    }

    private static void ecrirePied(XWPFFooter pied, List<String> credits) {
        boolean premier = true;
        for (String mention : credits) {
            XWPFParagraph paragraphe = premier && !pied.getParagraphs().isEmpty() ? pied.getParagraphs().get(0)
                    : pied.createParagraph();
            premier = false;
            paragraphe.setSpacingBefore(0);
            paragraphe.setSpacingAfter(0);
            paragraphe.setSpacingBetween(TAILLE_CREDITS * 1.25, LineSpacingRule.EXACT);
            texte(paragraphe.createRun(), mention, POLICE_SCRIPT, TAILLE_CREDITS);
        }
    }

    private static XWPFParagraph separateur(XWPFParagraph paragraphe) {
        paragraphe.setSpacingBefore(0);
        paragraphe.setSpacingAfter(0);
        paragraphe.setSpacingBetween(HAUTEUR_SEPARATEUR / 20.0, LineSpacingRule.EXACT);
        XWPFRun run = paragraphe.createRun();
        run.setFontSize(1);
        return paragraphe;
    }

    /** Grille d'une page : par rangée de cartes, une rangée d'Images puis, s'il y a des Écritures, une rangée de texte. */
    private static void grille(XWPFDocument document, Contenu contenu, PageFicheVue page, Mise mise) {
        List<CarteFicheVue> cartes = page.cartes();
        int rangeesCartes = (cartes.size() + mise.colonnes() - 1) / mise.colonnes();
        boolean avecTexte = !contenu.ecritures().isEmpty();
        XWPFTable tableau = document.createTable(rangeesCartes * (avecTexte ? 2 : 1), mise.colonnes());
        preparerTableau(tableau, mise);
        for (int rangee = 0; rangee < rangeesCartes; rangee++) {
            XWPFTableRow images = tableau.getRow(rangee * (avecTexte ? 2 : 1));
            hauteur(images, mise.hauteurImage(), TableRowHeightRule.EXACT);
            XWPFTableRow textes = avecTexte ? tableau.getRow(rangee * 2 + 1) : null;
            if (textes != null) {
                // Au moins : une forme longue qui passe à la ligne n'est jamais coupée.
                hauteur(textes, mise.hauteurTexte(), TableRowHeightRule.AT_LEAST);
            }
            for (int colonne = 0; colonne < mise.colonnes(); colonne++) {
                XWPFTableCell celluleImage = images.getCell(colonne);
                largeur(celluleImage, mise.largeurColonne());
                XWPFTableCell celluleTexte = textes == null ? null : textes.getCell(colonne);
                if (celluleTexte != null) {
                    largeur(celluleTexte, mise.largeurColonne());
                }
                int index = rangee * mise.colonnes() + colonne;
                if (index < cartes.size()) {
                    CarteFicheVue carte = cartes.get(index);
                    image(celluleImage, carte, contenu.fichiers(), mise);
                    if (celluleTexte != null) {
                        lignes(celluleTexte, carte, contenu);
                    }
                }
            }
        }
    }

    private static void preparerTableau(XWPFTable tableau, Mise mise) {
        CTTblPr proprietes = tableau.getCTTbl().getTblPr() == null ? tableau.getCTTbl().addNewTblPr()
                : tableau.getCTTbl().getTblPr();
        if (proprietes.isSetTblBorders()) {
            proprietes.unsetTblBorders();
        }
        if (proprietes.isSetTblStyle()) {
            proprietes.unsetTblStyle();
        }
        (proprietes.isSetTblLayout() ? proprietes.getTblLayout() : proprietes.addNewTblLayout())
                .setType(STTblLayoutType.FIXED);
        largeur(proprietes.isSetTblW() ? proprietes.getTblW() : proprietes.addNewTblW(), LARGEUR_UTILE);
        largeur(proprietes.isSetTblCellSpacing() ? proprietes.getTblCellSpacing() : proprietes.addNewTblCellSpacing(),
                ESPACEMENT_CELLULES);
        tableau.setCellMargins(MARGE_CELLULE, MARGE_CELLULE, MARGE_CELLULE, MARGE_CELLULE);
        CTTblGrid grille = tableau.getCTTbl().getTblGrid() == null ? tableau.getCTTbl().addNewTblGrid()
                : tableau.getCTTbl().getTblGrid();
        while (grille.sizeOfGridColArray() > 0) {
            grille.removeGridCol(0);
        }
        for (int colonne = 0; colonne < mise.colonnes(); colonne++) {
            grille.addNewGridCol().setW(BigInteger.valueOf(mise.largeurColonne()));
        }
    }

    private static void hauteur(XWPFTableRow rangee, int hauteur, TableRowHeightRule regle) {
        rangee.setHeight(hauteur);
        rangee.setHeightRule(regle);
        rangee.setCantSplitRow(true);
    }

    private static void largeur(XWPFTableCell cellule, int largeur) {
        largeur(proprietes(cellule).isSetTcW() ? proprietes(cellule).getTcW() : proprietes(cellule).addNewTcW(),
                largeur);
    }

    private static void largeur(CTTblWidth mesure, int largeur) {
        mesure.setType(STTblWidth.DXA);
        mesure.setW(BigInteger.valueOf(largeur));
    }

    private static CTTcPr proprietes(XWPFTableCell cellule) {
        return cellule.getCTTc().isSetTcPr() ? cellule.getCTTc().getTcPr() : cellule.getCTTc().addNewTcPr();
    }

    /** Cellule de l'Image : l'Image réduite à la cellule, ou un cadre vide bordé, légendé pour une Image supprimée. */
    private static void image(XWPFTableCell cellule, CarteFicheVue carte, Map<UUID, FichierImageVue> fichiers,
            Mise mise) {
        proprietes(cellule).addNewVAlign().setVal(STVerticalJc.CENTER);
        XWPFParagraph paragraphe = cellule.getParagraphs().get(0);
        paragraphe.setAlignment(ParagraphAlignment.CENTER);
        paragraphe.setSpacingBefore(0);
        paragraphe.setSpacingAfter(0);
        Optional<FichierImageVue> fichier = carte.image() == null ? Optional.empty()
                : Optional.ofNullable(fichiers.get(carte.image().id()));
        Optional<int[]> dimensions = fichier.flatMap(lu -> dimensions(lu.octets()));
        if (fichier.isPresent() && dimensions.isPresent()
                && placerImage(paragraphe, carte, fichier.get(), dimensions.get(), mise)) {
            return;
        }
        // Cadre vide : Mot à illustrer, Image supprimée, ou fichier illisible (sans légende, comme dans l'Aperçu).
        CTTcBorders bordures = proprietes(cellule).addNewTcBorders();
        for (CTBorder bordure : List.of(bordures.addNewTop(), bordures.addNewLeft(), bordures.addNewBottom(),
                bordures.addNewRight())) {
            bordure.setVal(STBorder.SINGLE);
            bordure.setSz(BigInteger.valueOf(6));
            bordure.setSpace(BigInteger.ZERO);
            bordure.setColor(TRAIT);
        }
        if (carte.cadreVide() == CadreVideFiche.IMAGE_SUPPRIMEE) {
            XWPFRun legende = texte(paragraphe.createRun(), LEGENDE_IMAGE_SUPPRIMEE, POLICE_SCRIPT, TAILLE_LEGENDE);
            legende.setColor(TRAIT);
        }
    }

    /**
     * Place l'Image, réduite pour tenir dans la cellule, proportions gardées, jamais agrandie au-delà de sa taille
     * native ; faux (et rien de placé) si POI refuse le fichier : la carte devient un cadre vide sans légende.
     */
    private static boolean placerImage(XWPFParagraph paragraphe, CarteFicheVue carte, FichierImageVue fichier,
            int[] dimensions, Mise mise) {
        int largeurMax = mise.largeurColonne() - 2 * MARGE_CELLULE - 40;
        int hauteurMax = mise.hauteurImage() - 2 * MARGE_CELLULE - RESERVE_PARAGRAPHE_IMAGE;
        double echelle = Math.min(TWIPS_PAR_PIXEL,
                Math.min((double) largeurMax / dimensions[0], (double) hauteurMax / dimensions[1]));
        double largeurPoints = dimensions[0] * echelle / 20.0;
        double hauteurPoints = dimensions[1] * echelle / 20.0;
        XWPFRun run = paragraphe.createRun();
        run.setFontSize(1);
        try (InputStream octets = new ByteArrayInputStream(fichier.octets())) {
            PictureType type = switch (fichier.typeMime()) {
                case "image/png" -> PictureType.PNG;
                case "image/jpeg" -> PictureType.JPEG;
                default -> throw new IllegalArgumentException("Type d'image refusé : " + fichier.typeMime());
            };
            run.addPicture(octets, type, nettoyer(carte.forme()) + (type == PictureType.PNG ? ".png" : ".jpg"),
                    Units.toEMU(largeurPoints), Units.toEMU(hauteurPoints));
            return true;
        } catch (IOException | InvalidFormatException | RuntimeException refus) {
            paragraphe.removeRun(paragraphe.getRuns().indexOf(run));
            return false;
        }
    }

    /** Cellule de texte : une ligne par Écriture, dans sa police, au texte de l'Aperçu. */
    private static void lignes(XWPFTableCell cellule, CarteFicheVue carte, Contenu contenu) {
        proprietes(cellule).addNewVAlign().setVal(STVerticalJc.TOP);
        boolean premiere = true;
        for (EcritureFiche ecriture : contenu.ecritures()) {
            XWPFParagraph paragraphe = premiere ? cellule.getParagraphs().get(0) : cellule.addParagraph();
            premiere = false;
            paragraphe.setAlignment(ParagraphAlignment.CENTER);
            paragraphe.setSpacingBefore(0);
            paragraphe.setSpacingAfter(0);
            paragraphe.setSpacingBetween(TAILLE_LIGNE * INTERLIGNE, LineSpacingRule.EXACT);
            texte(paragraphe.createRun(),
                    EcrituresFiche.texte(carte.forme(), carte.article(), ecriture, contenu.afficherArticle()),
                    police(ecriture), TAILLE_LIGNE);
        }
    }

    static String police(EcritureFiche ecriture) {
        return switch (ecriture) {
            case CAPITALES, SCRIPT -> POLICE_SCRIPT;
            case CURSIVE -> POLICE_CURSIVE;
            case ARIAL -> POLICE_ARIAL;
        };
    }

    private static XWPFRun texte(XWPFRun run, String texte, String police, int taille) {
        run.setText(nettoyer(texte));
        run.setFontFamily(police);
        run.setFontSize(taille);
        run.setLang(LANGUE);
        return run;
    }

    /** Texte sans caractère de contrôle interdit en XML, qu'un .docx ne peut pas contenir. */
    static String nettoyer(String texte) {
        return texte.replaceAll(CONTROLES_INTERDITS, "");
    }

    /** Largeur et hauteur en pixels d'un JPEG ou d'un PNG, sans le décoder ; vide s'il est illisible. */
    private static Optional<int[]> dimensions(byte[] octets) {
        try (ImageInputStream entree = ImageIO.createImageInputStream(new ByteArrayInputStream(octets))) {
            if (entree == null) {
                return Optional.empty();
            }
            Iterator<ImageReader> lecteurs = ImageIO.getImageReaders(entree);
            if (!lecteurs.hasNext()) {
                return Optional.empty();
            }
            ImageReader lecteur = lecteurs.next();
            try {
                lecteur.setInput(entree);
                int largeur = lecteur.getWidth(0);
                int hauteur = lecteur.getHeight(0);
                return largeur > 0 && hauteur > 0 ? Optional.of(new int[] { largeur, hauteur }) : Optional.empty();
            } finally {
                lecteur.dispose();
            }
        } catch (IOException | RuntimeException illisible) {
            return Optional.empty();
        }
    }

    // --- Polices intégrées (ECMA-376 Partie 1, § 17.8.1) ---

    /** Intègre Andika (titre, crédits, script, capitales), et Playwrite FR Moderne seulement s'il y a des lignes cursives. */
    private static void integrerPolices(XWPFDocument document, List<EcritureFiche> ecritures)
            throws IOException, InvalidFormatException {
        OPCPackage paquet = document.getPackage();
        PackagePart principal = document.getPackagePart();
        PackagePart tablePolices = principal.getRelationshipsByType(XWPFRelation.FONT_TABLE.getRelation()).size() > 0
                ? principal.getRelatedPart(
                        principal.getRelationshipsByType(XWPFRelation.FONT_TABLE.getRelation()).getRelationship(0))
                : creerTablePolices(paquet, principal);
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                .append("<w:fonts xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"")
                .append(" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">");
        int numero = 1;
        for (PoliceIntegree police : POLICES_INTEGREES) {
            if (police.nom().equals(POLICE_CURSIVE) && !ecritures.contains(EcritureFiche.CURSIVE)) {
                continue;
            }
            String cle = "{" + UUID.randomUUID().toString().toUpperCase(Locale.ROOT) + "}";
            PackagePartName nom = PackagingURIHelper.createPartName("/word/fonts/font" + numero++ + ".odttf");
            PackagePart partie = paquet.createPart(nom, TYPE_POLICE_MASQUEE);
            try (OutputStream sortie = partie.getOutputStream()) {
                sortie.write(masquer(PolicesFiche.octets(police.ressource()), cle));
            }
            URI cible = PackagingURIHelper.relativizeURI(tablePolices.getPartName().getURI(), nom.getURI());
            PackageRelationship relation = tablePolices.addRelationship(cible, TargetMode.INTERNAL, RELATION_POLICE);
            xml.append("<w:font w:name=\"").append(police.nom()).append("\">")
                    .append("<w:charset w:val=\"00\"/><w:family w:val=\"").append(police.famille()).append("\"/>")
                    .append("<w:pitch w:val=\"variable\"/>")
                    .append("<w:embedRegular r:id=\"").append(relation.getId()).append("\" w:fontKey=\"").append(cle)
                    .append("\"/></w:font>");
        }
        xml.append("<w:font w:name=\"").append(POLICE_ARIAL).append("\"><w:panose1 w:val=\"020B0604020202020204\"/>")
                .append("<w:charset w:val=\"00\"/><w:family w:val=\"swiss\"/><w:pitch w:val=\"variable\"/></w:font>")
                .append("</w:fonts>");
        try (OutputStream sortie = tablePolices.getOutputStream()) {
            sortie.write(xml.toString().getBytes(StandardCharsets.UTF_8));
        }
        CTSettings reglages = document.getSettings().getCTSettings();
        if (!reglages.isSetEmbedTrueTypeFonts()) {
            reglages.addNewEmbedTrueTypeFonts();
        }
    }

    private static PackagePart creerTablePolices(OPCPackage paquet, PackagePart principal)
            throws InvalidFormatException {
        PackagePartName nom = PackagingURIHelper.createPartName("/word/fontTable.xml");
        PackagePart partie = paquet.createPart(nom, TYPE_TABLE_POLICES);
        principal.addRelationship(PackagingURIHelper.relativizeURI(principal.getPartName().getURI(), nom.getURI()),
                TargetMode.INTERNAL, XWPFRelation.FONT_TABLE.getRelation());
        return partie;
    }

    /**
     * Police masquée : copie de la police dont les 32 premiers octets sont combinés par XOR à la clé, les 16 octets du
     * GUID {@code cle} lus du dernier au premier (ECMA-376 Partie 1, § 17.8.1).
     */
    static byte[] masquer(byte[] police, String cle) {
        byte[] cleOctets = cleDe(cle);
        byte[] masquee = police.clone();
        for (int index = 0; index < 32 && index < masquee.length; index++) {
            masquee[index] ^= cleOctets[index % 16];
        }
        return masquee;
    }

    /** Les 16 octets de la clé de masquage : ceux du GUID, du dernier au premier. */
    static byte[] cleDe(String cle) {
        String hexa = cle.replace("{", "").replace("}", "").replace("-", "");
        byte[] octets = new byte[16];
        for (int index = 0; index < 16; index++) {
            int debut = hexa.length() - 2 * (index + 1);
            octets[index] = (byte) Integer.parseInt(hexa.substring(debut, debut + 2), 16);
        }
        return octets;
    }

    /** Fichiers TTF des polices OFL, lus une fois dans le classpath. */
    private static final class PolicesFiche {

        private static final Map<String, byte[]> OCTETS = Map.of(
                POLICES_INTEGREES.get(0).ressource(), lire(POLICES_INTEGREES.get(0).ressource()),
                POLICES_INTEGREES.get(1).ressource(), lire(POLICES_INTEGREES.get(1).ressource()));

        static byte[] octets(String ressource) {
            return OCTETS.get(ressource);
        }

        private static byte[] lire(String ressource) {
            try (InputStream entree = ExportWord.class.getClassLoader().getResourceAsStream(ressource)) {
                if (entree == null) {
                    throw new IllegalStateException("Police absente du classpath : " + ressource);
                }
                return entree.readAllBytes();
            } catch (IOException erreur) {
                throw new UncheckedIOException(erreur);
            }
        }
    }
}
