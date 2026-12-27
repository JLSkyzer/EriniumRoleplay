package fr.eriniumgroup.roleplay.character;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.eriniumgroup.roleplay.character.appearance.Appearance;
import fr.eriniumgroup.roleplay.character.appearance.Catalog;
import fr.eriniumgroup.roleplay.character.clothing.Clothes;
import fr.eriniumgroup.roleplay.character.clothing.ClothingConfig;
import fr.eriniumgroup.roleplay.character.clothing.Worn;
import fr.eriniumgroup.roleplay.character.data.CharacterData;
import fr.eriniumgroup.roleplay.character.data.CharacterRecord;
import fr.eriniumgroup.roleplay.character.item.IdentityCardItem;
import fr.eriniumgroup.roleplay.character.logic.Identity;
import fr.eriniumgroup.roleplay.character.logic.IdentityRules;
import fr.eriniumgroup.roleplay.character.network.AppearancePacket;
import fr.eriniumgroup.roleplay.character.network.CardPacket;
import fr.eriniumgroup.roleplay.character.network.CharacterStatePacket;
import fr.eriniumgroup.roleplay.character.state.CharacterLedger;
import fr.eriniumgroup.roleplay.character.state.CharacterStates;
import fr.eriniumgroup.roleplay.core.rights.Right;
import fr.eriniumgroup.roleplay.core.rights.Rights;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.core.event.CharacterResetEvent;
import fr.eriniumgroup.roleplay.core.hold.PlayerHold;
import fr.eriniumgroup.roleplay.core.network.Network;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Le parcours d'un joueur, sur le fil serveur : où il en est (création, choix, retouche, en jeu), ce que ses demandes
 * ont le droit de faire, et ce que les clients doivent savoir. Le client ne décide de rien : chaque demande est rejugée
 * contre l'étape en cours, le catalogue et les règles d'identité.
 */
public final class CharacterService {

    public enum Stage {
        CREATING,
        CHOOSING,
        EDITING,
        PLAYING
    }

    private static final class Session {
        Stage stage;
        Vec3 anchor;

        Session(Stage stage, Vec3 anchor) {
            this.stage = stage;
            this.anchor = anchor;
        }
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private CharacterService() {
    }

    @Nullable
    public static Stage stage(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        return session == null ? null : session.stage;
    }

    /** Vrai tant que le joueur fabrique, choisit ou retouche : immobile et intouchable. */
    public static boolean held(ServerPlayer player) {
        Stage stage = stage(player);
        return stage != null && stage != Stage.PLAYING;
    }

    // ------------------------------------------------------------------------------------------------ parcours

    public static void onReady(ServerPlayer player) {
        // Mort, il reprendra à la réapparition : on ne change pas les affaires d'un mort.
        if (!CharacterConfig.active(player.server) || SESSIONS.containsKey(player.getUUID())
                || player.isDeadOrDying()) {
            return;
        }
        sendOthers(player);
        CharacterData data = CharacterData.get(player.server);
        CharacterData.Account account = data.account(player.getUUID());
        CharacterStates.purge(player, account.wiped());
        if (!account.characters().isEmpty()) {
            // Joueur d'avant les personnages séparés : ce qu'il porte est à son personnage actif.
            CharacterRecord current = account.active() != null ? account.active() : account.characters().get(0);
            CharacterStates.adopt(player, current.id());
        }
        if (account.characters().isEmpty()) {
            enter(player, Stage.CREATING);
        } else if (slots(player, account) > 1) {
            enter(player, Stage.CHOOSING);
        } else {
            // Le personnage joué la dernière fois, même si les emplacements ont été réduits depuis.
            CharacterRecord record = account.active() != null ? account.active() : account.characters().get(0);
            data.select(player.getUUID(), record.id());
            play(player, record, false);
        }
    }

    /** Après une mort : ce qui attendait un joueur vivant, et sa nouvelle place s'il est retenu. */
    public static void onRespawn(ServerPlayer player) {
        if (!CharacterConfig.active(player.server)) {
            return;
        }
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) {
            if (!PlayerHold.isHeld(player)) {
                onReady(player);
            }
            return;
        }
        CharacterStates.purge(player, CharacterData.get(player.server).account(player.getUUID()).wiped());
        session.anchor = player.position();
    }

    public static void forget(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
    }

    public static void clear() {
        SESSIONS.clear();
    }

    /** Le plus grand de ce que le staff a donné au compte et de ce que donne son rang. */
    private static int slots(ServerPlayer player, CharacterData.Account account) {
        int granted = Math.min(CharacterData.MAX_SLOTS, Rights.number(player, Right.CHARACTER_SLOTS, 1));
        return Math.max(account.slots(), granted);
    }

    /** Appelé à chaque tick : le joueur retenu reste où il est. */
    public static void hold(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session != null && session.stage != Stage.PLAYING) {
            PlayerHold.keepAt(player, session.anchor);
        }
    }

    private static void enter(ServerPlayer player, Stage stage) {
        // Retenu, il ne garde ni coffre ouvert ni monture.
        player.closeContainer();
        player.stopRiding();
        SESSIONS.put(player.getUUID(), new Session(stage, player.position()));
        sendState(player, null);
    }

    /**
     * Le joueur joue ce personnage : libre, avec ses affaires et à sa place. Un personnage jamais joué reçoit sa carte et
     * sa tenue de départ.
     */
    private static void play(ServerPlayer player, CharacterRecord record, boolean created) {
        // Libéré d'abord : retenu, il ne pourrait pas changer de dimension.
        SESSIONS.put(player.getUUID(), new Session(Stage.PLAYING, player.position()));
        CharacterLedger.Outcome outcome = CharacterStates.switchTo(player, record.id());
        if (created || outcome == CharacterLedger.Outcome.FRESH) {
            String sex = record.appearance().sex();
            Clothes.dress(player, sex, ClothingConfig.startingOutfit(sex));
            giveCard(player, record);
        }
        broadcast(player, record.appearance());
        JsonObject done = new JsonObject();
        done.addProperty("phase", "done");
        done.addProperty("created", created);
        send(player, done);
    }

    // ------------------------------------------------------------------------------------------------ demandes

    /** Une demande de la page, telle que le client l'envoie. Ce qui ne colle pas à l'étape en cours est ignoré. */
    public static void handle(ServerPlayer player, String request) {
        Session session = SESSIONS.get(player.getUUID());
        // Mort, il ne change pas de personnage : ses affaires ne bougent qu'une fois réapparu.
        if (session == null || session.stage == Stage.PLAYING || player.isDeadOrDying()) {
            return;
        }
        JsonObject json;
        String action;
        try {
            json = JsonParser.parseString(request).getAsJsonObject();
            action = json.get("a").getAsString();
        } catch (RuntimeException e) {
            return;
        }
        CharacterData data = CharacterData.get(player.server);
        CharacterData.Account account = data.account(player.getUUID());
        switch (session.stage) {
            case CREATING -> {
                if ("create".equals(action)) {
                    create(player, data, account, json);
                } else if ("back".equals(action) && !account.characters().isEmpty()) {
                    session.stage = Stage.CHOOSING;
                    sendState(player, null);
                }
            }
            case CHOOSING -> {
                if ("select".equals(action)) {
                    select(player, data, account, json);
                } else if ("new".equals(action) && account.characters().size() < slots(player, account)) {
                    session.stage = Stage.CREATING;
                    sendState(player, null);
                }
            }
            case EDITING -> {
                CharacterRecord current = account.active();
                if ("cancel".equals(action) && current != null) {
                    play(player, current, false);
                } else if ("edit".equals(action) && current != null) {
                    edit(player, data, current, json);
                }
            }
            default -> { }
        }
    }

    private static void create(ServerPlayer player, CharacterData data, CharacterData.Account account, JsonObject json) {
        if (data.blocked()) {
            sendState(player, "blocked");
            return;
        }
        if (account.characters().size() >= slots(player, account)) {
            return;
        }
        Optional<Appearance> appearance = appearance(json);
        if (appearance.isEmpty()) {
            sendState(player, "appearance");
            return;
        }
        Optional<Identity> identity = identity(json);
        if (identity.isEmpty()) {
            sendState(player, "identity");
            return;
        }
        Optional<String> problem = IdentityRules.problem(identity.get(), LocalDate.now());
        if (problem.isPresent()) {
            sendState(player, problem.get());
            return;
        }
        if (data.nameTaken(identity.get())) {
            sendState(player, "name_taken");
            return;
        }
        CharacterRecord record = data.create(player.getUUID(), identity.get(), appearance.get(),
                System.currentTimeMillis());
        Reference.LOGGER.info("{} a créé un personnage (carte {})", player.getGameProfile().getName(),
                record.cardNumber());
        play(player, record, true);
    }

    private static void select(ServerPlayer player, CharacterData data, CharacterData.Account account, JsonObject json) {
        CharacterRecord record;
        try {
            record = account.find(UUID.fromString(json.get("id").getAsString()));
        } catch (RuntimeException e) {
            return;
        }
        if (record != null) {
            data.select(player.getUUID(), record.id());
            play(player, record, false);
        }
    }

    private static void edit(ServerPlayer player, CharacterData data, CharacterRecord current, JsonObject json) {
        Optional<Appearance> appearance = appearance(json);
        if (appearance.isEmpty()) {
            sendState(player, "appearance");
            return;
        }
        CharacterRecord next = current.withAppearance(appearance.get());
        data.replace(player.getUUID(), next);
        play(player, next, false);
        Clothes.undressUnfit(player, next.appearance().sex());
    }

    /** L'apparence d'une demande, seulement si chacune de ses valeurs est permise. */
    private static Optional<Appearance> appearance(JsonObject json) {
        try {
            return Appearance.fromJson(json.getAsJsonObject("appearance"))
                    .filter(a -> Catalog.get().problem(a).isEmpty());
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private static Optional<Identity> identity(JsonObject json) {
        try {
            JsonObject i = json.getAsJsonObject("identity");
            return Optional.of(new Identity(i.get("first_name").getAsString().strip(),
                    i.get("last_name").getAsString().strip(), i.get("birth_date").getAsString(),
                    i.get("birth_place").getAsString().strip(), i.get("height").getAsInt()));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    // ------------------------------------------------------------------------------------------------ staff

    /** Rouvre au joueur l'éditeur complet. Faux s'il n'est pas en jeu avec un personnage. */
    public static boolean startEdit(ServerPlayer target) {
        // Un mort ne recevrait pas l'éditeur et resterait retenu sans page à sa réapparition.
        if (target.isDeadOrDying() || stage(target) != Stage.PLAYING
                || CharacterData.get(target.server).account(target.getUUID()).active() == null) {
            return false;
        }
        enter(target, Stage.EDITING);
        return true;
    }

    /**
     * Efface les personnages d'un compte et rend leur nombre. Un joueur en jeu recommence aussitôt la création ; un
     * joueur encore à la page du mot de passe la verra une fois connecté.
     */
    public static int wipe(MinecraftServer server, UUID account) {
        CharacterData data = CharacterData.get(server);
        if (data.blocked()) {
            return 0;
        }
        List<String> cards = data.wipe(account);
        MinecraftForge.EVENT_BUS.post(new CharacterResetEvent(server, account));
        // Personne ne garde son ancien visage, même s'il n'est pas là.
        Network.CHANNEL.send(PacketDistributor.ALL.noArg(), new AppearancePacket(account, ""));
        ServerPlayer player = server.getPlayerList().getPlayer(account);
        if (player != null) {
            player.getInventory().clearOrCountMatchingItems(stack -> IdentityCardItem.numbered(stack, cards), -1,
                    player.inventoryMenu.getCraftSlots());
            if (CharacterConfig.active(server) && SESSIONS.containsKey(account)) {
                // Ses affaires partent tout de suite ; mort ou pas encore entré, à la réapparition ou à l'entrée.
                if (!player.isDeadOrDying()) {
                    CharacterStates.purge(player, data.account(account).wiped());
                }
                enter(player, Stage.CREATING);
            }
        }
        return cards.size();
    }

    /** Remet la carte du personnage actif. Faux s'il n'y en a pas. */
    public static boolean reissueCard(ServerPlayer target) {
        CharacterRecord record = CharacterData.get(target.server).account(target.getUUID()).active();
        if (record == null || target.isDeadOrDying()) {
            return false;
        }
        giveCard(target, record);
        return true;
    }

    /** La carte montre la tenue du jour de sa délivrance, comme le visage. */
    private static void giveCard(ServerPlayer player, CharacterRecord record) {
        Clothes.give(player, IdentityCardItem.of(record, CharacterStates.outfit(player, record.id())));
    }

    // ------------------------------------------------------------------------------------------------ envois

    /** {@code viewer} regarde la carte écrite par {@link CharacterRecord#writeIdentity}. */
    public static void showCard(ServerPlayer viewer, JsonObject card) {
        Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), new CardPacket(card.toString()));
    }

    /** L'étape, et ce que la page doit en savoir ; {@code error} : le champ refusé. */
    private static void sendState(ServerPlayer player, @Nullable String error) {
        Stage stage = stage(player);
        CharacterData.Account account = CharacterData.get(player.server).account(player.getUUID());
        JsonObject state = new JsonObject();
        state.addProperty("phase", stage == Stage.CHOOSING ? "select" : stage == Stage.EDITING ? "edit" : "create");
        state.addProperty("slots", slots(player, account));
        JsonArray characters = new JsonArray();
        account.characters().forEach(record -> {
            JsonObject character = record.toJson();
            // Pour les portraits : la tenue de chaque personnage, en cours ou rangé.
            character.add("outfit", Worn.toJson(CharacterStates.outfit(player, record.id())));
            characters.add(character);
        });
        state.add("characters", characters);
        CharacterRecord active = account.active();
        if (stage == Stage.EDITING && active != null) {
            state.add("appearance", active.appearance().toJson());
        }
        if (error != null) {
            state.addProperty("error", error);
        }
        send(player, state);
    }

    private static void send(ServerPlayer player, JsonObject state) {
        Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new CharacterStatePacket(state.toString()));
    }

    /** Dit à tous les clients de quoi ce joueur a l'air ; {@code null} : son skin Minecraft. */
    private static void broadcast(ServerPlayer player, @Nullable Appearance appearance) {
        Network.CHANNEL.send(PacketDistributor.ALL.noArg(), packet(player, appearance));
    }

    private static void sendOthers(ServerPlayer viewer) {
        CharacterData data = CharacterData.get(viewer.server);
        for (ServerPlayer other : viewer.server.getPlayerList().getPlayers()) {
            CharacterRecord record = data.account(other.getUUID()).active();
            if (other != viewer && record != null && stage(other) != null) {
                Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), packet(other, record.appearance()));
            }
        }
    }

    private static AppearancePacket packet(ServerPlayer player, @Nullable Appearance appearance) {
        return new AppearancePacket(player.getUUID(), appearance == null ? "" : appearance.toJson().toString());
    }
}
