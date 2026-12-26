package fr.eriniumgroup.roleplay.character;

import fr.eriniumgroup.roleplay.character.client.RecentCache;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Les textures encore à l'écran ne sont pas libérées, même au-delà du nombre visé. */
class RecentCacheTest {

    @Test
    void whatIsStillBeingDrawnIsKeptBeyondTheTarget() {
        List<String> released = new ArrayList<>();
        RecentCache<String, String> cache = new RecentCache<>(2, 100, released::add);
        cache.put("a", "A", 0);
        cache.put("b", "B", 0);
        cache.put("c", "C", 1);
        assertEquals(List.of(), released);
        assertEquals("A", cache.get("a", 2));
    }

    @Test
    void whatWasNotSeenForAWhileIsReleasedOldestFirst() {
        List<String> released = new ArrayList<>();
        RecentCache<String, String> cache = new RecentCache<>(2, 100, released::add);
        cache.put("a", "A", 0);
        cache.put("b", "B", 0);
        cache.put("c", "C", 0);
        cache.get("a", 150);
        cache.put("d", "D", 200);
        assertEquals(List.of("B", "C"), released);
        assertNull(cache.get("b", 200));
        assertEquals("A", cache.get("a", 200));
    }

    @Test
    void clearingReleasesEverything() {
        List<String> released = new ArrayList<>();
        RecentCache<String, String> cache = new RecentCache<>(4, 100, released::add);
        cache.put("a", "A", 0);
        cache.put("b", "B", 0);
        cache.clear();
        assertEquals(List.of("A", "B"), released);
        assertNull(cache.get("a", 0));
    }

    @Test
    void heavyEntriesAreCountedByTheirWeight() {
        List<String> released = new ArrayList<>();
        RecentCache<String, String> cache = new RecentCache<>(10, 100, released::add);
        cache.put("a", "A", 4, 0);
        cache.put("b", "B", 4, 0);
        cache.put("c", "C", 4, 200);
        assertEquals(List.of("A"), released);
        cache.put("d", "D", 8, 400);
        assertEquals(List.of("A", "B", "C"), released);
        // Une entrée remplacée rend l'ancienne valeur et son poids.
        cache.put("d", "D2", 2, 400);
        cache.put("e", "E", 8, 600);
        assertEquals(List.of("A", "B", "C", "D"), released);
    }
}
