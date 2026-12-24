package fr.eriniumgroup.roleplay.protection;

import static org.junit.jupiter.api.Assertions.assertEquals;

import fr.eriniumgroup.roleplay.protection.logic.DenyMessages;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;

/** Le refus écrit par le staff : la mise en forme qu'il a choisie court jusqu'au bout, geste compris. */
class DenyMessagesTest {

    private static List<String> parts(String text) {
        return DenyMessages.custom(text, Component.literal("casser")).getSiblings().stream()
                .map(Component::getString).toList();
    }

    @Test
    void theTextAfterTheGestureKeepsItsFormatting() {
        assertEquals(List.of("\u00a7cInterdit de ", "casser", "\u00a7c ici \u00a7l", "casser", "\u00a7c\u00a7l !"),
                parts("\u00a7cInterdit de %what% ici \u00a7l%what% !"));
    }

    @Test
    void aResetOrANewColourDropsWhatCameBefore() {
        assertEquals(List.of("\u00a7c\u00a7l", "casser", "\u00a7c\u00a7l\u00a79bleu ", "casser", "\u00a79\u00a7r fin"),
                parts("\u00a7c\u00a7l%what%\u00a79bleu %what%\u00a7r fin"));
    }

    @Test
    void aPlainTextIsLeftAlone() {
        assertEquals(List.of("non : ", "casser", " ici"), parts("non : %what% ici"));
    }

    @Test
    void theGestureTakesTheColourOfItsPlace() {
        Component message = DenyMessages.custom("\u00a7cNon : %what%", Component.literal("casser"));
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.RED),
                message.getSiblings().get(1).getStyle().getColor());
    }
}
