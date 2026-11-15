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

## Final packaged client: release-blocking native crash

Final artifact `8180e970adcf28f3b96ec9060ac0c12cc6874a4183cf8b0ee5236156f01edc76`
also crashed before connecting, in owner launch 01 / PID 22952. Its original
`hs_err_pid22952.log` reports `EXCEPTION_ACCESS_VIOLATION` at `glfw.dll+0x101ab`,
on the render thread, after approximately 91 seconds. This launch used **260 FPS
and VSync**, so the earlier 30-FPS-specific hypothesis is disproved. Its Java
frames contain `JNI.invokeV(J)V` and `Minecraft.runTick`; the earlier failures
used `JNI.invokeV(DJ)V` / `RenderSystem.limitDisplayFPS`. Identical native offsets
do not by themselves establish an identical cause. No cannon interaction or
blacksmith screen was active at this startup failure.

The complete crash, launch receipt and original options are preserved under
`evidence-c08/retail-qualified/owner-startup-crash`. Retail gameplay continues on
a separately recorded retry; success on that retry cannot erase the failed
mandatory retail-stability gate. Root cause and the smallest safe production
correction remain unidentified. Replacing native dependencies, changing global
graphics behavior or making speculative runtime patches would exceed the approved
cannon integration scope. The required next work is a separately authorized
matching-runtime control/reproduction and native-call investigation, followed by
the smallest demonstrated correction and a complete retail rerun.

The retry did verify the packaged screen correction and successfully crafted the
exact paid deed, metal keg, iron ball and four-charge powder. Confirmed native
unload returned the exact crafted container, four charges, cotton and ball;
those same items were reloaded before normal save/restart. Final results record
the subsequent firing and recovery separately.

A qualification setup issue also reset the fresh profile's use-key and sneak
preferences: its minimal options file omitted Minecraft's data-version field.
The actual test corrected both through ordinary Controls UI. The helper now
includes the observed 1.21.1 options version, 3955, for future fresh profiles.
This is an isolated profile-setup correction, not a native-crash fix or mod-version
change; the distributable remains the already sealed 0.1.9 artifact.

Final owner launch 03 / PID 46136 then reproduced `glfw.dll+0x101ab` after about
193.6 seconds, after the fresh-JVM connection and before the loaded cannon fired.
Its full Java/native frames and launch record are separately preserved in
`owner-restart-crash`. A final bounded owner retry 04 completed the paid shot,
exact first tick, natural impact, confirmed deed recovery and preserved older-ball
pile round trip, then closed normally. Both independent retail players connected
after restart. The final server saved and shut down normally with an empty op list.
The two failed final-JAR JVMs remain the reason C08 is **BLOCKED / NO-GO**.

The retail inspection uses ordinary vanilla tick freeze/one-step; the first
immediate RCON read after requesting the step still reported tick zero, so a later
separate read verifies the actual completed tick one. The real projectile was not
spawned or altered by console. Its UUID, exact first-tick recurrence, 40 intact
target blocks and natural removal are independently checked by the retail collector.
The first vanilla iron-axe provision did not persist; the actual existing registered
`two_handed_axe` successfully performed the confirmed dismantling. No global item
policy was changed and no unsupported tool behavior is claimed as a cannon defect.

## Raw evidence and Git style checking

The general development ignore rules omit `.log`/`hs_err` files, so final archival
uses explicit force-add for this evidence directory. The first staged whitespace
check then correctly flagged spaces and progress output in original captured logs.
Its complete output is preserved in `git-raw-log-whitespace-first.log`. Those
captured bytes are retained, with a `.gitattributes` whitespace exception scoped
only to C08 archived `.log` files. All source/code whitespace checks remain active;
all sealed raw bytes are independently compared against Git index objects. This
is evidence retention, not an altered test assertion, result or runtime fix.
