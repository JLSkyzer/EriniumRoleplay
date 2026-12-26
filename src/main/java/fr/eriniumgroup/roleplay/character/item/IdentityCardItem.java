package fr.eriniumgroup.roleplay.character.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.character.CharacterFeature;
import fr.eriniumgroup.roleplay.character.CharacterService;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.data.CharacterData;
import fr.eriniumgroup.roleplay.character.data.CharacterRecord;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import java.util.List;

/**
 * La carte d'identité : la copie, sur un objet, de l'identité et de l'apparence d'un personnage le jour de sa
 * délivrance. Clic droit : la regarder ; clic droit sur un joueur proche : la lui montrer.
 */
public class IdentityCardItem extends Item {

    private static final double SHOW_DISTANCE = 5.0;
    private static final int VERSION = 1;

    public IdentityCardItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(CharacterRecord record, List<Worn> outfit) {
        ItemStack stack = new ItemStack(CharacterFeature.IDENTITY_CARD.get());
        CompoundTag tag = stack.getOrCreateTag();
        tag.putInt("v", VERSION);
        record.writeIdentity(tag);
        tag.putString("number", record.cardNumber());
        tag.putString("appearance", record.appearance().toJson().toString());
        tag.putString("outfit", Worn.toJson(outfit).toString());
        return stack;
    }

    /** Ce qu'on envoie à qui regarde la carte ; {@code null} pour une carte vierge ou illisible. */
    @Nullable
    public static JsonObject read(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || tag.getInt("v") != VERSION) {
            return null;
        }
        return Appearance.parse(tag.getString("appearance")).map(appearance -> {
            JsonObject json = new JsonObject();
            for (String key : new String[]{"first_name", "last_name", "birth_date", "birth_place", "number"}) {
                json.addProperty(key, tag.getString(key));
            }
            json.addProperty("height", tag.getInt("height"));
            json.add("appearance", appearance.toJson());
            // Une carte d'avant les vêtements n'en a pas.
            if (tag.contains("outfit")) {
                json.add("outfit", JsonParser.parseString(tag.getString("outfit")));
            }
            return json;
        }).orElse(null);
    }

    /** Vrai pour une carte portant l'un de ces numéros. */
    public static boolean numbered(ItemStack stack, List<String> numbers) {
        return stack.getItem() instanceof IdentityCardItem && stack.hasTag()
                && numbers.contains(stack.getTag().getString("number"));
    }

    /**
     * Ce que la carte en main peut montrer. Elle ne vaut que tant que son personnage existe : effacé par {@code /wipe} ou
     * jamais délivré, rien n'est montré et le porteur est prévenu.
     */
    @Nullable
    private static JsonObject valid(ServerPlayer holder, ItemStack stack) {
        JsonObject card = read(stack);
        if (card != null && !CharacterData.get(holder.server).issued(card.get("number").getAsString(),
                card.get("first_name").getAsString(), card.get("last_name").getAsString(),
                card.get("birth_date").getAsString())) {
            holder.displayClientMessage(Component.translatable("character.card.void"), true);
            return null;
        }
        return card;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer viewer) {
            JsonObject card = valid(viewer, stack);
            if (card != null) {
                CharacterService.showCard(viewer, card);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target,
                                                  InteractionHand hand) {
        if (!(target instanceof Player)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer shower && target instanceof ServerPlayer viewer
                && shower.distanceTo(viewer) <= SHOW_DISTANCE && !shower.getCooldowns().isOnCooldown(this)) {
            JsonObject card = valid(shower, stack);
            if (card != null) {
                card.addProperty("shown", true);
                CharacterService.showCard(viewer, card);
                shower.getCooldowns().addCooldown(this, 40);
                shower.displayClientMessage(Component.translatable("character.card.shown"), true);
            }
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = stack.getTag();
        if (tag != null) {
            String name = tag.getString("first_name") + " " + tag.getString("last_name");
            tooltip.add(Component.literal(name));
        }
    }
}
