package fr.eriniumgroup.roleplay.character.clothing;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** La tenue reçue par une page ou écrite sur une carte se relit ; ce qui est abîmé est ignoré. */
class WornJsonTest {

    @Test
    void anOutfitWrittenIsReadBack() {
        List<Worn> outfit = List.of(new Worn("haut/pull_marin", 2), new Worn("pantalon/chino", 0));
        assertEquals(outfit, Worn.fromJson(Worn.toJson(outfit)));
    }

    @Test
    void damagedEntriesAreIgnored() {
        assertEquals(List.of(new Worn("haut/pull_marin", 0)), Worn.fromJson(JsonParser.parseString(
                "[{\"variant\":1},3,{\"piece\":\"haut/pull_marin\"},{\"piece\":7,\"variant\":\"x\"},null]")));
        assertEquals(List.of(), Worn.fromJson(JsonParser.parseString("{}")));
        assertEquals(List.of(), Worn.fromJson(null));
    }
}
