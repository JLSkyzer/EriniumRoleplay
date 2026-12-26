package fr.eriniumgroup.roleplay.auth;

import io.netty.util.AttributeKey;
import net.minecraft.network.Connection;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * L'état d'authentification d'<strong>une session</strong> (une connexion), porté par la connexion elle-même (attribut
 * Netty) et non par le pseudo : une nouvelle session du même pseudo repart de zéro, un résultat tardif d'une session
 * fermée ne peut jamais en authentifier une autre.
 *
 * <p>{@code authenticated} est faux par défaut ; seul {@link AuthService} le lève, sur le fil serveur, après avoir
 * vérifié que cette session est toujours ouverte (mot de passe juste, ou reconnexion depuis une adresse retenue).
 */
public final class AuthSession {

    public static final AttributeKey<AuthSession> KEY = AttributeKey.valueOf("erinium_roleplay:auth_session");

    private final UUID sessionId;
    private final String name;
    private final String address;
    private volatile boolean authenticated;
    private volatile boolean mustChange;
    private volatile boolean closed;
    private volatile boolean resumed;
    private final AtomicBoolean inFlight = new AtomicBoolean();
    private final java.util.concurrent.atomic.AtomicInteger requests = new java.util.concurrent.atomic.AtomicInteger();

    public AuthSession(UUID sessionId, String name, String address) {
        this.sessionId = sessionId;
        this.name = name;
        this.address = address;
    }

    /** La session de cette connexion, si le module l'a créée (absente : module inactif ou connexion pas encore suivie). */
    public static Optional<AuthSession> of(Connection connection) {
        // Une connexion fictive (joueur simulé d'un mod, FakePlayer) n'a pas de canal : pas de session.
        io.netty.channel.Channel channel = connection.channel();
        return channel == null ? Optional.empty() : Optional.ofNullable(channel.attr(KEY).get());
    }

    /** Nombre de demandes d'authentification qu'une session peut émettre avant d'être renvoyée. */
    public static final int MAX_REQUESTS = 40;

    /** Compte une demande ; faux quand la session en a émis trop. */
    public boolean allowRequest() {
        return requests.incrementAndGet() <= MAX_REQUESTS;
    }

    public UUID sessionId() {
        return sessionId;
    }

    /** Le pseudo tel que le client l'a annoncé (casse comprise). */
    public String name() {
        return name;
    }

    /** L'adresse du client, brute ({@code AttemptPolicy.addressKey} la normalise). */
    public String address() {
        return address;
    }

    public boolean authenticated() {
        return authenticated;
    }

    /**
     * Lève le gel. Seul {@code AuthService} l'appelle, sur le fil serveur, après avoir vérifié que la session est
     * toujours ouverte ; public parce que les essais d'un autre paquet en ont besoin, jamais pour un autre usage.
     */
    public void authenticate() {
        this.authenticated = true;
        this.mustChange = false;
    }

    /** Vrai si cette session a été libérée sans mot de passe, depuis une adresse retenue. */
    public boolean resumed() {
        return resumed;
    }

    /** Reconnexion par adresse : seul {@code AuthService} l'appelle, sur le fil serveur. */
    void resume() {
        authenticate();
        this.resumed = true;
    }

    /** Vrai après une connexion avec un mot de passe provisoire : toujours gelée, mais autorisée à en changer. */
    public boolean mustChangePending() {
        return mustChange;
    }

    void markMustChange() {
        this.mustChange = true;
    }

    public boolean closed() {
        return closed;
    }

    /** À appeler quand la connexion se ferme : plus aucun résultat ne s'applique à cette session. */
    public void markClosed() {
        this.closed = true;
    }

    public boolean inFlight() {
        return inFlight.get();
    }

    /** Prend la place de la demande unique de la session ; faux si une autre est déjà en cours. */
    boolean beginRequest() {
        return inFlight.compareAndSet(false, true);
    }

    void endRequest() {
        inFlight.set(false);
    }
}
