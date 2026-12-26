package fr.eriniumgroup.roleplay.character.client;

import fr.eriniumgroup.roleplay.character.clothing.client.ClothingLayer;
import fr.eriniumgroup.roleplay.core.Reference;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Ajoute les couches des cheveux et des volumes de vêtements au rendu des joueurs, pour les deux modèles. */
@Mod.EventBusSubscriber(modid = Reference.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CharacterClientSetup {

    private CharacterClientSetup() {
    }

    @SubscribeEvent
    public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (String skin : event.getSkins()) {
            LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new HairLayer(renderer));
                renderer.addLayer(new ClothingLayer(renderer));
            }
        }
    }
}
