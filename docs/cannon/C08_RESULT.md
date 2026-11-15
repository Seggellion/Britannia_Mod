# Cannon C08 final integration and local release qualification

**Status: BLOCKED. Release recommendation: NO-GO.**

The integrated cannon gameplay, conservation, protection, geometry, regression,
normal-restart and package-content checks passed. The actual final retail JAR also
completed the paid gameplay loop on preserved retries. However, **two final-JAR
owner JVMs crashed in native `glfw.dll+0x101ab`**: one before connecting and one
after fresh-JVM reconnection. Successful retries cannot satisfy a crash-free
retail qualification gate. The cause remains unresolved; this is an observed
runtime/qualification-environment failure, not a demonstrated cannon-code cause.

Work stops at C08. **No push, deployment, version change, production-server change,
or subsequent milestone is authorized or performed.**

## Baseline, implementation and Git

Target: the registered `patch-19` worktree at
`C:/projects/britannia/mod/Britannia_Mod/tmp/medallion-patch19-port`, version **0.1.9**.
Initial clean HEAD `ee0709a09b817ec5b5750e00d605a7e1652ae453` is preserved in history.
The complete project playbook and C01–C07/C01-R1 reports were read before mutation.
[C08_PREFLIGHT.md](C08_PREFLIGHT.md) records boundaries and the user's explicit
approval to qualify normal **Adventure** gameplay, because the existing production
housing policy converts ordinary Survival players to Adventure each tick.

Artifact-source commit: **`7b84af16d748797fc1b990bd97fb27414f6e5480`**, built with a
clean working tree. The sole production Java correction displays the cannon
deed's already enforced **32 Oak Planks and Carpentry 65** in the existing
blacksmithing detail panel. It reads the registered recipe, reuses existing
wording, and changes no cost, skill, probability, payment, permission or recovery
rule. The shared language file remains byte-identical to its accepted baseline.
The correction was verified in the final packaged client's ordinary UI.

Development-only additions provide three C08 server cases and an opt-in full
48-combination gallery, preserving the default R1 fixture behavior. The new
namespace is explicitly excluded from both JARs. Isolated retail launch and
independent collection tools preserve original failures and receipts. The
closeout adds evidence/documentation and profile/collection tooling only; it
does not change packaged runtime bytes. In particular, the options helper now
includes Minecraft's observed options data version so first-run migration retains
the requested test bindings. The actual run set those preferences in normal UI.

The final local delivery HEAD and clean-worktree receipt are recorded after the
closeout commit in [delivery.json](../../build/cannon-c08/delivery.json), avoiding
a self-referential tracked commit hash. The outer `patch-18` worktree remains at
`92d2da37b059f6170cc6329333ffaaa4c7977f58`, with its original 13 untracked entries
and no tracked edits. No historical milestone report or evidence was rewritten.

## Milestone traceability and gameplay

| Scope | Fresh C08 verification and disposition |
| --- | --- |
| C01 art/controller | The accepted controller/member architecture, textures and footprint are unchanged. Fresh native views and actual packaged placement/rendering pass. |
| C01-R1 correction | Independent runtime vertex measurement confirms barrel axis 20 and wheel top 19.9800017502222 model units: gap 0.0199982497778 units. All 48 cardinal/elevation/view combinations and four traverse/combined poses pass fresh pixel review. |
| C02 economy/acquisition | Original economy cases pass, including tracked cave-wall saltpeter harvest, earned appliance charcoal, native smithing and exact reusable powder containers. Related farming/cotton, oven/fireplace and material/protection cases pass. Registered ash/lava rules, cotton identity, recipes and all asset/data payloads are unchanged. |
| C03 placement/ownership | All cardinal placement, support/clearance/refusal, exact deed, house transfer, protected recovery and chunk cases pass. Final retail ordinary unowned-ground placement refuses without spending; the approved setup-only admin exception places the actual crafted deed. The owner is immediately de-opped. Confirmed empty dismantling later returns that exact deed once. |
| C04 loading/aim | Ordered powder → one cotton → one iron ball, invalid-order/metal/capacity cases, exact unload, Creative credit, owner changes and obstruction/tick/epoch limits pass. Actual packaged unload returns all three exact inputs and four charges; the same inputs are reloaded, saved and restored. Native menus/poses cover the approved ±8° / 0–30° bounds. |
| C05 projectiles | Swept thin-wall/high-speed collision, nearest resolution, zero entity damage/knockback, cancellation/reentrancy, borders, unloaded flight, serialization and bounded lifetime/range cases pass. Eight native paid gallery/tree shots match both clients' server UUIDs. The final packaged paid shot admits exactly one real projectile with correct muzzle/first-tick state and no target damage. |
| C06 trees | All 24 original cases and new actual generated-species checks pass. Recorded oak converts in both native clients; unknown wood, protected trees and full inventory remain intact. Natural provenance, isolation/protection, ambiguity and loaded-only bounds are unchanged. Modded/managed-fruit trees remain deliberately unsupported and are tested as exclusions. |
| C07 piles | Original conservation, capacity, Creative/mixed-credit, claim, support-loss, queue/replay and concurrency cases pass with all 41 protected source/assets unchanged. Fresh two-client native stages and queued-recovery restart pass. The packaged JAR also places/retrieves the preserved older exact paid ball on ordinary open ground. |
| C08 integration | New crafted-receipt end-to-end, seven generated species, eight-cannon/64-shot workload, related systems, package payload and native/restart gates pass. **Retail stability is BLOCKED**, despite completed retail gameplay on retries. |

The new end-to-end server case uses actual existing smithing/crafting services:
64 iron + 32 oak planks for the deed, 25 iron for the keg, 12 iron for one ball,
then one saltpeter + one charcoal + one sulphurous ash + that exact keg for four
charges. It pays one cotton/ball, fires, converts a recorded oak to 19 existing
kindling, returns the exact three-charge container and reclaims the exact crafted
deed without replay payment. Existing skill/session/quality/failure conventions
are preserved. Iron balls remain stack limit **one**; piles contain 1–4 separate
exact items and never automatically load a cannon.

Seven genuinely generated, recorded bounded vanilla variants converted with exact
yields: oak **19**, spruce **19**, birch **20**, jungle **25**, acacia **30**, dark oak
**67** and cherry **45**. A seed-624 cherry had 281 leaves, exceeding the unchanged
256-leaf cap. Additional oversized variants had 337/343 leaves. All stayed intact
and yielded zero; a bounded seed-2 cherry qualified. Species support does not mean
every variant qualifies. Bounds remain 64 wood, 256 leaves, radius 8 and height 24.

## Automated results and failed attempts

| Verification | Result |
| --- | --- |
| Complete JUnit baseline, final restored run | **4,775 passed, 23 unchanged skips, 4,798 total, 605 classes; zero failures/errors** |
| Fresh final cannon GameTest invocation | **All 105 required cases passed**: all 102 accepted cases plus three C08 cases |
| Original separate C01 art namespace | **1 required case passed**, with its original opt-in preview flag; all-facing pose serialization and late tracking. Thus 106 distinct cannon cases are covered across these two invocations. |
| Broad related-system invocation | 1,504 completed: **1,503 passed**, sole failure in the new cherry fixture's incorrect bounded-seed assumption. All **1,501 pre-existing related cases passed**. The corrected C08 case passes in the final 105-case run; this is not claimed as one wholly green 1,504-case invocation. |
| Existing appliance/grain lifecycle | **3 write + 3 fresh-JVM read observations passed**, using actual saved Anvil/SavedData |
| Qualification helper tests | **17 passed**, one existing platform/symlink-capability skip |
| Active resource scope | **Zero errors/warnings**, 14,219 unrelated baseline findings outside scope |
| Authored resource/geometry checks | R1 assets, C04 collision source and C07 pile resources pass unchanged |
| Packaging/content validation | `jar jarJar verifyDeployableJar artifactIdentity` passes; independent payload and compiled-byte comparisons pass |

Original JUnit XMLs, skip identities and raw run logs are under
[evidence-c08](evidence-c08/). No assertion or historical hash was weakened.
[C08_FINDINGS.md](C08_FINDINGS.md) classifies all failed attempts separately:
missing new empty structure; two language keys rejected by the unchanged C07
preservation test and then removed; a new offhand-blind yield counter corrected
after saved NBT proved 64+3 delivery; open-sky workload setup corrected to use
actual nearby stone targets; and the oversized cherry assumption above.

Retail setup failures remain visible too: an initial launcher filename mismatch,
a duplicate option, expired smithing sessions, fresh-options migration and a
Guest Quick Play attempt one second before the restarted listener was ready.
Normal Direct Connection subsequently succeeded. Expected probability-based
smithing failures consumed their prescribed inputs; expired sessions preserved
them. These are distinct from the native JVM crashes and from gameplay defects.

## Fresh native views, multiplayer and restart

Three fresh dedicated runs each used independent Dev and ApplianceGuest JVMs:

| Run | Completed stages | Original frames | Fresh-JVM restart |
| --- | ---: | ---: | --- |
| `appliance-dedicated-cannon-c01-r1-c08` | **72**: 52 gallery + 20 ordered-load/aim/fire | **124** | Four cardinal cannons, exact paid deeds, final aim/load identities retained |
| `appliance-dedicated-cannon-c06-c08` | **20**, four real paid shots | **24** | Empty load, exact deed and 61 standing tree members retained |
| `appliance-dedicated-cannon-c07-c08` | **20** | **41** | Four exact owner-targeted owed balls delivered once, debt 4 → 0; separate two-ball pile unchanged |

All **189** native originals were inspected. Dev supplies the complete required
front/side/top/isometric × 0/15/30° × four-facing matrix; Guest's supplemental
gallery camera is independently isometric. Fresh views show the lower cheek
silhouette, supported trunnions, centered bore, clear breech channel and no visible
terrain/carriage clipping. Geometric numbers alone were not used as visual proof.
Independent 104 socket comparisons per client give maximum error
**0.000003902613 blocks**; recorded server trajectory recurrence error is **zero**.
Both clients observe the same four gallery and four tree shot UUIDs. The final
gallery includes an actual unauthorized guest firing race. Loading/Creative and
other adversarial accounting are also exercised in dedicated server cases.

[C08_PIXEL_REVIEW.md](C08_PIXEL_REVIEW.md) links every reviewed original and
records background/lighting/framing limits. Raw client reports remain
`ACQUIRED_PENDING_PIXEL_REVIEW`; this separate review does not rewrite them.
The 13 final-package game captures bring the distinct final reviewed total to
**202**, excluding additional preserved earlier retail/control attempts.

## Bounded performance observations

The final dedicated workload fires **64 paid shots** in eight waves from eight
cannons, reaching **eight simultaneous projectiles** against stone 24 blocks away.
All 64 resolve at the declared targets; **zero remain** after settling. Production
adds **zero forced chunks**, idle roots emit **zero repeated updates**, and active
roots emit 128 updates. Eight embedded ordinary owners actually track their roots;
18 batches in the broad run and 16 in the final run were acknowledged from actual
outbound chunk packets. This measures server update behavior, not Internet bandwidth.

| Final complete-level window | Samples | Median ms | p95 ms | Max ms |
| --- | ---: | ---: | ---: | ---: |
| Idle | 100 | 1.6766 | 2.9627 | 36.3179 |
| Active | 400 | 1.7239 | 23.8671 | 44.2961 |
| Eight load/fire transactions per wave | 8 | 22.8520 | 30.4316 | 30.4316 |

Explicit fixture setup holds 96 chunks; no production ticket is added. Heap is
674,913,520 bytes after setup and 1,157,152,328 at report, without forced GC. This
is an observation, not allocation/leak proof. No cannon-specific time/memory
threshold is established, so no invented passing threshold, capacity or native FPS
claim is made. Existing operation/entity/tree bounds remain asserted. Broader-run
setup/overload warnings and a 400.3264-ms active maximum remain in its separate
raw evidence; the final distributions above do not replace those observations.

## Actual distributable and retail gameplay

Deployable **review candidate**, not an approved release:
[britannia_mod-0.1.9-all.jar](../../build/libs/britannia_mod-0.1.9-all.jar)

- **38,734,838 bytes**.
- **SHA-256 `8180e970adcf28f3b96ec9060ac0c12cc6874a4183cf8b0ee5236156f01edc76`**.
- Embedded `mod.version=0.1.9`, `git.branch=patch-19`,
  `git.head=7b84af16d748797fc1b990bd97fb27414f6e5480`, `git.dirty=false`.
- Preserved bundled GeckoLib **4.6.6** and NanoHTTPD **2.2.0** bytes/configuration.
- **8,137 asset/data entries and all 69 cannon classes identical to accepted R1**.
  Across production compiled classes, 3,091 are unchanged; only the verified
  blacksmith screen differs. Its packaged bytes equal the tested compiled bytes.
  The only other changed JAR payload is build metadata. Required models, atlas,
  blockstates, powder recipe and collision source exist; firing uses the existing
  vanilla sound event. Both artifacts exclude QA classes and fixture resources.

The thin, nondeployable companion is 38,163,200 bytes, SHA-256
`4e841e0fc732424e4e12ccc22762e4b764c65c5270aba3a0b02fe6a34451f2ce`.
[packages.json](evidence-c08/packages.json) and original build log record both.

`run/cannon-c08-retail-qualified` uses copied public runtime libraries/assets,
retail **forgeserver/forgeclient** launch targets, loopback-only offline test
identities C08Owner/C08Guest, and only this all.jar in each fresh mods directory.
No development classpath, QA flag/class, fixture resource, normal launcher profile,
production world or service credential is used. Only the normally closed ordinary
R1 retail test save is imported for existing-save compatibility; its source is
unchanged. Native fixture worlds are never imported into retail.

The actual packaged ordinary Adventure owner successfully crafts the deed/keg/ball
and registered powder, places the paid deed using the approved setup exception,
loads/aims, confirms exact unload, reloads the same inputs, survives a normal server
save/fresh-JVM restart, and fires. Exactly one real ball appears at the visible
muzzle. Vanilla tick freeze/one-step is used only for inspection; actual motion
matches the approved recurrence and then resumes naturally. All 40 stone targets
remain intact and no projectile remains. The exact three-charge crafted container
returns, flint wear increments once, and confirmed dismantling with the existing
Two Handed Axe returns the exact deed once. The preserved older paid ball also
round-trips through a real packaged pile unchanged. Older inventory and the
original cannon are retained. Console raw-material/skill/platform/camera/tool setup
is disclosed; no natural skill-training or manual harvesting claim is inferred.

Two independent retail clients connect before and after the normal server restart.
The verified gameplay loop spans preserved retries, **not one crash-free run**.
The final server and successful owner/observer clients close normally; the final
operator list is empty. [Retail verification](evidence-c08/retail-qualified/verification.json)
independently compares exact SNBT/NBT receipts and projectile observations.

## Blocker, limits and release decision

Final-JAR owner launch **01 / PID 22952** fails after about 91 seconds before
connection. Launch **03 / PID 46136** fails after about 193.6 seconds, after
reconnection and before firing. Both report native `glfw.dll+0x101ab` on the render
thread, with `JNI.invokeV(J)V` / `Minecraft.runTick` frames. Both use the standard
260-FPS/VSync setting. Earlier accepted-R1 retail attempts also crashed at the
same native offset with 30 FPS and a different Java calling path. A bounded
NeoForge-only empty-mods control ran about nine minutes without reproducing it;
that is **inconclusive**, not proof of an external cause. The failure also occurring
at 260 FPS disproves the initial FPS-specific hypothesis. Full `hs_err`, options,
launch identities and successful retries remain preserved.

No safe production correction has been identified. C08 authorization §9 requires
separate approval before expanding into global graphics/native dependencies or
substantial architecture. The concrete next work is a matching-runtime controlled
reproduction and native-call investigation, followed by the smallest demonstrated
correction and a fresh retail qualification. Speculative dependency upgrades,
graphics changes or hiding the failed attempts are not performed.

Other retained limits: four historical unused alias models have BOM findings in
the broad substring scan; unrelated equipment/crop model warnings remain; active
cannon assets validate cleanly and all resource bytes match R1. External service
credentials are absent, so these tests do not assert production Rails/house-service
availability or persistence. Normal saves/restarts do not establish abrupt
power-loss atomicity. Performance observations do not establish server capacity.

**NO-GO for separately authorized release.** All completed feature and conservation
checks remain reviewable, but mandatory final retail stability failed. Historical
3,090 file hashes, both original R1 artifacts and all 41 C07 protected files remain
unchanged. [evidence-manifest.json](evidence-c08/evidence-manifest.json) seals copied
receipts, original images and raw failures without newline normalization. The
raw `.log` archive alone is exempt from style whitespace checking so captured
trailing spaces remain intact; the first flagged check is preserved as evidence.
All source-code style checks remain enabled. The
delivery receipt verifies staged/index bytes and final local Git/package identity.

## Reproduction

Use Java 21 process-locally, retain 0.1.9, choose fresh marked directories, and keep
classes/resources frozen while native JVMs run. Do not use `clean`, overwrite an
attempt or package with `allowDirty`.

```powershell
.\gradlew.bat test runGameTestServer '-PgameTestNamespaces=britannia_cannon_c08,britannia_cannon_c01_r1,britannia_cannon_c07,britannia_cannon_c06,britannia_cannon_c05,britannia_cannon_c04,britannia_cannon_c03,britannia_cannon_c02' -PgameTestRunDirectory=run/cannon-c08-review --no-daemon --no-configuration-cache --console=plain
```

Native commands and preparations are recorded in the C01-R1/C06/C07 reports and
C08 logs; the full C08 gallery is selected only by `c08_full_gallery: true` in its
fresh disposable R1 marker. Run existing lifecycle namespaces with `write`, then
`read` in the same fresh disposable directory. Build from a clean source commit:

```powershell
.\gradlew.bat jar jarJar verifyDeployableJar artifactIdentity -x compileJava --no-daemon --no-configuration-cache --console=plain
python tools/cannon/retail_c08.py prepare --profile cannon-c08-retail-review
```

Wait for retail listener readiness before connecting clients; preserve first-run
onboarding and ordinary Controls preferences. The exact retail collector validates
the archived C08 run's fixed observed receipts; it is not a generic gameplay bot.
No browser was used. All browser testing, if later required, remains Chrome-only.
