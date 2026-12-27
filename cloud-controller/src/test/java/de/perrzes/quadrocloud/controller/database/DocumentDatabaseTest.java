package de.perrzes.quadrocloud.controller.database;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DocumentDatabaseTest {
    @Test
    void keepsValuesAcrossRestarts(@TempDir Path home) throws IOException {
        DocumentDatabase database = new DocumentDatabase(home);
        database.put("players", "steve", "{\"coins\":1}");
        assertEquals(5, database.add("coins", "steve", 5));
        assertEquals(3, database.add("coins", "steve", -2));
        assertThrows(IllegalArgumentException.class, () -> database.get("no/slash", "a"));
        database.close();

        DocumentDatabase reopened = new DocumentDatabase(home);
        assertEquals(Optional.of("{\"coins\":1}"), reopened.get("players", "steve"));
        assertEquals(Optional.of("3"), reopened.get("coins", "steve"));
        reopened.close();
    }
}
