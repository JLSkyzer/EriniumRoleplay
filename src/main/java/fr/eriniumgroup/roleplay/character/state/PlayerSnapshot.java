package fr.eriniumgroup.roleplay.character.state;

import fr.eriniumgroup.roleplay.character.clothing.data.Wardrobe;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.core.event.PlayerRelocatedEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;

import javax.annotation.Nullable;
import java.util.ArrayList;

/**
 * Tout ce qui est propre à un personnage sur un joueur : inventaire, coffre de l'Ender, vêtements, lieu, vie, faim,
 * expérience, effets, air, feu, point de réapparition. Ni mode de jeu ni droits ; les données d'autres mods restent
 * communes au compte. Une clé absente vaut l'état d'un personnage neuf.
 */
final class PlayerSnapshot {

    private PlayerSnapshot() {
    }

    static CompoundTag capture(ServerPlayer player) {
        CompoundTag tag = new CompoundTag();
        tag.put("inventory", player.getInventory().save(new ListTag()));
        tag.putInt("selected", player.getInventory().selected);
        tag.put("ender", player.getEnderChestInventory().createTag());
        tag.put("wardrobe", Wardrobe.of(player).serializeNBT());

        ListTag position = new ListTag();
        position.add(DoubleTag.valueOf(player.getX()));
        position.add(DoubleTag.valueOf(player.getY()));
        position.add(DoubleTag.valueOf(player.getZ()));
        tag.put("position", position);
        tag.putString("dimension", player.level().dimension().location().toString());
        tag.putFloat("yaw", player.getYRot());
        tag.putFloat("pitch", player.getXRot());

        tag.putFloat("health", player.getHealth());
        tag.putFloat("absorption", player.getAbsorptionAmount());
        CompoundTag food = new CompoundTag();
        player.getFoodData().addAdditionalSaveData(food);
        tag.put("food", food);
        tag.putInt("xp_level", player.experienceLevel);
        tag.putFloat("xp_progress", player.experienceProgress);
        tag.putInt("xp_total", player.totalExperience);
        tag.putInt("score", player.getScore());
        ListTag effects = new ListTag();
        player.getActiveEffects().forEach(effect -> effects.add(effect.save(new CompoundTag())));
        tag.put("effects", effects);
        tag.putInt("air", player.getAirSupply());
        tag.putInt("fire", player.getRemainingFireTicks());
        tag.putInt("frozen", player.getTicksFrozen());

        BlockPos respawn = player.getRespawnPosition();
        if (respawn != null) {
            CompoundTag spawn = new CompoundTag();
            spawn.putInt("x", respawn.getX());
            spawn.putInt("y", respawn.getY());
            spawn.putInt("z", respawn.getZ());
            spawn.putString("dimension", player.getRespawnDimension().location().toString());
            spawn.putFloat("angle", player.getRespawnAngle());
            spawn.putBoolean("forced", player.isRespawnForced());
            tag.put("respawn", spawn);
        }
        return tag;
    }

    /** Remet le joueur dans cet état ; {@code {}} : un personnage neuf, au point d'apparition du monde. */
    static void apply(ServerPlayer player, CompoundTag tag) {
        Inventory inventory = player.getInventory();
        inventory.load(tag.getList("inventory", Tag.TAG_COMPOUND));
        inventory.selected = Inventory.isHotbarSlot(tag.getInt("selected")) ? tag.getInt("selected") : 0;
        player.getEnderChestInventory().fromTag(tag.getList("ender", Tag.TAG_COMPOUND));
        Wardrobe.of(player).deserializeNBT(tag.getCompound("wardrobe"));

        // Les effets d'abord : ils fixent la vie maximale et ajoutent de l'absorption.
        new ArrayList<>(player.getActiveEffects()).forEach(effect -> player.removeEffect(effect.getEffect()));
        for (Tag element : tag.getList("effects", Tag.TAG_COMPOUND)) {
            MobEffectInstance effect = MobEffectInstance.load((CompoundTag) element);
            if (effect != null) {
                player.addEffect(effect);
            }
        }
        float health = tag.contains("health") ? tag.getFloat("health") : player.getMaxHealth();
        player.setHealth(health > 0 ? health : player.getMaxHealth());
        player.setAbsorptionAmount(tag.getFloat("absorption"));
        player.getFoodData().readAdditionalSaveData(tag.contains("food", Tag.TAG_COMPOUND)
                ? tag.getCompound("food") : fullFood());
        player.totalExperience = tag.getInt("xp_total");
        player.experienceProgress = tag.getFloat("xp_progress");
        player.setExperienceLevels(tag.getInt("xp_level"));
        player.setScore(tag.getInt("score"));
        player.setAirSupply(tag.contains("air") ? tag.getInt("air") : player.getMaxAirSupply());
        player.setRemainingFireTicks(tag.getInt("fire"));
        player.setTicksFrozen(tag.getInt("frozen"));

        respawnPoint(player, tag);
        move(player, tag);

        player.connection.send(new ClientboundSetCarriedItemPacket(inventory.selected));
        player.inventoryMenu.broadcastFullState();
    }

    private static CompoundTag fullFood() {
        CompoundTag food = new CompoundTag();
        food.putInt("foodLevel", 20);
        food.putFloat("foodSaturationLevel", 5.0F);
        food.putInt("foodTickTimer", 0);
        food.putFloat("foodExhaustionLevel", 0.0F);
        return food;
    }

    private static void respawnPoint(ServerPlayer player, CompoundTag tag) {
        CompoundTag spawn = tag.getCompound("respawn");
        ResourceKey<Level> dimension = dimension(spawn.getString("dimension"));
        if (!tag.contains("respawn", Tag.TAG_COMPOUND) || dimension == null) {
            player.setRespawnPosition(Level.OVERWORLD, null, 0.0F, false, false);
            return;
        }
        player.setRespawnPosition(dimension, new BlockPos(spawn.getInt("x"), spawn.getInt("y"), spawn.getInt("z")),
                spawn.getFloat("angle"), spawn.getBoolean("forced"), false);
    }

    private static void teleport(ServerPlayer player, ServerLevel level, Vec3 to, float yaw, float pitch) {
        player.teleportTo(level, to.x, to.y, to.z, yaw, pitch);
        // Pendant la réapparition, la connexion porte encore l'ancien objet joueur : le nouveau est déplacé à la main.
        if (player.level() == level) {
            player.moveTo(to.x, to.y, to.z, yaw, pitch);
        }
    }

    private static void move(ServerPlayer player, CompoundTag tag) {
        ListTag position = tag.getList("position", Tag.TAG_DOUBLE);
        ResourceKey<Level> dimension = dimension(tag.getString("dimension"));
        ServerLevel level = dimension == null ? null : player.server.getLevel(dimension);
        // La traversée d'un portail ne doit pas renvoyer aussitôt ailleurs un personnage repris dedans.
        player.setPortalCooldown();
        if (position.size() == 3 && level != null) {
            teleport(player, level, new Vec3(position.getDouble(0), position.getDouble(1), position.getDouble(2)),
                    tag.getFloat("yaw"), tag.getFloat("pitch"));
        } else {
            ServerLevel overworld = player.server.overworld();
            teleport(player, overworld, worldSpawn(player, overworld), overworld.getSharedSpawnAngle(), 0.0F);
        }
        if (dimension != null && !player.level().dimension().equals(dimension)) {
            Reference.LOGGER.warn("{} n'a pas pu être ramené dans {}", player.getGameProfile().getName(),
                    dimension.location());
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0F;
        MinecraftForge.EVENT_BUS.post(new PlayerRelocatedEvent(player));
    }

    /** Le point d'apparition du monde, remonté jusqu'à une place libre comme à une réapparition. */
    private static Vec3 worldSpawn(ServerPlayer player, ServerLevel level) {
        BlockPos spawn = level.getSharedSpawnPos();
        double x = spawn.getX() + 0.5;
        double z = spawn.getZ() + 0.5;
        int y = spawn.getY();
        while (y < level.getMaxBuildHeight()
                && !level.noCollision(player, player.getDimensions(player.getPose()).makeBoundingBox(x, y, z))) {
            y++;
        }
        return new Vec3(x, y, z);
    }

    @Nullable
    private static ResourceKey<Level> dimension(String name) {
        ResourceLocation location = name.isEmpty() ? null : ResourceLocation.tryParse(name);
        return location == null ? null : ResourceKey.create(Registries.DIMENSION, location);
    }
}
