package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldguard.protection.flags.Flags;
import fr.eriniumgroup.roleplay.protection.logic.PassiveRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.List;

/** Un nuage de potion n'applique ses effets dangereux qu'à qui la zone le permet, comme le plugin. */
@Mixin(AreaEffectCloud.class)
public abstract class AreaEffectCloudMixin {

    @Shadow
    private Potion potion;

    @Shadow
    @Final
    private List<MobEffectInstance> effects;

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private <T extends Entity> List<T> eriniumCloud(Level level, Class<T> type, AABB box) {
        AreaEffectCloud self = (AreaEffectCloud) (Object) this;
        List<T> victims = level.getEntitiesOfClass(type, box);
        if (level instanceof ServerLevel server) {
            List<MobEffectInstance> all = new ArrayList<>(potion.getEffects());
            all.addAll(effects);
            if (PassiveRules.isDamaging(all)) {
                victims.removeIf(victim -> victim instanceof LivingEntity living && PassiveRules.refusesEffect(server,
                        living, self.getOwner(), self, Flags.POTION_SPLASH, true));
            }
        }
        return victims;
    }
}
