package fr.eriniumgroup.roleplay;

import fr.eriniumgroup.roleplay.character.CharacterFeature;
import fr.eriniumgroup.roleplay.core.hold.HoldGuard;
import net.minecraftforge.common.MinecraftForge;
import fr.eriniumgroup.roleplay.auth.AuthFeature;
import fr.eriniumgroup.roleplay.core.Reference;
import fr.eriniumgroup.roleplay.core.rights.Rights;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * Point d'entree du mod. Il ne contient aucune logique de jeu : il branche les fonctionnalites sur les bus
 * d'evenements, dans l'ordre. Voir ARCHITECTURE.md pour le decoupage.
 */
@Mod(Reference.MOD_ID)
public final class EriniumRoleplay {

    public EriniumRoleplay(FMLJavaModLoadingContext context) {
        IEventBus modBus = context.getModEventBus();
        modBus.addListener(this::onCommonSetup);
        Rights.connect();

        // Brancher ici, une ligne par fonctionnalite : Xxx.register(modBus);
        ProtectionFeature.register(modBus);
        AuthFeature.register(modBus);
        CharacterFeature.register(modBus);
        MinecraftForge.EVENT_BUS.register(HoldGuard.class);
    }

    private void onCommonSetup(FMLCommonSetupEvent event) {
        Reference.LOGGER.info("Erinium Roleplay : initialisation commune terminee");
    }
}
