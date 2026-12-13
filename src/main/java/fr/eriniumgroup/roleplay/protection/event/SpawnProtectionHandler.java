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
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Ce qui apparaît dans le monde : créatures, foudre, orbes d'expérience. */
public final class SpawnProtectionHandler {

    /** Les entités en cours de changement de dimension : leur arrivée rejoue l'événement d'apparition. */
    private static final Set<UUID> TRAVELLING = new HashSet<>();

    private SpawnProtectionHandler() {
    }

    /** En dernier : un voyage annulé par un autre mod n'est pas retenu. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTravel(EntityTravelToDimensionEvent event) {
        TRAVELLING.add(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        // Une entité relue du disque, ou qui arrive d'une autre dimension, existait déjà : la refuser la détruirait.
        if (TRAVELLING.remove(entity.getUUID()) || event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        boolean refused;
        if (entity instanceof LightningBolt) {
            refused = ProtectionGuard.denies(level, entity.blockPosition(), Flags.LIGHTNING);
        } else if (entity instanceof ExperienceOrb) {
            refused = ProtectionGuard.denies(level, entity.blockPosition(), Flags.EXP_DROPS);
        } else if (entity instanceof AreaEffectCloud cloud) {
            refused = ProtectionFeature.isRunning() && PassiveRules.refusesCloud(level, cloud);
        } else if (entity instanceof Mob mob) {
            // Comme le plugin : un familier apprivoisé peut toujours apparaître.
            boolean tamed = mob instanceof TamableAnimal animal && animal.isTame();
            refused = !tamed && ProtectionFeature.refusesSpawn(level, mob);
        } else {
            return;
        }
        if (refused) {
            event.setCanceled(true);
        }
    }
}
