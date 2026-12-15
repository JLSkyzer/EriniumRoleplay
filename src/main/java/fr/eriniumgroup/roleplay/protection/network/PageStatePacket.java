package fr.eriniumgroup.roleplay.protection.network;

import fr.eriniumgroup.roleplay.protection.page.RegionPageState;
import net.minecraft.network.FriendlyByteBuf;

/** Serveur vers client : l'état des régions ou la réponse à une demande, pour la page. */
public record PageStatePacket(String json) {

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(json, RegionPageState.MAX_BYTES);
    }

    public static PageStatePacket decode(FriendlyByteBuf buf) {
        return new PageStatePacket(buf.readUtf(RegionPageState.MAX_BYTES));
    }
}
