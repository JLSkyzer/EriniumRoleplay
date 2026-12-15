package fr.eriniumgroup.roleplay.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.RegionShape;
import fr.eriniumgroup.roleplay.protection.page.FlagMeta;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Ce que la page reçoit d'une forme et d'une valeur de flag. */
class RegionPageTextTest {

    private static RegionShape.Column at(int x, int z) {
        return new RegionShape.Column(x, z);
    }

    @Test
    void unPaveADesQuatreCoinsQuiEnglobentSesBlocs() {
        RegionShape cuboid = new RegionShape("a", 0, RegionShape.Kind.CUBOID, 0, 10, List.of(at(0, 0), at(2, 4)));
        assertEquals(List.of(at(0, 0), at(3, 0), at(3, 5), at(0, 5)), cuboid.footprint());
    }

    @Test
    void unPolygoneGardeSesSommets() {
        List<RegionShape.Column> vertices = List.of(at(0, 0), at(5, 0), at(2, 6));
        assertEquals(vertices,
                new RegionShape("p", 0, RegionShape.Kind.POLYGON, 0, 10, vertices).footprint());
    }

    /** La page renvoie le texte reçu : une espace après la virgule entrerait dans la valeur suivante. */
    @Test
    void unEnsembleSEcritSansEspaces() {
        assertEquals("alpha,beta", FlagMeta.text(Flags.NONPLAYER_PROTECTION_DOMAINS,
                new LinkedHashSet<>(List.of("beta", "alpha"))));
    }
}
