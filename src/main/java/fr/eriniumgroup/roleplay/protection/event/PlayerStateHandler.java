package fr.eriniumgroup.roleplay.protection.event;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import fr.eriniumgroup.roleplay.protection.logic.PlayerStateRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Dégâts et faim d'un joueur dans une région : {@code invincible}, {@code fall-damage}, {@code natural-hunger-drain}. */
public final class PlayerStateHandler {

    private PlayerStateHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(LivingAttackEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        DamageSource source = event.getSource();
        // /kill et le vide passent : sinon un joueur tombé sous le monde y resterait.
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && PlayerStateRules.isInvincible(player)) {
            event.setCanceled(true);
            player.clearFire();
            removeAttacker(player, source.getEntity());
        } else if ((source.is(DamageTypes.FALL) || source.is(DamageTypes.FLY_INTO_WALL))
                && PlayerStateRules.refuses(player, Flags.FALL_DAMAGE)) {
            event.setCanceled(true);
        }
    }

    /** Option {@code invincibility-removes-mobs} : la bête qui frappe un invincible disparaît. */
    private static void removeAttacker(ServerPlayer player, Entity attacker) {
        if (attacker instanceof LivingEntity && !(attacker instanceof Player)
                && !(attacker instanceof TamableAnimal pet && pet.isTame())
                && WorldGuard.getInstance().getPlatform().getGlobalStateManager()
                .get(ForgeWorlds.world(player.serverLevel())).regionInvinciblityRemovesMobs) {
            attacker.discard();
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (!ProtectionFeature.isRunning() || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        if (event.phase == TickEvent.Phase.END) {
            // Forge n'annonce pas l'embrasement : le feu d'un invincible s'éteint à la fin du tick.
            if (player.isOnFire() && PlayerStateRules.isInvincible(player)) {
                player.clearFire();
            }
            return;
        }
        FoodData food = player.getFoodData();
        // La saturation baisse toujours ; une fois vide, l'effort n'entame plus la barre de faim.
        if (food.getSaturationLevel() <= 0.0F && food.getExhaustionLevel() > 0.0F
                && (PlayerStateRules.isInvincible(player) || PlayerStateRules.refuses(player, Flags.HUNGER_DRAIN))) {
            food.setExhaustion(0.0F);
        }
    }
}
