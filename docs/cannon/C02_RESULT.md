# Cannon C02 result

Status: PASS for C02 economy/material/model scope. Authoritative decisions:
[C02_DECISIONS.md](C02_DECISIONS.md). Owner stage review gates C03.
Accepted predecessor: C01. Target remains existing patch-19, baseline
`624a49d61769c04a61c037ce319a5abc14205dfc`, mod 0.1.9. All changes are local and
uncommitted; no branch switch, merge, remote mutation or deployment.

## Implemented scope

- Existing blacksmith service and screen: iron-only cannonballs, stack limit one,
  capacity checked before charging, existing skill/quality/session conventions.
  Ammunition workflow exposes ball, deed and existing metal keg. Six icon buttons
  adapt to narrow GUI widths. No new smithing implementation.
- One added deed catalogue recipe; the existing 204 entries remain identical.
  No production deed placement before C03.
- Four-charge powder-keg state stores the actual paid container. A vanilla-grid
  special recipe consumes one of each approved input. Pure charge/remainder
  planning preserves components and rejects malformed state. No firing or load
  interaction is introduced.
- Original three-dimensional ball and iron-keg models, editable sources and
  deterministic assets, plus saltpeter icon/deposit assets. C01 assets unchanged.
- Saltpeter reuses the wild-resource registry, scheduler, saved nodes, protection,
  replenishment and harvest event. Cave proximity uses loaded-only section queries.
  Ash keeps existing lava rules and gains a bounded underground candidate path.
- Earned charcoal uses the existing appliance controller, empty-hand control,
  inventory delivery and recovery journal. Old saves default to zero residue.
  Burning time, active fuel capacity, migration refunds and heat curves remain.
- Existing cotton identity/crop is reused; no arbitrary per-shot quantity or new
  cotton recipe. See [the player recipe guide](../../content/cannon/ammunition/README.md).

## Verification

| Check | Status |
|---|---|
| Existing catalogue recipes unchanged | PASS: 204 original recipe objects equal HEAD |
| Deterministic item assets | PASS: 13 outputs, sphere bounded inside 1.8-unit bore |
| Compile and scoped units | PASS: 178 tests across 32 classes, zero failures/errors/skips; `build-cannon-c02-focused-final.log` |
| New/changed resource validation | PASS: zero errors/warnings in final C02 scope; `build-cannon-c02-resources.log` |
| Dedicated recipe/inventory/resource/charcoal checks | PASS: all eight required GameTests, normal save/exit; `build-cannon-c02-gametest.log`, fresh `run/cannon-c02-gametest-v2` |
| Native GUI/item/material pixels | PASS in C02 scope: five original frames reviewed; item/ground ball, six-button workflow, iron/copper recipe visibility, cave-wall saltpeter and existing lava ash. Legacy shield/armor icons remain outside this acceptance scope. |
| Native saved keg reload | PASS: actual inventory retained 3/4 charges and exact named container; unobstructed sixth image reviewed after normal save/restart |
| Local package/version/QA exclusions | PASS: all/thin jars exclude QA classes and both cannon fixture namespaces; all jar contains exact C02 runtime resources/classes, unchanged C01 art, bundled dependencies and embedded 0.1.9 / patch-19 / dirty=true metadata |

[The verification receipt](evidence-c02/verification.json) records 178 passing
units (32 classes, no skips), eight passing required dedicated tests, six original
native frames, source hashes, log receipts, prior failed-attempt identities and
the package identity. [Pixel review](evidence-c02/PIXEL_REVIEW.md) records the exact
visual scope and inherited icon limitations. The local all-jar SHA-256 is
`5dacac68b757d523f65fed5e147b7d54dcdef699762ba8f9016a9c050a4fb0aa`.
It passed the existing gate only with the explicit dirty-development exception;
it is **not a release candidate**, and nothing was deployed.

## Reproduction

Use process-local JDK 21 and the actual patch-19 worktree. Preserve failed logs
and fixtures. Never rebuild classes/resources underneath a live client/server.

```powershell
python -B tools/cannon/build_c02_assets.py --check
.\gradlew.bat compileJava processResources test --tests 'com.seggellion.britannia_mod.skill.crafting.*' --tests 'com.seggellion.britannia_mod.appliance.*' --tests 'com.seggellion.britannia_mod.wildresource.*' --tests 'com.seggellion.britannia_mod.cannon.*' --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat runGameTestServer -PgameTestNamespaces=britannia_cannon_c02 -PgameTestRunDirectory=run/cannon-c02-gametest-v2 -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
python -B tools/cannon/prepare_c02_fixture.py --run-name cannon-c02-native-v2
.\gradlew.bat runClient -PcannonEconomyPreview=true -PalligatorClientRunDirectory=run/cannon-c02-native-v2 '-PapplianceQuickPlayWorld=Appliance Cannon C02' -x compileJava -x processResources --no-daemon --no-configuration-cache --console=plain
.\gradlew.bat jar jarJar verifyDeployableJar -PallowDirty -x compileJava --no-daemon --no-configuration-cache --console=plain
python -B tools/cannon/collect_c02_evidence.py
```

Native acquisition uses an unpublished marked clone of the already closed
appliance fixture. No external-service credentials are allowed by the QA driver.
Only after its normal save/exit, set its marker `reload` true and repeat the same
client command to verify saved powder/container data. Use a fresh run name if a
report already exists; do not overwrite failures. This is development-client
qualification and a dirty local package, not retail-JAR or release acceptance.
The restart profile set `tutorialStep:none` in its local options file so the
item model review was unobstructed; the original gallery captures retain toasts.

## Remaining stage boundaries

C03 owns deed placement/clearance/ownership and requires C02 stage review. C04
owns actual inventory commitment of powder/cotton/ball, cotton amount, incomplete
loads, unloading, controls and ignition. C05–C08 remain separate reviewed gates.
No new damage, PvP, tree conversion, cannonball pile or unrelated project work.

## Attempts, risks and rollback

The first compile found a QA-only Minecraft NBT parsing overload mismatch; it was
corrected and the full scoped build/178 units passed. Initial item resources had
156 display/coplanar-face warnings. Shared coordinate boundaries, nonoverlapping
keg sections and all display slots corrected those; final scoped validation has
zero warnings. Preserve the original attempt logs rather than rewriting them.
Only QA gallery code and model resources changed after the passing unit run;
final compile/resource preparation and actual native review cover those changes.
The first dedicated attempt passed six of eight cases. Its grid fixture used the
client-only menu constructor (no server recipe recomputation), and its appliance
fixture omitted the established open-sky annotation. Correcting those QA setups
produced eight passes, retaining exact ingredient/container and teardown assertions;
no production placement or crafting policy was weakened. The failed log is
preserved as `build-cannon-c02-gametest-first.log`.
The first native gallery correctly refused ash on its artificial smooth-stone
support; its lava query also required the complete 20-block loaded neighborhood.
The marked QA copy now supplies natural stone and explicitly loads that query's
chunks. Production support/proximity/loading policies are unchanged. The failed
zero-frame report and original run remain preserved; accepted acquisition uses
fresh `run/cannon-c02-native-v2`.

The broader resource backlog and unrelated deprecation/unchecked Java warnings
are inherited; this is not a global asset or C08 release gate. World scans remain
bounded and loaded-only. Charcoal claims use existing normal-operation delivery
and recovery guarantees; this does not add cross-file hard-crash atomicity.
Two existing smithing icons (bronze shield and platemail tunic) still show missing
thumbnails in the native UI. Their model bytes equal HEAD; C02 new/changed assets
validate and render correctly. They are explicitly retained in the pixel record.

Rollback is scoped to C02 additions and reviewed C02 hunks, preserving accepted
C01 work. Preserve saves containing the new item/block IDs and saved charcoal
before running an older jar; older code does not recognize those additions.
No production save was opened and no package was deployed.
