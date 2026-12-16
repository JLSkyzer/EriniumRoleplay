package fr.eriniumgroup.roleplay.auth.network;

import net.minecraft.network.FriendlyByteBuf;

import java.util.Arrays;

/**
 * Client vers serveur : une demande d'authentification. Le paquet ne porte <strong>jamais le pseudo</strong> : le serveur
 * sait déjà qui parle (la session de la connexion), un client ne peut donc pas viser le compte d'un autre.
 *
 * <p>Les mots de passe sont des tableaux, effacés par le service après usage ; {@link #toString()} ne montre jamais leur
 * contenu (un paquet finit volontiers dans un journal d'erreur). Pour {@code CHANGE}, {@code password} est l'ancien et
 * {@code second} le nouveau ; pour {@code REGISTER}, {@code second} est la confirmation ; pour {@code LOGIN} il est vide.
 */
public record AuthRequestPacket(Action action, char[] password, char[] second) {

    public enum Action {
        REGISTER, LOGIN, CHANGE
    }

    /** Longueur maximale d'un champ, en caractères (celle d'un mot de passe : voir {@code AuthRules}). */
    public static final int MAX_FIELD = 128;

    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(action);
        buf.writeUtf(new String(password), MAX_FIELD);
        buf.writeUtf(new String(second), MAX_FIELD);
    }

    public static AuthRequestPacket decode(FriendlyByteBuf buf) {
        Action action = buf.readEnum(Action.class);
        return new AuthRequestPacket(action, buf.readUtf(MAX_FIELD).toCharArray(), buf.readUtf(MAX_FIELD).toCharArray());
    }

    /** Efface les deux tableaux. */
    public void wipe() {
        Arrays.fill(password, '\0');
        Arrays.fill(second, '\0');
    }

    @Override
    public String toString() {
        return "AuthRequestPacket[action=" + action + ", password=***, second=***]";
    }
}
