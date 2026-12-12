package fr.eriniumgroup.roleplay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.eriniumgroup.roleplay.core.Reference;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;

class ReferenceTest {

    @Test
    void modIdRespecteLaRegleDeForge() {
        assertTrue(Reference.MOD_ID.matches("[a-z][a-z0-9_]{1,63}"), Reference.MOD_ID);
    }

    @Test
    void modIdCorrespondAGradleProperties() throws IOException {
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(Path.of("gradle.properties"))) {
            props.load(in);
        }
        assertEquals(props.getProperty("mod_id"), Reference.MOD_ID);
    }
}
