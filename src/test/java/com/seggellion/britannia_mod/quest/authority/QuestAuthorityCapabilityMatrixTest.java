package com.seggellion.britannia_mod.quest.authority;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestAuthorityCapabilityMatrixTest {
    @Test
    void everyAuthorityRowCitesAnExistingUnitTestAndGameTest() throws Exception {
        Path root = Path.of(System.getProperty("britannia.projectDir", "."));
        for (QuestAuthorityCapabilities.Row row : QuestAuthorityCapabilities.supportedMatrix()) {
            assertCitation(root.resolve("src/test/java/com/seggellion/britannia_mod/quest/authority"), row.unitTest());
            assertCitation(root.resolve("src/main/java/com/seggellion/britannia_mod/gametest"), row.gameTest());
        }
        assertEquals(4, QuestAuthorityCapabilities.supportedMatrix().size());
    }

    private static void assertCitation(Path directory, String citation) throws Exception {
        String[] parts = citation.split("#", -1);
        assertEquals(2, parts.length, citation);
        Path source = directory.resolve(parts[0] + ".java");
        assertTrue(Files.isRegularFile(source), citation);
        assertTrue(Files.readString(source).matches("(?s).*\\b" + java.util.regex.Pattern.quote(parts[1])
                + "\\s*\\(.*"), citation);
    }
}
