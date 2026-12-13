package fr.eriniumgroup.roleplay.protection.event;

import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Explosion;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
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
 * positions refusees sont epargnees. Comme lui, une explosion est jugee comme une construction : par les droits du joueur
 * qui l'a provoquee, sinon par la zone d'ou elle part. Un flag d'explosion refuse l'interdit en plus, pour tous.
 */
public final class ExplosionProtectionHandler {

    private ExplosionProtectionHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !ProtectionFeature.isRunning()) {
            return;
        }
        Blast blast = Blast.of(level, event.getExplosion());
        // Retirer la position empeche aussi le feu qu'une boule de feu y allumerait.
        event.getAffectedBlocks().removeIf(pos -> ProtectionGuard.denies(level, pos, blast.flag())
                || !blast.mayDestroy(pos, blast.blockFlags()));

        // regions.explosion-flags-block-entity-damage : le flag d'explosion protege aussi les joueurs et les monstres.
        boolean spareLiving = WorldGuard.getInstance().getPlatform().getGlobalStateManager()
                .get(ForgeWorlds.world(level)).explosionFlagCancellation;
        event.getAffectedEntities().removeIf(entity -> isSpared(blast, entity, spareLiving));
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

    private static boolean isSpared(Blast blast, Entity entity, boolean spareLiving) {
        ServerLevel level = blast.level();
        BlockPos pos = entity.blockPosition();
        boolean decoration = entity instanceof HangingEntity || entity instanceof ArmorStand;
        if ((decoration || spareLiving) && ProtectionGuard.denies(level, pos, blast.flag())) {
            return true;
        }
        if (entity instanceof ItemFrame && ProtectionGuard.denies(level, pos, Flags.ENTITY_ITEM_FRAME_DESTROY)
                || entity instanceof Painting && ProtectionGuard.denies(level, pos, Flags.ENTITY_PAINTING_DESTROY)) {
            return true;
        }
        if (decoration || entity instanceof EndCrystal) {
            return !blast.mayDestroy(pos);
        }
        if (entity instanceof Boat || entity instanceof AbstractMinecart) {
            return !blast.mayDestroy(pos, Flags.DESTROY_VEHICLE);
        }
        return entity instanceof PathfinderMob && !(entity instanceof Enemy)
                && !blast.mayDestroy(pos, Flags.DAMAGE_ANIMALS);
    }

    /** Une explosion et ce qui la juge : son flag, le joueur qui en repond, a defaut son point de depart. */
    private record Blast(ServerLevel level, StateFlag flag, StateFlag[] blockFlags, @Nullable ServerPlayer actor,
                         BlockPos origin) {

        static Blast of(ServerLevel level, Explosion explosion) {
            Entity direct = explosion.getDirectSourceEntity();
            ExplosionSource source = sourceOf(direct);
            StateFlag[] blockFlags = source == ExplosionSource.TNT
                    ? new StateFlag[] {Flags.BLOCK_BREAK, Flags.TNT}
                    : new StateFlag[] {Flags.BLOCK_BREAK};
            ServerPlayer actor = explosion.getIndirectSourceEntity() instanceof ServerPlayer player ? player : null;
            // Sans entite (lit, ancre), le centre de l'explosion dit d'ou elle part.
            BlockPos origin = direct != null ? ProtectionGuard.originOf(direct) : BlockPos.containing(explosion.getPosition());
            return new Blast(level, ExplosionFlags.of(source), blockFlags, actor, origin);
        }

        boolean mayDestroy(BlockPos pos, StateFlag... flags) {
            return actor != null
                    ? ProtectionGuard.canBuild(actor, level, pos, null, flags)
                    : ProtectionGuard.allowsFrom(level, origin, pos, flags);
        }
    }
}
