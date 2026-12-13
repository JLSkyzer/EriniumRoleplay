package fr.eriniumgroup.roleplay.mixin.protection;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Mixin : aucun événement Forge n'annonce toutes les téléportations ({@code /tp}, WorldEdit, autres mods). Ce compteur
 * du serveur augmente à chacune ; il est seulement lu.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public interface ServerGamePacketListenerAccessor {

    @Accessor("awaitingTeleport")
    int erinium$awaitingTeleport();
}
