package fr.eriniumgroup.roleplay.character.client;

import java.util.LinkedHashMap;
import java.util.function.Consumer;

/** Un cache qui ne libère que ce qui n'a pas servi depuis un moment : ce qui est à l'écran n'est jamais chassé. */
public final class RecentCache<K, V> {

    private static final class Slot<V> {
        private final V value;
        private final long weight;
        private long usedAt;

        private Slot(V value, long weight, long usedAt) {
            this.value = value;
            this.weight = weight;
            this.usedAt = usedAt;
        }
    }

    /** Ordre d'accès : la moins récemment utilisée en tête. */
    private final LinkedHashMap<K, Slot<V>> entries = new LinkedHashMap<>(16, 0.75f, true);
    private final int target;
    private final long keep;
    private final Consumer<V> release;
    private long total;

    /**
     * @param target total visé (un par entrée sans poids), dépassé plutôt que de libérer ce qui sert encore
     * @param keep   durée, dans l'unité de {@code now}, pendant laquelle une entrée utilisée reste intouchable
     */
    public RecentCache(int target, long keep, Consumer<V> release) {
        this.target = target;
        this.keep = keep;
        this.release = release;
    }

    public V get(K key, long now) {
        Slot<V> slot = entries.get(key);
        if (slot == null) {
            return null;
        }
        slot.usedAt = now;
        return slot.value;
    }

    public void put(K key, V value, long now) {
        put(key, value, 1, now);
    }

    /** Une entrée qui pèse {@code weight} dans le total visé. Celle qu'elle remplace est libérée. */
    public void put(K key, V value, long weight, long now) {
        Slot<V> replaced = entries.put(key, new Slot<>(value, weight, now));
        total += weight;
        if (replaced != null) {
            total -= replaced.weight;
            if (replaced.value != value) {
                release.accept(replaced.value);
            }
        }
        var oldest = entries.values().iterator();
        while (total > target && oldest.hasNext()) {
            Slot<V> slot = oldest.next();
            if (now - slot.usedAt < keep) {
                break;
            }
            total -= slot.weight;
            release.accept(slot.value);
            oldest.remove();
        }
    }

    public void clear() {
        entries.values().forEach(slot -> release.accept(slot.value));
        entries.clear();
        total = 0;
    }
}
