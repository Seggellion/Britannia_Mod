Analyze and fix seven defects found during native testing of the completed **UltimaCraft Patch 19 grain mill, malting, and baking project**.

Repository: `C:\projects\britannia\mod\Britannia_Mod\`

Read applicable `AGENTS.md`, the project playbook, implementation records, and current code. Verify the actual Patch 19 worktree and completed implementation commit before editing; the outer checkout was previously on Patch 18.

These new requirements supersede earlier instructions about click-to-start milling, manual output collection, and a mill interface consisting only of world controls.

Work from current `patch-19` on an isolated feature branch. Preserve existing work and version **0.1.9**. Complete investigation, implementation, appropriate regression checks, and final integration into **local `patch-19`**. Leave **`patch-18` untouched**. No remote push or deployment is requested.

## 1. Oven structures can be partially destroyed in Creative

Observed: I partially destroyed an oven while in Creative mode. This must not happen.

Investigate the actual Creative/admin destruction path, including client prediction, server handling, and protections for every structural member.

Required behavior:

- Ordinary left-click breaking must never remove individual structural parts of ovens, fireplaces, or grain mills, including in Creative and for administrators.
- Authorized removal remains **right-click with an axe through the existing confirmation/re-deeding interaction**.
- Cover controllers, member blocks, and installed chimney parts belonging to an appliance, including existing saved geometry versions.
- Preserve legitimate interactions with separately placed oven contents, including removing bread or barley.
- Cancel prohibited destruction early enough to prevent temporary client-side holes, break effects, or later server/client disagreement.
- Preserve exactly-once deed recovery, ownership checks, saved structure journals, fuel, and stored contents.

Do not solve this by making all surrounding blocks or ordinary oven contents unbreakable.

## 2. Flint-and-steel ignition fails for ovens and fireplaces

Observed error:

“The flue is obstructed, unloaded or awaiting validation, fuel is persevered.”

Search the actual localization text too, including the likely “fuel is preserved” wording.

Trace ignition from the clicked member through controller resolution, authorization, fuel availability, structure reconciliation, flue validation, and final ignition. Determine the exact failing predicate instead of assuming the generic message identifies the cause.

Reproduce separately with:

- A newly placed, intact fireplace.
- A newly placed, intact oven.
- Existing saved installations after reload/restart.
- An oven with and without bread/barley content.
- A genuinely obstructed flue.
- A temporarily unloaded or validation-pending installation.
- The already damaged installation, if available, distinguished from intact fixtures.

Check for regressions involving the new cooking-content block, geometry coordinates, installation identity, stale validation state, and interaction dispatch.

Fix false refusals for valid installations. Preserve genuine obstruction/unloaded-state protections and fuel conservation. Temporary validation states must recover correctly when the necessary chunks and structure are valid.

Do not bypass flue checks, force-load arbitrary chunks, silently recreate appliances, or delete saved installation data. If an installation is genuinely damaged, provide accurate recovery guidance rather than falsely reporting it as valid.

## 3. Rename “tinder” to “kindling”

This is a **wording correction only**.

Change current human-readable references throughout the Patch 19 feature: item names, tooltips, feedback, instructions, help commands, maintained documentation, and relevant test expectations. Preserve appropriate capitalization.

Keep existing persistent item IDs, translation keys where compatibility requires them, saved keys, recipes, fuel quantities, burn durations, and stack behavior. An internal legacy identifier containing `tinder` is acceptable where renaming it would affect compatibility; players should see **Kindling**.

Do not introduce a new fuel item or change fuel balance.

## 4. Add a grain-mill screen while preserving the working side lever

The existing physical switch on the mill works, looks excellent, and must remain functional.

Also add an **empty-hand right-click view screen** where players can inspect the mill and switch between **Coarse** and **Fine**.

Required behavior:

- Retain the physical lever, its appearance, and its interaction.
- Give the screen a medieval oak appearance consistent with the mill.
- Both controls modify one authoritative server-side mode.
- Changes made through either control appear correctly in the other.
- Show the current mode and useful grain/fill/status information.
- Validate reach, ownership, installation identity, and busy state on server requests.
- Opening the screen or selecting a mode must not start unattended milling.

Resolve its interaction with hold-to-mill deliberately:

- A short empty-hand click on the mill body opens the screen.
- Holding right-click on the body engages milling instead of opening the screen.
- Directly clicking the physical lever retains its distinct toggle action.
- Use a short, documented tap-versus-hold recognition threshold if needed. The actual milling work still requires five seconds of active holding.
- Do not open the screen immediately on mouse-down and thereby swallow every attempted milling hold.

Update instructions so this distinction is discoverable.

## 5. Remove grain-mill destruction particles and immediate breaking

Observed: attempting to destroy the mill as an administrator produces breaking particles. There should be no ordinary mining/destroy interaction.

Make ordinary attack/break attempts produce **no block-damage particles, cracking overlay, destruction animation, or structural removal**. Cover Creative/admin and Survival, every member, and all facings.

Preserve normal milling effects and legitimate axe right-click confirmation effects. Scope suppression to protected structural parts; do not disable particles globally.

Verify this through native client interaction, not only a server-side cancellation test.

## 6. Milling requires holding right-click

Replace the current delayed autonomous job with **hold-to-operate milling**.

Required contract:

- The player must actively hold right-click on the mill to perform milling.
- A valid batch requires **100 eligible server ticks / five nominal seconds of active milling**.
- The mechanical model animates only while a valid player is actively milling.
- Grinding sound, if present, follows the same active state.
- A quick click must not start a job that finishes unattended.
- Releasing before completion immediately stops animation/sound and cancels that incomplete attempt, resetting its milling progress without consuming or duplicating ingredients.
- Closing/opening a screen, losing focus, changing the relevant hand/item, moving out of reach, changing dimension, disconnecting, dying, or losing authorization must terminate the session appropriately.
- Unload/restart must not resume a stale player-held session automatically.
- Only one valid operator can advance a mill at a time. Multiple users or repeated packets cannot accelerate it.
- Validate the continuing interaction on the server. Do not trust a client-reported completion, indefinite start flag, or abandoned session.
- Mode/input changes cannot substitute another recipe during a held attempt.

Preserve exact ingredient components and any escrow when canceling. No output is earned before a complete held interval.

One completed interval produces one recipe output. If another batch runs during the same continuous hold, it requires another full five seconds; releasing always stops further milling.

Use the project’s existing input/network conventions where suitable. Explicitly investigate empty-hand continuous use and the existing bowl press guards so the new gesture does not break other interactions.

## 7. Automatically dispense completed flour bags

Finished flour bags must **automatically eject into the world from a safe outlet/front position on the mill**, without a separate extraction click.

Required behavior:

- One completed fine batch consumes ten appropriate sheaves and dispenses one correct flour bag containing twenty portions.
- Respect orientation; bags must emerge outside collision geometry in every facing.
- Spawn output server-side only.
- Preserve output components, grain identity, and existing quality rules.
- Use the same delivery mechanism consistently for cracked-grain and grist bags, retaining their approved recipes.
- Prevent duplicate delivery through repeated packets, overlapping completion callbacks, extraction, teardown, or reload.
- If spawning is blocked or canceled, retain exactly one completed pending output and retry safely. Do not lose it, refund already-paid ingredients as well, or mint another bag on each retry.
- Pending delivery may finish delivering an already-earned bag after release; it must not advance further milling or keep the model grinding.

## Investigation, verification, and delivery

First reproduce and record each issue against the current implementation. Then make bounded fixes and update the maintained playbook/help text where these requirements replace earlier behavior. Do not stop after producing another discovery report.

Add meaningful regression coverage for:

- Creative/admin structural break prevention and native effect suppression.
- Valid versus obstructed/pending flue ignition, including reload recovery.
- Existing Kindling item/save compatibility and unchanged fuel behavior.
- Screen/lever synchronization and authorization.
- Tap-to-open versus hold-to-mill.
- Held timing boundaries, early release, focus/session loss, unloading, restart, and simultaneous users.
- Exactly-once automatic dispensing, canceled delivery, pending-output persistence, and all facings.
- Existing bowl interactions, bread/barley cooking, deed recovery, and save compatibility.

Run focused checks first, then required broader checks. Native evidence is necessary for the actual screen, gestures, particles, ignition, model animation, and bag ejection. Clearly distinguish executed checks from anything unavailable.

When required gates pass, commit the fixes, integrate any intervening Patch 19 changes safely, and **merge into local `patch-19` without another routine confirmation**. Build the real `britannia_mod-0.1.9-all.jar` from the final integrated HEAD using the existing provenance gates.

Finish with a seven-row issue table showing cause, correction, and verification; the final `patch-19` commit/merge result; artifact path and SHA-256; native evidence; and any remaining concrete limitations. Confirm that `patch-18` was not modified or pushed.