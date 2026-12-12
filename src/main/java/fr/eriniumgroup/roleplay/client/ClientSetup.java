package fr.eriniumgroup.roleplay.client;

import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Initialisation cote client uniquement. Tout ce qui touche au rendu, aux ecrans ou aux touches vit sous
 * {@code fr.eriniumgroup.roleplay.client} : cette classe n'est jamais chargee sur un serveur dedie.
 */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {

    private ClientSetup() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        Reference.LOGGER.info("Erinium Roleplay : initialisation client terminee");
    }
}
