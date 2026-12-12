package fr.eriniumgroup.roleplay.protection.event;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import fr.eriniumgroup.roleplay.protection.logic.ExplosionFlags;
import fr.eriniumgroup.roleplay.protection.logic.ExplosionFlags.ExplosionSource;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;

/**
 * Retire d'une explosion les blocs et les entites proteges. Contrairement au plugin, l'explosion a lieu : seules les
 * positions refusees sont epargnees.
 */
public final class ExplosionProtectionHandler {

    private ExplosionProtectionHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ProtectionFeature.isRunning()) {
            return;
        }
        StateFlag flag = ExplosionFlags.of(sourceOf(event.getExplosion().getDirectSourceEntity()));
        // Retirer la position empeche aussi le feu qu'une boule de feu y allumerait.
        event.getAffectedBlocks().removeIf(pos -> !ProtectionGuard.allows(level, pos, null, flag));

        // regions.explosion-flags-block-entity-damage : le refus protege aussi les joueurs et les animaux.
        boolean spareLiving = WorldGuard.getInstance().getPlatform().getGlobalStateManager()
                .get(ForgeWorlds.world(level)).explosionFlagCancellation;
        event.getAffectedEntities().removeIf(entity -> isSpared(level, entity, flag, spareLiving));
    }

    private static ExplosionSource sourceOf(@Nullable Entity source) {
        if (source instanceof Creeper) {
            return ExplosionSource.CREEPER;
        }
        if (source instanceof PrimedTnt || source instanceof MinecartTNT) {
            return ExplosionSource.TNT;
        }
        if (source instanceof LargeFireball) {
            return ExplosionSource.GHAST_FIREBALL;
        }
        if (source instanceof WitherBoss || source instanceof WitherSkull) {
            return ExplosionSource.WITHER;
        }
        return ExplosionSource.OTHER;
    }

    private static boolean isSpared(ServerLevel level, Entity entity, StateFlag flag, boolean spareLiving) {
        boolean decoration = entity instanceof HangingEntity || entity instanceof ArmorStand;
        if ((decoration || spareLiving) && !allows(level, entity, flag)) {
            return true;
        }
        if (entity instanceof ItemFrame) {
            return !allows(level, entity, Flags.ENTITY_ITEM_FRAME_DESTROY);
        }
        return entity instanceof Painting && !allows(level, entity, Flags.ENTITY_PAINTING_DESTROY);
    }

    private static boolean allows(ServerLevel level, Entity entity, StateFlag flag) {
        return ProtectionGuard.allows(level, entity.blockPosition(), null, flag);
    }
}
