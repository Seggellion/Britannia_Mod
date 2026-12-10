package com.seggellion.britannia_mod.server.http;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;

/**
 * Resolves closed Rails API operations from a validated service origin.
 * Callers supply raw path and query values; this class performs the only encoding pass.
 */
public final class RailsApiUrlResolver {
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();
    private final URI serviceOrigin;

    private RailsApiUrlResolver(URI serviceOrigin) {
        this.serviceOrigin = serviceOrigin;
    }

    public static RailsApiUrlResolver fromConfiguredBase(String configuredBase) {
        return new RailsApiUrlResolver(normalizeServiceOrigin(configuredBase));
    }

    public static RailsApiUrlResolver fromServiceOrigin(URI serviceOrigin) {
        Objects.requireNonNull(serviceOrigin, "serviceOrigin");
        return new RailsApiUrlResolver(normalizeServiceOrigin(serviceOrigin.toString()));
    }

    /**
     * Accepts a service root, with a trailing /api only as a compatibility input, and
     * returns an origin URI with no path, query, user-info, or fragment.
     */
    public static URI normalizeServiceOrigin(String configuredBase) {
        if (configuredBase == null || configuredBase.isBlank()) {
            throw new IllegalArgumentException("API base URL is missing");
        }

        try {
            URI parsed = new URI(configuredBase.trim());
            String scheme = parsed.getScheme() == null
                ? "" : parsed.getScheme().toLowerCase(Locale.ROOT);
            String host = parsed.getHost() == null
                ? "" : withoutIpv6Brackets(parsed.getHost()).toLowerCase(Locale.ROOT);

            if (parsed.isOpaque() || !(scheme.equals("http") || scheme.equals("https"))) {
                throw new IllegalArgumentException("API base URL must use HTTP or HTTPS");
            }
            if (host.isEmpty()) {
                throw new IllegalArgumentException("API base URL must include a valid host");
            }
            if (parsed.getRawUserInfo() != null) {
                throw new IllegalArgumentException("API base URL must not include user-info");
            }
            if (parsed.getRawQuery() != null) {
                throw new IllegalArgumentException("API base URL must not include a query");
            }
            if (parsed.getRawFragment() != null) {
                throw new IllegalArgumentException("API base URL must not include a fragment");
            }
            int port = parsed.getPort();
            if (port == 0 || port > 65_535) {
                throw new IllegalArgumentException("API base URL has an invalid port");
            }

            String rawPath = parsed.getRawPath();
            if (rawPath == null) rawPath = "";
            if (!(rawPath.isEmpty() || rawPath.equals("/")
                || rawPath.equals("/api") || rawPath.equals("/api/"))) {
                throw new IllegalArgumentException(
                    "API base URL must be a service origin; endpoint paths are not supported"
                );
            }
            if (scheme.equals("http") && !isExplicitLoopback(host)) {
                throw new IllegalArgumentException("Non-loopback API base URLs must use HTTPS");
            }

            return new URI(scheme, null, host, port, null, null, null);
        } catch (URISyntaxException error) {
            throw new IllegalArgumentException("API base URL is invalid", error);
        }
    }

    public URI serviceOrigin() {
        return serviceOrigin;
    }

    public URI resolve(Endpoint endpoint) {
        return resolve(endpoint, Map.of(), Map.of());
    }

    public URI resolvePath(Endpoint endpoint, Map<String, String> pathParameters) {
        return resolve(endpoint, pathParameters, Map.of());
    }

    public URI resolveQuery(Endpoint endpoint, Map<String, String> queryParameters) {
        return resolve(endpoint, Map.of(), queryParameters);
    }

    public URI resolve(Endpoint endpoint, Map<String, String> pathParameters,
                       Map<String, String> queryParameters) {
        Objects.requireNonNull(endpoint, "endpoint");
        Objects.requireNonNull(pathParameters, "pathParameters");
        Objects.requireNonNull(queryParameters, "queryParameters");

        if (!pathParameters.keySet().equals(endpoint.pathParameterNames())) {
            throw new IllegalArgumentException("Path parameters do not match endpoint " + endpoint.symbolicName());
        }
        if (!endpoint.allowedQueryParameters().containsAll(queryParameters.keySet())) {
            throw new IllegalArgumentException("Query parameter is not allowed for endpoint " + endpoint.symbolicName());
        }

        StringBuilder rawPath = new StringBuilder("/api");
        for (String segment : endpoint.templateSegments()) {
            rawPath.append('/');
            if (segment.startsWith(":")) {
                String name = segment.substring(1);
                String value = pathParameters.get(name);
                if (value == null || value.isEmpty()) {
                    throw new IllegalArgumentException("Path parameter is missing for endpoint " + endpoint.symbolicName());
                }
                rawPath.append(encodeComponent(value));
            } else {
                rawPath.append(segment);
            }
        }

        StringJoiner query = new StringJoiner("&");
        queryParameters.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .forEach(entry -> {
                if (entry.getValue() == null) {
                    throw new IllegalArgumentException(
                        "Query parameter is null for endpoint " + endpoint.symbolicName()
                    );
                }
                query.add(encodeComponent(entry.getKey()) + "=" + encodeComponent(entry.getValue()));
            });

        String rawUri = serviceOrigin.toASCIIString() + rawPath;
        if (query.length() > 0) rawUri += "?" + query;
        try {
            return new URI(rawUri);
        } catch (URISyntaxException impossible) {
            throw new IllegalStateException("Resolved Rails endpoint is invalid", impossible);
        }
    }

    private static boolean isExplicitLoopback(String host) {
        return host.equals("localhost") || host.equals("127.0.0.1") || host.equals("::1");
    }

    private static String withoutIpv6Brackets(String host) {
        return host.startsWith("[") && host.endsWith("]")
            ? host.substring(1, host.length() - 1) : host;
    }

    private static String encodeComponent(String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        StringBuilder encoded = new StringBuilder(bytes.length);
        for (byte raw : bytes) {
            int valueByte = raw & 0xff;
            if ((valueByte >= 'a' && valueByte <= 'z')
                || (valueByte >= 'A' && valueByte <= 'Z')
                || (valueByte >= '0' && valueByte <= '9')
                || valueByte == '-' || valueByte == '.' || valueByte == '_' || valueByte == '~') {
                encoded.append((char) valueByte);
            } else {
                encoded.append('%')
                    .append(HEX[valueByte >>> 4])
                    .append(HEX[valueByte & 0x0f]);
            }
        }
        return encoded.toString();
    }

    public enum Endpoint {
        WORLD_BOOTSTRAP("world_bootstrap/:shard", "player_uuid", "minecraft_uuid", "minecraft_username", "profile"),
        QUEST_START("quests/:quest_id/start"),
        QUEST_INTERACT("quests/interact"),
        QUEST_TRANSITION("quests/:quest_id/choose"),
        QUEST_TRIGGER("quests/:quest_id/trigger_node"),
        QUEST_ABANDON("quests/:quest_id/abandon"),
        QUEST_QUIT("quests/:quest_state_id/quit"),
        QUEST_JOURNAL("status/:player_uuid"),
        QUEST_CLEAR_ALL("quests/clear_all"),
        QUEST_RECORD_KILL("quests/record_kill"),
        MINECRAFT_VERIFY("minecraft_verifications/verify"),
        CATALOG("catalog", "city", "role", "npc_type", "shard"),
        TRADER_CATALOG("trader_catalog"),
        CITY_COMMODITIES("city_commodities", "city"),
        ECONOMIC_CATALOG("economic_catalog", "economic_npc_type_key", "city_public_id"),
        /**
         * The economic Trader buyback quote (player sells to the NPC).
         *
         * <p>{@link #ECONOMIC_CATALOG} is retail-only: it selects rows by
         * {@code ProductListing.where(npc_type:)}, and every seeded listing belongs to a
         * {@code vendor} key — no listing has ever belonged to a {@code trader} key, so it
         * answers a Trader with an honest empty {@code rows} array. Buyback quotes here
         * instead, priced by the same authority {@code EconomicTraderSale} settles with, so a
         * row quoted {@code available} is a row the sale will honour. The NPC is identified by
         * {@code world_npc_public_id} alone — city, type and kind are resolved server-side from
         * the active assignment, never from the client.
         */
        ECONOMIC_BUYBACK_CATALOG("economic_buyback_catalog"),
        /** Vendor/Trader Milestone 20: desired TownPerson population + city regions. */
        CITY_POPULATIONS("city_populations"),
        /**
         * Vendor/Trader Milestone 14: the Rails-authoritative Vendor retail
         * transaction. Prices are never sent as authority — the request carries
         * the quoted expected price and Rails re-validates through the same
         * {@code ProductAvailability} the catalog used, rejecting stale quotes.
         */
        ECONOMIC_PURCHASE("economic_purchase"),
        MERCHANT_PURCHASE("merchant_transactions"),
        TRADER_SALE("trader_transactions"),
        TRADER_SALE_RECEIPT("trader_sale_receipt", "idempotency_key", "player_uuid"),
        TRANSACTION("transactions"),
        HOUSE_CREATE("houses"),
        // Housing Deed Milestone 2: the shard read side, used once at server start to put
        // every house region back into StructureRegionManager. Same path as HOUSE_CREATE;
        // the verb and the shard query are what separate them.
        HOUSE_INDEX("houses", "shard"),
        HOUSE_DELETE("houses/delete"),
        HOUSE_RENAME("houses/rename"),
        SKILL_CONFIG("skills/config"),
        PLAYER_SKILLS("player_skills", "uuid", "username", "shard"),
        SKILL_GAIN("skills/gain"),
        SKILL_SET("skills/set"),
        /**
         * Guildmaster training. Its own operation rather than another {@code skills/*} action
         * because a purchase writes a skill, credits a city treasury and records a ledger row as
         * one transaction — see {@code GuildTraining::Purchase}.
         */
        GUILD_TRAINING("guild_training"),
        BLESSED_ITEMS("blessed_items", "minecraft_uuid"),
        /**
         * Starfarer M4: where this shard reports what physically happened to a blessed
         * item it was asked to deliver. Signed, per-server authenticated, and keyed by the
         * per-shard materialization identity rather than the entitlement.
         */
        BLESSED_ITEM_MATERIALIZATION_RESULT("v2/blessed_item_materializations/:instance_uuid/result"),
        ORE_VEINS("ore_veins", "shard"),
        SHARD_USER_ADJUST_STATS("shard_users/:user_id/adjust_stats"),
        SHARD_USER_TREE_ESTABLISHMENT("shard_users/:user_id/award_tree_establishment"),
        SERVICE_NPC_SPAWN_OPERATIONS("service_npc_spawn_operations"),
        SERVICE_NPC_STALE_POST_REPORTS("service_npc_stale_post_reports"),
        WORLD_STATE_CHANGES("world_state_changes/:shard", "from_version"),
        RESOURCE_DEPOSIT_PREVIEWS_PENDING("v2/resource_deposit_previews/pending"),
        RESOURCE_DEPOSIT_PREVIEW_RESULT("v2/resource_deposit_previews/:preview_uuid/result"),
        RESOURCE_DEPOSIT_MATERIALIZATIONS_PENDING("v2/resource_deposit_materializations/pending"),
        RESOURCE_DEPOSIT_MATERIALIZATION_RESULT("v2/resource_deposit_materializations/:operation_uuid/result"),
        RESOURCE_DEPOSIT_REMOVAL_PREVIEWS_PENDING("v2/resource_deposit_removal_previews/pending"),
        RESOURCE_DEPOSIT_REMOVAL_PREVIEW_RESULT("v2/resource_deposit_removal_previews/:preview_uuid/result"),
        RESOURCE_DEPOSIT_REMOVALS_PENDING("v2/resource_deposit_removals/pending"),
        RESOURCE_DEPOSIT_REMOVAL_RESULT("v2/resource_deposit_removals/:operation_uuid/result"),
        /**
         * Rowan farming questline M3 (protocol sections 1.6, 1.7): the v2 reward-delivery tier.
         * The pending listing serves on-demand reconciliation (the world bootstrap carries the
         * same array at login); the result callback is where this server reports {@code applied}
         * or {@code queued} once its own durable ledger and player marker exist.
         */
        QUEST_REWARD_DELIVERIES_PENDING("v2/quest_reward_deliveries/pending", "player_uuid"),
        QUEST_REWARD_DELIVERY_RESULT("v2/quest_reward_deliveries/:delivery_uuid/result"),
        /**
         * Rowan farming questline M5 (protocol section 2.3): where this server reports a farming
         * mutation it observed at an authoritative success point. Same v2 tier as the delivery
         * endpoints; the body carries a server-minted {@code event_uuid} that is Rails'
         * idempotency key, so a retry after a lost response advances nothing twice.
         */
        QUEST_ACTION_EVENTS("v2/quest_action_events"),
        /**
         * Rowan farming questline, strict item hand-ins (protocol section 1.5.3). There is
         * deliberately no prepare endpoint: a hand-in is minted by the player's own claim on
         * {@code POST /api/quests/:id/choose}, so a shard cannot mint transactions nobody asked
         * for. These two are what a shard reports afterwards, and how it recovers an answer it
         * never saw -- and the reconciliation one is read-only on the Rails side, so no amount of
         * retrying it can cause a second removal.
         */
        QUEST_ITEM_HANDIN_RESULT("v2/quest_item_handins/:handin_uuid/result"),
        QUEST_ITEM_HANDIN_RECONCILE("v2/quest_item_handins/reconcile"),
        /**
         * Rowan farming questline M9 item 7: where this server asks for one bounded replacement of
         * a piece of mandatory tutorial equipment, on behalf of a player who lost theirs. The bound
         * lives in Rails -- per player, per quest, per item -- so it survives a reconnect and a
         * quest restart, and the replacement comes back as an ordinary reward delivery rather than
         * down a second path.
         */
        QUEST_EQUIPMENT_REISSUES("v2/quest_equipment_reissues"),
        QUEST_V2_OFFERS("v2/quests/offers", "contract_version", "giver_public_id"),
        QUEST_V2_ACCEPTANCES("v2/quests/acceptances"),
        QUEST_V2_COMMANDS("v2/quests/commands"),
        QUEST_V2_OBSERVATIONS("v2/quests/observations"),
        QUEST_V2_HANDINS("v2/quests/handins"),
        QUEST_V2_HANDIN_RESULT("v2/quests/handins/result"),
        QUEST_V2_HANDIN_RECONCILE("v2/quests/handins/reconcile"),
        QUEST_V2_JOURNAL("v2/quests/journal", "contract_version", "player_uuid", "limit", "cursor"),
        QUEST_V2_REQUIREMENTS("v2/quests/requirements", "contract_version", "player_uuid", "run_public_id"),
        /** D-0130 / attestation contract v1: Rails-owned location manifest, signed server GET. */
        QUEST_AUTHORITY_LOCATION_MANIFEST("v2/quest_authority/location_manifest"),
        /** D-0130 / attestation contract v1 r3: opens the loader process session. */
        SERVER_ATTESTATION_SESSIONS("v2/server_attestations/sessions"),
        /** D-0130 / attestation contract v1 r3: signed, gzip-compressed evidence envelopes. */
        SERVER_ATTESTATIONS("v2/server_attestations"),
        BANKING_OPEN("banking/open"),
        BANKING_DEPOSIT_PREPARE("banking/deposit/prepare"),
        BANKING_WITHDRAWAL_PREPARE("banking/withdrawal/prepare"),
        BANKING_CURRENCY_DEPOSIT_PREPARE("banking/currency/deposit/prepare"),
        BANKING_CURRENCY_DEPOSIT_ALL_PREPARE("banking/currency/deposit/all/prepare"),
        BANKING_CURRENCY_WITHDRAWAL_PREPARE("banking/currency/withdrawal/prepare"),
        BANKING_CHEQUE_ISSUANCE_PREPARE("banking/cheque/issue/prepare"),
        BANKING_CHEQUE_REDEEM("banking/cheque/redeem"),
        BANKING_CHEQUE_REDEEM_STORED("banking/cheque/redeem_stored"),
        BANKING_CONFIRM("banking/confirm"),
        BANKING_CANCEL("banking/cancel"),
        CITY_FOOD_AND_WOOD_SUPPLY("cities/:city/food_and_wood_supply"),
        CITY_FOOD_SUPPLY("cities/:city/food_supply"),
        CITY_TRADE_DATA("cities/:city/trade_data"),
        /** Heartbeat contract v1.1: {@code POST /api/server_heartbeat}, signed; see server.health. */
        SERVER_HEARTBEAT("server_heartbeat"),
        NPC_CREATE("npcs"),
        NPC_UPSERT("npcs/upsert"),
        NPC_SYNC("npcs/sync"),
        NPC_HEARTBEAT("npcs/:npc_id/heartbeat"),
        NPC_INACTIVE("npcs/:npc_id/inactive"),
        NPC_DESPAWN("npcs/:npc_id/despawn"),
        NPC_DEATH("npcs/:npc_id/death"),
        NPC_STATUS("npcs/:npc_id/status"),
        NPC_DELETE("npcs/:npc_id");

        private final List<String> templateSegments;
        private final Set<String> pathParameterNames;
        private final Set<String> allowedQueryParameters;

        Endpoint(String template, String... allowedQueryParameters) {
            this.templateSegments = List.copyOf(Arrays.asList(template.split("/", -1)));
            Set<String> pathNames = new HashSet<>();
            for (String segment : templateSegments) {
                if (segment.isEmpty()) throw new IllegalArgumentException("Endpoint template contains an empty segment");
                if (segment.startsWith(":")) {
                    String name = segment.substring(1);
                    if (name.isEmpty() || !pathNames.add(name)) {
                        throw new IllegalArgumentException("Endpoint template has an invalid path parameter");
                    }
                } else if (!segment.matches("[A-Za-z0-9._~-]+")) {
                    throw new IllegalArgumentException("Endpoint template has an invalid literal segment");
                }
            }
            this.pathParameterNames = Collections.unmodifiableSet(pathNames);
            this.allowedQueryParameters = Set.copyOf(Arrays.asList(allowedQueryParameters));
        }

        public String symbolicName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String symbolicPath() {
            return "/api/" + String.join("/", templateSegments);
        }

        private List<String> templateSegments() {
            return templateSegments;
        }

        private Set<String> pathParameterNames() {
            return pathParameterNames;
        }

        private Set<String> allowedQueryParameters() {
            return allowedQueryParameters;
        }
    }
}
