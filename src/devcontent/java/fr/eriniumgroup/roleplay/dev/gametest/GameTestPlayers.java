package fr.eriniumgroup.roleplay.dev.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.common.util.FakePlayer;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Joueurs fictifs des GameTests, avec le niveau d'operateur voulu. */
final class GameTestPlayers {

    private GameTestPlayers() {
    }

    /** Operateur de niveau 2 : tous les droits sur les regions. */
    static FakePlayer admin(GameTestHelper helper, String name) {
        return player(helper, name, 2);
    }

    /** Joueur sans aucun droit. */
    static FakePlayer stranger(GameTestHelper helper, String name) {
        return player(helper, name, 0);
    }

    private static FakePlayer player(GameTestHelper helper, String name, int permissionLevel) {
        GameProfile profile = new GameProfile(
                UUID.nameUUIDFromBytes(("erinium-gametest:" + name).getBytes(StandardCharsets.UTF_8)), name);
        FakePlayer player = new FakePlayer(helper.getLevel(), profile) {
            @Override
            protected int getPermissionLevel() {
                return permissionLevel;
            }
        };
        BlockPos middle = helper.absolutePos(new BlockPos(2, 2, 2));
        player.setPos(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5);
        return player;
    }

    /** Passe une commande comme le ferait le joueur ; rend le resultat de la commande (0 en cas d'echec). */
    static int command(FakePlayer player, String line) {
        return player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), line);
    }
}
