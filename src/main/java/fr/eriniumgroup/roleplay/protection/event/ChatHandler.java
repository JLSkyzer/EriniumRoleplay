package fr.eriniumgroup.roleplay.protection.event;

import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.protection.ApplicableRegionSet;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.util.command.CommandFilter;
import fr.eriniumgroup.roleplay.protection.ProtectionFeature;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeLocalPlayer;
import fr.eriniumgroup.roleplay.protection.adapter.ForgeWorlds;
import fr.eriniumgroup.roleplay.protection.logic.DenyMessages;
import fr.eriniumgroup.roleplay.protection.logic.ProtectionGuard;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.CommandEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Parole et commandes : {@code send-chat}, {@code blocked-cmds}, {@code allowed-cmds}. */
public final class ChatHandler {

    private ChatHandler() {
    }

    /** Appelé hors du fil du serveur : on ne fait que lire les régions, sans créer de session ni toucher au monde. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (!ProtectionFeature.isRunning() || player instanceof FakePlayer) {
            return;
        }
        ForgeLocalPlayer local = ForgeLocalPlayer.of(player);
        ApplicableRegionSet set = regionsAt(local);
        if (!set.testState(local, Flags.SEND_CHAT)) {
            ProtectionGuard.say(local, set.queryValue(local, Flags.DENY_MESSAGE), DenyMessages.what("chat"));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onCommand(CommandEvent event) {
        CommandSourceStack source = event.getParseResults().getContext().getSource();
        ServerPlayer player = source.getPlayer();
        if (!ProtectionFeature.isRunning() || player == null || player instanceof FakePlayer) {
            return;
        }
        ForgeLocalPlayer local = ForgeLocalPlayer.of(player);
        if (WorldGuard.getInstance().getPlatform().getSessionManager()
                .hasBypass(local, ForgeWorlds.world(player.serverLevel()))) {
            return;
        }
        ApplicableRegionSet set = regionsAt(local);
        String text = event.getParseResults().getReader().getString();
        String typed = text.startsWith("/") ? text : "/" + text;
        if (!new CommandFilter(set.queryValue(local, Flags.ALLOWED_CMDS), set.queryValue(local, Flags.BLOCKED_CMDS))
                .apply(typed)) {
            ProtectionGuard.say(local, set.queryValue(local, Flags.DENY_MESSAGE), DenyMessages.what("command", typed));
            event.setCanceled(true);
        }
    }

    private static ApplicableRegionSet regionsAt(ForgeLocalPlayer local) {
        return WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery()
                .getApplicableRegions(local.getLocation());
    }
}
