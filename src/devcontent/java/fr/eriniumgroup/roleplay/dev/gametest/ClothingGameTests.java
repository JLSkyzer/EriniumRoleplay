package fr.eriniumgroup.roleplay.dev.gametest;

import net.minecraft.world.entity.Entity;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import fr.eriniumgroup.roleplay.character.CharacterConfig;
import fr.eriniumgroup.roleplay.character.CharacterFeature;
import fr.eriniumgroup.roleplay.character.CharacterService;
import fr.eriniumgroup.roleplay.character.CharacterService.Stage;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.clothing.ClothingConfig;
import fr.eriniumgroup.roleplay.character.clothing.ClothingFeature;
import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.data.Wardrobe;
import fr.eriniumgroup.roleplay.character.clothing.item.ClothingItem;
import fr.eriniumgroup.roleplay.character.clothing.menu.ClothingMenu;
import fr.eriniumgroup.roleplay.character.data.CharacterData;
import fr.eriniumgroup.roleplay.character.state.CharacterLedger;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les vêtements et les personnages séparés, module des personnages en marche. La tenue de départ est forcée : un homme en
 * reçoit une, une femme commence sans rien, ce qui sert aux essais qui veulent une garde-robe vide.
 */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class ClothingGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "clothing";
    private static final BlockPos STAND = new BlockPos(2, 2, 2);
    private static final BlockPos MIN = new BlockPos(0, 1, 0);
    private static final BlockPos MAX = new BlockPos(2, 4, 4);
    private static final BlockPos INSIDE = new BlockPos(1, 2, 2);
    private static final BlockPos OUTSIDE = new BlockPos(4, 2, 2);

    private static final String TEE = "haut/tshirt_poche";
    private static final String JEAN = "pantalon/jean_droit";
    private static final String SHOES = "chaussures/baskets_toile";
    private static final String OVERALLS = "gilet/salopette_jean";
    private static final String TIARA = "accessoire_cheveux/diademe";

    private static final int OUTFIT = 41, REFUSAL = 42, STATE = 31;

    @BeforeBatch(batch = BATCH)
    public static void moduleOn(ServerLevel level) {
        CharacterConfig.forceForTests(true);
        ClothingConfig.forceForTests(Map.of("m", List.of(TEE + "#1", JEAN + "#0"), "f", List.of()));
    }

    @AfterBatch(batch = BATCH)
    public static void moduleBackToConfiguration(ServerLevel level) {
        CharacterConfig.forceForTests(null);
        ClothingConfig.forceForTests(null);
    }

    // ------------------------------------------------------------------------------------------------ porter

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theMenuDressesAndUndresses(GameTestHelper helper) {
        try (SimulatedPlayer player = woman(helper, "Vet_Menu")) {
            player.getInventory().setItem(9, ClothingItem.of(JEAN, 2));
            helper.assertTrue(ClothingFeature.open(player), "menu refusé");
            helper.assertTrue(player.containerMenu instanceof ClothingMenu, "pas le menu des vêtements");

            // Majuscule + clic depuis la première case de l'inventaire.
            click(player, ClothingMenu.WARDROBE, ClickType.QUICK_MOVE);
            helper.assertTrue(wears(player, ClothingSlot.BOTTOMS, JEAN), "jean non enfilé");
            helper.assertTrue(player.getInventory().getItem(9).isEmpty(), "jean resté dans l'inventaire");

            // Posé à la souris.
            player.containerMenu.setCarried(ClothingItem.of(TEE, 0));
            click(player, ClothingSlot.TOP.ordinal(), ClickType.PICKUP);
            helper.assertTrue(wears(player, ClothingSlot.TOP, TEE), "haut non enfilé");
            helper.assertTrue(player.containerMenu.getCarried().isEmpty(), "haut resté au curseur");

            click(player, ClothingSlot.BOTTOMS.ordinal(), ClickType.QUICK_MOVE);
            helper.assertTrue(Wardrobe.of(player).get(ClothingSlot.BOTTOMS).isEmpty(), "jean non retiré");
            helper.assertTrue(count(player, JEAN) == 1, "jean perdu ou doublé : " + count(player, JEAN));
            helper.assertTrue(refusals(player).isEmpty(), "refus inattendu : " + refusals(player));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void refusalsChangeNothingAndSayWhy(GameTestHelper helper) {
        try (SimulatedPlayer player = man(helper, "Vet_Refus")) {
            helper.assertTrue(ClothingFeature.open(player), "menu refusé");

            // La salopette occupe la place du pantalon, déjà porté.
            player.containerMenu.setCarried(ClothingItem.of(OVERALLS, 0));
            click(player, ClothingSlot.VEST.ordinal(), ClickType.PICKUP);
            helper.assertTrue(Wardrobe.of(player).get(ClothingSlot.VEST).isEmpty(), "salopette enfilée sur un jean");
            helper.assertTrue(ClothingItem.worn(player.containerMenu.getCarried()).isPresent(), "salopette perdue");
            helper.assertTrue(wears(player, ClothingSlot.BOTTOMS, JEAN), "jean retiré tout seul");
            helper.assertTrue(refusals(player).contains(
                    "clothing.refusal.occupied|clothing.erinium_roleplay.piece.pantalon.jean_droit"),
                    "refus : " + refusals(player));

            // Une pièce réservée aux femmes.
            player.containerMenu.setCarried(ClothingItem.of(TIARA, 0));
            click(player, ClothingSlot.HAIR_ACCESSORY.ordinal(), ClickType.PICKUP);
            helper.assertTrue(Wardrobe.of(player).get(ClothingSlot.HAIR_ACCESSORY).isEmpty(), "diadème sur un homme");
            helper.assertTrue(refusals(player).contains("clothing.refusal.wrong_sex|"), "refus : " + refusals(player));

            // Un second haut par majuscule + clic : la place est prise, rien n'est échangé.
            player.containerMenu.setCarried(ItemStack.EMPTY);
            player.getInventory().setItem(9, ClothingItem.of("haut/mariniere", 0));
            click(player, ClothingMenu.WARDROBE, ClickType.QUICK_MOVE);
            helper.assertTrue(wears(player, ClothingSlot.TOP, TEE), "haut échangé tout seul");
            helper.assertTrue(count(player, "haut/mariniere") == 1, "marinière perdue");
            helper.assertTrue(refusals(player).contains("clothing.refusal.taken|"), "refus : " + refusals(player));

            // Autre chose qu'un vêtement n'entre pas.
            player.containerMenu.setCarried(new ItemStack(Items.STONE));
            click(player, ClothingSlot.HAT.ordinal(), ClickType.PICKUP);
            helper.assertTrue(Wardrobe.of(player).get(ClothingSlot.HAT).isEmpty(), "une pierre comme chapeau");
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aHeldPlayerCannotOpenTheMenu(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Vet_Retenu", STAND)) {
            helper.assertTrue(CharacterService.stage(player) == Stage.CREATING, "pas en création");
            helper.assertFalse(ClothingFeature.open(player), "menu ouvert à un joueur retenu");
            helper.assertTrue(player.containerMenu == player.inventoryMenu, "un menu est ouvert");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aNewCharacterWearsTheStartingOutfit(GameTestHelper helper) {
        try (SimulatedPlayer player = man(helper, "Vet_Depart")) {
            // Dans l'ordre des emplacements, avec les coloris demandés.
            helper.assertTrue(Wardrobe.of(player).outfit().equals(List.of(new Worn(JEAN, 0), new Worn(TEE, 1))),
                    "tenue de départ : " + Wardrobe.of(player).outfit());

            ItemStack card = card(player);
            helper.assertTrue(card != null && card.getTag().getString("outfit").contains(TEE),
                    "la carte ne montre pas la tenue");
            JsonObject state = lastState(player);
            helper.assertTrue("done".equals(state.get("phase").getAsString()), "page : " + state);
        }
        helper.succeed();
    }

    /** Les portraits de l'accueil montrent la tenue de chaque personnage, en cours ou rangé. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theChoicePageShowsEveryOutfit(GameTestHelper helper) {
        GameProfile profile = profile("Vet_Portraits");
        MinecraftServer server = helper.getLevel().getServer();
        CharacterData.get(server).setSlots(profile.getId(), 2);
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            create(player, "Marc", "Portrait", "m");
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            CharacterService.handle(player, "{\"a\":\"new\"}");
            create(player, "Maya", "Portrait", "f");
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            JsonArray characters = lastState(player).getAsJsonArray("characters");
            helper.assertTrue(characters.size() == 2, "personnages : " + characters);
            JsonArray first = characters.get(0).getAsJsonObject().getAsJsonArray("outfit");
            JsonArray second = characters.get(1).getAsJsonObject().getAsJsonArray("outfit");
            helper.assertTrue(first.size() == 2 && first.toString().contains(TEE), "tenue rangée : " + first);
            helper.assertTrue(second.size() == 0, "tenue en cours : " + second);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------------------------------ garder

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void clothesAreKeptOnDeathAndReconnect(GameTestHelper helper) {
        GameProfile profile = profile("Vet_Mort");
        List<Worn> expected = List.of(new Worn(TEE, 1), new Worn(JEAN, 0));
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            create(player, "Max", "Mortel", "m");
            helper.assertTrue(Wardrobe.of(player).outfit().containsAll(expected), "tenue de départ absente");
            player.die(player.damageSources().generic());
            player.setHealth(0);
            ServerPlayer revived = player.reviveAsNewPlayer();
            helper.assertTrue(Wardrobe.of(revived).outfit().containsAll(expected),
                    "vêtements perdus à la mort : " + Wardrobe.of(revived).outfit());
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            helper.assertTrue(Wardrobe.of(player).outfit().containsAll(expected),
                    "vêtements perdus à la reconnexion : " + Wardrobe.of(player).outfit());
            helper.assertTrue(Wardrobe.of(player).outfit().size() == 2, "vêtements doublés");
        }
        helper.succeed();
    }

    /** Une tenue changée est annoncée à tous, une fois par tick ; un nouvel arrivant reçoit celles des autres. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void outfitsAreAnnounced(GameTestHelper helper) {
        SimulatedPlayer wearer = woman(helper, "Vet_Porte");
        SimulatedPlayer viewer = woman(helper, "Vet_Regarde");
        SimulatedPlayer[] late = new SimulatedPlayer[1];
        helper.runAfterDelay(3, () -> {
            Wardrobe.of(wearer).set(ClothingSlot.BOTTOMS, ClothingItem.of(JEAN, 3));
            Wardrobe.of(wearer).set(ClothingSlot.TOP, ClothingItem.of(TEE, 2));
        });
        helper.runAfterDelay(6, () -> late[0] = woman(helper, "Vet_Tard"));
        helper.runAfterDelay(9, () -> {
            try (wearer; viewer; SimulatedPlayer newcomer = late[0]) {
                String expected = JEAN + "#3," + TEE + "#2";
                List<String> seen = outfits(viewer, wearer.getUUID());
                helper.assertTrue(!seen.isEmpty() && expected.equals(seen.get(seen.size() - 1)), "vu : " + seen);
                helper.assertTrue(seen.stream().filter(expected::equals).count() == 1, "annoncée en boucle : " + seen);
                List<String> received = outfits(newcomer, wearer.getUUID());
                helper.assertTrue(received.contains(expected), "le nouvel arrivant n'a pas la tenue : " + received);
                helper.succeed();
            }
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void anUnreadableWardrobeIsNeverRewritten(GameTestHelper helper) {
        CompoundTag newer = new CompoundTag();
        newer.putInt("version", Wardrobe.VERSION + 1);
        newer.putString("inconnu", "x");
        Wardrobe wardrobe = new Wardrobe();
        wardrobe.deserializeNBT(newer);
        helper.assertTrue(wardrobe.blocked(), "version plus récente acceptée");
        wardrobe.set(ClothingSlot.TOP, ClothingItem.of(TEE, 0));
        helper.assertTrue(wardrobe.get(ClothingSlot.TOP).isEmpty(), "une case illisible a reçu un vêtement");
        helper.assertTrue(newer.equals(wardrobe.serializeNBT()), "données plus récentes réécrites");

        try (SimulatedPlayer player = woman(helper, "Vet_Illisible")) {
            Wardrobe.of(player).deserializeNBT(newer);
            helper.assertFalse(ClothingFeature.open(player), "menu ouvert sur une garde-robe illisible");
            Wardrobe.of(player).deserializeNBT(new CompoundTag());
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------------------ un état par personnage

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void eachCharacterKeepsItsOwnThingsAndPlace(GameTestHelper helper) {
        GameProfile profile = profile("Vet_Deux");
        MinecraftServer server = helper.getLevel().getServer();
        CharacterData.get(server).setSlots(profile.getId(), 2);
        ServerLevel nether = server.getLevel(Level.NETHER);
        BlockPos place = helper.absolutePos(STAND);
        Vec3 first = new Vec3(place.getX() + 0.5, 90, place.getZ() + 0.5);
        UUID alice;
        UUID berthe;
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            create(player, "Alice", "Double", "f");
            alice = account(player).active().id();
            player.getInventory().setItem(10, new ItemStack(Items.DIAMOND, 3));
            player.getEnderChestInventory().setItem(4, new ItemStack(Items.EMERALD, 2));
            player.getInventory().selected = 6;
            Wardrobe.of(player).set(ClothingSlot.TOP, ClothingItem.of(TEE, 2));
            player.setHealth(11);
            player.giveExperienceLevels(7);
            player.getFoodData().setFoodLevel(13);
            player.addEffect(new MobEffectInstance(MobEffects.LUCK, 6000, 1));
            player.setRespawnPosition(Level.OVERWORLD, place.above(3), 45, true, false);
            player.teleportTo(nether, first.x, first.y, first.z, 90, 10);
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            helper.assertTrue(CharacterService.stage(player) == Stage.CHOOSING, "pas de choix");
            // Ce qui est posé dans la grille de fabrication reste au personnage qu'on quitte.
            player.inventoryMenu.getCraftSlots().setItem(0, new ItemStack(Items.STICK, 5));
            CharacterService.handle(player, "{\"a\":\"new\"}");
            create(player, "Berthe", "Double", "f");
            berthe = account(player).active().id();
            helper.assertTrue(count(player, Items.DIAMOND) == 0 && count(player, Items.STICK) == 0,
                    "le second personnage a les affaires du premier");
            helper.assertTrue(player.inventoryMenu.getCraftSlots().isEmpty(), "grille de fabrication gardée");
            helper.assertTrue(player.getEnderChestInventory().isEmpty(), "coffre de l'Ender partagé");
            helper.assertTrue(Wardrobe.of(player).outfit().isEmpty(), "vêtements partagés");
            helper.assertTrue(player.getHealth() == player.getMaxHealth(), "vie : " + player.getHealth());
            helper.assertTrue(player.experienceLevel == 0 && player.getFoodData().getFoodLevel() == 20,
                    "expérience ou faim partagées");
            helper.assertTrue(player.getActiveEffects().isEmpty(), "effets partagés");
            helper.assertTrue(player.getRespawnPosition() == null, "réapparition partagée");
            helper.assertTrue(player.level().dimension() == Level.OVERWORLD, "resté dans le Nether");
            player.getInventory().setItem(11, new ItemStack(Items.GOLD_INGOT, 4));
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            select(player, alice);
            helper.assertTrue(player.getInventory().getItem(10).is(Items.DIAMOND)
                    && count(player, Items.DIAMOND) == 3, "diamants : " + count(player, Items.DIAMOND));
            helper.assertTrue(count(player, Items.STICK) == 5, "bâtons de la grille : " + count(player, Items.STICK));
            helper.assertTrue(count(player, Items.GOLD_INGOT) == 0, "l'or de l'autre");
            helper.assertTrue(cards(player) == 1, "cartes : " + cards(player));
            helper.assertTrue(player.getInventory().selected == 6, "case choisie : " + player.getInventory().selected);
            helper.assertTrue(player.getEnderChestInventory().getItem(4).getCount() == 2, "coffre de l'Ender perdu");
            helper.assertTrue(Wardrobe.of(player).outfit().equals(List.of(new Worn(TEE, 2))), "vêtements perdus");
            helper.assertTrue(player.getHealth() == 11, "vie : " + player.getHealth());
            helper.assertTrue(player.experienceLevel == 7, "niveaux : " + player.experienceLevel);
            helper.assertTrue(player.getFoodData().getFoodLevel() == 13, "faim");
            helper.assertTrue(player.hasEffect(MobEffects.LUCK), "effet perdu");
            helper.assertTrue(place.above(3).equals(player.getRespawnPosition()) && player.isRespawnForced(),
                    "point de réapparition : " + player.getRespawnPosition());
            helper.assertTrue(player.level() == nether, "dimension : " + player.level().dimension().location());
            helper.assertTrue(player.position().distanceTo(first) < 0.01, "position : " + player.position());
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            // Relu du disque après la déconnexion : toujours Alice, ses affaires et rien de plus.
            helper.assertTrue(count(player, Items.DIAMOND) == 3, "diamants après relecture");
            select(player, berthe);
            helper.assertTrue(count(player, Items.GOLD_INGOT) == 4, "or : " + count(player, Items.GOLD_INGOT));
            helper.assertTrue(count(player, Items.DIAMOND) == 0 && count(player, Items.STICK) == 0,
                    "les affaires d'Alice sont restées");
            helper.assertTrue(player.level().dimension() == Level.OVERWORLD, "Berthe dans le Nether");
        }
        helper.succeed();
    }

    /** Joueur d'avant les personnages séparés : ce qu'il porte va à son personnage actif, rien n'est vidé. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void belongingsFromBeforeGoToTheActiveCharacter(GameTestHelper helper) {
        GameProfile profile = profile("Vet_Avant");
        MinecraftServer server = helper.getLevel().getServer();
        UUID old;
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            create(player, "Vera", "Avant", "f");
            old = account(player).active().id();
            player.getInventory().setItem(12, new ItemStack(Items.DIAMOND, 2));
            player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).remove(CharacterLedger.KEY);
        }
        CharacterData.get(server).setSlots(profile.getId(), 2);
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            helper.assertTrue(count(player, Items.DIAMOND) == 2, "affaires vidées");
            CharacterService.handle(player, "{\"a\":\"new\"}");
            create(player, "Violette", "Avant", "f");
            helper.assertTrue(count(player, Items.DIAMOND) == 0, "affaires partagées avec le nouveau");
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            select(player, old);
            helper.assertTrue(count(player, Items.DIAMOND) == 2, "affaires perdues : " + count(player, Items.DIAMOND));
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void wipeDestroysTheBelongingsOfAnOnlinePlayer(GameTestHelper helper) {
        try (SimulatedPlayer player = woman(helper, "Vet_Efface")) {
            player.getInventory().setItem(10, new ItemStack(Items.DIAMOND, 3));
            player.getEnderChestInventory().setItem(0, new ItemStack(Items.EMERALD));
            Wardrobe.of(player).set(ClothingSlot.TOP, ClothingItem.of(TEE, 0));
            CharacterService.wipe(player.server, player.getUUID());
            helper.assertTrue(player.getInventory().isEmpty(), "inventaire gardé");
            helper.assertTrue(player.getEnderChestInventory().isEmpty(), "coffre de l'Ender gardé");
            helper.assertTrue(Wardrobe.of(player).outfit().isEmpty(), "vêtements gardés");
            helper.assertTrue(CharacterService.stage(player) == Stage.CREATING, "pas de nouvelle création");
            create(player, "Nina", "Nouvelle", "f");
            helper.assertTrue(cards(player) == 1 && count(player, Items.DIAMOND) == 0, "affaires revenues");
        }
        helper.succeed();
    }

    /**
     * Après 20 ticks sur l'écran de mort, le jeu retire l'entité du monde mais le joueur reste dans la liste : le serveur
     * doit continuer à tourner, et le staff ne doit rien pouvoir lui rouvrir.
     */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aPlayerLeftOnTheDeathScreenDoesNotStopTheServer(GameTestHelper helper) {
        SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile("Vet_Ecran_Mort"), STAND);
        create(player, "Remi", "Attente", "m");
        player.die(player.damageSources().generic());
        player.setHealth(0);
        // Ce que fait LivingEntity.tickDeath au vingtième tick.
        player.remove(Entity.RemovalReason.KILLED);
        helper.runAfterDelay(3, () -> {
            try (player) {
                helper.assertTrue(player.server.getPlayerList().getPlayer(player.getUUID()) != null, "joueur parti");
                helper.assertFalse(CharacterService.startEdit(player), "éditeur rouvert pour un mort");
                helper.assertFalse(CharacterService.reissueCard(player), "carte rendue à un mort");
                ServerPlayer revived = player.reviveAsNewPlayer();
                helper.assertTrue(Wardrobe.of(revived).outfit().contains(new Worn(JEAN, 0)),
                        "vêtements perdus : " + Wardrobe.of(revived).outfit());
                helper.succeed();
            }
        });
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aPlayerWipedWhileDeadDoesNotRestartAtTheOldBed(GameTestHelper helper) {
        try (SimulatedPlayer player = woman(helper, "Vet_Lit")) {
            BlockPos bed = helper.absolutePos(STAND);
            player.setRespawnPosition(player.level().dimension(), bed, 0.0F, true, false);
            player.die(player.damageSources().generic());
            player.setHealth(0);
            CharacterService.wipe(player.server, player.getUUID());
            ServerPlayer revived = player.reviveAsNewPlayer();
            double distance = revived.position().distanceTo(Vec3.atBottomCenterOf(bed));
            helper.assertTrue(distance > 3, "le nouveau personnage démarre au lit de l'effacé : " + revived.position());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void wipeReachesAnOfflinePlayerAtTheNextEntry(GameTestHelper helper) {
        GameProfile profile = profile("Vet_Absent");
        MinecraftServer server = helper.getLevel().getServer();
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            create(player, "Odile", "Absente", "f");
            player.getInventory().setItem(10, new ItemStack(Items.DIAMOND, 3));
            player.getEnderChestInventory().setItem(0, new ItemStack(Items.EMERALD));
            Wardrobe.of(player).set(ClothingSlot.TOP, ClothingItem.of(TEE, 0));
        }
        CharacterService.wipe(server, profile.getId());
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            helper.assertTrue(CharacterService.stage(player) == Stage.CREATING, "pas en création");
            helper.assertTrue(player.getInventory().isEmpty(), "inventaire gardé");
            helper.assertTrue(player.getEnderChestInventory().isEmpty(), "coffre de l'Ender gardé");
            helper.assertTrue(Wardrobe.of(player).outfit().isEmpty(), "vêtements gardés");
            create(player, "Olga", "Nouvelle", "f");
            player.getInventory().setItem(10, new ItemStack(Items.GOLD_INGOT));
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            helper.assertTrue(count(player, Items.GOLD_INGOT) == 1, "effacé une seconde fois");
        }
        helper.succeed();
    }

    /** Reprendre un personnage hors d'une région dont on ne sort pas ne ramène pas le joueur dedans. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void switchingCharactersIsNotAMoveThroughRegions(GameTestHelper helper) {
        GameProfile profile = profile("Vet_Region");
        MinecraftServer server = helper.getLevel().getServer();
        CharacterData.get(server).setSlots(profile.getId(), 2);
        RegionFixture region = RegionFixture.define(helper, "vet_sortie", MIN, MAX);
        region.region().setFlag(Flags.EXIT, StateFlag.State.DENY);
        region.region().setFlag(Flags.EXIT_VIA_TELEPORT, StateFlag.State.DENY);
        UUID[] outside = new UUID[1];
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, OUTSIDE)) {
            create(player, "Rita", "Dehors", "f");
            outside[0] = account(player).active().id();
        }
        SimulatedPlayer[] player = new SimulatedPlayer[1];
        helper.runAfterDelay(2, () -> {
            try (SimulatedPlayer creating = SimulatedPlayer.rejoin(helper, profile, OUTSIDE)) {
                CharacterService.handle(creating, "{\"a\":\"new\"}");
                create(creating, "Rosa", "Dedans", "f");
                BlockPos in = helper.absolutePos(INSIDE);
                creating.teleportTo(in.getX() + 0.5, in.getY(), in.getZ() + 0.5);
            }
            player[0] = SimulatedPlayer.rejoin(helper, profile, OUTSIDE);
        });
        BlockPos out = helper.absolutePos(OUTSIDE);
        Vec3 expected = new Vec3(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
        helper.runAfterDelay(6, () -> {
            // La région retient bien : une téléportation ordinaire est refusée.
            player[0].teleportTo(expected.x, expected.y, expected.z);
        });
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(player[0].position().distanceTo(expected) > 1, "la région ne retient pas");
            select(player[0], outside[0]);
        });
        helper.runAfterDelay(16, () -> {
            try (region; SimulatedPlayer done = player[0]) {
                helper.assertTrue(done.position().distanceTo(expected) < 0.01,
                        "ramené dans la région : " + done.position() + " au lieu de " + expected);
                helper.succeed();
            }
        });
    }

    // ------------------------------------------------------------------------------------------------ staff

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theStaffGivesClothes(GameTestHelper helper) {
        try (SimulatedPlayer player = woman(helper, "Vet_Donne")) {
            helper.assertTrue(command(player, "vetement donner @s " + JEAN) == 0, "un joueur se sert");
            helper.assertTrue(console(player, "vetement donner Vet_Donne " + JEAN + " 2") == 1, "don refusé");
            helper.assertTrue(player.getInventory().items.stream()
                    .anyMatch(stack -> ClothingItem.worn(stack).filter(new Worn(JEAN, 2)::equals).isPresent()),
                    "jean non reçu");
            helper.assertTrue(console(player, "vetement donner Vet_Donne pantalon/inconnu") == 0, "pièce inconnue");
            helper.assertTrue(console(player, "vetement donner Vet_Donne " + JEAN + " 40") == 0, "coloris inconnu");
            helper.assertTrue(console(player, "vetement tenue Vet_Donne T1") == 1, "tenue refusée");
            helper.assertTrue(count(player, "haut/mariniere") == 1 && count(player, "sac/besace_cuir") == 1,
                    "tenue incomplète");
            helper.assertTrue(console(player, "vetement tenue Vet_Donne T99") == 0, "tenue inconnue");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------------------------------ aides

    private static GameProfile profile(String name) {
        return new GameProfile(UUID.randomUUID(), name);
    }

    /** Une femme en jeu, garde-robe vide. */
    private static SimulatedPlayer woman(GameTestHelper helper, String name) {
        SimulatedPlayer player = SimulatedPlayer.join(helper, name, STAND);
        create(player, "Zélie", name.substring(4), "f");
        return player;
    }

    /** Un homme en jeu, dans la tenue de départ forcée. */
    private static SimulatedPlayer man(GameTestHelper helper, String name) {
        SimulatedPlayer player = SimulatedPlayer.join(helper, name, STAND);
        create(player, "Yves", name.substring(4), "m");
        return player;
    }

    private static void create(SimulatedPlayer player, String first, String last, String sex) {
        JsonObject identity = new JsonObject();
        identity.addProperty("first_name", first);
        identity.addProperty("last_name", last);
        identity.addProperty("birth_date", "1990-01-01");
        identity.addProperty("birth_place", "Lyon");
        identity.addProperty("height", 172);
        JsonObject request = new JsonObject();
        request.addProperty("a", "create");
        request.add("identity", identity);
        request.add("appearance", Catalog.get().initial(sex).toJson());
        CharacterService.handle(player, request.toString());
        if (CharacterService.stage(player) != Stage.PLAYING) {
            throw new IllegalStateException("création refusée pour " + first + " " + last + " : " + lastState(player));
        }
    }

    private static void select(SimulatedPlayer player, UUID id) {
        CharacterService.handle(player, "{\"a\":\"select\",\"id\":\"" + id + "\"}");
        if (CharacterService.stage(player) != Stage.PLAYING) {
            throw new IllegalStateException("choix refusé : " + lastState(player));
        }
    }

    private static CharacterData.Account account(SimulatedPlayer player) {
        return CharacterData.get(player.server).account(player.getUUID());
    }

    private static void click(SimulatedPlayer player, int slot, ClickType type) {
        player.containerMenu.clicked(slot, 0, type, player);
    }

    private static boolean wears(ServerPlayer player, ClothingSlot slot, String piece) {
        return ClothingItem.worn(Wardrobe.of(player).get(slot)).map(Worn::piece).filter(piece::equals).isPresent();
    }

    /** Le nombre de vêtements de cette pièce dans l'inventaire. */
    private static int count(SimulatedPlayer player, String piece) {
        return (int) player.getInventory().items.stream()
                .filter(stack -> ClothingItem.worn(stack).map(Worn::piece).filter(piece::equals).isPresent())
                .count();
    }

    private static int count(SimulatedPlayer player, net.minecraft.world.item.Item item) {
        return player.getInventory().countItem(item);
    }

    private static ItemStack card(SimulatedPlayer player) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(CharacterFeature.IDENTITY_CARD.get())) {
                return stack;
            }
        }
        return null;
    }

    private static int cards(SimulatedPlayer player) {
        return player.getInventory().countItem(CharacterFeature.IDENTITY_CARD.get());
    }

    private static int command(SimulatedPlayer player, String line) {
        return player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), line);
    }

    private static int console(SimulatedPlayer any, String line) {
        return any.server.getCommands().performPrefixedCommand(any.server.createCommandSourceStack(), line);
    }

    /** Les données de nos paquets de ce numéro reçus par ce joueur, du plus ancien au plus récent. */
    private static List<FriendlyByteBuf> packets(SimulatedPlayer player, int id) {
        List<FriendlyByteBuf> found = new ArrayList<>();
        for (ClientboundCustomPayloadPacket packet : player.received(ClientboundCustomPayloadPacket.class)) {
            if (packet.getIdentifier().equals(Reference.id("main"))) {
                FriendlyByteBuf data = packet.getData();
                if (data.readUnsignedByte() == id) {
                    found.add(data);
                }
            }
        }
        return found;
    }

    /** Les refus reçus, sous la forme {@code clé|clé de l'argument}. */
    private static List<String> refusals(SimulatedPlayer player) {
        return packets(player, REFUSAL).stream().map(data -> data.readUtf(128) + "|" + data.readUtf(128)).toList();
    }

    /** Les tenues reçues d'un joueur, sous la forme {@code pièce#coloris,…}. */
    private static List<String> outfits(SimulatedPlayer viewer, UUID wearer) {
        List<String> outfits = new ArrayList<>();
        for (FriendlyByteBuf data : packets(viewer, OUTFIT)) {
            if (!data.readUUID().equals(wearer)) {
                continue;
            }
            List<String> pieces = new ArrayList<>();
            for (int left = data.readVarInt(); left > 0; left--) {
                pieces.add(data.readUtf(64) + "#" + data.readVarInt());
            }
            outfits.add(String.join(",", pieces));
        }
        return outfits;
    }

    private static JsonObject lastState(SimulatedPlayer player) {
        List<FriendlyByteBuf> states = packets(player, STATE);
        return states.isEmpty() ? new JsonObject()
                : JsonParser.parseString(states.get(states.size() - 1).readUtf(32767)).getAsJsonObject();
    }
}
