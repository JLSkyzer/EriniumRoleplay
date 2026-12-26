package fr.eriniumgroup.roleplay;

import fr.eriniumgroup.roleplay.lang.LangFiles;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Aucun texte en brut : ce qu'un joueur lit est une clé de traduction. Toutes les sources du jeu sont lues,
 * commentaires et annotations écartés ; une chaîne est un texte si elle est donnée à une méthode d'affichage, ou si
 * elle contient un espace entre deux mots ou une majuscule. Les journaux et les contrôles d'arguments sont écartés.
 * Chaque autre exception est une ligne de liste blanche avec sa raison.
 */
class RawTextTest {

    private static final List<String> FOLDERS = List.of("src/worldguard/java", "src/main/java");

    /** Des fichiers ou des dossiers qu'aucun joueur ne lit. */
    private static final Map<String, String> UNREAD = Map.ofEntries(
            Map.entry("com/sk89q/worldguard/commands/GeneralCommands.java", "commandes non enregistrées"),
            Map.entry("com/sk89q/worldguard/commands/ToggleCommands.java", "commandes non enregistrées"),
            Map.entry("com/sk89q/worldguard/commands/WorldGuardCommands.java", "/wg n'est pas branchée (voir RegionTextGameTests)"),
            Map.entry("com/sk89q/worldguard/util/report/", "rapports écrits sur le disque par /wg report, non branchée"),
            Map.entry("com/sk89q/worldguard/config/ConfigurationManager.java", "commentaires des fichiers de configuration"),
            Map.entry("com/sk89q/worldguard/config/WorldConfiguration.java", "commentaires des fichiers de configuration"),
            Map.entry("fr/eriniumgroup/roleplay/auth/AuthConfig.java", "commentaires et noms du fichier de configuration"),
            Map.entry("fr/eriniumgroup/roleplay/character/CharacterConfig.java", "commentaires et noms du fichier de configuration"),
            Map.entry("fr/eriniumgroup/roleplay/character/clothing/ClothingConfig.java", "commentaires et noms du fichier de configuration"),
            Map.entry("com/sk89q/worldguard/protection/managers/storage/file/YamlRegionFile.java", "en-têtes de fichier et journaux"),
            Map.entry("com/sk89q/worldguard/protection/managers/migration/", "migrations, qui n'écrivent qu'au journal"));

    /** Les chaînes techniques, une à une : {@code Fichier.java "texte"}. */
    private static final Set<String> TECHNICAL = Set.of(
            // nom de méthode cherché par réflexion, bout d'un nom de classe, liste écrite au journal
            "Closer.java \"addSuppressed\"", "FlagHelperBox.java \"Flag\"", "WorldGuard.java \"Known tasks:\"",
            // noms de fils d'exécution et de tâches internes
            "WorldGuard.java \"WorldGuard Task Executor - %s\"", "RegionContainerImpl.java \"WorldGuard Region I/O\"",
            "ChunkHashTable.java \"WorldGuard Region Chunk Table - \"", "SamplerBuilder.java \"WorldGuard Sampler\"",
            "MCEF.java \"MCEF-Shutdown\"", "ProgressTimerMixin.java \"WorldEdit Progress\"",
            // expressions régulières, algorithmes, noms de champs et de protocoles
            "Flag.java \"^[:A-Za-z0-9\\\\-]{1,40}$\"", "ProtectedRegion.java \"^[A-Za-z0-9_,'\\\\-\\\\+/]{1,}$\"",
            "WorldGuardExceptionConverter.java \"^For input string: \\\"(.*)\\\"$\"",
            "AuthCommand.java \"ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789\"",
            "AccountStore.java \"createdAt\"", "AccountStore.java \"mustChange\"", "RegionPageState.java \"groupeDefaut\"",
            // champs du fichier des comptes (version 2), représentation interne qui masque l'adresse, motif d'adresse
            "AccountStore.java \"rememberedAddress\"", "AccountStore.java \"rememberedAt\"",
            "Account.java \"Remembered[address=***, at=\"",
            "RememberRules.java \"[0-9A-Fa-f.]*:[0-9A-Fa-f:.]*\"",
            "PasswordHasher.java \"PBKDF2WithHmacSHA256\"", "AttemptPolicy.java \"[0-9A-Fa-f:.]+\"",
            "AuthRules.java \"[A-Za-z0-9_]{3,16}\"", "OwnerText.java \"[&§][0-9A-Fa-fK-Ok-oRr]|`[A-Za-z0-9]\"",
            "OwnerText.java \"[\\\\p{Cntrl}\\\\s]+\"", "CefUtil.java \"MCEF/2\"", "MCEFDownloader.java \"SHA-256\"",
            "MCEF.java \"META-INF/MANIFEST.MF\"", "ModScheme.java \"OK\"", "MCEFPlatform.java \"mac os x\"",
            // représentations internes (toString), jamais affichées
            "MemoryRegionDatabase.java \"MEMORY\"", "ProtectedRegion.java \"ProtectedRegion{\"",
            "PasswordHasher.java \"Hash[iterations=\"", "AuthRequestPacket.java \"AuthRequestPacket[action=\"",
            // nom propre, et source d'un bannissement lue dans le fichier des bannis
            "Notify.java \"WG: \"", "ForgeLocalPlayer.java \"WorldGuard\"", "ForgePlatform.java \"Forge\"",
            // phrases du lecteur de commandes, reconnues pour être remplacées par une clé
            "RegionCommandBridge.java \"Too few arguments\"", "RegionCommandBridge.java \"Too many arguments\"",
            "RegionCommandBridge.java \"Unknown flag\"",
            // contexte écrit au journal, ou réponse à une page étrangère au mod
            "MovementHandler.java \"suivi de \"", "RegionViewHandler.java \"affichage des regions\"",
            "RegionPageHandler.java \"page des regions\"", "ForgeSessionManager.java \"session de \"",
            "WebBridge.java \"page refusée\"",
            // champ du catalogue des vêtements, et noms sous lesquels le jeu écrit la faim
            "ClothingCatalog.java \"hidesUnderwear\"", "PlayerSnapshot.java \"foodLevel\"",
            "PlayerSnapshot.java \"foodSaturationLevel\"", "PlayerSnapshot.java \"foodTickTimer\"",
            "PlayerSnapshot.java \"foodExhaustionLevel\"",
            // préfixe des numéros de carte d'identité
            "CharacterData.java \"ER-%06d\"");

    private static final Pattern TOKEN = Pattern.compile(
            "//[^\\n]*|/\\*.*?\\*/|\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\])+'", Pattern.DOTALL);
    private static final Pattern SHOWN = Pattern.compile("(TextComponent\\.of|TextComponent\\.builder|\\.print|\\.printError"
            + "|\\.printDebug|\\.printRaw|\\.printInfo|Format\\.wrap|CommandException|\\.onSuccess|\\.onFailure"
            + "|\\.sendMessageAfterDelay|InvalidFlagFormat|UnresolvedNamesException|Component\\.literal|\\.sendSystemMessage"
            + "|\\.sendSuccess|\\.sendFailure|\\.disconnect)\\($");
    private static final Pattern WORD = Pattern.compile("\\p{L}{2,}");
    private static final Pattern PROSE = Pattern.compile("\\p{L} +\\p{L}|\\p{Lu}");
    /** Les appels dont les chaînes vont au journal ou à un programmeur, sur une ligne ou sur plusieurs. */
    private static final Pattern NOT_SHOWN = Pattern.compile("\\b(?:log|LOG|LOGGER|logger|getLogger\\(\\))\\.\\w+\\(|\\bgetLogger\\(|\\brequireNonNull\\("
            + "|\\bnew FlagConflictException\\("
            + "|\\.log\\(|\\bcheckNotNull\\(|\\bcheckArgument\\(|\\bcheckState\\(|\\bassertTrue\\("
            + "|\\bnew (?:IllegalArgumentException|IllegalStateException|UnsupportedOperationException|IOException"
            + "|UncheckedIOException|NullPointerException|RuntimeException)\\(");
    /** Une clé de traduction : des mots reliés par des points ({@code itemGroup.*} : le préfixe des onglets créatifs). */
    private static final Pattern KEY_SHAPED = Pattern.compile("(?:itemGroup|[a-z0-9_]+)(?:\\.[A-Za-z0-9_]+)+\\.?");
    /** Une clé entière d'un des préfixes du mod : elle doit exister. */
    private static final Pattern MOD_KEY = Pattern.compile(
            "(?:rg|wg|auth|cadastre|protection|character|clothing|itemGroup)(?:\\.[A-Za-z0-9_]+)+");

    @Test
    void noPlayerTextIsWrittenInTheSources() {
        List<String> found = new ArrayList<>();
        for (Path path : sources()) {
            read(path, (number, token, shown) -> {
                String text = token.substring(1, token.length() - 1);
                if (!WORD.matcher(text).find() || text.startsWith("/") || text.startsWith("https://")
                        || text.startsWith("http://") || KEY_SHAPED.matcher(text).matches()
                        || TECHNICAL.contains(path.getFileName() + " " + token)) {
                    return;
                }
                if (shown || PROSE.matcher(text).find()) {
                    found.add(path.getFileName() + ":" + number + " " + token);
                }
            });
        }
        assertEquals("", String.join("\n", found), found.size() + " textes bruts");
    }

    @Test
    void everyKeyNamedInTheSourcesExists() throws IOException {
        Set<String> known = LangFiles.load("en_us").keySet();
        List<String> missing = new ArrayList<>();
        for (Path path : sources()) {
            read(path, (number, token, shown) -> {
                String text = token.substring(1, token.length() - 1);
                if (MOD_KEY.matcher(text).matches() && !known.contains(text)) {
                    missing.add(path.getFileName() + ":" + number + " " + text);
                }
            });
        }
        assertTrue(missing.isEmpty(), "clés nommées mais absentes des fichiers de langue : " + missing);
    }

    private static List<Path> sources() {
        List<Path> sources = new ArrayList<>();
        for (String folder : FOLDERS) {
            try (Stream<Path> files = Files.walk(Path.of(folder))) {
                files.filter(path -> path.toString().endsWith(".java"))
                        .filter(path -> UNREAD.keySet().stream()
                                .noneMatch(unread -> path.toString().replace('\\', '/').contains(unread)))
                        .sorted().forEach(sources::add);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return sources;
    }

    private interface Literal {
        void seen(int line, String token, boolean givenToADisplayMethod);
    }

    private static void read(Path path, Literal literal) {
        String source;
        try {
            source = blank(Files.readString(path, StandardCharsets.UTF_8),
                    Pattern.compile("(?m)^\\s*@\\w+\\("));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        source = blank(source, NOT_SHOWN);
        Matcher tokens = TOKEN.matcher(source);
        while (tokens.find()) {
            String token = tokens.group();
            if (!token.startsWith("\"")) {
                continue;
            }
            int lineStart = source.lastIndexOf('\n', tokens.start()) + 1;
            int number = (int) source.substring(0, tokens.start()).chars().filter(c -> c == '\n').count() + 1;
            literal.seen(number, token, SHOWN.matcher(source.substring(lineStart, tokens.start())).find());
        }
    }

    /**
     * Efface chaque appel reconnu, jusqu'à sa parenthèse fermante : {@code @Command(...)} et les autres annotations à
     * arguments, les journaux. Les lignes restent, les numéros ne bougent pas.
     */
    private static String blank(String source, Pattern opening) {
        StringBuilder kept = new StringBuilder(source);
        Matcher call = opening.matcher(source);
        while (call.find()) {
            int depth = 1;
            int i = call.end();
            boolean quoted = false;
            for (; i < source.length() && depth > 0; i++) {
                char c = source.charAt(i);
                if (quoted) {
                    if (c == '\\') {
                        i++;
                    } else if (c == '"') {
                        quoted = false;
                    }
                } else if (c == '"') {
                    quoted = true;
                } else if (c == '(') {
                    depth++;
                } else if (c == ')') {
                    depth--;
                }
            }
            for (int j = call.start(); j < i; j++) {
                if (kept.charAt(j) != '\n') {
                    kept.setCharAt(j, ' ');
                }
            }
        }
        return kept.toString();
    }
}
