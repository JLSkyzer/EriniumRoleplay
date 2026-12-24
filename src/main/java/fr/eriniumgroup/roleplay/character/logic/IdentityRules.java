package fr.eriniumgroup.roleplay.character.logic;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Ce qu'une identité a le droit d'être. Le serveur seul en juge. */
public final class IdentityRules {

    public static final int MIN_AGE = 18;
    public static final int MAX_AGE = 90;
    public static final int NAME_MAX = 24;
    public static final int PLACE_MAX = 30;
    public static final int MIN_HEIGHT = 140;
    public static final int MAX_HEIGHT = 210;

    /** Des lettres, séparées une à une par une espace, un trait d'union ou une apostrophe. */
    private static final Pattern NAME = Pattern.compile("\\p{L}+(?:[ '’-]\\p{L}+)*");
    private static final Pattern MARKS = Pattern.compile("\\p{M}+");

    private IdentityRules() {
    }

    /** Le nom du premier champ refusé, vide si l'identité est acceptable. */
    public static Optional<String> problem(Identity identity, LocalDate today) {
        if (!name(identity.firstName(), NAME_MAX)) {
            return Optional.of("first_name");
        }
        if (!name(identity.lastName(), NAME_MAX)) {
            return Optional.of("last_name");
        }
        if (!adult(identity.birthDate(), today)) {
            return Optional.of("birth_date");
        }
        if (!name(identity.birthPlace(), PLACE_MAX)) {
            return Optional.of("birth_place");
        }
        if (identity.height() < MIN_HEIGHT || identity.height() > MAX_HEIGHT) {
            return Optional.of("height");
        }
        return Optional.empty();
    }

    private static boolean name(String text, int max) {
        return text != null && text.length() >= 2 && text.length() <= max && NAME.matcher(text).matches();
    }

    private static boolean adult(String date, LocalDate today) {
        try {
            LocalDate birth = LocalDate.parse(date, DateTimeFormatter.ISO_LOCAL_DATE.withResolverStyle(ResolverStyle.STRICT));
            return !birth.isAfter(today.minusYears(MIN_AGE)) && birth.isAfter(today.minusYears(MAX_AGE + 1L));
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    /** Deux noms qui ont la même clé sont le même nom : ni la casse ni les accents ne les distinguent. */
    public static String nameKey(String first, String last) {
        return fold(first) + "|" + fold(last);
    }

    private static String fold(String text) {
        String plain = MARKS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
        return plain.replace('’', '\'').toLowerCase(Locale.ROOT);
    }
}
