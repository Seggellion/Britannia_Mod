# C08 GLFW diagnosis and retail requalification

**C08: PASS. Local release recommendation: GO for user review.**

The native failure was reproduced independently of Minecraft, Britannia and any
OpenGL context, then isolated to direct forced activation between independent
GLFW processes. Correcting the **qualification focus workflow** allowed the exact
existing **0.1.9** release candidate to complete two-client gameplay and a fresh
server/client JVM restart without a retail crash. No production code, dependency,
driver, global graphics setting or packaged byte changed. No push or deployment.

This is an additive follow-up to [C08_RESULT.md](C08_RESULT.md). Its original
BLOCKED/NO-GO result accurately records the earlier unresolved failures and remains
unchanged. This report supersedes that unresolved retail-stability disposition;
it does not erase failed attempts or claim that the underlying forced-activation
interop path has been fixed in GLFW.

## Confirmed native diagnosis

The unchanged retail `glfw.dll` is 496,128 bytes, SHA-256
`affa7e54eb0dedce4a5721c327c1a16035edbbd039cd402e08107d6d2d55eb1a`, reporting
GLFW **3.4.0** through the installed LWJGL **3.3.3** runtime. A local PE/import
analysis, without installing a disassembler, verifies the fault instruction:

```
glfw.dll + 0x101ab: 80 bc 3d 90 00 00 00 01
cmp byte ptr [rdi + rbp + 0x90], 1
```

The preceding calls resolve to `GetActiveWindow`, `GetPropW` and `GetKeyState`.
In all four unique historical crash logs, RBP is 340, the left-Shift key index,
and the fault address equals RDI + 340 + 0x90. This matches the window key-state
read in [GLFW 3.4's Win32 modifier-release polling](https://github.com/glfw/glfw/blob/3.4/src/win32_window.c#L1977-L2002).

The standalone probe creates two independent GLFW windows with `GLFW_NO_API`.
It loads the exact retail DLL, without Minecraft, NeoForge, Britannia, GeckoLib
or an OpenGL context. Both processes first completed a 180-second unattended
baseline normally. In a fresh pair, the first direct computer-use activation of
background probe A immediately reproduced the same `+0x101ab` access violation:

| Evidence | Exact observed value |
| --- | --- |
| Crashed probe A | PID 32372, elapsed 20.354757 seconds |
| A's own GLFW window pointer | `0x20825c83630` |
| Surviving probe B | PID 28968 |
| B's printed GLFW window pointer | `0x291ff2370b0` |
| A's faulting RDI | **`0x291ff2370b0`**, exactly B's pointer |
| Address read by A | `0x291ff237294`, exactly B's pointer + 340 + 0x90 |

This proves a foreign-process window-pointer dereference under that activation
path, with no game or rendering code involved. The computer-use call reported
`failed to activate captured window`; the target JVM had crashed. The raw error,
full HotSpot crash, both printed pointers and timestamps are preserved under
[diagnostic/activation-01](evidence-c08-glfw/diagnostic/activation-01).

Microsoft documents that [GetActiveWindow uses the calling thread's message queue](https://learn.microsoft.com/en-us/windows/win32/api/winuser/nf-winuser-getactivewindow)
and that [attached input threads share focus and keyboard state](https://learn.microsoft.com/en-us/windows/win32/api/winuser/nf-winuser-attachthreadinput).
Shared input queues therefore explain the observed foreign pointer, but the
helper's internal implementation was **not inspected**. That mechanism is an
inference; the exact cross-process pointer match is directly measured.

## Smallest correction: qualification workflow

Before activating another GLFW client, activate and observe a disposable,
separate **non-GLFW Swing window**, then activate and observe the intended client.
All external input still uses the supported computer-use skill. The neutral
window neither inspects nor controls another process. No custom Win32 input
helper, patched DLL, replacement dependency or graphics setting is introduced.

A fresh probe pair completed the full 180 seconds with repeated bridge → A and
bridge → B transitions, real `focused=1` observations in both logs, normal exits
and no crash. Two activations of each probe were recorded. A separate Alt+Tab /
Alt+Escape attempt also ended normally but never established focus in probe A;
it is retained as **inconclusive**, not counted as the effective focus control.
The failed direct-activation attempt remains a deliberate positive diagnostic
reproduction, separate from the subsequently successful retail qualification.

The retail rerun records **10 verified neutral-to-client transitions**. This
corrects the demonstrated test-environment trigger while retaining the original
native library and graphics configuration. Direct forced GLFW-to-GLFW activation
remains a known interop limitation; this report makes no universal stability claim
for other automation tools or input-queue arrangements.

## Fresh actual retail qualification

The new marked profile is `run/cannon-c08-retail-glfw`, isolated to loopback.
It uses the actual retail `forgeclient` / `forgeserver` launch targets, installed
public runtime libraries, and the exact completed ordinary C08 save. All **48**
imported source-save files remain unchanged. No development classpath, QA classes,
QA flags or fixture resources are loaded. Both players are ordinary **Adventure**
players under the user's previously approved qualification scope.

| Client | PID | First log → normal close, local time | Observed log span |
| --- | --- | --- | --- |
| Owner, before restart | 40852 | 11:07:50 → 11:17:52 | 602 seconds |
| Guest, before restart | 34740 | 11:09:19 → 11:17:30 | 491 seconds |
| Owner, fresh JVM | 44060 | 11:19:37 → 11:28:45 | 548 seconds |
| Guest, fresh JVM | 15420 | 11:19:37 → 11:29:05 | 568 seconds |

Both server JVMs, PIDs **56276** and **32620**, saved all dimensions and stopped
normally. All four client logs end with `Stopping!`; there are **zero retail
native crashes**, no HotSpot error files, and no GLFW-error/FATAL matches in their
launch logs. Both clients retain the same GLFW DLL hash, 260 FPS preference and
VSync as the failed final-artifact run. These are bounded observed runs, not a
promise of unlimited uptime. All 15 task-created diagnostic/retail JVMs have exited.

The independent collector validates all **102** RCON command/response rows and
11 inventory observations:

- Native anvil crafting consumes exactly **12 iron ingots** for one new component-bearing
  iron ball. The preserved older ball remains untouched by the shot.
- Unowned placement refuses without spending the exact previously crafted deed.
  The same approved setup-only op/place/deop exception places it on the disposable
  platform; operator lists are empty at both phase checkpoints. All subsequent
  interactions use ordinary permissions. Fresh profile crafting skills and raw
  iron/cotton are provisioned as test setup; no economy or permission rule changes.
- Native powder → cotton → new ball loading reserves the exact three-charge paid
  keg. Traverse **+1°**, elevation **1°**, all three paid inputs and the exact deed
  survive normal save and fresh server/client JVMs.
- Confirmed empty-hands unloading returns those exact inputs with all **three**
  charges. The same items reload without duplication or normalization.
- Native flint-and-steel firing creates **one** real projectile, spends one ball
  and cotton, increases flint wear once, and returns the exact crafted container
  with **two** charges. Logical muzzle error is **0.0 blocks**; the same projectile
  UUID's first position/drag/gravity recurrence matches independently.
- Ordinary vanilla freeze/one-step is used only for observation. Natural flight
  resumes, the projectile clears, all **40** stone target blocks remain intact,
  and both players retain 20 health. No projectile is spawned, modified or killed
  through a console command.
- Confirmed axe dismantling returns the exact paid deed once. The original older
  cannon's complete saved installation is unchanged. Native pile placement and
  empty-hands retrieval preserve the older paid ball's exact components.

All **11 unique original game PNGs** were opened and reviewed directly; see
[the follow-up pixel review](C08_GLFW_PIXEL_REVIEW.md). The two clients show coherent
barrel/carriage support and the same real first-tick projectile. Existing unrelated
missing blacksmith category thumbnails and baseline resource warnings remain
historical findings, not silently relabelled as clean resources.

## Package, preserved evidence and disposition

Work remains on `patch-19`, starting from clean
`e70b5f8e52a92d081ee021d996d5f0bb52405e07`. The accepted R1 baseline remains in
history. This follow-up adds diagnostic tools, evidence and documentation only,
plus raw-log attributes scoped to the new evidence directory.

The distributable remains **`build/libs/britannia_mod-0.1.9-all.jar`**,
**38,734,838 bytes**, SHA-256
**`8180e970adcf28f3b96ec9060ac0c12cc6874a4183cf8b0ee5236156f01edc76`**.
It embeds clean artifact source `7b84af16d748797fc1b990bd97fb27414f6e5480`,
`patch-19`, `mod.version=0.1.9`, `git.dirty=false`. The follow-up closing commit
does not rebuild or relabel it. No packaged bytes, dependency declarations,
production cannon code, C07 implementation, global policy or graphics setting
changed. Therefore the existing C08 unit, server, geometry, workload and package
checks remain applicable to the exact tested artifact; they are **not claimed as
newly rerun tests** in this diagnosis follow-up.

The original blocked report, findings, all four unique historical native crashes,
old artifacts and **2,200** sealed C08 evidence files retain their original bytes.
New evidence is separately sealed by
[evidence-manifest.json](evidence-c08-glfw/evidence-manifest.json), with native
diagnosis in [diagnosis.json](evidence-c08-glfw/diagnostic/diagnosis.json) and exact
retail checks in [retail-verification.json](evidence-c08-glfw/retail-verification.json).
The outer `patch-18` checkout is unchanged.

Final local closing-commit identity and the clean-worktree/package receipt are
recorded after commit in [delivery.json](../../build/cannon-c08-glfw/delivery.json),
without a self-referential tracked commit hash.

**C08 is unblocked for local release-candidate approval. No push, deployment or
production-server change was performed.** No dependency or global graphics change
is proposed or required for this qualification correction. Any future replacement
of GLFW or broader input/graphics behavior remains separate work to flag before
implementation, as requested.
