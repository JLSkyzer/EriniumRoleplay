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
}
