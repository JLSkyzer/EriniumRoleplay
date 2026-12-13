package fr.eriniumgroup.roleplay.protection.event;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.logic.PassiveRules;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Ce qui apparaît dans le monde : créatures, foudre, orbes d'expérience. */
public final class SpawnProtectionHandler {

    /**
     * Marque d'une entité déjà admise dans un monde. Elle la suit sur le disque, dans la sauvegarde d'un joueur (monture)
     * et d'un monde à l'autre (portail, {@code /tp}) : la refuser à ce retour la détruirait. La valeur est la version.
     */
    private static final String ADMITTED = "erinium_roleplay:admitted";

    private SpawnProtectionHandler() {
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level) || entity.getPersistentData().contains(ADMITTED)) {
            return;
        }
        if (!event.loadedFromDisk() && refuses(level, entity)) {
            event.setCanceled(true);
        } else if (entity instanceof Mob || entity instanceof ExperienceOrb || entity instanceof AreaEffectCloud) {
            entity.getPersistentData().putInt(ADMITTED, 1);
        }
    }

    private static boolean refuses(ServerLevel level, Entity entity) {
        if (entity instanceof LightningBolt) {
            return ProtectionGuard.denies(level, entity.blockPosition(), Flags.LIGHTNING);
        }
        if (entity instanceof ExperienceOrb) {
            return ProtectionGuard.denies(level, entity.blockPosition(), Flags.EXP_DROPS);
        }
        if (entity instanceof AreaEffectCloud cloud) {
            return ProtectionFeature.isRunning() && PassiveRules.refusesCloud(level, cloud);
        }
        if (entity instanceof Mob mob) {
            // Comme le plugin : un familier apprivoisé peut toujours apparaître.
            boolean tamed = mob instanceof TamableAnimal animal && animal.isTame();
            return !tamed && ProtectionFeature.refusesSpawn(level, mob);
        }
        return false;
    }
}
