package fr.eriniumgroup.roleplay.dev.gametest;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;

import java.util.ArrayList;
import java.util.List;

/** Ce qu'un joueur simulé a reçu, lu comme des clés : le serveur n'envoie aucune phrase, le client traduit. */
final class Heard {

    private Heard() {
    }

    /** Un même message porte toutes ces clés (ou arguments). */
    static boolean keys(SimulatedPlayer player, String... wanted) {
        return player.received(ClientboundSystemChatPacket.class).stream()
                .anyMatch(packet -> packet.content() != null && parts(packet.content()).containsAll(List.of(wanted)));
    }

    /** Tout ce que le joueur a reçu, pour le message d'un essai en échec. */
    static List<List<String>> all(SimulatedPlayer player) {
        return player.received(ClientboundSystemChatPacket.class).stream()
                .filter(packet -> packet.content() != null)
                .map(packet -> {
                    List<String> parts = parts(packet.content());
                    return parts.isEmpty() ? List.of(packet.content().getString()) : parts;
                })
                .toList();
    }

    /** Les clés et les arguments texte d'un composant, à toute profondeur, bulles d'aide comprises. */
    static List<String> parts(Component component) {
        List<String> parts = new ArrayList<>();
        collect(component, parts);
        return parts;
    }

    private static void collect(Component component, List<String> parts) {
        if (component.getContents() instanceof TranslatableContents contents) {
            parts.add(contents.getKey());
            for (Object arg : contents.getArgs()) {
                if (arg instanceof Component child) {
                    parts.add(child.getString());
                    collect(child, parts);
                } else {
                    parts.add(String.valueOf(arg));
                }
            }
        }
        HoverEvent hover = component.getStyle().getHoverEvent();
        Component bubble = hover == null ? null : hover.getValue(HoverEvent.Action.SHOW_TEXT);
        if (bubble != null) {
            collect(bubble, parts);
        }
        component.getSiblings().forEach(sibling -> collect(sibling, parts));
    }
}
