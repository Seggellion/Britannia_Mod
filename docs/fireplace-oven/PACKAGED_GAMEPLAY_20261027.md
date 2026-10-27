# Packaged appliance gameplay check — 2026-10-27

Packaged client startup and world entry **passed**. Human gameplay **found an oven geometry defect** (oversized body); the appliance appearance gate is reopened. The client was left running for the user's check, then saved and exited normally before preparing the compact correction. Startup is not gameplay acceptance.

## Exact artifact and launch

- Branch at launch: `patch-19`; clean local HEAD `b3823aaa129c6f4d2bf336dd0b426e62419de073`.
- Unchanged artifact: `build/libs/britannia_mod-0.1.9-all.jar`, 37,641,200 bytes.
- SHA256: `aac71c94fc13eed1692f259ac0aa5dbf1f3bca0d16ad23b99b0418028c50f03b`.
- Embedded source: `a070fae8a61aa15301777580b926f83648c46e02`, branch `patch-19`, version `0.1.9`, `git.dirty=false`, build timestamp `2026-10-27T20:38:37.024905100Z`.
- Isolated client: `run/appliance-packaged-review-20261027`; its only top-level mod JAR is a byte-identical copy of the artifact above.
- World: `saves/Appliance Packaged Review`, copied from the closed disposable dedicated confirmation fixture. The original world was not changed. Its internal historical level name remains `Appliance Corrective Boundaries`.

```powershell
.\gradlew.bat -I tools/plaster-corner/packaged-client.gradle runClient '-PalligatorClientRunDirectory=run/appliance-packaged-review-20261027' '-PapplianceQuickPlayWorld=Appliance Packaged Review' --no-configuration-cache --console=plain
```

The existing packaged-client init script clears `MOD_CLASSES`, excludes project compiled classes/resources and standalone GeckoLib/NanoHTTPD from the launch and legacy classpaths, then lets NeoForge discover the candidate in `mods/`. The log confirms discovery of the exact JAR and both bundled dependencies. This uses the pinned NeoForge SDK's `forgeclientuserdev` bootstrap, with packaged production mod bytes, rather than a separately installed retail launcher profile. Resource preparation does not rebuild or replace the qualified JAR.

The actual client rendered the copied fireplace world, joined as `Dev` at `(15.5, 108, 12.5)`, and started an `IntegratedServer`. Its automatic startup report and a real `/grabby env` command both reported the artifact hash and clean source identity above. An original Windows capture records the in-game response. Normal right-click Use replaces the earlier qualification-only F7 binding in this isolated instance.

## Human handoff

The user was asked to check appliance use, axe Confirm/Cancel/Escape, fire/smoke, oven cavity clearance and re-deeding, reporting pass or specific issues. The user reported that both ovens are about twice the intended height and requested a two-block-square body, mid-torso baking floor, dome just above head height, thicker cavity walls and equal firebox/cavity opening widths, with the chimney unchanged. See `COMPACT_OVEN_HANDOFF.md` for the correction. The later closeout saved the world and exited the client normally (exit code 0). No broad manual combination coverage, reconnect, or packaged dedicated-server gameplay is claimed by this record.

This instance has no backend configuration. Startup records missing `config/britannia_mod.properties`, failed world bootstrap with zero cached regions, and skill fetch failures. Consequently it cannot qualify live backend accounts, current house-service ownership, or external protection/rank plugins. The client remains playable, but those diagnostics are retained as limits. Animation/model/resource warnings also appear; no claim of an error-free overall startup log is made.

This new launch supersedes only the earlier handoff's statement that packaged client execution had not been attempted. Earlier unit, GameTest, dedicated-server, lifecycle and development-runtime native results retain their original scope. Release version and artifact bytes remain unchanged. No push, production deployment, live-world modification or source change occurred.

Evidence: [runtime identity](evidence/confirmation-permissions/packaged-gameplay/runtime-identity.txt), [original in-game capture](evidence/confirmation-permissions/packaged-gameplay/01-packaged-identity.jpg), and [machine-readable session record](evidence/confirmation-permissions/packaged-gameplay/session.json). The active launch log is `build-confirmation-packaged-gameplay.log`; committed evidence contains a lossless gzip startup snapshot (`startup-log-snapshot.txt.gz`) rather than a hash attributed to the still-growing log. The identity excerpt normalizes text whitespace; the gzip preserves the original log bytes across Git line-ending conversion.
