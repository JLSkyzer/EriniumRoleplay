package fr.eriniumgroup.roleplay.protection.logic;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import fr.eriniumgroup.roleplay.protection.platform.ForgeWorldConfiguration;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

import javax.annotation.Nullable;
import java.util.Collection;

/**
 * Ce qui agit sans qu'un joueur frappe : fusées, potions, blocs pressés, œufs. L'auteur est le joueur qui en répond s'il y
 * en a un, sinon la case d'où l'entité vient.
 */
public final class PassiveRules {

    private PassiveRules() {
    }

    /** Une victime d'une fusée ou d'une potion, comme {@code onDamageEntity} du plugin avec le flag ajouté. */
    public static boolean refusesEffect(ServerLevel level, LivingEntity victim, @Nullable Entity thrower, Entity carrier,
                                        StateFlag flag, boolean damaging) {
        BlockPos pos = victim.blockPosition();
        if (victim instanceof Player || victim instanceof Enemy || victim instanceof AmbientCreature) {
            if (ProtectionGuard.denies(level, pos, flag)) {
                return true;
            }
            if (!damaging || !(victim instanceof ServerPlayer target) || target == thrower) {
                return false;
            }
            if (thrower instanceof ServerPlayer attacker) {
                return !ProtectionGuard.canPvp(attacker, target, level);
            }
            return thrower instanceof LivingEntity && !ProtectionGuard.allows(level, pos, target, Flags.MOB_DAMAGE);
        }
        StateFlag base = damaging && victim instanceof PathfinderMob ? Flags.DAMAGE_ANIMALS : Flags.INTERACT;
        return refusesBuild(level, pos, thrower, carrier, base, flag);
    }

    /** Le nuage d'une potion persistante, ou d'un creeper à effets, au moment où il apparaît. */
    public static boolean refusesCloud(ServerLevel level, AreaEffectCloud cloud) {
        Entity owner = cloud.getOwner();
        return refusesBuild(level, cloud.blockPosition(), owner, owner != null ? owner : cloud, Flags.POTION_SPLASH);
    }

    public static boolean isDamaging(Collection<MobEffectInstance> effects) {
        return effects.stream().anyMatch(instance -> instance.getEffect().getCategory() == MobEffectCategory.HARMFUL
                || instance.getEffect() == MobEffects.GLOWING || instance.getEffect() == MobEffects.BAD_OMEN);
    }

    /** Une plaque, un fil, un bouton ou une grande feuille actionnés par une entité. */
    public static boolean refusesPress(ServerLevel level, BlockPos pos, Entity entity, StateFlag flag) {
        Entity owner = entity instanceof Projectile projectile ? projectile.getOwner() : null;
        Entity actor = entity instanceof ServerPlayer ? entity : owner instanceof ServerPlayer ? owner : null;
        return refusesBuild(level, pos, actor, entity, Flags.INTERACT, flag);
    }

    /** Un œuf de tortue sur le point d'être cassé par une entité. */
    public static boolean refusesEggBreak(ServerLevel level, BlockPos pos, Entity entity) {
        if (!ProtectionFeature.isRunning()) {
            return false;
        }
        ForgeWorldConfiguration config = (ForgeWorldConfiguration) WorldGuard.getInstance().getPlatform()
                .getGlobalStateManager().get(ForgeWorlds.world(level));
        if (entity instanceof Player ? config.disablePlayerTurtleEggTrampling : config.disableCreatureTurtleEggTrampling) {
            return true;
        }
        return refusesBuild(level, pos, entity instanceof ServerPlayer ? entity : null, entity,
                Flags.BLOCK_BREAK, Flags.TRAMPLE_BLOCKS);
    }

    private static boolean refusesBuild(ServerLevel level, BlockPos pos, @Nullable Entity actor, Entity carrier,
                                        StateFlag... flags) {
        if (actor instanceof ServerPlayer player) {
            return !ProtectionGuard.canBuild(player, level, pos, null, flags);
        }
        return !ProtectionGuard.allowsFrom(level, ProtectionGuard.originOf(carrier), pos, flags);
    }
}
