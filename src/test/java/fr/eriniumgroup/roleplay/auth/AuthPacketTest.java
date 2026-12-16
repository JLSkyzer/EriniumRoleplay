package fr.eriniumgroup.roleplay.auth;

import fr.eriniumgroup.roleplay.auth.network.AuthRequestPacket;
import fr.eriniumgroup.roleplay.auth.network.AuthRequestPacket.Action;
import fr.eriniumgroup.roleplay.auth.network.AuthStatePacket;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthPacketTest {

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    @Test
    void roundTripKeepsFields() {
        FriendlyByteBuf buf = buffer();
        new AuthRequestPacket(Action.CHANGE, "Zq7!kxP2-é".toCharArray(), "Mv3#tRw9".toCharArray()).encode(buf);
        AuthRequestPacket decoded = AuthRequestPacket.decode(buf);
        assertEquals(Action.CHANGE, decoded.action());
        assertArrayEquals("Zq7!kxP2-é".toCharArray(), decoded.password());
        assertArrayEquals("Mv3#tRw9".toCharArray(), decoded.second());
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void toStringNeverContainsPassword() {
        AuthRequestPacket packet = new AuthRequestPacket(Action.LOGIN, "Zq7!kxP2-secret".toCharArray(),
                "Mv3#tRw9-autre".toCharArray());
        String text = packet.toString();
        assertFalse(text.contains("Zq7!kxP2"));
        assertFalse(text.contains("secret"));
        assertFalse(text.contains("Mv3#tRw9"));
        assertTrue(text.contains("LOGIN"));
    }

    @Test
    void rejectsOversizedFields() {
        FriendlyByteBuf buf = buffer();
        buf.writeEnum(Action.LOGIN);
        buf.writeUtf("a".repeat(129), 32767);
        buf.writeUtf("", 32767);
        assertThrows(RuntimeException.class, () -> AuthRequestPacket.decode(buf));
    }

    @Test
    void rejectsUnknownAction() {
        FriendlyByteBuf buf = buffer();
        buf.writeVarInt(99);
        buf.writeUtf("x");
        buf.writeUtf("y");
        assertThrows(RuntimeException.class, () -> AuthRequestPacket.decode(buf));
    }

    @Test
    void encodeRefusesOversizedFields() {
        AuthRequestPacket packet = new AuthRequestPacket(Action.LOGIN, "a".repeat(129).toCharArray(), new char[0]);
        assertThrows(RuntimeException.class, () -> packet.encode(buffer()));
    }

    @Test
    void wipeClearsBothArrays() {
        AuthRequestPacket packet = new AuthRequestPacket(Action.CHANGE, "abc".toCharArray(), "def".toCharArray());
        packet.wipe();
        assertArrayEquals(new char[3], packet.password());
        assertArrayEquals(new char[3], packet.second());
    }

    @Test
    void statePacketRoundTripAndLimit() {
        FriendlyByteBuf buf = buffer();
        new AuthStatePacket("{\"mode\":\"login\"}").encode(buf);
        assertEquals("{\"mode\":\"login\"}", AuthStatePacket.decode(buf).json());

        assertThrows(RuntimeException.class, () -> new AuthStatePacket("x".repeat(2049)).encode(buffer()));
        FriendlyByteBuf big = buffer();
        big.writeUtf("x".repeat(2049), 32767);
        assertThrows(RuntimeException.class, () -> AuthStatePacket.decode(big));
    }
}
