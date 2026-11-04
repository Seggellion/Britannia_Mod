package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QuestAuthorityJsonTest {
    @Test
    void canonicalizationSortsObjectsNormalizesNumbersAndPreservesArrays() {
        var value = JsonParser.parseString("{\"z\":-0.0,\"a\":[3.00,1,2],\"escape\":\"x\\ny\"}");
        assertEquals("{\"a\":[3,1,2],\"escape\":\"x\\ny\",\"z\":0}",
                QuestAuthorityJson.canonicalString(value));
        assertEquals(QuestAuthorityJson.sha256(value), QuestAuthorityJson.sha256(
                JsonParser.parseString("{\"escape\":\"x\\ny\",\"a\":[3,1.0,2e0],\"z\":0}")));
    }

    @Test
    void canonicalizationRejectsNonFiniteNumbers() {
        assertThrows(IllegalArgumentException.class,
                () -> QuestAuthorityJson.canonicalBytes(new com.google.gson.JsonPrimitive(Double.NaN)));
    }
}
