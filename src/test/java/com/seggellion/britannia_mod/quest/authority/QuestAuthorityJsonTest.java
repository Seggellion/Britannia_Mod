package com.seggellion.britannia_mod.quest.authority;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QuestAuthorityJsonTest {
    @Test
    void approvedRevisionThreeVectorsMatchRailsBytesAndDigests() {
        assertVector("{ \"b\": 1, \"a_\": null, \"a0\": false, \"a\": { \"d\": [3, 2, 1], \"c\": true } }",
                "{\"a\":{\"c\":true,\"d\":[3,2,1]},\"a0\":false,\"a_\":null,\"b\":1}",
                "uc-attest/test/v1", "ade37613e41b82fae52801190c024c5588341ff743610cfc296e793f08f714f6");
        assertVector("{\"s\": \"quote \\\" backslash \\\\ slash \\/ tilde ~ space  end\"}",
                "{\"s\":\"quote \\\" backslash \\\\ slash / tilde ~ space  end\"}",
                "uc-attest/test/v1", "a0c8a6549ad884b1c40d24446bfe9dc3fc25a57cfb27303bfb47daccc8d8bbd1");
        assertVector("{\"min\": -9007199254740991, \"max\": 9007199254740991, \"zero\": 0}",
                "{\"max\":9007199254740991,\"min\":-9007199254740991,\"zero\":0}",
                "uc-attest/test/v1", "fc7d6885872e203d53075da24031fa9b170656989ec2ef6d1feaca8c0f73ca30");
        assertVector("{\"o\": {}, \"a\": [], \"n\": [[], {}]}",
                "{\"a\":[],\"n\":[[],{}],\"o\":{}}", "uc-attest/test/v1",
                "5c73518ad6c8668ee3a0a5ebd8a7c6588c5036229802da86d28ebddd46a93cd4");

        String depth32 = "{}";
        for (int index = 0; index < 31; index++) depth32 = "{\"a\":" + depth32 + "}";
        assertVector(depth32, depth32, "uc-attest/test/v1",
                "d3befea623337c8d28115ba8322c79d9e197ec2d2b23152f27d54231ed8779e4");

        assertVector("{\"files\": [[\"data/britannia_mod/recipe/plaster_from_limestone.json\", "
                        + "\"2d711642b726b04401627ca9fbac32f5c8530fb1903cc4db02258717921a4881\"], "
                        + "[\"data/minecraft/tags/item/planks.json\", "
                        + "\"e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855\"]]}",
                "{\"files\":[[\"data/britannia_mod/recipe/plaster_from_limestone.json\",\"2d711642b726b04401627ca9fbac32f5c8530fb1903cc4db02258717921a4881\"],[\"data/minecraft/tags/item/planks.json\",\"e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855\"]]}",
                "uc-attest/datapack-files/v1", "5115562267e6b9949e58e4e716f79fad612d5117d258f26a6ef99011b7cbc365");

        assertVector("{\"id\":\"minecraft:oak_planks\",\"serializer\":\"minecraft:crafting_shapeless\","
                        + "\"inputs\":[{\"alternatives\":[{\"members\":[\"minecraft:oak_log\",\"minecraft:oak_wood\","
                        + "\"minecraft:stripped_oak_log\",\"minecraft:stripped_oak_wood\"],\"tag\":\"minecraft:oak_logs\"}]}],"
                        + "\"output\":{\"count\":4,\"item\":\"minecraft:oak_planks\"},\"support\":\"supported\"}",
                "{\"id\":\"minecraft:oak_planks\",\"inputs\":[{\"alternatives\":[{\"members\":[\"minecraft:oak_log\",\"minecraft:oak_wood\",\"minecraft:stripped_oak_log\",\"minecraft:stripped_oak_wood\"],\"tag\":\"minecraft:oak_logs\"}]}],\"output\":{\"count\":4,\"item\":\"minecraft:oak_planks\"},\"serializer\":\"minecraft:crafting_shapeless\",\"support\":\"supported\"}",
                "uc-attest/recipe-entry/v1", "fd2439dada9f2ea9f42423a5d1258fe104e6f6a4be0c4e09df9c94723c2282d5");
        String hopper = "{\"id\":\"minecraft:hopper\",\"output\":{\"count\":1,\"item\":\"minecraft:hopper\"},"
                + "\"serializer\":\"minecraft:crafting_shaped\",\"shape\":{\"height\":3,\"slots\":["
                + "{\"alternatives\":[{\"members\":[\"minecraft:iron_ingot\"],\"tag\":\"c:ingots/iron\"}]},null,"
                + "{\"alternatives\":[{\"members\":[\"minecraft:iron_ingot\"],\"tag\":\"c:ingots/iron\"}]},"
                + "{\"alternatives\":[{\"members\":[\"minecraft:iron_ingot\"],\"tag\":\"c:ingots/iron\"}]},"
                + "{\"alternatives\":[{\"inputs\":[{\"alternatives\":[{\"members\":[\"minecraft:chest\","
                + "\"minecraft:trapped_chest\"],\"tag\":\"c:chests/wooden\"}]},{\"alternatives\":[{\"members\":["
                + "\"minecraft:trapped_chest\"],\"tag\":\"c:chests/trapped\"}]}],\"members\":[\"minecraft:chest\"],"
                + "\"resolver\":\"neoforge:difference\",\"resolver_version\":1}]},{\"alternatives\":[{\"members\":["
                + "\"minecraft:iron_ingot\"],\"tag\":\"c:ingots/iron\"}]},null,{\"alternatives\":[{\"members\":["
                + "\"minecraft:iron_ingot\"],\"tag\":\"c:ingots/iron\"}]},null],\"width\":3},\"support\":\"supported\"}";
        assertVector(hopper, hopper, "uc-attest/recipe-entry/v1",
                "02656a0410419d4fe005b3d41e6484781bc121d4fc8cc0c8f0671bcd36907e78");
        assertVector("{\"id\":\"minecraft:firework_rocket\",\"serializer\":\"minecraft:crafting_special_firework_rocket\","
                        + "\"support\":\"unsupported\",\"unsupported_reason\":\"special_serializer\"}",
                "{\"id\":\"minecraft:firework_rocket\",\"serializer\":\"minecraft:crafting_special_firework_rocket\",\"support\":\"unsupported\",\"unsupported_reason\":\"special_serializer\"}",
                "uc-attest/recipe-entry/v1", "03593a1c7c5a1fae43dd5b65c90b5e7633383c351beed7a32737dcd78fafd8da");
    }

    @Test
    void outOfProfileValuesAreRefused() {
        for (String input : new String[]{"{\"a\":1.5}", "{\"a\":1e2}", "{\"a\":-0}",
                "{\"a\":9007199254740992}", "{\"a\":\"é\"}", "{\"A\":1}"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> QuestAuthorityJson.canonicalBytes(JsonParser.parseString(input)), input);
        }
        assertThrows(IllegalArgumentException.class,
                () -> QuestAuthorityJson.canonicalBytes(JsonParser.parseString("[1]")));
        JsonObject tooDeep = new JsonObject();
        JsonObject cursor = tooDeep;
        for (int index = 1; index < 33; index++) {
            JsonObject child = new JsonObject();
            cursor.add("a", child);
            cursor = child;
        }
        assertThrows(IllegalArgumentException.class, () -> QuestAuthorityJson.canonicalBytes(tooDeep));
    }

    private static void assertVector(String input, String canonical, String domain, String digest) {
        var value = JsonParser.parseString(input);
        assertEquals(canonical, QuestAuthorityJson.canonicalString(value));
        assertEquals(digest, QuestAuthorityJson.digest(domain, value));
    }
}
