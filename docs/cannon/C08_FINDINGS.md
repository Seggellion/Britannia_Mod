# C08 findings and attempts

This is an incremental qualification record. It does not declare C08 complete.
The final disposition belongs in `C08_RESULT.md`.

## Confirmed in-scope defect: deed requirements missing from the screen

The retail 0.1.9 JAR's ordinary ammunition workflow displayed the cannon deed's
64 iron and Blacksmithy 65 but omitted its 32 board and Carpentry 65 requirements.
Both requirements were already enforced by the server. The recipe also correctly
disappeared from the carousel until all required materials were available.
The original game capture is
`evidence-c08/retail-restart-first/C08Owner/screenshots/2026-11-15_08.02.27.png`.

The correction adds two detail lines only for the cannon deed, reading the actual
registered ingredient item/count and Carpentry requirement. It reuses the existing
material wording and the detail panel's existing plain-text style. No recipe,
success probability, consumption, skill, registry, placement or recovery rule changes.
Fresh native review of the corrected screen is required before closing this finding.

An initial implementation added two language keys. The unchanged C01-R1 preservation
test correctly failed because the shared language file is one of C07's 41 protected
files. The second unit attempt retains **4,774 passes, 1 failure, 23 existing skips**.
The language file was restored byte-for-byte; all 41 protected hashes now match.
No test or historical hash was changed to accommodate the correction.

The next complete unit run restored the baseline: **4,775 passed, 23 unchanged
skips, 605 classes**. Original XML files are in `evidence-c08/unit-third-passed`.

## Native runtime failures under investigation

Two isolated retail client JVMs crashed in native `glfw.dll+0x101ab`, with the
Java stack at `RenderSystem.limitDisplayFPS`, while configured at 30 FPS:

- Owner PID 62064, before any cannon was placed in this fresh world.
- Observer PID 31016, after reconnecting to the normally saved world.

Original launch and `hs_err` logs are retained under the retail attempt evidence.
There is no demonstrated root cause yet. The owner and observer retries using the
ordinary VSync/maximum-FPS options both remained connected until normal shutdown;
this is a bounded observation, not proof of a fix. A separate NeoForge-only control
with an empty mods directory is prepared by `tools/cannon/retail_c08.py control`.
That control is diagnostic only and cannot satisfy cannon gameplay acceptance.
No native dependency or global launcher/graphics setting is changed.

The NeoForge-only control ran for approximately nine minutes at the observed
30-FPS setting, with only Minecraft/NeoForge in its mod list, then closed and saved
normally. It did not reproduce the crash during that bounded observation. This is
inconclusive about root cause, rather than proof that the native crash is external
to the packaged mod. Its original logs, empty-mod marker and F3 game frame remain
under `evidence-c08/glfw-control-first`.

## Qualification setup failures, preserved separately

- The first retail client launcher used a vanilla JAR filename that did not match
  NeoForge's installed ignore list, causing a duplicate `minecraft` module. The
  launcher now preserves the installed manifest's expected filename.
- One owner retry appended an already present VSync option and was rejected for a
  duplicate option key. Subsequent option edits parse keys before updating them.
- The first new C08 server attempt failed before running cases because its new
  namespace lacked the generated empty structure. It was added to the existing
  structure generator and explicitly excluded from distributable JARs.
- An independent measurement initially demanded nominal wheel-height equality at
  1e-9 model units. Five-decimal export rounding produces a 0.0000017502222-unit
  difference. `independent-geometry.json` retains that attempt and compares against
  the already established 0.000011-unit native-export rounding tolerance. Geometry
  and collision assertions are unchanged.
- A desktop input timeout during a deed attempt had an unknown UI outcome. The
  server inventory proved all inputs remained present. No success is claimed.

## Expected production refusals and baseline findings

The retail metal-keg attempt at Blacksmithy 100 displayed 65% success: the first
attempt failed and spent exactly 25 iron; the next spent another 25 and succeeded.
A deed attempt at the displayed 85% chance failed and spent exactly 64 iron and
32 oak planks. These use the existing approved smithing failure rules, rather than
free retries. A deliberately observed expired smithing session preserved every
ingredient. The local transcript records each provision, attempt and result.

Retail players are ordinary Adventure players, as explicitly approved after the
global Survival-to-Adventure policy was identified. Console provisioning of raw
materials, test skill values, the anvil/platform and setup-only admin placement is
disclosed; it is not a claim that a new character naturally earned those skills.
Both gameplay players were de-opped for loading, aiming, smithing and firing.

No external service credentials were configured. Existing startup warnings and
bounded failed skill fetch/persistence requests are retained in full logs. No
production Rails endpoint, account, shard, world or normal launcher was modified.

The broad substring resource scan found four historical BOM-bearing alias models:
heavy/light cannonball and heavy/light ship cannon. They are not the active cannon
assets. The narrower active-asset validation has zero errors/warnings; the broad
failed report remains available. Unrelated existing smithing equipment icons also
show missing-model thumbnails. Active cannon ball, keg and deed icons rendered.

The qualification-helper tests passed 17 cases, with their existing platform skip
for symlink creation when the OS does not grant that capability. No Windows
security setting or symlink privilege was changed to make it pass.

## Third server attempt: new-fixture corrections

The **102 existing cannon cases passed**, as did the new complete crafted-receipt
case: exact 64 iron/32 oak-plank deed, 25-iron actual keg, 12-iron actual ball,
registered powder crafting, paid loading, four actual one-degree aim actions,
one paid shot, recorded-oak conversion to 19 kindling, exact three-charge container
return, and exact crafted deed recovery without replay payout.

Two newly added cases failed. The evidence remains in
`evidence-c08/integration-third-failed`:

- Dark oak delivered exactly **67** kindling: **64 in main inventory plus three
  in the approved offhand destination**. The new counter incorrectly inspected
  only the main inventory. The saved original player NBT proves delivery; the
  corrected assertion counts the whole approved inventory, including offhand.
- The first performance fixture fired into open sky and incorrectly expected all
  shots to resolve before the next 50-tick wave, although the approved active
  lifetime is 200 ticks and no nearby target had been provided. The corrected
  workload defines stone impact targets 24 blocks away inside its explicitly
  prepared corridor. It retains exact eight-projectile admission, 64 paid shots,
  actual target-collision and complete cleanup assertions, records every flight,
  and introduces no production lifetime or tick-time threshold.

The failed performance attempt measured 100 idle and 50 active level ticks, with
actual emitted chunk batches and root updates observed. Its incomplete workload
is not presented as successful performance qualification. Setup/overload warnings
remain in the broad logs, distinct from the measured steady windows.

## Broader regression and cherry-variant diagnosis

The broad dedicated run completed 1,504 cases: 1,503 passed, with its sole failure
in the newly added species fixture. All 1,501 pre-existing related-system cases
passed, including normal milling, dough-rest/baking timers, housing, farming,
smithing, item recovery and actual chunk eviction/reload. The crafted-receipt
and corrected eight-cannon/64-shot cases also passed.

The new species fixture had incorrectly called its seed-624 cherry bounded.
The diagnostic rerun measured **17 wood and 281 leaves**, exceeding the unchanged
256-leaf cap. Seeds 0 and 1 likewise exceeded that cap (337 and 343 leaves).
All three remained intact after an actual impact request and delivered no kindling.
Seed 2 produced a recorded 152-member cherry and converted to exactly 45 kindling.
The fixture now records those conservative refusals, then requires an eligible
generated variant for each of the seven already supported vanilla species.
It fails immediately if a bounded otherwise-supported tree lacks provenance.
The original failing log is preserved under `evidence-c08/broader-first`.
No production provenance, size limit, material classification or yield changed.
