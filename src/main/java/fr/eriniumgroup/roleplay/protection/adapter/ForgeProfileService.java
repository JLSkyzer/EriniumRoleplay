package fr.eriniumgroup.roleplay.protection.adapter;

import com.google.common.collect.ImmutableList;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.enginehub.squirrelid.Profile;
import org.enginehub.squirrelid.resolver.ProfileService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Noms et identifiants des joueurs deja vus par le serveur : ceux connectes depuis le demarrage, puis
 * {@code usercache.json}. Aucun appel a Mojang : {@code GameProfileCache.get(nom)} en fait un sur un nom inconnu et
 * bloquerait le serveur.
 */
public final class ForgeProfileService implements ProfileService {

    private static final Logger LOGGER = LoggerFactory.getLogger("WorldGuard");

    private final Path userCache;
    private final Map<String, Profile> seenByName = new ConcurrentHashMap<>();

    public ForgeProfileService(Path userCache) {
        this.userCache = userCache;
    }

    public void remember(UUID id, String name) {
        seenByName.put(name.toLowerCase(Locale.ROOT), new Profile(id, name));
    }

    /** Tous les profils connus, ceux de la session en dernier (ils l'emportent). */
    public List<Profile> known() {
        List<Profile> known = new ArrayList<>(readUserCache());
        known.addAll(seenByName.values());
        return known;
    }

    private List<Profile> readUserCache() {
        List<Profile> profiles = new ArrayList<>();
        if (!Files.isRegularFile(userCache)) {
            return profiles;
        }
        try (Reader reader = Files.newBufferedReader(userCache, StandardCharsets.UTF_8)) {
            for (JsonElement element : JsonParser.parseReader(reader).getAsJsonArray()) {
                JsonObject entry = element.getAsJsonObject();
                profiles.add(new Profile(UUID.fromString(entry.get("uuid").getAsString()), entry.get("name").getAsString()));
            }
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Protection : {} illisible, seuls les joueurs connectes sont connus", userCache, e);
        }
        return profiles;
    }

    @Override
    public int getIdealRequestLimit() {
        return Integer.MAX_VALUE;
    }

    @Override
    public Profile findByName(String name) {
        Profile seen = seenByName.get(name.toLowerCase(Locale.ROOT));
        if (seen != null) {
            return seen;
        }
        return readUserCache().stream()
                .filter(profile -> profile.getName().equalsIgnoreCase(name))
                .findFirst().orElse(null);
    }

    @Override
    public Profile findByUuid(UUID id) {
        for (Profile seen : seenByName.values()) {
            if (seen.getUniqueId().equals(id)) {
                return seen;
            }
        }
        return readUserCache().stream()
                .filter(profile -> profile.getUniqueId().equals(id))
                .findFirst().orElse(null);
    }

    @Override
    public ImmutableList<Profile> findAllByName(Iterable<String> names) {
        ImmutableList.Builder<Profile> found = ImmutableList.builder();
        findAllByName(names, profile -> {
            found.add(profile);
            return true;
        });
        return found.build();
    }

    @Override
    public void findAllByName(Iterable<String> names, Predicate<Profile> consumer) {
        for (String name : names) {
            Profile profile = findByName(name);
            if (profile != null && !consumer.test(profile)) {
                return;
            }
        }
    }

    @Override
    public ImmutableList<Profile> findAllByUuid(Iterable<UUID> ids) {
        ImmutableList.Builder<Profile> found = ImmutableList.builder();
        findAllByUuid(ids, profile -> {
            found.add(profile);
            return true;
        });
        return found.build();
    }

    @Override
    public void findAllByUuid(Iterable<UUID> ids, Predicate<Profile> consumer) {
        for (UUID id : ids) {
            Profile profile = findByUuid(id);
            if (profile != null && !consumer.test(profile)) {
                return;
            }
        }
    }
}
