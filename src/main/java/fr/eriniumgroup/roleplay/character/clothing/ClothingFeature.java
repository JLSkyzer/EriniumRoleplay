package fr.eriniumgroup.roleplay.character.clothing;

import fr.eriniumgroup.roleplay.character.clothing.command.ClothingCommands;
import fr.eriniumgroup.roleplay.character.clothing.data.Wardrobe;
import fr.eriniumgroup.roleplay.character.clothing.data.WardrobeProvider;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.character.clothing.menu.ClothingMenu;
import fr.eriniumgroup.roleplay.character.clothing.network.ClothingPackets;
import fr.eriniumgroup.roleplay.character.data.CharacterData;
import fr.eriniumgroup.roleplay.character.data.CharacterRecord;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.core.hold.PlayerHold;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les vêtements : l'objet, la garde-robe du joueur, son menu, la tenue annoncée aux clients. Une partie du personnage :
 * branchée par {@code CharacterFeature}.
 */
public final class ClothingFeature {

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Reference.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, Reference.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Reference.MOD_ID);

    public static final RegistryObject<Item> CLOTHING =
            ITEMS.register("clothing", () -> new ClothingItem(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<MenuType<ClothingMenu>> MENU =
            MENUS.register("clothing", () -> IForgeMenuType.create(ClothingMenu::new));
    /** Un onglet créatif par partie du corps ({@link ClothingGroup}), chacun dans l'ordre de la tête aux pieds. */
    public static final Map<ClothingGroup, RegistryObject<CreativeModeTab>> CREATIVE_TABS = registerTabs();

    /** La dernière tenue annoncée de chaque joueur connecté. */
    private static final Map<UUID, List<Worn>> ANNOUNCED = new HashMap<>();

    private ClothingFeature() {
    }

    private static Map<ClothingGroup, RegistryObject<CreativeModeTab>> registerTabs() {
        Map<ClothingGroup, RegistryObject<CreativeModeTab>> tabs = new EnumMap<>(ClothingGroup.class);
        for (ClothingGroup group : ClothingGroup.values()) {
            tabs.put(group, TABS.register(group.tabName(), () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.erinium_roleplay." + group.tabName()))
                    .icon(() -> icon(group))
                    .displayItems((parameters, output) -> group.slots().forEach(slot ->
                            ClothingCatalog.get().pieces().stream().filter(piece -> piece.slot() == slot)
                                    .forEach(piece -> {
                                        for (int variant = 0; variant < piece.variants().size(); variant++) {
                                            output.accept(ClothingItem.of(piece.id(), variant));
                                        }
                                    })))
                    .build()));
        }
        return tabs;
    }

    /** L'image d'un onglet : une pièce parlante de sa partie du corps, à défaut la première. */
    private static ItemStack icon(ClothingGroup group) {
        String shown = switch (group) {
            case HEAD -> "chapeau/feutre";
            case TORSO -> "haut/tshirt_fusee";
            case LEGS -> "chaussures/baskets_montantes";
            case ACCESSORIES -> "sac/sac_a_dos";
        };
        String id = ClothingCatalog.get().piece(shown).map(ClothingCatalog.Piece::id)
                .orElseGet(() -> ClothingCatalog.get().pieces().stream()
                        .filter(piece -> ClothingGroup.of(piece.slot()) == group)
                        .findFirst().map(ClothingCatalog.Piece::id).orElse(shown));
        return ClothingItem.of(id, 0);
    }

    @SuppressWarnings("removal") // Forge 47 : seul ModLoadingContext.get() enregistre une configuration par nom de fichier.
    public static void register(IEventBus modBus) {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, ClothingConfig.SPEC,
                "erinium_roleplay-clothing.toml");
        ITEMS.register(modBus);
        MENUS.register(modBus);
        TABS.register(modBus);
        modBus.addListener((RegisterCapabilitiesEvent event) -> event.register(Wardrobe.class));
        ClothingPackets.register(ClothingFeature::open);
        MinecraftForge.EVENT_BUS.addGenericListener(Entity.class, ClothingFeature::attach);
        MinecraftForge.EVENT_BUS.addListener(ClothingFeature::copy);
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent event) ->
                ClothingCommands.register(event.getDispatcher()));
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                welcome(player);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) ->
                ANNOUNCED.remove(event.getEntity().getUUID()));
        MinecraftForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> ANNOUNCED.clear());
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ServerTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) {
                event.getServer().getPlayerList().getPlayers().forEach(ClothingFeature::announce);
            }
        });
    }

    /** Ouvre la garde-robe d'un joueur. Faux, sans rien ouvrir, s'il est retenu, mort ou spectateur. */
    public static boolean open(ServerPlayer player) {
        if (PlayerHold.isHeld(player) || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        Wardrobe wardrobe = Wardrobe.of(player);
        if (wardrobe.blocked()) {
            player.displayClientMessage(Component.translatable("clothing.refusal.blocked"), true);
            return false;
        }
        String sex = sexOf(player);
        NetworkHooks.openScreen(player, new SimpleMenuProvider(
                        (id, inventory, opener) -> new ClothingMenu(id, inventory, wardrobe, sex),
                        Component.translatable("clothing.menu.title")),
                buffer -> buffer.writeUtf(sex == null ? "" : sex, 1));
        return true;
    }

    /** Le sexe du personnage actif, {@code null} sans personnage (module éteint). */
    @Nullable
    public static String sexOf(ServerPlayer player) {
        CharacterRecord active = CharacterData.get(player.server).account(player.getUUID()).active();
        return active == null ? null : active.appearance().sex();
    }

    private static void attach(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            WardrobeProvider provider = new WardrobeProvider();
            event.addCapability(Reference.id("wardrobe"), provider);
            event.addListener(provider::invalidate);
        }
    }

    /** Les vêtements sont gardés à la mort, et au retour de l'End. */
    private static void copy(PlayerEvent.Clone event) {
        event.getOriginal().reviveCaps();
        event.getOriginal().getCapability(Wardrobe.CAPABILITY).ifPresent(old ->
                Wardrobe.of(event.getEntity()).deserializeNBT(old.serializeNBT()));
        event.getOriginal().invalidateCaps();
    }

    /** À qui arrive : les tenues déjà annoncées. La sienne partira à tous au prochain tick. */
    private static void welcome(ServerPlayer newcomer) {
        ANNOUNCED.remove(newcomer.getUUID());
        ANNOUNCED.forEach((player, outfit) ->
                ClothingPackets.outfit(PacketDistributor.PLAYER.with(() -> newcomer), player, outfit));
    }

    /** Une tenue qui a changé, de quelque façon que ce soit, est annoncée au plus une fois par tick. */
    private static void announce(ServerPlayer player) {
        // Mort depuis 20 ticks ou parti au générique de l'End, il reste dans la liste des joueurs, mais Forge a retiré
        // ses capacités : sa garde-robe n'existe plus jusqu'à sa réapparition.
        if (player.isRemoved()) {
            return;
        }
        List<Worn> outfit = Wardrobe.of(player).outfit();
        if (!outfit.equals(ANNOUNCED.get(player.getUUID()))) {
            ANNOUNCED.put(player.getUUID(), outfit);
            ClothingPackets.outfit(PacketDistributor.ALL.noArg(), player.getUUID(), outfit);
        }
    }
}
