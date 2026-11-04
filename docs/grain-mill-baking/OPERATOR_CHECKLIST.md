# Patch 19 migration and verification

This procedure accompanies version0.1.9. Its steps are operator guidance, not a claim that the final integration/package gate has passed. Actual execution results belong in `ACCEPTANCE.md` and `IMPLEMENTATION_STATUS.md`.

Before changing a real server, stop it normally and retain a complete world backup, including player data, region files and dimension data. Use the final provenance-verified bundled jar and matching clients. Development fixture commands/classes are excluded from the deployable jar. No external economy-service change is required.

Existing planted IDs, oven installations and ready-made breads remain in place. There is no bulk inventory conversion. The custom-soil crop with `CropId=wheat` is Britannia Wheat; its product retains `minecraft:wheat` plus that existing provenance field. Unmarked vanilla wheat remains ordinary wheat. Rice and other crops retain their previous behavior. Successful mature grain harvests yield one sheaf; established farming failures still apply.

Known legacy wheat/oat/rye flour bags without baking data count as twenty portions. A present invalid schema refuses use and retains its data. Legacy water pitchers marked `FilledWithWater=true` count as two bowl equivalents only when numeric water data is absent; numeric data always takes precedence. Empty pitcher placement remains available. Use remaining water before placing a pitcher or collecting juice. Full flour bags can stack; independently timed dough/soaking bowls/loaves and partial flour bags cannot. Full ItemStack components must accompany transfers and backups.

Mills use the existing oven-deed availability convention: this baseline has admin-issued appliance deeds, with no new NPC price or acquisition recipe. Place the2×3×3 mill inside a currently owned house on six supported cells, with all eighteen cells clear and loaded. Current administrators retain the existing appliance exception. An empty mill returns one deed through the normal axe confirmation; release, return unused input in the view screen and clear the front outlet first. World damage uses saved, exactly-once recovery. A canceled item spawn can leave a legitimate deferred recovery claim until its destination is loaded and accepts delivery.

Run these checks on a disposable copy before adopting the jar:

1. Confirm all six sheaf names and separate vanilla/custom-soil wheat. Check an existing crop failure, seeds and straw without changing skills or permission rules.
2. Tap the mill body empty-handed to inspect; use the screen or original oak lever for Fine/Coarse. Hold Use on the body: after six recognition ticks (0.3 seconds), grind ten same-grain sheaves for100 active ticks (5 nominal seconds). Release early and verify exact grain returns with zero progress. One twenty-portion bag ejects automatically at the front; a blocked outlet retains it for retry. Check coarse ten-sheaf cracked grain and coarse ten-malt grist; mixed/short/wrong-mode inputs refuse.
3. Scoop twenty times with empty bowls. After the first scoop inspect19 remaining; after the twentieth the bag is gone, with no empty sack or twenty-first portion. Move a partial bag through storage and save/restart it.
4. Hold flour in the main hand and water in the off hand, releasing Use between preparations. One water bowl returns two empty bowls. A full pitcher makes two dough balls, retains one then zero water units and refuses a third mix. It returns one flour bowl each time and retains the pitcher.
5. Leave dough or soaking barley in unloaded storage for6000 running-server game-time ticks. Move it, log out and restart without resetting its saved deadline. Shutdown adds no elapsed wall time. Low TPS increases elapsed wall time.
6. Put one ready dough in an existing oven cavity. A second loaf or barley portion refuses. Light the valid oven, remove the food with an empty main hand and reinsert it. Heat is preserved: light golden1800, ideal2400, dark3000, burned3600, severely burned4200. Only the three baked stages are edible. Extinguishing, invalid flues and unloading pause heat.
7. Prepare one barley sheaf with its water bowl, rest6000 ticks, dry1200 heated ticks and extract exactly one malt plus its original empty bowl. At1199 extraction retains the unfinished bowl. Ten finished malt items coarse-mill to one grist bag.
8. Check two authorized clients and an unauthorized player, full inventories, simultaneous operators and canceled bag delivery, re-deeding, chunk load orders and server restart. Compare exact item counts and installation UUIDs. Check existing cake/pot and legacy oven geometry on the disposable copy.
9. Compare held/dropped/in-oven loaf appearances, all five mill fills, both oak lever states, work/paused/late-tracking animation and normal day/night lighting in native Minecraft.

Ordinary players can use `/baking help`. Tooltips show grain, remaining flour/water, rest readiness, drying exposure and bread stage. Holding Use for60 ticks with the other hand empty discards one preparation bowl's contents and returns that one bowl; it does not create fertilizer or quest credit.

Partial flour, staged portions and nonempty/invalid pitchers are refused by local sale and quest-hand-in paths that would otherwise lose components. Whole valid full bags, old ready-made bread and unchanged NPC manufacture retain their previous commodity IDs. Do not strip custom data to force a refused item through a trade.

If a tooltip reports unverifiable contents or a machine journal is quarantined, preserve the original complete data and backup for inspection. Unknown schemas never imply a fresh bag, water refill, completed food or free refund. Do not delete recovery records or replace an installation UUID with a guessed identity.

Structural attacks, including Creative/admin attacks, must leave every installed member intact without break particles or cracks. Remove complete installations only through the authorized axe right-click confirmation. Food and surrounding construction remain independently usable.

If ignition refuses, use the reported cause and coordinate. Clear a genuine sky-column obstruction or return when the whole installation is loaded, then retry. A pending validation budget recovers on a later tick. A damaged or mismatched installation requires inspection of its original backup and saved journal; adding Kindling cannot repair missing members. Never delete journal rows or guess replacement UUIDs. Kindling retains the legacy `appliance_tinder` identity and existing fuel quantities.
