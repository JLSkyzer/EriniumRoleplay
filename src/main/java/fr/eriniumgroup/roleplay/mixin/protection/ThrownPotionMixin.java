package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.PassiveRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/** Forge n'annonce pas qui une potion jetée atteint : les victimes protégées sont retirées de la liste. */
@Mixin(ThrownPotion.class)
public abstract class ThrownPotionMixin {

    @Redirect(method = "applySplash", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private <T extends Entity> List<T> eriniumSplash(Level level, Class<T> type, AABB box,
                                                     List<MobEffectInstance> effects, Entity direct) {
        ThrownPotion self = (ThrownPotion) (Object) this;
        List<T> victims = level.getEntitiesOfClass(type, box);
        if (level instanceof ServerLevel server) {
            boolean damaging = PassiveRules.isDamaging(effects);
            victims.removeIf(victim -> victim instanceof LivingEntity living && PassiveRules.refusesEffect(server, living,
                    self.getOwner(), self, Flags.POTION_SPLASH, damaging));
        }
        return victims;
    }
}
