package fr.eriniumgroup.roleplay.protection.event;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import javax.annotation.Nullable;

/** Ce qu'un distributeur lance reste jugé depuis sa case, pas depuis l'endroit où il est arrivé. */
public final class DispenserProtectionHandler {

    /** La case du distributeur qui tire en ce moment ; fil du serveur seulement. */
    @Nullable
    private static BlockPos firing;

    private DispenserProtectionHandler() {
    }

    public static void begin(BlockPos dispenser) {
        firing = dispenser.immutable();
    }

    public static void end() {
        firing = null;
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (firing != null && !event.getLevel().isClientSide()
                && (entity instanceof Projectile || entity instanceof PrimedTnt)) {
            ProtectionGuard.markOrigin(entity, firing);
        }
    }

    /**
     * Sans lanceur, la petite boule de feu allume et la flèche enflammée amorce sans aucun événement de bloc : l'impact est
     * jugé ici, depuis la case du distributeur.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onImpact(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (!(projectile.level() instanceof ServerLevel level) || !ProtectionFeature.isRunning()
                || !(event.getRayTraceResult() instanceof BlockHitResult hit)) {
            return;
        }
        BlockPos origin = ProtectionGuard.markedOrigin(projectile);
        if (origin == null) {
            return;
        }
        boolean refused;
        if (projectile instanceof SmallFireball) {
            BlockPos target = hit.getBlockPos().relative(hit.getDirection());
            refused = ProtectionGuard.denies(level, target, Flags.GHAST_FIREBALL)
                    || !ProtectionGuard.allowsFrom(level, origin, target, Flags.BLOCK_PLACE, Flags.LIGHTER);
        } else if (projectile instanceof ThrownPotion) {
            // Une potion persistante laisse un nuage là où elle tombe : il ne doit pas naître dans la zone.
            refused = !ProtectionGuard.allowsFrom(level, origin, hit.getBlockPos().relative(hit.getDirection()),
                    Flags.POTION_SPLASH);
        } else {
            refused = projectile.isOnFire() && level.getBlockState(hit.getBlockPos()).is(Blocks.TNT)
                    && !ProtectionGuard.allowsFrom(level, origin, hit.getBlockPos(), Flags.BLOCK_BREAK, Flags.TNT);
        }
        if (refused) {
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE);
            projectile.discard();
        }
    }
}
