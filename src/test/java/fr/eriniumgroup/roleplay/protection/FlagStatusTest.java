package fr.eriniumgroup.roleplay.protection;

import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.protection.logic.FlagStatus;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Un flag qu'on peut poser doit dire s'il agit. */
class FlagStatusTest {

    @Test
    void everyRegisteredFlagIsClassified() throws IllegalAccessException {
        List<String> missing = new ArrayList<>();
        int count = 0;
        for (Field field : Flags.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && Flag.class.isAssignableFrom(field.getType())) {
                Flag<?> flag = (Flag<?>) field.get(null);
                count++;
                if (!FlagStatus.isListed(flag)) {
                    missing.add(flag.getName());
                }
            }
        }
        assertEquals(List.of(), missing);
        assertTrue(count > 100, "flags lus : " + count);
    }

    @Test
    void breezeAndWindChargeAreNotApplicable() {
        assertEquals(FlagStatus.NOT_APPLICABLE, FlagStatus.of(Flags.WIND_CHARGE_BURST));
        assertEquals(FlagStatus.NOT_APPLICABLE, FlagStatus.of(Flags.BREEZE_WIND_CHARGE));
    }

    @Test
    void entryIsAppliedByTheMovementHandler() {
        assertEquals(FlagStatus.ENFORCED, FlagStatus.of(Flags.ENTRY));
    }

    @Test
    void aFlagAddedByAnotherModIsPending() {
        assertEquals(FlagStatus.PENDING, FlagStatus.of(new StateFlag("inconnu-des-essais", true)));
    }

    @Test
    void flagsAppliedByTheHandlersAreEnforced() {
        for (Flag<?> flag : List.of(Flags.BLOCK_BREAK, Flags.CHEST_ACCESS, Flags.PVP, Flags.CREEPER_EXPLOSION,
                Flags.PISTONS, Flags.ITEM_DROP, Flags.DENY_MESSAGE)) {
            assertEquals(FlagStatus.ENFORCED, FlagStatus.of(flag), flag.getName());
        }
    }
}
