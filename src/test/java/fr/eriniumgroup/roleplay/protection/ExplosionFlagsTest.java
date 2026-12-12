package fr.eriniumgroup.roleplay.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.ExplosionFlags;
import fr.eriniumgroup.roleplay.protection.logic.ExplosionFlags.ExplosionSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;

/** Chaque origine d'explosion repond a un seul flag. */
class ExplosionFlagsTest {

    @Test
    void eachSourceHasItsFlag() {
        assertSame(Flags.CREEPER_EXPLOSION, ExplosionFlags.of(ExplosionSource.CREEPER));
        assertSame(Flags.GHAST_FIREBALL, ExplosionFlags.of(ExplosionSource.GHAST_FIREBALL));
        assertSame(Flags.TNT, ExplosionFlags.of(ExplosionSource.TNT));
        assertSame(Flags.WITHER_DAMAGE, ExplosionFlags.of(ExplosionSource.WITHER));
        assertSame(Flags.OTHER_EXPLOSION, ExplosionFlags.of(ExplosionSource.OTHER));
    }
}
