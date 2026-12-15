package fr.eriniumgroup.roleplay.protection.logic;

import java.util.regex.Pattern;

/** Le message d'entrée ou de sortie d'un propriétaire : une ligne, sans couleur, courte. */
public final class OwnerText {
    public static final int MAX = 100;

    /** Les trois notations de couleur que WorldGuard interprète : {@code &c}, {@code §c}, {@code `r}. */
    private static final Pattern CODES = Pattern.compile("[&§][0-9A-Fa-fK-Ok-oRr]|`[A-Za-z0-9]");
    /** Les débuts de code restés seuls, et la barre oblique d'échappement. */
    private static final Pattern LEFTOVERS = Pattern.compile("[§`\\\\]");

    private OwnerText() {
    }

    public static String clean(String text) {
        if (text == null) {
            return "";
        }
        String out = text;
        String before;
        do {
            // Jusqu'à stabilité : retirer un code peut en reconstituer un autre.
            before = out;
            out = CODES.matcher(out.replace("\\n", " ")).replaceAll("");
            // Les restes ne partent qu'une fois les codes entiers retirés : sinon « §§aa » garderait son « a ».
            if (out.equals(before)) {
                out = LEFTOVERS.matcher(out).replaceAll("");
            }
        } while (!out.equals(before));
        out = out.replaceAll("[\\p{Cntrl}\\s]+", " ").trim();
        if (out.length() > MAX) {
            int end = Character.isHighSurrogate(out.charAt(MAX - 1)) ? MAX - 1 : MAX;
            out = out.substring(0, end).trim();
        }
        return out;
    }
}
