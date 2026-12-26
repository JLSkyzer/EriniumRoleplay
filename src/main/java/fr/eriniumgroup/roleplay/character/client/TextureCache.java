package fr.eriniumgroup.roleplay.character.client;

import com.mojang.blaze3d.platform.NativeImage;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

/**
 * Des textures composées à la demande : l'image se compose hors du fil de rendu, l'envoi à la carte graphique se fait sur
 * le fil de rendu, et ce qu'on ne voit plus est libéré. Touché sur le fil de rendu seulement.
 */
public final class TextureCache<K> {

    /** Une texture dessinée depuis moins longtemps que cela n'est jamais libérée. */
    private static final long KEEP_NANOS = 5_000_000_000L;

    private final RecentCache<K, ResourceLocation> ready;
    private final Set<K> pending = new HashSet<>();
    private final Executor composer;
    private final int mips;
    /** Change à chaque {@link #clear} : une composition partie avant n'est plus rangée. */
    private int generation;

    /**
     * @param target total visé : un par texture, ou la somme des poids donnés à {@link #get}
     * @param mips   nombre de niveaux de réduction
     */
    public TextureCache(int target, int mips, Executor composer) {
        this.ready = new RecentCache<>(target, KEEP_NANOS, ComposedTexture::release);
        this.mips = mips;
        this.composer = composer;
    }

    /** La texture si elle est prête, sans rien demander ; la garde en vie. */
    @Nullable
    public ResourceLocation peek(K key) {
        return ready.get(key, System.nanoTime());
    }

    /**
     * La texture, {@code null} tant qu'elle se compose.
     *
     * @param weight ce qu'elle pèse dans le total visé
     */
    @Nullable
    public ResourceLocation get(K key, int weight, Supplier<NativeImage> compose) {
        ResourceLocation texture = peek(key);
        if (texture != null) {
            return texture;
        }
        if (pending.add(key)) {
            int asked = generation;
            CompletableFuture.supplyAsync(compose, composer).whenCompleteAsync((image, failure) -> {
                if (failure != null) {
                    // La clé reste en attente : on ne recommence pas à chaque image.
                    Reference.LOGGER.error("Texture impossible à composer : {}", key, failure);
                    return;
                }
                if (asked != generation) {
                    image.close();
                    return;
                }
                pending.remove(key);
                ready.put(key, ComposedTexture.upload(image, mips), weight, System.nanoTime());
            }, Minecraft.getInstance());
        }
        return null;
    }

    /** Des compositions sont-elles attendues ? */
    public boolean busy() {
        return !pending.isEmpty();
    }

    public void clear() {
        generation++;
        ready.clear();
        pending.clear();
    }
}
