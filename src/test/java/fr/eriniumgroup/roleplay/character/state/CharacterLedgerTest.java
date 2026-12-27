package fr.eriniumgroup.roleplay.character.state;

import fr.eriniumgroup.roleplay.character.state.CharacterLedger.Outcome;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CharacterLedgerTest {

    private static final UUID ANNA = UUID.randomUUID();
    private static final UUID BRUNO = UUID.randomUUID();

    private static CompoundTag things(String name) {
        CompoundTag tag = new CompoundTag();
        tag.putString("things", name);
        return tag;
    }

    private static Supplier<CompoundTag> holding(String name) {
        return () -> things(name);
    }

    private static Supplier<CompoundTag> mustNotCapture() {
        return () -> {
            throw new AssertionError("capture inutile");
        };
    }

    @Test
    void aCharacterLostByACrashHandsItsBelongingsToTheNextOne() {
        CompoundTag persisted = new CompoundTag();
        CharacterLedger ledger = new CharacterLedger(persisted);
        ledger.adopt(ANNA);
        assertTrue(ledger.adoptOrphan(BRUNO, List.of(BRUNO), List.of()));
        assertEquals(Outcome.SAME, ledger.switchTo(BRUNO, mustNotCapture()).outcome());
    }

    @Test
    void belongingsStayWithAKnownAWipedOrAnAlreadyStoredCharacter() {
        CompoundTag persisted = new CompoundTag();
        CharacterLedger ledger = new CharacterLedger(persisted);
        ledger.adopt(ANNA);
        assertFalse(ledger.adoptOrphan(BRUNO, List.of(ANNA, BRUNO), List.of()), "Anna existe");
        assertFalse(ledger.adoptOrphan(BRUNO, List.of(BRUNO), List.of(ANNA)), "Anna est effacée : à détruire");
        ledger.switchTo(BRUNO, holding("sac d'Anna"));
        ledger.switchTo(ANNA, holding("sac de Bruno"));
        assertFalse(ledger.adoptOrphan(BRUNO, List.of(BRUNO), List.of()), "Bruno a déjà les siennes");
        assertEquals(ANNA, ledger.live().orElseThrow());
    }

    @Test
    void theFirstSwitchAdoptsTheCurrentBelongings() {
        CompoundTag persisted = new CompoundTag();
        CharacterLedger.Switch done = new CharacterLedger(persisted).switchTo(ANNA, mustNotCapture());
        assertEquals(Outcome.ADOPTED, done.outcome());
        assertEquals(ANNA, new CharacterLedger(persisted).live().orElseThrow());
        assertEquals(CharacterLedger.VERSION, persisted.getCompound(CharacterLedger.KEY).getInt("version"));
    }

    @Test
    void switchingStoresOneStateAndGivesBackTheOther() {
        CompoundTag persisted = new CompoundTag();
        CharacterLedger ledger = new CharacterLedger(persisted);
        ledger.adopt(ANNA);
        CharacterLedger.Switch fresh = ledger.switchTo(BRUNO, holding("sac d'Anna"));
        assertEquals(Outcome.FRESH, fresh.outcome());
        assertNull(fresh.state());
        assertEquals(things("sac d'Anna"), ledger.state(ANNA).orElseThrow());
        CharacterLedger.Switch back = ledger.switchTo(ANNA, holding("sac de Bruno"));
        assertEquals(Outcome.RESTORED, back.outcome());
        assertEquals(things("sac d'Anna"), back.state());
        // L'état repris ne reste pas rangé : un seul exemplaire.
        assertTrue(ledger.state(ANNA).isEmpty());
        assertEquals(things("sac de Bruno"), ledger.state(BRUNO).orElseThrow());
        assertEquals(Outcome.SAME, ledger.switchTo(ANNA, mustNotCapture()).outcome());
    }

    @Test
    void adoptingNeverReplacesTheCharacterInPlay() {
        CharacterLedger ledger = new CharacterLedger(new CompoundTag());
        ledger.adopt(ANNA);
        ledger.adopt(BRUNO);
        assertEquals(ANNA, ledger.live().orElseThrow());
    }

    @Test
    void aWipeDestroysTheStatesAndTheLiveBelongingsOnce() {
        CharacterLedger ledger = new CharacterLedger(new CompoundTag());
        ledger.adopt(ANNA);
        ledger.switchTo(BRUNO, holding("Anna"));
        assertTrue(ledger.purge(List.of(ANNA, BRUNO)));
        assertTrue(ledger.state(ANNA).isEmpty());
        assertTrue(ledger.live().isEmpty());
        assertFalse(ledger.purge(List.of(ANNA, BRUNO)), "détruit deux fois");
    }

    @Test
    void aWipeOfOthersLeavesTheCharacterInPlay() {
        CharacterLedger ledger = new CharacterLedger(new CompoundTag());
        ledger.adopt(ANNA);
        assertFalse(ledger.purge(List.of(BRUNO)));
        assertEquals(ANNA, ledger.live().orElseThrow());
    }

    @Test
    void aWipeReachesBelongingsFromBeforeTheLedger() {
        // Joueur d'avant : ses affaires actuelles sont celles du personnage effacé.
        CharacterLedger ledger = new CharacterLedger(new CompoundTag());
        assertFalse(ledger.purge(List.of()));
        assertTrue(ledger.purge(List.of(ANNA)));
        assertFalse(ledger.purge(List.of(ANNA)));
    }

    @Test
    void anUnreadableLedgerIsNeverTouched() {
        CompoundTag newer = new CompoundTag();
        CompoundTag written = new CompoundTag();
        written.putInt("version", CharacterLedger.VERSION + 1);
        written.putString("unknown", "x");
        newer.put(CharacterLedger.KEY, written);
        CompoundTag copy = newer.copy();
        CharacterLedger ledger = new CharacterLedger(newer);
        assertFalse(ledger.readable());
        ledger.adopt(ANNA);
        assertEquals(Outcome.BLOCKED, ledger.switchTo(BRUNO, mustNotCapture()).outcome());
        assertFalse(ledger.purge(List.of(ANNA)));
        assertTrue(ledger.live().isEmpty());
        assertEquals(copy, newer);

        CompoundTag broken = new CompoundTag();
        broken.putString(CharacterLedger.KEY, "pas un registre");
        assertFalse(new CharacterLedger(broken).readable());
    }
}
