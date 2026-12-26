package fr.eriniumgroup.roleplay.dev;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.eriniumgroup.roleplay.character.CharacterConfig;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.appearance.SkinComposer;
import fr.eriniumgroup.roleplay.character.client.AppearanceStore;
import fr.eriniumgroup.roleplay.character.client.AppearanceTextures;
import fr.eriniumgroup.roleplay.character.client.CharacterClient;
import fr.eriniumgroup.roleplay.character.client.Dresser;
import fr.eriniumgroup.roleplay.character.clothing.Clothes;
import fr.eriniumgroup.roleplay.character.clothing.ClothingCatalog;
import fr.eriniumgroup.roleplay.character.clothing.ClothingSlot;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingStore;
import fr.eriniumgroup.roleplay.character.clothing.client.ClothingTextures;
import fr.eriniumgroup.roleplay.character.clothing.data.Wardrobe;
import fr.eriniumgroup.roleplay.client.web.mcef.MCEF;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

/**
 * Les vêtements à l'écran avec un vrai client ({@code -Derinium.probe=clothing}, lancement {@code runClientClothing}) :
 * des habitants habillés des tenues du pack (à comparer à ses planches), les poses, les chapeaux sur les cheveux, les
 * armures, de loin ; puis le joueur habillé par le serveur, à la première personne, et les portraits. Images dans
 * {@code screenshots}, verdict dans {@code clothing.json}. N'écoute ni la souris ni le clavier de la machine.
 */
@Mod.EventBusSubscriber(modid = "erinium_roleplay", value = Dist.CLIENT)
public final class ClothingFlow extends Scenario {
    private static final Logger LOG = LogManager.getLogger("erinium-tenues");
    private static final int MENU_LIMIT = 20 * 240;
    private static final double FLOOR = -60;
    /** Où se tiennent les habitants : le mur gris est derrière, la caméra devant. */
    private static final double ROW = 0.5;

    private static ClothingFlow flow;
    private static boolean finished;
    private static int menuTicks;

    private final JsonObject results = new JsonObject();
    private final List<Integer> figures = new ArrayList<>();
    private boolean failed;
    private int nextId = -1000;
    /** Le dernier habitant posé. */
    private Mannequin last;
    private ArmorStand eye;

    private ClothingFlow() {
        then(1, m -> {
            GLFW.glfwSetWindowSize(m.getWindow().getWindow(), 1280, 720);
            m.options.pauseOnLostFocus = false;
            m.getTutorial().setStep(TutorialSteps.NONE);
            m.options.guiScale().set(2);
            m.resizeDisplay();
            // Sans le module des personnages : pas de création à l'arrivée, l'apparence est donnée par le banc.
            CharacterConfig.forceForTests(false);
            PageRegionFlow.createWorld(m);
        });
        when(60, m -> m.level != null && m.player != null && m.screen == null, m -> server(m, server -> {
            ServerLevel level = server.overworld();
            level.setDayTime(5000);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            level.setWeatherParameters(20000, 0, false, false);
            for (int x = -8; x <= 8; x++) {
                for (int y = 0; y < 5; y++) {
                    level.setBlock(new BlockPos(x, (int) FLOOR + y, 3), Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState(), 2);
                }
            }
            // À l'écart : il ne doit s'interposer devant aucune caméra, même la plus lointaine.
            server.getPlayerList().getPlayers().get(0).teleportTo(level, 24.5, FLOOR, -12, 0, 0);
        }));
        pause(60);

        // Les tenues du pack : de trois quarts, de dos, en marche et de profil, comme sur ses planches.
        for (String[] outfit : new String[][]{{"T1", "m"}, {"T2", "m"}, {"T3", "f"}, {"T4", "m"}, {"T5", "f"},
                {"T6", "f"}, {"T7", "f"}, {"T8", "m"}, {"T9", "m"}, {"T10", "f"}, {"T11", "f"}, {"T13", "f"},
                {"T15", "f"}, {"T16", "m"}, {"T38", "m"}, {"T50", "f"}, {"T54", "f"}, {"T59", "m"}}) {
            sheet(outfit[0], outfit[1]);
        }

        // Les poses, avec des jupes longues.
        String[][] skirts = {{"T1", "m"}, {"T6", "f"}, {"T13", "f"}, {"T15", "f"}};
        scene("accroupis", 4.4, 0.95, 30, m -> {
            for (int i = 0; i < skirts.length; i++) {
                Mannequin figure = figure(m, skirts[i][1], outfit(skirts[i][0]), column(i, 4, 1.05), FLOOR, 215);
                figure.crouching();
            }
        });
        scene("assis", 4.4, 0.7, 30, m -> {
            for (int i = 0; i < skirts.length; i++) {
                figure(m, skirts[i][1], outfit(skirts[i][0]), column(i, 4, 1.15), FLOOR - 0.45, 90).sitting();
            }
        });
        scene("marche-profil", 4.4, 0.95, 30, m -> {
            for (int i = 0; i < skirts.length; i++) {
                figure(m, skirts[i][1], outfit(skirts[i][0]), column(i, 4, 1.05), FLOOR, 90).walking();
            }
        });

        // Une robe assise de près : seule, puis avec le reste de sa tenue.
        scene("assis-detail", 3.3, 0.6, 30, m -> {
            List<Worn> dress = outfit("T6").stream().filter(w -> "haut/robe_pull".equals(w.piece())).toList();
            figure(m, "f", dress, column(0, 3, 1.15), FLOOR - 0.45, 90).sitting();
            figure(m, "f", outfit("T6"), column(1, 3, 1.15), FLOOR - 0.45, 90).sitting();
            figure(m, "f", dress, column(2, 3, 1.15), FLOOR - 0.45, 135).sitting();
        });

        // Les chapeaux sur les cheveux, de près.
        heads("chapeaux-face", 205);
        heads("chapeaux-cote", 100);
        heads("chapeaux-dos", 10);

        // Les armures par-dessus.
        scene("armures", 4.4, 0.95, 30, m -> {
            armor(figure(m, "m", outfit("T8"), column(0, 4, 1.05), FLOOR, 200), Items.IRON_HELMET,
                    Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS);
            armor(figure(m, "f", outfit("T6"), column(1, 4, 1.05), FLOOR, 200), Items.AIR, Items.IRON_CHESTPLATE,
                    Items.AIR, Items.IRON_BOOTS);
            armor(figure(m, "f", outfit("T13"), column(2, 4, 1.05), FLOOR, 200), Items.AIR, Items.AIR,
                    Items.IRON_LEGGINGS, Items.AIR);
            armor(figure(m, "m", outfit("T38"), column(3, 4, 1.05), FLOOR, 200), Items.IRON_HELMET, Items.AIR,
                    Items.AIR, Items.AIR);
        });

        // De loin : les textures réduites.
        scene("loin", 14, 0.95, 30, m -> {
            String[] ids = {"T1", "T5", "T6", "T8", "T13", "T15", "T50", "T59"};
            String[] sexes = {"m", "f", "f", "m", "f", "f", "f", "m"};
            for (int i = 0; i < ids.length; i++) {
                figure(m, sexes[i], outfit(ids[i]), column(i, ids.length, 1.1), FLOOR, 190);
            }
        });
        then(1, m -> {
            Dresser.Dressed dressed = Dresser.of(last);
            check("de loin : skin réduit", width(dressed.skin()) == SkinComposer.SIZE / 4);
            boolean light = dressed.volumes().length > 0;
            for (ResourceLocation texture : dressed.volumes()) {
                int width = width(texture);
                light &= width > 0 && width <= 512;
            }
            check("de loin : volumes réduits", light);
        });

        // Le joueur lui-même, habillé par le serveur.
        then(5, m -> {
            clearFigures(m);
            AppearanceStore.put(m.player.getUUID(), appearance("m"));
        });
        dress("m", "T1");
        then(5, m -> {
            stand(m, 0.5, 200);
            camera(m, 0.5, FLOOR + 0.95, ROW - 4.4, 0, 0, 30);
        });
        textures();
        capture("joueur-face");
        then(1, m -> check("de près : skin en 2048", width(Dresser.of(m.player.getUUID()).skin()) == SkinComposer.SIZE));
        then(1, m -> {
            Dresser.Dressed dressed = Dresser.of(m.player.getUUID());
            boolean sharp = dressed.volumes().length > 0, mipmaps = true;
            for (int i = 0; i < dressed.volumes().length; i++) {
                sharp &= width(dressed.volumes()[i]) == dressed.look().volumes().get(i).atlas();
                mipmaps &= GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER)
                        == GL11.GL_LINEAR_MIPMAP_LINEAR;
            }
            check("de près : volumes à la taille de leur atlas", sharp);
            check("mipmaps des volumes gardés après le rendu", mipmaps);
        });
        // Marche, accroupi et assis pour de vrai, vus de côté.
        then(5, m -> {
            stand(m, -2.5, -90);
            camera(m, 0.5, FLOOR + 0.95, ROW - 4.4, 0, 0, 30);
        });
        textures();
        for (int i = 0; i < 16; i++) {
            then(1, m -> m.player.setDeltaMovement(0.14, m.player.getDeltaMovement().y, 0));
        }
        then(1, m -> {
            PageProbe.capturer(m, "joueur-marche");
            m.player.setDeltaMovement(0, 0, 0);
        });
        then(20, m -> {
            stand(m, 0.5, -55);
            m.options.keyShift.setDown(true);
        });
        pause(20);
        capture("joueur-accroupi");
        // Relâché avant de monter : tant que le serveur le croit accroupi, il redescend aussitôt.
        then(5, m -> m.options.keyShift.setDown(false));
        then(10, m -> {
            server(m, server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().get(0);
                Minecart cart = new Minecart(EntityType.MINECART, server.overworld());
                cart.moveTo(0.5, FLOOR, ROW, -90, 0);
                server.overworld().addFreshEntity(cart);
                player.startRiding(cart, true);
            });
        });
        pause(40);
        capture("joueur-assis");
        then(5, m -> server(m, server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            Entity cart = player.getVehicle();
            player.stopRiding();
            if (cart != null) {
                cart.discard();
            }
        }));

        // Première personne : les manches, puis les gants.
        firstPerson("premiere-personne-manches");
        dress("f", "T15");
        then(1, m -> AppearanceStore.put(m.player.getUUID(), appearance("f")));
        firstPerson("premiere-personne-gants");
        then(5, m -> {
            stand(m, 0.5, 160);
            camera(m, 0.5, FLOOR + 0.95, ROW - 4.4, 0, 0, 30);
        });
        textures();
        capture("joueur-robe-longue");

        // Les portraits : choix du personnage puis carte d'identité.
        then(10, m -> {
            m.setCameraEntity(m.player);
            m.options.hideGui = false;
            m.options.fov().set(70);
            CharacterClient.state(selectState().toString());
        });
        pause(80);
        textures();
        capture("portraits-choix");
        then(5, m -> CharacterClient.state("{\"phase\":\"done\"}"));
        then(20, m -> CharacterClient.card(character("Inès", "Valmont", "f", "T6").toString()));
        pause(80);
        textures();
        capture("portrait-carte");
        then(5, m -> m.setScreen(null));
        pause(10);

        // La garde-robe, ses boutons et les objets.
        WardrobeScenes.add(this);
    }

    // ------------------------------------------------------------------------------------------------ scènes

    /** Une tenue sur quatre habitants : de trois quarts, de dos, en marche et de profil. */
    private void sheet(String outfit, String sex) {
        scene("tenue-" + outfit, 4.4, 0.95, 30, m -> {
            List<Worn> worn = outfit(outfit);
            figure(m, sex, worn, column(0, 4, 1.0), FLOOR, 205);
            figure(m, sex, worn, column(1, 4, 1.0), FLOOR, 0);
            figure(m, sex, worn, column(2, 4, 1.0), FLOOR, 140).walking();
            figure(m, sex, worn, column(3, 4, 1.0), FLOOR, 90);
        });
    }

    /** Des coiffures sous un béret, une casquette, un canotier et un bonnet, en gros plan. */
    private void heads(String name, float yaw) {
        scene(name, 3.3, 1.62, 30, m -> {
            figure(m, "f", outfit("T6"), column(0, 4, 0.8), FLOOR, yaw);
            figure(m, appearance("m", "male/courts/quiff_01"), outfit("T38"), column(1, 4, 0.8), FLOOR, yaw);
            figure(m, "f", outfit("T50"), column(2, 4, 0.8), FLOOR, yaw);
            figure(m, appearance("f", "female/longs/long_01"), outfit("T7"), column(3, 4, 0.8), FLOOR, yaw);
        });
    }

    /** Pose des habitants, place la caméra, attend les textures et prend l'image. */
    private void scene(String name, double distance, double height, int fov, java.util.function.Consumer<Minecraft> build) {
        then(2, m -> {
            clearFigures(m);
            build.accept(m);
            camera(m, 0.5, FLOOR + height, ROW - distance, 0, 0, fov);
        });
        textures();
        capture(name);
    }

    private void firstPerson(String name) {
        then(5, m -> {
            stand(m, 0.5, 0);
            m.setCameraEntity(m.player);
            m.options.hideGui = false;
            m.options.fov().set(70);
            server(m, server -> server.getPlayerList().getPlayers().get(0)
                    .teleportTo(server.overworld(), 0.5, FLOOR, ROW - 3, 0, 25));
        });
        pause(20);
        textures();
        capture(name);
    }

    /** Colonne {@code i} de gauche à droite à l'écran (la caméra regarde vers +z : sa gauche est vers +x). */
    private static double column(int i, int of, double spacing) {
        return 0.5 + ((of - 1) / 2.0 - i) * spacing;
    }

    private void camera(Minecraft m, double x, double y, double z, float yaw, float pitch, int fov) {
        if (eye == null || eye.level() != m.level) {
            eye = new ArmorStand(EntityType.ARMOR_STAND, m.level);
        }
        eye.moveTo(x, y - eye.getEyeHeight(), z, yaw, pitch);
        eye.yHeadRot = eye.yHeadRotO = yaw;
        m.setCameraEntity(eye);
        m.options.fov().set(fov);
        m.options.hideGui = true;
    }

    /** Place le joueur devant le mur, tourné vers {@code yaw}. */
    private static void stand(Minecraft m, double x, float yaw) {
        // Le corps d'un joueur immobile ne suit la tête qu'à 50 degrés près : on le tourne avec elle.
        m.player.setYRot(yaw);
        m.player.yBodyRot = m.player.yBodyRotO = m.player.yHeadRot = m.player.yHeadRotO = yaw;
        server(m, server -> server.getPlayerList().getPlayers().get(0)
                .teleportTo(server.overworld(), x, FLOOR, ROW, yaw, 0));
    }

    private Mannequin figure(Minecraft m, String sex, List<Worn> outfit, double x, double y, float yaw) {
        return figure(m, appearance(sex), outfit, x, y, yaw);
    }

    private Mannequin figure(Minecraft m, Appearance appearance, List<Worn> outfit, double x, double y, float yaw) {
        Mannequin figure = new Mannequin(m.level, appearance);
        figure.outfit(outfit);
        figure.place(x, y, ROW, yaw);
        int id = nextId--;
        // addPlayer ne donne pas l'identifiant à l'entité : sans cela on ne la retrouve pas pour la retirer.
        figure.setId(id);
        figures.add(id);
        m.level.addPlayer(id, figure);
        last = figure;
        return figure;
    }

    private void clearFigures(Minecraft m) {
        figures.forEach(id -> m.level.removeEntity(id, Entity.RemovalReason.DISCARDED));
        figures.clear();
    }

    private static void armor(Mannequin figure, Item head, Item chest, Item legs, Item feet) {
        figure.setItemSlot(EquipmentSlot.HEAD, new ItemStack(head));
        figure.setItemSlot(EquipmentSlot.CHEST, new ItemStack(chest));
        figure.setItemSlot(EquipmentSlot.LEGS, new ItemStack(legs));
        figure.setItemSlot(EquipmentSlot.FEET, new ItemStack(feet));
    }

    // ------------------------------------------------------------------------------------------------ données

    static Appearance appearance(String sex) {
        return appearance(sex, "m".equals(sex) ? "male/courts/crop_01" : "female/longs/long_01");
    }

    private static Appearance appearance(String sex, String hair) {
        Appearance a = Catalog.get().initial(sex);
        return Catalog.get().normalize(new Appearance(sex, a.body(), a.skin(), a.eyes(), a.iris(), a.nose(), a.mouth(),
                a.brows(), hair, "#65402A", 0, "", "", "", List.of(), a.underwear(), a.underwearColor()));
    }

    private static List<Worn> outfit(String id) {
        return ClothingCatalog.get().outfit(id).orElseThrow(() -> new IllegalStateException("tenue inconnue " + id))
                .pieces();
    }

    /** Habille le joueur par le serveur : sa garde-robe est vidée puis remplie, le paquet de tenue suit. */
    private void dress(String sex, String id) {
        then(5, m -> server(m, server -> {
            ServerPlayer player = server.getPlayerList().getPlayers().get(0);
            Wardrobe wardrobe = Wardrobe.of(player);
            for (ClothingSlot slot : ClothingSlot.values()) {
                wardrobe.set(slot, ItemStack.EMPTY);
            }
            Clothes.dress(player, sex, outfit(id).stream().map(w -> w.piece() + "#" + w.variant()).toList());
            player.getInventory().clearContent();
        }));
        when(20, m -> ClothingStore.of(m.player.getUUID()).size() == outfit(id).size()
                        && ClothingStore.of(m.player.getUUID()).containsAll(outfit(id)),
                m -> check("tenue " + id + " reçue du serveur", true));
    }

    private static JsonObject character(String first, String last, String sex, String outfit) {
        JsonObject json = new JsonObject();
        json.addProperty("id", UUID.nameUUIDFromBytes((first + last).getBytes(StandardCharsets.UTF_8)).toString());
        json.addProperty("first_name", first);
        json.addProperty("last_name", last);
        json.addProperty("birth_date", "1994-03-08");
        json.addProperty("birth_place", "Saint-Étienne");
        json.addProperty("height", 172);
        json.addProperty("number", "CR-000123");
        json.add("appearance", appearance(sex).toJson());
        json.add("outfit", Worn.toJson(outfit(outfit)));
        return json;
    }

    private static JsonObject selectState() {
        JsonObject state = new JsonObject();
        state.addProperty("phase", "select");
        state.addProperty("slots", 3);
        JsonArray characters = new JsonArray();
        characters.add(character("Inès", "Valmont", "f", "T6"));
        characters.add(character("Marc", "Delorme", "m", "T8"));
        characters.add(character("Lina", "Perrin", "f", "T13"));
        state.add("characters", characters);
        return state;
    }

    // ------------------------------------------------------------------------------------------------ outils

    /** Attend que tout ce qui est à l'écran soit composé. */
    void textures() {
        pause(10);
        when(20, m -> !AppearanceTextures.busy() && !ClothingTextures.busy(), m -> {
        });
    }

    /** La largeur de la texture sur la carte graphique, qu'elle laisse liée. */
    private static int width(ResourceLocation texture) {
        if (texture == null) {
            return 0;
        }
        RenderSystem.bindTexture(Minecraft.getInstance().getTextureManager().getTexture(texture).getId());
        return GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
    }

    void pause(int ticks) {
        then(ticks, m -> {
        });
    }

    void capture(String name) {
        then(15, m -> PageProbe.capturer(m, name));
        pause(3);
    }

    void check(String name, boolean ok) {
        results.addProperty(name, ok);
        failed |= !ok;
        LOG.info("[tenues] {} : {}", name, ok ? "oui" : "NON");
    }

    private void finish(Minecraft minecraft, String failure) {
        finished = true;
        CharacterConfig.forceForTests(null);
        if (failure != null) {
            results.addProperty("echec", failure);
        }
        results.addProperty("verdict", failure == null && !failed ? "PASS" : "FAIL");
        try {
            Files.writeString(new File(minecraft.gameDirectory, "clothing.json").toPath(),
                    new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(results),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.error("[tenues] clothing.json non écrit", e);
        }
        LOG.info("[tenues] fini : {}", results.get("verdict").getAsString());
        minecraft.stop();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (!ProbeConfig.clothing() || event.phase != TickEvent.Phase.END || finished) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (flow == null) {
            if (!(minecraft.screen instanceof TitleScreen) || minecraft.getOverlay() != null || !MCEF.isInitialized()) {
                if (++menuTicks > MENU_LIMIT) {
                    finished = true;
                    LOG.error("[tenues] menu titre jamais atteint");
                    minecraft.stop();
                }
                return;
            }
            flow = new ClothingFlow();
        }
        try {
            if (flow.tick(minecraft)) {
                flow.finish(minecraft, null);
            }
        } catch (Throwable t) {
            LOG.error("[tenues] échec", t);
            flow.finish(minecraft, t.toString());
        }
    }
}
