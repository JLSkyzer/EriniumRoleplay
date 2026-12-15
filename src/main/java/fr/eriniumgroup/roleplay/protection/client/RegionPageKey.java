package fr.eriniumgroup.roleplay.protection.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** La touche qui ouvre la page de gestion des régions (F6, modifiable dans les réglages). */
public final class RegionPageKey {

    private static final KeyMapping OPEN = new KeyMapping("key.erinium_roleplay.page", InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F6, "key.categories.erinium_roleplay");

    private RegionPageKey() {
    }

    @Mod.EventBusSubscriber(modid = Reference.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(OPEN);
        }
    }

    @Mod.EventBusSubscriber(modid = Reference.MOD_ID, value = Dist.CLIENT)
    public static final class Input {
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            while (event.phase == TickEvent.Phase.END && OPEN.consumeClick()) {
                RegionPage.open();
            }
        }
    }
}
