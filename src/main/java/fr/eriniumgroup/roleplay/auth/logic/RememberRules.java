package fr.eriniumgroup.roleplay.auth.logic;

import javax.annotation.Nullable;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Les règles de la reconnexion sans mot de passe par adresse : quelle adresse peut être retenue, et combien de temps.
 * Pures, sans Minecraft et sans réseau (aucune résolution de nom).
 *
 * <p>Jamais retenues : la boucle locale, l'adresse « toute machine », la multidiffusion, tout ce qui n'est pas une
 * adresse (partie solo, canal d'essai) et les adresses de la machine du serveur elle-même : un tunnel ou un proxy posé à
 * côté du serveur fait arriver tout le monde sous l'une d'elles.
 *
 * <p>Les adresses de réseau privé ou de liaison ne le sont que sur réglage : une passerelle Docker, un routeur ou un tunnel
 * sur une autre machine fait arriver tous les joueurs d'Internet sous une même adresse de ce genre.
 */
public final class RememberRules {

    /**
     * La durée (0 : fonction éteinte), le nombre de comptes qu'une même adresse peut faire reconnecter, et si les
     * adresses d'un réseau privé sont retenues.
     */
    public record Settings(long durationMillis, int maxAccountsPerAddress, boolean privateAddresses) {
    }

    private static final String OCTET = "(25[0-5]|2[0-4][0-9]|1[0-9][0-9]|[1-9]?[0-9])";
    private static final Pattern IPV4 = Pattern.compile(OCTET + "(\\." + OCTET + "){3}");
    private static final Pattern IPV6 = Pattern.compile("[0-9A-Fa-f.]*:[0-9A-Fa-f:.]*");

    private RememberRules() {
    }

    /** La forme retenue d'une adresse, ou rien si elle ne doit jamais l'être. */
    public static Optional<String> eligible(@Nullable String address, Predicate<InetAddress> ownAddress,
                                            boolean privateAddresses) {
        return literal(address)
                .filter(a -> !a.isLoopbackAddress() && !a.isAnyLocalAddress() && !a.isMulticastAddress())
                .filter(a -> privateAddresses || !privateNetwork(a))
                .filter(a -> !ownAddress.test(a))
                .map(InetAddress::getHostAddress);
    }

    /** Réseau privé (10/8, 172.16/12, 192.168/16, fc00::/7, 100.64/10) ou adresse de liaison. */
    private static boolean privateNetwork(InetAddress address) {
        if (address.isSiteLocalAddress() || address.isLinkLocalAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        return bytes.length == 16 ? (bytes[0] & 0xFE) == 0xFC
                : (bytes[0] & 0xFF) == 100 && (bytes[1] & 0xC0) == 64;
    }

    /** Le mot de passe saisi à {@code at} vaut-il encore à {@code now} ? Une date à venir n'est pas crue. */
    public static boolean stillValid(long at, long now, long durationMillis) {
        return durationMillis > 0 && now >= at && now - at < durationMillis;
    }

    /** Une adresse telle qu'un journal peut la montrer : assez pour reconnaître un réseau, pas un abonné. */
    public static String masked(String address) {
        if (IPV4.matcher(address).matches()) {
            int second = address.indexOf('.', address.indexOf('.') + 1);
            return address.substring(0, second) + ".x.x";
        }
        if (address.startsWith("v6:")) {
            return address.substring(0, Math.min(address.length(), 11)) + "…";
        }
        int second = address.indexOf(':', address.indexOf(':') + 1);
        return IPV6.matcher(address).matches() && second > 0 ? address.substring(0, second) + ":…" : "?";
    }

    /** L'adresse écrite en chiffres, et rien d'autre ; l'identifiant de zone d'une adresse de liaison est ignoré. */
    private static Optional<InetAddress> literal(@Nullable String address) {
        if (address == null) {
            return Optional.empty();
        }
        int zone = address.indexOf('%');
        String text = zone >= 0 ? address.substring(0, zone) : address;
        boolean v4 = IPV4.matcher(text).matches();
        if (!v4 && !IPV6.matcher(text).matches()) {
            return Optional.empty();
        }
        try {
            // Entre crochets, une adresse IPv6 mal formée est refusée sans interroger le moindre serveur de noms.
            return Optional.of(InetAddress.getByName(v4 ? text : "[" + text + "]"));
        } catch (UnknownHostException e) {
            return Optional.empty();
        }
    }
}
