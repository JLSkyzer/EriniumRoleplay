package fr.eriniumgroup.roleplay.auth;

import com.google.gson.JsonObject;
import fr.eriniumgroup.roleplay.auth.command.AuthCommand;
import fr.eriniumgroup.roleplay.auth.data.AccountStore;
import fr.eriniumgroup.roleplay.auth.logic.AttemptPolicy;
import fr.eriniumgroup.roleplay.auth.logic.AuthRules;
import fr.eriniumgroup.roleplay.auth.logic.RememberRules;
import fr.eriniumgroup.roleplay.auth.network.AuthGate;
import fr.eriniumgroup.roleplay.auth.network.AuthPackets;
import fr.eriniumgroup.roleplay.auth.network.AuthRequestPacket;
import fr.eriniumgroup.roleplay.auth.network.AuthStatePacket;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.core.event.PlayerReadyEvent;
import fr.eriniumgroup.roleplay.core.hold.PlayerHold;
import fr.eriniumgroup.roleplay.core.network.Network;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundDisconnectPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketAddress;
import java.net.SocketException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;

/**
 * La connexion par mot de passe : branche la configuration, les paquets, les événements de gel et le service de comptes.
 *
 * <p>Un joueur qui revient depuis l'adresse d'où il a saisi son mot de passe, dans le délai, est libéré à l'arrivée
 * sans page ({@link AuthService#resume}) ; {@code /deconnexion} fait oublier cette adresse.
 *
 * <p>Une session non connectée est <strong>gelée</strong> : le filtre {@link AuthGate} jette ses paquets de jeu, les
 * événements de {@code core.hold.HoldGuard} refusent ce qui passerait quand même, et {@code EntityTriggerMixin} la rend
 * insensible aux plaques de pression. Rien de tout cela n'écrit dans les données du joueur : ni mode de jeu, ni
 * invulnérabilité, ni effet (voir le test {@code frozenPlayerTakesNoDamageAndWritesNoPersistentState}).
 */
public final class AuthFeature {

    /** Période (ticks) du rappel d'état envoyé à la page tant que la session est gelée. */
    private static final int REMINDER_TICKS = 100;
    private static final int STATE_VERSION = 1;

    /** Ce qu'on retient d'une session gelée, hors de l'état d'authentification porté par la connexion. */
    private static final class Freeze {
        final String addressKey;
        final int beganTick;
        @Nullable
        Vec3 anchor;
        int lastReminderTick;
        @Nullable
        AuthResult lastResult;

        Freeze(String addressKey, int beganTick) {
            this.addressKey = addressKey;
            this.beganTick = beganTick;
            this.lastReminderTick = beganTick;
        }
    }

    /** Les moyens d'un serveur en marche : comptes, politique d'essais, service et fils de calcul. */
    private static final class Runtime {
        final AccountStore store;
        final AttemptPolicy policy;
        final AuthService service;
        /** Demandes de calcul qui peuvent attendre derrière les deux fils ; au-delà : « réessayez ». */
        static final int HASH_QUEUE = 32;

        final ExecutorService writer;
        final ExecutorService hasher;
        final ScheduledExecutorService scheduler;

        Runtime(MinecraftServer server) {
            this(server, null);
        }

        /** {@code given} : un magasin imposé (essais) ; sinon celui du dossier du serveur, hors du monde. */
        Runtime(MinecraftServer server, @Nullable AccountStore given) {
            Path file = server.getServerDirectory().toPath().resolve("erinium_roleplay").resolve("auth")
                    .resolve("accounts.json");
            this.writer = Executors.newSingleThreadExecutor(daemon("erinium-auth-ecriture"));
            this.hasher = AuthService.boundedPool(2, HASH_QUEUE, daemon("erinium-auth-calcul"));
            this.scheduler = Executors.newSingleThreadScheduledExecutor(daemon("erinium-auth-delai"));
            this.store = given != null ? given : AccountStore.load(file, writer);
            this.policy = new AttemptPolicy(System::currentTimeMillis, AuthConfig.settings());
            this.service = new AuthService(store, policy, hasher, server, () -> reservedNames(server),
                    System::currentTimeMillis, (delay, task) -> scheduler.schedule(task, delay,
                    java.util.concurrent.TimeUnit.MILLISECONDS),
                    AuthConfig::remember, AuthFeature::ownAddress);
            if (store.blocked()) {
                Reference.LOGGER.error("Connexion par mot de passe BLOQUEE : {} est illisible. Aucune connexion ni "
                        + "inscription ne sera acceptée tant qu'il n'est pas réparé ; le fichier n'est pas modifié.", file);
            }
        }

        void shutdown() {
            scheduler.shutdownNow();
            hasher.shutdownNow();
            writer.shutdown();
        }
    }

    private static final Map<UUID, Freeze> FREEZES = new ConcurrentHashMap<>();
    @Nullable
    private static volatile Runtime runtime;
    /** Essais seulement : un client et un serveur sur la même machine ont forcément « une adresse du serveur ». */
    private static volatile boolean ownAddressAllowed;

    private AuthFeature() {
    }

    @SuppressWarnings("removal") // Forge 47 : seul ModLoadingContext.get() enregistre une configuration par nom de fichier.
    public static void register(IEventBus modBus) {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, AuthConfig.SPEC, "erinium_roleplay-auth.toml");
        AuthPackets.register(AuthFeature::onRequest);
        PlayerHold.register(AuthFeature::frozen);
        MinecraftForge.EVENT_BUS.addListener(AuthFeature::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(AuthFeature::onLoggedIn);
        MinecraftForge.EVENT_BUS.addListener(AuthFeature::onLoggedOut);
        MinecraftForge.EVENT_BUS.addListener(AuthFeature::onServerStarting);
        MinecraftForge.EVENT_BUS.addListener(AuthFeature::onRegisterCommands);
        MinecraftForge.EVENT_BUS.addListener(AuthFeature::onServerStopped);
    }

    // ------------------------------------------------------------------------------------------------ session

    /** Cette session est-elle gelée (module actif pour elle, et pas encore connectée) ? */
    public static boolean frozen(ServerPlayer player) {
        if (player.connection == null) {
            return false;
        }
        Optional<AuthSession> session = AuthSession.of(player.connection.connection);
        return session.isPresent() && !session.get().authenticated();
    }

    /**
     * Ouvre la session d'un joueur qui arrive : état de connexion sur la connexion elle-même, filtre de paquets,
     * rappel d'état. Appelé par le mixin d'arrivée, avant que le joueur ne soit rattaché à sa connexion.
     */
    public static void begin(Connection connection, ServerPlayer player) {
        begin(connection, player, addressOf(connection));
    }

    /** Comme {@link #begin(Connection, ServerPlayer)}, avec l'adresse que l'appelant impose (essais). */
    public static void begin(Connection connection, ServerPlayer player, String address) {
        MinecraftServer server = player.server;
        AuthSession session = new AuthSession(UUID.randomUUID(), player.getGameProfile().getName(), address);
        // Gelée d'abord, jugée ensuite : une session refusée ne reste pas un instant libre.
        connection.channel().attr(AuthSession.KEY).set(session);
        AuthGate.install(connection.channel(), session);
        Runtime rt = runtime(server);
        // Même adresse qu'à sa dernière saisie du mot de passe, dans le délai : libre tout de suite, sans page. Les refus
        // de pseudo (et les bannissements) ont déjà eu lieu, avant que le joueur ne soit placé.
        if (rt.service.resume(session)) {
            Reference.LOGGER.info("{} reconnecté sans mot de passe, depuis la même adresse (session {})",
                    session.name(), session.sessionId());
            return;
        }
        String addressKey = AttemptPolicy.addressKey(address);
        int others = (int) FREEZES.values().stream().filter(f -> f.addressKey.equals(addressKey)).count();
        FREEZES.put(session.sessionId(), new Freeze(addressKey, server.getTickCount()));
        if (!rt.policy.allowSession(address, others)) {
            Reference.LOGGER.warn("Trop de sessions non connectées depuis {} : {} refusé",
                    RememberRules.masked(addressKey), session.name());
            kick(connection, player, Component.translatable("auth.kick.busy"));
            return;
        }
        if (player.connection != null) {
            announce(player);
        }
    }

    /**
     * Refus de connexion décidé avant que vanilla ne renvoie un joueur déjà en place : pseudo invalide, casse différente
     * du compte, ou pseudo d'un joueur déjà connecté. Une session en place mais <em>non</em> connectée n'est pas un
     * obstacle : le remplacement du doublon par Minecraft la renvoie, et le vrai propriétaire entre.
     */
    public static Optional<Component> refusal(MinecraftServer server, com.mojang.authlib.GameProfile profile) {
        String name = profile.getName();
        if (!AuthRules.validName(name)) {
            return Optional.of(Component.translatable("auth.refuse.invalid_name"));
        }
        Optional<fr.eriniumgroup.roleplay.auth.data.Account> account = runtime(server).store.find(AuthRules.key(name));
        if (account.isPresent() && !account.get().name().equals(name)) {
            return Optional.of(Component.translatable("auth.refuse.case", account.get().name()));
        }
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            boolean sameIdentity = other.getUUID().equals(profile.getId())
                    || other.getGameProfile().getName().equalsIgnoreCase(name);
            if (sameIdentity && !frozen(other)) {
                return Optional.of(Component.translatable("auth.refuse.online"));
            }
        }
        return Optional.empty();
    }

    /** Un joueur connecté (session présente et libérée) peut demander à changer son mot de passe. */
    public static boolean canChangePassword(ServerPlayer player) {
        return sessionOf(player).map(AuthSession::authenticated).orElse(false);
    }

    /** {@code /motdepasse} : la page de changement s'ouvre ; la demande elle-même passe par le paquet d'authentification. */
    public static void openChange(ServerPlayer player) {
        sessionOf(player).filter(AuthSession::authenticated)
                .ifPresent(session -> sendState(player, session, null, 0, "change"));
    }

    /** {@code /deconnexion} : le joueur connecté fait oublier son adresse ; son mot de passe lui sera redemandé. */
    public static void forgetAddress(ServerPlayer player, Consumer<AuthResult> done) {
        sessionOf(player).filter(AuthSession::authenticated)
                .ifPresent(session -> runtime(player.server).service.forget(session.name(), done));
    }

    /** Le service de comptes du serveur (commandes du staff). */
    public static AuthService service(MinecraftServer server) {
        return runtime(server).service;
    }

    /** Une action du staff au journal : auteur, action, pseudo. Jamais le mot de passe, qui n'existe pas encore ici. */
    public static void audit(net.minecraft.commands.CommandSourceStack source, String action, String name) {
        Reference.LOGGER.info("[auth] {} lance /auth {} {}", source.getTextName(), action, name);
    }

    public static void auditResult(net.minecraft.commands.CommandSourceStack source, String action, String name, AuthResult result) {
        Reference.LOGGER.info("[auth] /auth {} {} par {} : {}", action, name, source.getTextName(), result);
    }

    /** Essais seulement : joue une demande comme si le paquet venait d'arriver du client. */
    public static void requestForTests(ServerPlayer player, AuthRequestPacket packet) {
        onRequest(player, packet);
    }

    /** Essais seulement : la politique d'essais en place. */
    public static AttemptPolicy policyForTests(MinecraftServer server) {
        return runtime(server).policy;
    }

    /** Lève le gel de cette session (connexion réussie, ou décision du staff) et en informe la page. */
    public static void release(ServerPlayer player) {
        sessionOf(player).ifPresent(session -> {
            session.authenticate();
            finish(player, session);
        });
    }

    private static Optional<AuthSession> sessionOf(ServerPlayer player) {
        return player.connection == null ? Optional.empty() : AuthSession.of(player.connection.connection);
    }

    private static void finish(ServerPlayer player, AuthSession session) {
        FREEZES.remove(session.sessionId());
        sendState(player, session, null, 0);
        Reference.LOGGER.info("{} s'est connecté (session {})", session.name(), session.sessionId());
        // Aussi après un changement de mot de passe : ceux qui écoutent tiennent compte d'un joueur déjà en jeu.
        MinecraftForge.EVENT_BUS.post(new PlayerReadyEvent(player));
    }

    // ------------------------------------------------------------------------------------------------ demandes

    private static void onRequest(ServerPlayer player, AuthRequestPacket packet) {
        Optional<AuthSession> found = sessionOf(player);
        if (found.isEmpty() || found.get().closed()) {
            packet.wipe();
            return;
        }
        AuthSession session = found.get();
        if (!session.allowRequest()) {
            packet.wipe();
            kick(player.connection.connection, player, Component.translatable("auth.kick.flood"));
            return;
        }
        Runtime rt = runtime(player.server);
        Consumer<AuthResult> done = result -> {
            Freeze freeze = FREEZES.get(session.sessionId());
            if (freeze != null) {
                freeze.lastResult = result;
            }
            if (session.authenticated() && result == AuthResult.OK) {
                finish(player, session);
            } else if (session.authenticated()) {
                // Un refus sur une session déjà connectée (changement volontaire) : la page reste ouverte avec l'erreur.
                sendState(player, session, result, 0, "change");
            } else {
                sendState(player, session, result, 0);
            }
        };
        switch (packet.action()) {
            case REGISTER -> rt.service.register(session, packet.password(), packet.second(), done);
            case LOGIN -> {
                // Une connexion n'a pas de second champ : s'il en vient un quand même, on l'efface sans le lire.
                java.util.Arrays.fill(packet.second(), '\0');
                rt.service.login(session, packet.password(), done);
            }
            case CHANGE -> rt.service.change(session, packet.password(), packet.second(), done);
        }
    }

    // ------------------------------------------------------------------------------------------------ page

    private static void announce(ServerPlayer player) {
        sessionOf(player).ifPresent(session -> {
            Freeze freeze = FREEZES.get(session.sessionId());
            if (freeze != null) {
                freeze.anchor = player.position();
            }
            sendState(player, session, null, 0);
        });
    }

    /** L'état de la page : phase (register, login, change, blocked, done), pseudo, page fermable, délai restant, dernier résultat. */
    private static void sendState(ServerPlayer player, AuthSession session, @Nullable AuthResult result, long waitMillis) {
        sendState(player, session, result, waitMillis, null);
    }

    private static void sendState(ServerPlayer player, AuthSession session, @Nullable AuthResult result, long waitMillis,
                                  @Nullable String forcedPhase) {
        Runtime rt = runtime(player.server);
        Freeze freeze = FREEZES.get(session.sessionId());
        JsonObject json = new JsonObject();
        json.addProperty("v", STATE_VERSION);
        json.addProperty("phase", forcedPhase != null ? forcedPhase : phase(rt, session));
        json.addProperty("name", session.name());
        // Une session connectée qui rouvre la page (/motdepasse) peut la fermer ; une session gelée, non.
        json.addProperty("free", session.authenticated());
        int remaining = freeze == null ? 0
                : Math.max(0, (AuthConfig.timeoutTicks() - (player.server.getTickCount() - freeze.beganTick)) / 20);
        json.addProperty("remaining", remaining);
        if (result != null) {
            json.addProperty("result", result.name());
        }
        if (waitMillis > 0) {
            json.addProperty("wait", waitMillis);
        }
        Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new AuthStatePacket(json.toString()));
    }

    private static String phase(Runtime rt, AuthSession session) {
        if (session.authenticated()) {
            return "done";
        }
        if (rt.store.blocked()) {
            return "blocked";
        }
        if (session.mustChangePending()) {
            return "change";
        }
        return rt.store.find(AuthRules.key(session.name())).isPresent() ? "login" : "register";
    }

    // ------------------------------------------------------------------------------------------------ événements

    private static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            if (frozen(player)) {
                announce(player);
            } else {
                if (sessionOf(player).map(AuthSession::resumed).orElse(false)) {
                    player.sendSystemMessage(Component.translatable("auth.remember.resumed"));
                }
                MinecraftForge.EVENT_BUS.post(new PlayerReadyEvent(player));
            }
        }
    }

    private static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sessionOf(player).ifPresent(session -> {
                session.markClosed();
                FREEZES.remove(session.sessionId());
            });
        }
    }

    /** Dit au démarrage si le module est actif (un administrateur doit pouvoir le lire) et charge alors les comptes. */
    private static void onServerStarting(ServerStartingEvent event) {
        MinecraftServer server = event.getServer();
        boolean active = AuthConfig.active(server);
        Reference.LOGGER.info("Connexion par mot de passe : {} (mode {}, serveur dédié : {}, authentification Mojang : {})",
                active ? "ACTIVE" : "inactive", AuthConfig.mode(), server.isDedicatedServer(), server.usesAuthentication());
        if (active) {
            runtime(server);
            RememberRules.Settings remember = AuthConfig.remember();
            if (remember.durationMillis() > 0) {
                Reference.LOGGER.info("Reconnexion automatique par adresse : {} h après le mot de passe. Derrière un proxy "
                        + "ou un tunnel qui masque l'adresse des joueurs, mettre rememberAddressHours à 0.",
                        remember.durationMillis() / 3_600_000L);
            } else {
                Reference.LOGGER.info("Reconnexion automatique par adresse : désactivée.");
            }
        }
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        AuthCommand.register(event.getDispatcher());
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        Runtime rt = runtime;
        runtime = null;
        FREEZES.clear();
        if (rt != null) {
            rt.shutdown();
        }
    }

    private static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || FREEZES.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        int now = server.getTickCount();
        int timeout = AuthConfig.timeoutTicks();
        // Une copie : renvoyer un joueur le retire de la liste sur-le-champ, en plein parcours.
        for (ServerPlayer player : new java.util.ArrayList<>(server.getPlayerList().getPlayers())) {
            Optional<AuthSession> found = sessionOf(player);
            if (found.isEmpty() || found.get().authenticated()) {
                continue;
            }
            AuthSession session = found.get();
            Freeze freeze = FREEZES.get(session.sessionId());
            if (freeze == null) {
                continue;
            }
            if (now - freeze.beganTick >= timeout) {
                Reference.LOGGER.info("{} n'a pas terminé sa connexion à temps : renvoyé", session.name());
                kick(player.connection.connection, player, Component.translatable("auth.kick.timeout"));
                FREEZES.remove(session.sessionId());
                continue;
            }
            if (freeze.anchor != null) {
                PlayerHold.keepAt(player, freeze.anchor);
            }
            if (now - freeze.lastReminderTick >= REMINDER_TICKS) {
                freeze.lastReminderTick = now;
                sendState(player, session, freeze.lastResult, 0);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ aides

    /** Essais seulement : remplace le magasin de comptes par un magasin en mémoire. */
    public static void useStoreForTests(MinecraftServer server, AccountStore store) {
        synchronized (AuthFeature.class) {
            Runtime old = runtime;
            runtime = new Runtime(server, store);
            if (old != null) {
                old.shutdown();
            }
        }
    }

    /** Essais seulement : le magasin en place. */
    public static AccountStore storeForTests(MinecraftServer server) {
        return runtime(server).store;
    }

    /** Essais seulement : oublie le magasin et les sessions ; le prochain besoin recrée l'état normal. */
    public static void resetForTests() {
        synchronized (AuthFeature.class) {
            Runtime old = runtime;
            runtime = null;
            FREEZES.clear();
            if (old != null) {
                old.shutdown();
            }
        }
    }

    /** Une adresse portée par cette machine ? Dans le doute, oui : on redemandera le mot de passe. */
    private static boolean ownAddress(InetAddress address) {
        if (ownAddressAllowed) {
            return false;
        }
        try {
            return NetworkInterface.getByInetAddress(address) != null;
        } catch (SocketException e) {
            return true;
        }
    }

    /** Essais seulement : admet les adresses de la machine du serveur (la boucle locale reste refusée). */
    public static void allowOwnAddressForTests(boolean allowed) {
        ownAddressAllowed = allowed;
    }

    private static Runtime runtime(MinecraftServer server) {
        Runtime rt = runtime;
        if (rt == null) {
            synchronized (AuthFeature.class) {
                rt = runtime;
                if (rt == null) {
                    rt = new Runtime(server);
                    runtime = rt;
                }
            }
        }
        return rt;
    }

    /** Les pseudos qu'on ne peut pas s'inscrire soi-même : ceux de la configuration et les opérateurs du serveur. */
    private static Set<String> reservedNames(MinecraftServer server) {
        Set<String> names = new HashSet<>(AuthConfig.reservedNames());
        for (String name : server.getPlayerList().getOps().getUserList()) {
            names.add(AuthRules.key(name));
        }
        return names;
    }

    private static String addressOf(Connection connection) {
        SocketAddress remote = connection.getRemoteAddress();
        if (remote instanceof InetSocketAddress inet && inet.getAddress() != null) {
            return inet.getAddress().getHostAddress();
        }
        return String.valueOf(remote).toLowerCase(Locale.ROOT);
    }

    private static void kick(Connection connection, ServerPlayer player, Component reason) {
        if (player.connection != null) {
            player.connection.disconnect(reason);
            return;
        }
        connection.send(new ClientboundDisconnectPacket(reason),
                PacketSendListener.thenRun(() -> connection.disconnect(reason)));
        connection.setReadOnly();
    }

    private static java.util.concurrent.ThreadFactory daemon(String name) {
        return task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            return thread;
        };
    }
}
