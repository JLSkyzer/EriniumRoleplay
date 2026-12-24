package fr.eriniumgroup.roleplay.dev.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import fr.eriniumgroup.roleplay.character.CharacterConfig;
import fr.eriniumgroup.roleplay.character.CharacterFeature;
import fr.eriniumgroup.roleplay.character.CharacterService;
import fr.eriniumgroup.roleplay.character.CharacterService.Stage;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.data.CharacterData;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.core.hold.PlayerHold;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** La création de personnage, avec le module forcé en marche : parcours, refus, carte, staff. */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class CharacterGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "character";
    private static final BlockPos STAND = new BlockPos(2, 2, 2);
    private static final int STATE = 31, APPEARANCE = 32, CARD = 33;

    @BeforeBatch(batch = BATCH)
    public static void moduleOn(ServerLevel level) {
        CharacterConfig.forceForTests(true);
    }

    @AfterBatch(batch = BATCH)
    public static void moduleBackToConfiguration(ServerLevel level) {
        CharacterConfig.forceForTests(null);
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void newPlayerIsHeldAndAskedToCreate(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Perso_Neuf", STAND)) {
            helper.assertTrue(CharacterService.stage(player) == Stage.CREATING, "étape : " + CharacterService.stage(player));
            helper.assertTrue(PlayerHold.isHeld(player), "le joueur n'est pas retenu");
            helper.assertTrue("create".equals(phase(player)), "page de création non demandée");
            float health = player.getHealth();
            player.hurt(player.damageSources().generic(), 4);
            helper.assertTrue(player.getHealth() == health, "un joueur en création est blessé");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void forgedRequestsCreateNothing(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Perso_Faux", STAND)) {
            CharacterData.Account account = account(player);
            CharacterService.handle(player, "pas du json");
            CharacterService.handle(player, request(player, "Faux", "Mineur", "2015-01-01", initial("m")));
            helper.assertTrue("birth_date".equals(error(player)), "mineur accepté : " + error(player));
            Appearance forged = with(initial("m"), "#00FF00", initial("m").hair());
            CharacterService.handle(player, request(player, "Faux", "Teint", "1990-01-01", forged));
            helper.assertTrue("appearance".equals(error(player)), "couleur hors palette acceptée");
            CharacterService.handle(player, "{\"a\":\"select\",\"id\":\"" + UUID.randomUUID() + "\"}");
            CharacterService.handle(player, "{\"a\":\"edit\",\"appearance\":" + initial("m").toJson() + "}");
            helper.assertTrue(account.characters().isEmpty(), "un personnage a été créé");
            helper.assertTrue(CharacterService.stage(player) == Stage.CREATING, "étape changée");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void creationGivesTheCardAndReleases(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Perso_Cree", STAND)) {
            Appearance appearance = Catalog.get().random("f", new java.util.Random(4));
            CharacterService.handle(player, request(player, "Inès", "Valmont", "1994-03-08", appearance));
            helper.assertTrue(CharacterService.stage(player) == Stage.PLAYING, "création refusée : " + error(player));
            helper.assertFalse(PlayerHold.isHeld(player), "toujours retenu");
            helper.assertTrue(appearance.equals(account(player).active().appearance()), "apparence non enregistrée");
            ItemStack card = card(player);
            helper.assertTrue(card != null, "pas de carte dans l'inventaire");
            helper.assertTrue("Inès".equals(card.getTag().getString("first_name"))
                    && "Valmont".equals(card.getTag().getString("last_name")), "carte au mauvais nom");
            helper.assertFalse(payloads(player, APPEARANCE).isEmpty(), "apparence non annoncée");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theSameNameIsRefused(GameTestHelper helper) {
        try (SimulatedPlayer first = SimulatedPlayer.join(helper, "Perso_Nom1", STAND);
             SimulatedPlayer second = SimulatedPlayer.join(helper, "Perso_Nom2", STAND)) {
            CharacterService.handle(first, request(first, "Zoé", "Lefèvre", "1990-01-01", initial("f")));
            CharacterService.handle(second, request(second, "ZOE", "Lefevre", "1985-06-06", initial("f")));
            helper.assertTrue("name_taken".equals(error(second)), "homonyme accepté");
            helper.assertTrue(account(second).characters().isEmpty(), "homonyme enregistré");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void leavingDuringCreationResumesIt(GameTestHelper helper) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "Perso_Parti");
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            helper.assertTrue(CharacterService.stage(player) == Stage.CREATING, "pas en création");
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            helper.assertTrue(CharacterService.stage(player) == Stage.CREATING, "la création ne reprend pas");
            helper.assertTrue("create".equals(phase(player)), "page non redemandée");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aSecondSlotOffersTheChoice(GameTestHelper helper) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "Perso_Deux");
        MinecraftServer server = helper.getLevel().getServer();
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            CharacterService.handle(player, request(player, "Paul", "Deuxplaces", "1990-01-01", initial("m")));
        }
        CharacterData.get(server).setSlots(profile.getId(), 2);
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            helper.assertTrue(CharacterService.stage(player) == Stage.CHOOSING, "pas de choix");
            UUID id = account(player).characters().get(0).id();
            CharacterService.handle(player, "{\"a\":\"select\",\"id\":\"" + id + "\"}");
            helper.assertTrue(CharacterService.stage(player) == Stage.PLAYING, "choix refusé");
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            CharacterService.handle(player, "{\"a\":\"new\"}");
            helper.assertTrue(CharacterService.stage(player) == Stage.CREATING, "pas de nouveau personnage");
            CharacterService.handle(player, "{\"a\":\"back\"}");
            helper.assertTrue(CharacterService.stage(player) == Stage.CHOOSING, "pas de retour au choix");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void staffReopensTheEditor(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Perso_Retouche", STAND);
             SimulatedPlayer other = SimulatedPlayer.join(helper, "Perso_Autre", STAND)) {
            CharacterService.handle(player, request(player, "Rémi", "Retouche", "1990-01-01", initial("m")));
            CharacterService.handle(other, request(other, "Aude", "Autre", "1990-01-01", initial("f")));
            helper.assertTrue(command(other, "adminskin Perso_Retouche") == 0, "un joueur ouvre l'éditeur d'un autre");
            helper.assertTrue(console(player, "adminskin Perso_Retouche") == 1, "le staff est refusé");
            helper.assertTrue(CharacterService.stage(player) == Stage.EDITING, "pas en retouche");
            helper.assertTrue(PlayerHold.isHeld(player), "non retenu pendant la retouche");
            Appearance next = Catalog.get().random("m", new java.util.Random(11));
            CharacterService.handle(player, "{\"a\":\"edit\",\"appearance\":" + next.toJson() + "}");
            helper.assertTrue(CharacterService.stage(player) == Stage.PLAYING, "retouche non terminée");
            helper.assertTrue(next.equals(account(player).active().appearance()), "retouche non enregistrée");
            console(player, "adminskin Perso_Retouche");
            CharacterService.handle(player, "{\"a\":\"cancel\"}");
            helper.assertTrue(CharacterService.stage(player) == Stage.PLAYING, "annulation refusée");
            helper.assertTrue(next.equals(account(player).active().appearance()), "annuler a changé l'apparence");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void wipeStartsOver(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Perso_Efface", STAND)) {
            CharacterService.handle(player, request(player, "Nadia", "Efface", "1990-01-01", initial("f")));
            helper.assertTrue(console(player, "wipe @a[name=Perso_Efface]") == 1, "/wipe refusé");
            helper.assertTrue(account(player).characters().isEmpty(), "personnage gardé");
            helper.assertTrue(card(player) == null, "carte gardée");
            helper.assertTrue(CharacterService.stage(player) == Stage.CREATING, "pas de nouvelle création");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theCardIsShownToAPlayerNearby(GameTestHelper helper) {
        try (SimulatedPlayer owner = SimulatedPlayer.join(helper, "Perso_Montre", STAND);
             SimulatedPlayer viewer = SimulatedPlayer.join(helper, "Perso_Regarde", STAND)) {
            CharacterService.handle(owner, request(owner, "Hugo", "Montreur", "1990-01-01", initial("m")));
            ItemStack card = card(owner);
            viewer.moveTo(owner.getX() + 2, owner.getY(), owner.getZ(), 0, 0);
            card.getItem().interactLivingEntity(card, owner, viewer, InteractionHand.MAIN_HAND);
            List<String> seen = payloads(viewer, CARD);
            helper.assertTrue(seen.size() == 1, "carte reçue " + seen.size() + " fois");
            JsonObject json = JsonParser.parseString(seen.get(0)).getAsJsonObject();
            helper.assertTrue("Hugo".equals(json.get("first_name").getAsString()) && json.get("shown").getAsBoolean(),
                    "carte reçue : " + json);
            owner.getCooldowns().removeCooldown(CharacterFeature.IDENTITY_CARD.get());
            viewer.moveTo(owner.getX() + 9, owner.getY(), owner.getZ(), 0, 0);
            card.getItem().interactLivingEntity(card, owner, viewer, InteractionHand.MAIN_HAND);
            helper.assertTrue(payloads(viewer, CARD).size() == 1, "carte montrée à 9 blocs");
        }
        helper.succeed();
    }

    /** Les personnages survivent à l'écriture et à la relecture ; des données plus récentes ne sont pas réécrites. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void savedCharactersAreReadBack(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Perso_Disque", STAND)) {
            CharacterService.handle(player, request(player, "Léa", "Disque", "1990-01-01", initial("f")));
            MinecraftServer server = helper.getLevel().getServer();
            CompoundTag written = CharacterData.get(server).save(new CompoundTag());
            CharacterData.Account read = CharacterData.load(written).account(player.getUUID());
            helper.assertTrue(account(player).characters().equals(read.characters()), "personnages différents");
            helper.assertTrue(read.active() != null, "personnage actif perdu");
            CompoundTag newer = written.copy();
            newer.putInt("version", CharacterData.VERSION + 1);
            newer.putString("inconnu", "x");
            CharacterData foreign = CharacterData.load(newer);
            helper.assertTrue(foreign.blocked(), "version plus récente acceptée");
            helper.assertTrue(newer.equals(foreign.save(new CompoundTag())), "données plus récentes réécrites");
        }
        helper.succeed();
    }

    /** Un fichier abîmé bloque la création ; il n'est ni remplacé par des données vides ni réécrit. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void unreadableDataIsNeverReplaced(GameTestHelper helper) {
        try {
            File folder = Files.createTempDirectory("erinium-personnages").toFile();
            File file = new File(folder, "erinium_roleplay_characters.dat");
            byte[] garbage = "pas du NBT".getBytes(StandardCharsets.UTF_8);
            Files.write(file.toPath(), garbage);
            DimensionDataStorage storage = new DimensionDataStorage(folder, DataFixers.getDataFixer());
            CharacterData broken = CharacterData.open(storage, folder);
            helper.assertTrue(broken.blocked(), "un fichier illisible passe pour un serveur neuf");
            broken.setSlots(UUID.randomUUID(), 3);
            storage.save();
            helper.assertTrue(Arrays.equals(garbage, Files.readAllBytes(file.toPath())), "fichier illisible réécrit");

            CompoundTag entry = new CompoundTag();
            entry.putInt("slots", 1);
            ListTag accounts = new ListTag();
            accounts.add(entry);
            CompoundTag bad = new CompoundTag();
            bad.putInt("version", CharacterData.VERSION);
            bad.put("accounts", accounts);
            CharacterData half = CharacterData.load(bad.copy());
            helper.assertTrue(half.blocked(), "entrée abîmée acceptée");
            helper.assertTrue(bad.equals(half.save(new CompoundTag())), "entrée abîmée réécrite");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        helper.succeed();
    }

    /** Une carte sans place dans l'inventaire tombe au sol au lieu de disparaître. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aFullInventoryDoesNotDestroyTheCard(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Perso_Plein", STAND)) {
            for (int slot = 0; slot < player.getInventory().items.size(); slot++) {
                player.getInventory().items.set(slot, new ItemStack(Items.STONE, 64));
            }
            CharacterService.handle(player, request(player, "Iris", "Pleine", "1990-01-01", initial("f")));
            List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class,
                    player.getBoundingBox().inflate(3),
                    entity -> entity.getItem().is(CharacterFeature.IDENTITY_CARD.get())
                            && "Pleine".equals(entity.getItem().getTag().getString("last_name")));
            helper.assertTrue(dropped.size() == 1, "carte au sol : " + dropped.size());
            dropped.forEach(ItemEntity::discard);
        }
        helper.succeed();
    }

    /** Après /wipe, l'ancienne carte ne se montre plus ; les cartes des autres ne sont pas retirées. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void anErasedCharactersCardIsVoid(GameTestHelper helper) {
        try (SimulatedPlayer owner = SimulatedPlayer.join(helper, "Perso_Ancien", STAND);
             SimulatedPlayer other = SimulatedPlayer.join(helper, "Perso_Voisin", STAND)) {
            CharacterService.handle(owner, request(owner, "Alan", "Ancien", "1990-01-01", initial("m")));
            CharacterService.handle(other, request(other, "Bea", "Voisine", "1990-01-01", initial("f")));
            ItemStack old = card(owner).copy();
            owner.getInventory().add(card(other).copy());
            console(owner, "wipe @a[name=Perso_Ancien]");
            boolean keptOther = owner.getInventory().items.stream().anyMatch(stack ->
                    stack.is(CharacterFeature.IDENTITY_CARD.get()) && "Voisine".equals(stack.getTag().getString("last_name")));
            helper.assertTrue(keptOther, "la carte d'un autre a été retirée");
            owner.moveTo(other.getX() + 2, other.getY(), other.getZ(), 0, 0);
            old.getItem().interactLivingEntity(old, owner, other, InteractionHand.MAIN_HAND);
            helper.assertTrue(payloads(other, CARD).isEmpty(), "une carte effacée se montre encore");
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void theEditorClosesAnOpenContainer(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Perso_Coffre", STAND)) {
            CharacterService.handle(player, request(player, "Carl", "Coffre", "1990-01-01", initial("m")));
            player.openMenu(new SimpleMenuProvider((id, inventory, p) -> ChestMenu.threeRows(id, inventory),
                    Component.empty()));
            helper.assertTrue(player.containerMenu != player.inventoryMenu, "coffre non ouvert");
            console(player, "adminskin Perso_Coffre");
            helper.assertTrue(player.containerMenu == player.inventoryMenu, "coffre resté ouvert");
        }
        helper.succeed();
    }

    /** Ramené à un emplacement, le compte garde le personnage qu'il jouait. */
    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void fewerSlotsKeepThePlayedCharacter(GameTestHelper helper) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "Perso_Second");
        MinecraftServer server = helper.getLevel().getServer();
        CharacterData.get(server).setSlots(profile.getId(), 2);
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            CharacterService.handle(player, request(player, "Dina", "Premiere", "1990-01-01", initial("f")));
        }
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            CharacterService.handle(player, "{\"a\":\"new\"}");
            CharacterService.handle(player, request(player, "Dora", "Seconde", "1990-01-01", initial("f")));
        }
        CharacterData.get(server).setSlots(profile.getId(), 1);
        try (SimulatedPlayer player = SimulatedPlayer.rejoin(helper, profile, STAND)) {
            helper.assertTrue("Seconde".equals(account(player).active().identity().lastName()),
                    "personnage repris : " + account(player).active().identity().lastName());
        }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void aPlayerInCreationTriggersNoPlate(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Perso_Plaque", STAND)) {
            helper.assertTrue(player.isIgnoringBlockTriggers(), "un joueur en création déclenche les plaques");
            CharacterService.handle(player, request(player, "Elie", "Plaque", "1990-01-01", initial("m")));
            helper.assertFalse(player.isIgnoringBlockTriggers(), "un joueur en jeu ne déclenche plus rien");
        }
        helper.succeed();
    }

    // ------------------------------------------------------------------------------------------------ aides

    private static Appearance initial(String sex) {
        return Catalog.get().initial(sex);
    }

    private static Appearance with(Appearance a, String skin, String hair) {
        return new Appearance(a.sex(), a.body(), skin, a.eyes(), a.iris(), a.nose(), a.mouth(), a.brows(), hair,
                a.hairColor(), a.gray(), a.streaks(), a.beard(), a.mustache(), a.details(), a.underwear(),
                a.underwearColor());
    }

    private static CharacterData.Account account(SimulatedPlayer player) {
        return CharacterData.get(player.server).account(player.getUUID());
    }

    private static String request(SimulatedPlayer player, String first, String last, String born, Appearance appearance) {
        JsonObject identity = new JsonObject();
        identity.addProperty("first_name", first);
        identity.addProperty("last_name", last);
        identity.addProperty("birth_date", born);
        identity.addProperty("birth_place", "Lyon");
        identity.addProperty("height", 172);
        JsonObject request = new JsonObject();
        request.addProperty("a", "create");
        request.add("identity", identity);
        request.add("appearance", appearance.toJson());
        return request.toString();
    }

    private static int command(SimulatedPlayer player, String line) {
        return player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), line);
    }

    /** La commande passée depuis la console, comme par le staff ; {@code any} ne sert qu'à joindre le serveur. */
    private static int console(SimulatedPlayer any, String line) {
        return any.server.getCommands().performPrefixedCommand(any.server.createCommandSourceStack(), line);
    }

    private static ItemStack card(SimulatedPlayer player) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(CharacterFeature.IDENTITY_CARD.get())) {
                return stack;
            }
        }
        return null;
    }

    /** Les textes de nos paquets de ce numéro reçus par ce joueur, du plus ancien au plus récent. */
    private static List<String> payloads(SimulatedPlayer player, int id) {
        List<String> found = new ArrayList<>();
        for (ClientboundCustomPayloadPacket packet : player.received(ClientboundCustomPayloadPacket.class)) {
            if (!packet.getIdentifier().equals(Reference.id("main"))) {
                continue;
            }
            FriendlyByteBuf data = packet.getData();
            if (data.readUnsignedByte() == id) {
                if (id == APPEARANCE) {
                    data.readUUID();
                }
                found.add(data.readUtf(32767));
            }
        }
        return found;
    }

    private static JsonObject lastState(SimulatedPlayer player) {
        List<String> states = payloads(player, STATE);
        return states.isEmpty() ? new JsonObject()
                : JsonParser.parseString(states.get(states.size() - 1)).getAsJsonObject();
    }

    private static String phase(SimulatedPlayer player) {
        JsonObject state = lastState(player);
        return state.has("phase") ? state.get("phase").getAsString() : "";
    }

    private static String error(SimulatedPlayer player) {
        JsonObject state = lastState(player);
        return state.has("error") ? state.get("error").getAsString() : "";
    }
}
