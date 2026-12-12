package fr.eriniumgroup.roleplay.dev.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.common.util.FakePlayer;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Joueurs fictifs des GameTests, avec le niveau d'operateur voulu. */
final class GameTestPlayers {

    private GameTestPlayers() {
    }

    /** Operateur de niveau 2 : tous les droits sur les regions. */
    static Recorder admin(GameTestHelper helper, String name) {
        return player(helper, name, 2);
    }

    /** Joueur sans aucun droit. */
    static Recorder stranger(GameTestHelper helper, String name) {
        return player(helper, name, 0);
    }

    /** Joueur fictif qui garde ce qu'on lui ecrit. */
    static final class Recorder extends FakePlayer {

        private final int permissionLevel;
        private final List<String> messages = new ArrayList<>();

        private Recorder(ServerLevel level, GameProfile profile, int permissionLevel) {
            super(level, profile);
            this.permissionLevel = permissionLevel;
        }

        @Override
        protected int getPermissionLevel() {
            return permissionLevel;
        }

        @Override
        public void sendSystemMessage(Component message, boolean overlay) {
            messages.add(message.getString());
        }

        /** La derniere ligne recue qui contient ce texte, ou {@code null}. */
        @Nullable
        String lastMessage(String containing) {
            for (int i = messages.size() - 1; i >= 0; i--) {
                if (messages.get(i).contains(containing)) {
                    return messages.get(i);
                }
            }
            return null;
        }
    }

    private static Recorder player(GameTestHelper helper, String name, int permissionLevel) {
        GameProfile profile = new GameProfile(
                UUID.nameUUIDFromBytes(("erinium-gametest:" + name).getBytes(StandardCharsets.UTF_8)), name);
        Recorder player = new Recorder(helper.getLevel(), profile, permissionLevel);
        BlockPos middle = helper.absolutePos(new BlockPos(2, 2, 2));
        player.setPos(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5);
        return player;
    }

    /** Passe une commande comme le ferait le joueur ; rend le resultat de la commande (0 en cas d'echec). */
    static int command(FakePlayer player, String line) {
        return player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), line);
    }
}
