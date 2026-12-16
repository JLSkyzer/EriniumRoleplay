package fr.eriniumgroup.roleplay.auth.event;

import fr.eriniumgroup.roleplay.auth.AuthFeature;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Le filet d'événements d'une session gelée. Le vrai gel est le filtre de paquets ({@code AuthGate}), qui jette tout ce
 * que le client enverrait ; ces gardes couvrent ce qui arrive quand même par le serveur lui-même (un essai direct, un
 * autre mod, un coup venu d'ailleurs) et ne dépendent d'aucune permission : un opérateur non connecté est gelé comme
 * n'importe qui.
 */
public final class FrozenGuard {

    private FrozenGuard() {
    }

    private static boolean frozen(Entity entity) {
        return entity instanceof ServerPlayer player && AuthFeature.frozen(player);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (frozen(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (frozen(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** Toutes les variantes : clic droit ou gauche sur un bloc, dans le vide, sur une entité, avec un objet. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteract(PlayerInteractEvent event) {
        if (frozen(event.getEntity()) && event.isCancelable()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onAttack(AttackEntityEvent event) {
        if (frozen(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** Pas attaquable : rien ne l'atteint, d'où que vienne le coup. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onVictim(LivingAttackEvent event) {
        if (frozen(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHurt(LivingHurtEvent event) {
        if (frozen(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** Les monstres ne s'acharnent pas sur un joueur qui ne peut rien faire. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewTarget() != null && frozen(event.getNewTarget()) && event.isCancelable()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onChat(ServerChatEvent event) {
        if (frozen(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    /** Aucune commande, niveau d'opérateur compris : l'exécution est refusée avant même l'analyse des droits. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onCommand(CommandEvent event) {
        if (frozen(event.getParseResults().getContext().getSource().getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onToss(ItemTossEvent event) {
        if (frozen(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPickup(EntityItemPickupEvent event) {
        if (frozen(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDimension(EntityTravelToDimensionEvent event) {
        if (frozen(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** L'ouverture d'un conteneur n'est pas annulable : on le referme au tick suivant, hors de l'événement. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onContainer(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player && AuthFeature.frozen(player)) {
            player.server.execute(player::closeContainer);
        }
    }
}
