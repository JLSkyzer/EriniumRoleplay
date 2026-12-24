package fr.eriniumgroup.roleplay.dev.gametest;

import fr.eriniumgroup.roleplay.auth.AuthConfig;
import fr.eriniumgroup.roleplay.auth.AuthFeature;
import fr.eriniumgroup.roleplay.auth.data.AccountStore;
import fr.eriniumgroup.roleplay.character.CharacterConfig;
import fr.eriniumgroup.roleplay.character.CharacterService;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.nio.file.Path;

/** La création de personnage avec le mot de passe en marche : rien ne s'ouvre avant que le joueur soit connecté. */
@GameTestHolder("erinium_roleplay")
@PrefixGameTestTemplate(false)
public final class CharacterAuthGameTests {

    private static final String TEMPLATE = "vide";
    private static final String BATCH = "character_auth";
    private static final BlockPos STAND = new BlockPos(2, 2, 2);

    @BeforeBatch(batch = BATCH)
    public static void modulesOn(ServerLevel level) {
        AuthConfig.forceForTests(true);
        AuthFeature.useStoreForTests(level.getServer(), AccountStore.load(Path.of("in-memory-character.json"),
                Runnable::run, (target, data) -> { }));
        CharacterConfig.forceForTests(true);
    }

    @AfterBatch(batch = BATCH)
    public static void modulesBackToConfiguration(ServerLevel level) {
        CharacterConfig.forceForTests(null);
        AuthConfig.forceForTests(null);
        AuthFeature.resetForTests();
    }

    @GameTest(template = TEMPLATE, batch = BATCH)
    public static void wipeAtThePasswordPageOpensNothing(GameTestHelper helper) {
        try (SimulatedPlayer player = SimulatedPlayer.join(helper, "Perso_Gele", STAND)) {
            helper.assertTrue(AuthFeature.frozen(player), "joueur non gelé");
            player.server.getCommands().performPrefixedCommand(player.server.createCommandSourceStack(), "wipe @a[name=Perso_Gele]");
            helper.assertTrue(CharacterService.stage(player) == null,
                    "la page de personnage s'ouvre par-dessus le mot de passe : " + CharacterService.stage(player));
        }
        helper.succeed();
    }
}
