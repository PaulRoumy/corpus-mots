package fr.corpusmots.vocabulaire.persistance;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class MotRepository implements PanacheRepositoryBase<Mot, UUID> {

    /**
     * Insère le Mot de clé {@code formeCle} s'il n'existe pas encore ({@code ON CONFLICT DO NOTHING}) : jamais d'erreur
     * de doublon, même face à une insertion concurrente, qui fait attendre cette requête jusqu'à sa fin.
     * {@code forme_recherche} vaut {@code unaccent(forme_cle)} (AD-10). Un {@code article} non nul est enregistré à
     * l'insertion, ou complète celui d'un Mot existant qui n'en a pas ; il ne remplace jamais un article enregistré.
     *
     * @return vrai si l'article d'un Mot existant vient d'être complété
     */
    public boolean insererSiAbsent(String forme, String formeCle, String article) {
        int inseres = getEntityManager().createNativeQuery(
                "insert into mot (forme, forme_cle, forme_recherche, article)"
                        + " values (:forme, :cle, unaccent(:cle), cast(:article as text))"
                        + " on conflict (forme_cle) do nothing")
                .setParameter("forme", forme)
                .setParameter("cle", formeCle)
                .setParameter("article", article)
                .executeUpdate();
        if (article == null || inseres > 0) {
            return false;
        }
        return getEntityManager().createNativeQuery(
                "update mot set article = :article where forme_cle = :cle and article is null")
                .setParameter("article", article)
                .setParameter("cle", formeCle)
                .executeUpdate() > 0;
    }

    /**
     * Complète l'article du Mot {@code id} s'il n'en a pas ; ne remplace jamais un article enregistré.
     *
     * @return vrai si l'article vient d'être complété
     */
    public boolean completerArticle(UUID id, String article) {
        return getEntityManager()
                .createNativeQuery("update mot set article = :article where id = :id and article is null")
                .setParameter("article", article)
                .setParameter("id", id)
                .executeUpdate() > 0;
    }

    public Optional<Mot> parCle(String formeCle) {
        return find("formeCle", formeCle).firstResultOptional();
    }

    /**
     * Mots dont {@code forme_recherche} égale {@code unaccent(formeCle)} : même forme sans casse ni accents (« cote »
     * trouve « côte » et « côté »), sans recherche partielle. {@code formeCle} est une clé de {@code Lexique} ;
     * l'égalité est calculée comme à l'insertion ({@link #insererSiAbsent}) et servie par l'index trigramme
     * ({@code gin_trgm_ops} accepte l'égalité).
     */
    @SuppressWarnings("unchecked")
    public List<Mot> parFormeRecherche(String formeCle) {
        return getEntityManager().createNativeQuery(
                "select m.id, m.forme, m.forme_cle, m.article, m.cree_le from mot m"
                        + " where m.forme_recherche = unaccent(:cle)", Mot.class)
                .setParameter("cle", formeCle)
                .getResultList();
    }

    /** Mots de ces identifiants ; les identifiants inconnus sont ignorés. */
    public List<Mot> lire(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : list("id in ?1", ids);
    }
}
