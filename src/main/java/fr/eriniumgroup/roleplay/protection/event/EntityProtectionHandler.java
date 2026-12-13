package fr.eriniumgroup.roleplay.protection.event;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import fr.eriniumgroup.roleplay.protection.logic.PassiveRules;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import fr.eriniumgroup.roleplay.protection.platform.ForgeWorldConfiguration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.AbstractMinecartContainer;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerSleepInBedEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.event.level.PistonEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Combat, entites, objets et pistons. Les familles d'entites et leurs flags sont celles de
 * {@code RegionProtectionListener} ({@code onDamageEntity}, {@code onUseEntity}, {@code onEntityMount}).
 */
public final class EntityProtectionHandler {

    private EntityProtectionHandler() {
    }

    // --- Degats ---

    /** Degats sur un etre vivant ; pour un projectile ou un familier, l'auteur est le proprietaire. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingAttack(LivingAttackEvent event) {
        LivingEntity target = event.getEntity();
        DamageSource source = event.getSource();
        Entity attacker = source.getEntity();
        if (source.is(DamageTypes.FIREWORKS) && target.level() instanceof ServerLevel level
                && PassiveRules.refusesEffect(level, target, attacker,
                attacker != null ? attacker : source.getDirectEntity(), Flags.FIREWORK_DAMAGE, true)) {
            event.setCanceled(true);
            return;
        }
        // Le familier d'un joueur present agit en son nom.
        if (attacker instanceof OwnableEntity pet && pet.getOwner() instanceof ServerPlayer master) {
            attacker = master;
        }
        if (attacker == null || attacker == target || !(target.level() instanceof ServerLevel level)) {
            return;
        }
        if (attacker instanceof ServerPlayer player) {
            if (!canDamage(player, level, target)) {
                event.setCanceled(true);
            }
        } else if (target instanceof ServerPlayer victim && attacker instanceof LivingEntity
                && !ProtectionGuard.allows(level, victim.blockPosition(), victim, Flags.MOB_DAMAGE)) {
            event.setCanceled(true);
        } else if (target instanceof PathfinderMob && !(target instanceof Enemy)
                // Les victimes d'une explosion sont déjà triées par ExplosionProtectionHandler.
                && !source.is(DamageTypeTags.IS_EXPLOSION)
                && !ProtectionGuard.allowsFrom(level, ProtectionGuard.originOf(attacker), target.blockPosition(),
                Flags.DAMAGE_ANIMALS)) {
            event.setCanceled(true);
        }
    }

    /** Tout ce qu'un joueur frappe, y compris ce qui n'est pas vivant (vehicules, cadres, tableaux). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttackEntity(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getTarget().level() instanceof ServerLevel level
                && !canDamage(player, level, event.getTarget())) {
            event.setCanceled(true);
        }
    }

    /**
     * Les porte-armures et les non-vivants touches par un projectile ne passent pas par {@link LivingAttackEvent} : le
     * projectile les traverse.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        Entity target = hit.getEntity();
        if (target instanceof LivingEntity && !(target instanceof ArmorStand)) {
            return;
        }
        Entity owner = event.getProjectile().getOwner();
        boolean refused = owner instanceof ServerPlayer player ? !canDamage(player, level, target)
                : refusesBreaking(level, owner != null ? owner : event.getProjectile(), target);
        if (refused) {
            event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
        }
    }

    /** Un décor ou un véhicule atteint par le tir de ce qui n'est pas un joueur. */
    private static boolean refusesBreaking(ServerLevel level, Entity shooter, Entity target) {
        if (!ProtectionFeature.isRunning()
                || !(isDecoration(target) || target instanceof Boat || target instanceof AbstractMinecart)) {
            return false;
        }
        ForgeWorldConfiguration config = (ForgeWorldConfiguration) WorldGuard.getInstance().getPlatform()
                .getGlobalStateManager().get(ForgeWorlds.world(level));
        BlockPos pos = target.blockPosition();
        if (target instanceof ArmorStand && config.blockEntityArmorStandDestroy
                || target instanceof ItemFrame && (config.blockEntityItemFrameDestroy
                || ProtectionGuard.denies(level, pos, Flags.ENTITY_ITEM_FRAME_DESTROY))
                || target instanceof Painting && (config.blockEntityPaintingDestroy
                || ProtectionGuard.denies(level, pos, Flags.ENTITY_PAINTING_DESTROY))) {
            return true;
        }
        StateFlag[] flags = target instanceof Boat || target instanceof AbstractMinecart
                ? new StateFlag[] {Flags.DESTROY_VEHICLE} : new StateFlag[0];
        return !ProtectionGuard.allowsFrom(level, ProtectionGuard.originOf(shooter), pos, flags);
    }

    private static boolean canDamage(ServerPlayer player, ServerLevel level, Entity target) {
        if (target instanceof Player) {
            return !(target instanceof ServerPlayer victim) || victim == player
                    || ProtectionGuard.canPvp(player, victim, level);
        }
        if (target instanceof Enemy || target instanceof AmbientCreature) {
            return true;
        }
        BlockPos pos = target.blockPosition();
        if (target instanceof Boat || target instanceof AbstractMinecart) {
            return ProtectionGuard.canBuild(player, level, pos, "modifier ceci", Flags.DESTROY_VEHICLE);
        }
        if (isDecoration(target)) {
            return ProtectionGuard.canBuild(player, level, pos, "modifier ceci");
        }
        if (target instanceof PathfinderMob) {
            return ProtectionGuard.canBuild(player, level, pos, "blesser cette créature", Flags.DAMAGE_ANIMALS);
        }
        return ProtectionGuard.canBuild(player, level, pos, "frapper ceci", Flags.INTERACT);
    }

    /** Ce que l'utiliser modifie revient a construire. */
    private static boolean isDecoration(Entity target) {
        return target instanceof HangingEntity || target instanceof ArmorStand || target instanceof EndCrystal
                || target instanceof Allay || target instanceof AbstractMinecartContainer;
    }

    // --- Clic droit sur une entite ---

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getLevel() instanceof ServerLevel level
                && !canUse(player, level, event.getTarget(), event.getHand())) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getLevel() instanceof ServerLevel level
                && !canUse(player, level, event.getTarget(), event.getHand())) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    private static boolean canUse(ServerPlayer player, ServerLevel level, Entity target, InteractionHand hand) {
        // Comme le plugin : joueurs, monstres et villageois restent abordables.
        if (target instanceof Player || target instanceof Enemy || target instanceof AmbientCreature
                || target instanceof Npc) {
            return true;
        }
        BlockPos pos = target.blockPosition();
        // Un bateau a coffre ne s'ouvre qu'accroupi ; sinon on monte dedans.
        boolean opensInventory = target instanceof ContainerEntity
                && (!(target instanceof Boat) || player.isSecondaryUseActive());
        if (opensInventory) {
            return ProtectionGuard.canBuild(player, level, pos, "ouvrir ceci", Flags.CHEST_ACCESS);
        }
        ItemStack held = player.getItemInHand(hand);
        if (target instanceof AbstractHorse horse) {
            // Accroupi sur un animal apprivoise, le clic ouvre son inventaire.
            if (horse.isTamed() && player.isSecondaryUseActive()) {
                return ProtectionGuard.canBuild(player, level, pos, "ouvrir ceci", Flags.CHEST_ACCESS);
            }
            // Le reste (monter, nourrir, seller) demande le droit de monter ; la laisse reste une construction.
            return held.is(Items.LEAD)
                    ? ProtectionGuard.canBuild(player, level, pos, "utiliser ceci")
                    : ProtectionGuard.canBuild(player, level, pos, "monter là-dessus", Flags.RIDE, Flags.INTERACT);
        }
        if (target instanceof ItemFrame frame && !frame.getItem().isEmpty()) {
            return ProtectionGuard.canBuild(player, level, pos, "modifier ceci", Flags.ITEM_FRAME_ROTATE);
        }
        if (isDecoration(target)) {
            return ProtectionGuard.canBuild(player, level, pos, "modifier ceci");
        }
        if (target instanceof Boat || target instanceof AbstractMinecart) {
            // Monter est juge par onMount ; attacher une laisse reste une construction.
            return !held.is(Items.LEAD) || ProtectionGuard.canBuild(player, level, pos, "utiliser ceci");
        }
        return ProtectionGuard.canBuild(player, level, pos, "utiliser ceci", Flags.INTERACT);
    }

    /** Le serveur remet un joueur qui se connecte sur sa monture ; fil du serveur seulement. */
    private static boolean remounting;

    public static void beginRemount() {
        remounting = true;
    }

    public static void endRemount() {
        remounting = false;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMount(EntityMountEvent event) {
        if (!remounting && event.isMounting() && event.getEntityMounting() instanceof ServerPlayer player
                && event.getLevel() instanceof ServerLevel level
                && !ProtectionGuard.canBuild(player, level, event.getEntityBeingMounted().blockPosition(), "monter là-dessus",
                Flags.RIDE, Flags.INTERACT)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onSleep(PlayerSleepInBedEvent event) {
        BlockPos bed = event.getPos();
        if (bed != null && event.getEntity() instanceof ServerPlayer player && player.level() instanceof ServerLevel level
                && !ProtectionGuard.canBuild(player, level, bed, "dormir", Flags.INTERACT, Flags.SLEEP)) {
            event.setResult(Player.BedSleepingProblem.OTHER_PROBLEM);
        }
    }

    // --- Objets ---

    /**
     * Forge a deja retire l'objet de l'inventaire : annuler sans le rendre le detruirait. Ce qui ne rentre pas tombe
     * quand meme.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onToss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level)
                || ProtectionGuard.canBuild(player, level, player.blockPosition(), "jeter des objets", Flags.ITEM_DROP)) {
            return;
        }
        ItemEntity item = event.getEntity();
        ItemStack stack = item.getItem().copy();
        player.getInventory().add(stack);
        if (stack.isEmpty()) {
            event.setCanceled(true);
        } else {
            item.setItem(stack);
        }
        player.containerMenu.sendAllDataToRemote();
    }

    /** Sans message : le ramassage est retente a chaque tick tant que le joueur reste dessus. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPickup(EntityItemPickupEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.level() instanceof ServerLevel level
                && !ProtectionGuard.canBuild(player, level, event.getItem().blockPosition(), null, Flags.ITEM_PICKUP)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPickupXp(PlayerXpEvent.PickupXp event) {
        if (event.getEntity() instanceof ServerPlayer player && player.level() instanceof ServerLevel level
                && !ProtectionGuard.canBuild(player, level, event.getOrb().blockPosition(), null, Flags.ITEM_PICKUP)) {
            event.setCanceled(true);
        }
    }

    // --- Pistons ---

    /**
     * Chaque case quittee ou atteinte doit permettre les pistons, et la zone du piston doit avoir le droit d'y
     * construire : un piston pose dehors ne pousse pas dans la region voisine.
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPiston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos piston = event.getPos();
        Direction facing = event.getDirection();
        boolean extending = event.getPistonMoveType().isExtend;
        if (!extending && !level.getBlockState(piston).is(Blocks.STICKY_PISTON)) {
            return;
        }
        if (extending && !canPistonTouch(level, piston, piston.relative(facing), false)) {
            event.setCanceled(true);
            return;
        }
        PistonStructureResolver resolver = event.getStructureHelper();
        if (resolver == null || !resolver.resolve()) {
            return;
        }
        Direction push = resolver.getPushDirection();
        for (BlockPos pos : resolver.getToPush()) {
            if (!canPistonTouch(level, piston, pos, true)
                    || !canPistonTouch(level, piston, pos.relative(push), false)) {
                event.setCanceled(true);
                return;
            }
        }
        for (BlockPos pos : resolver.getToDestroy()) {
            if (!canPistonTouch(level, piston, pos, true)) {
                event.setCanceled(true);
                return;
            }
        }
    }

    private static boolean canPistonTouch(ServerLevel level, BlockPos piston, BlockPos target, boolean removes) {
        return ProtectionGuard.allows(level, target, null, Flags.PISTONS)
                && ProtectionGuard.allowsFrom(level, piston, target, removes ? Flags.BLOCK_BREAK : Flags.BLOCK_PLACE);
    }
}
