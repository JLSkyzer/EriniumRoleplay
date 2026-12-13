package fr.eriniumgroup.roleplay.mixin.protection;

import com.sk89q.worldedit.command.util.FutureProgressListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Timer;

/**
 * Aucun événement Forge ne le permet : WorldEdit 7.2.15 date ses messages d'attente avec un Timer non démon, créé à la
 * première commande asynchrone (les {@code /rg} comprises). Le serveur dédié ne s'éteint alors jamais après
 * {@code stop} (constaté sur Forge 47.4.23). Le Timer est rendu démon.
 */
@Mixin(value = FutureProgressListener.class, remap = false)
public abstract class ProgressTimerMixin {

    @Redirect(method = "<clinit>", at = @At(value = "NEW", target = "()Ljava/util/Timer;"))
    private static Timer eriniumDaemonTimer() {
        return new Timer("WorldEdit Progress", true);
    }
}
