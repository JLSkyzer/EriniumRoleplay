package fr.eriniumgroup.roleplay.character;

import fr.eriniumgroup.roleplay.character.clothing.ClothingFeature;
import fr.eriniumgroup.roleplay.character.command.CharacterCommands;
import fr.eriniumgroup.roleplay.character.item.IdentityCardItem;
import fr.eriniumgroup.roleplay.character.network.CharacterPackets;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.core.event.PlayerReadyEvent;
import fr.eriniumgroup.roleplay.core.hold.PlayerHold;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Les personnages : création (apparence puis identité), carte d'identité et commandes du staff. Le parcours est dans
 * {@link CharacterService}, les règles dans {@code logic/} et {@code appearance/}.
 */
public final class CharacterFeature {

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Reference.MOD_ID);
    public static final RegistryObject<Item> IDENTITY_CARD =
            ITEMS.register("identity_card", () -> new IdentityCardItem(new Item.Properties().stacksTo(1)));

    private CharacterFeature() {
    }

    @SuppressWarnings("removal") // Forge 47 : seul ModLoadingContext.get() enregistre une configuration par nom de fichier.
    public static void register(IEventBus modBus) {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, CharacterConfig.SPEC,
                "erinium_roleplay-character.toml");
        ITEMS.register(modBus);
        // Les vêtements font partie du personnage.
        ClothingFeature.register(modBus);
        CharacterPackets.register(CharacterService::handle);
        PlayerHold.register(CharacterService::held);
        MinecraftForge.EVENT_BUS.addListener((PlayerReadyEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                CharacterService.onReady(player);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                CharacterService.forget(player);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> CharacterService.clear());
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                CharacterService.onRespawn(player);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                CharacterCommands.register(event.getDispatcher()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.PlayerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player) {
                CharacterService.hold(player);
            }
        });
    }
}
