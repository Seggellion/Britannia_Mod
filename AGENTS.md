# Repository instructions

## Patch 19 version

The user directed on 2026-10-27 that all Patch 19 changes use **0.1.9**.

- Keep `gradle.properties` at `mod_version=0.1.9` for every Patch 19 change, including work on branches derived from Patch 19. Do not revert to `0.1.8c` or increment the release version for individual features unless the user explicitly changes this instruction.
- The deployable bundled artifact is `build/libs/britannia_mod-0.1.9-all.jar`. Verify its embedded version and source identity; do not rename an older JAR to satisfy this filename.
- `build.gradle` rejects a different declared or effective version on `patch-19`, including command-line overrides. Preserve this check.
- Use the actual Patch 19 checkout for Patch 19 tasks. Verify branch, HEAD, status and worktree before editing; do not substitute the Patch 18 checkout.
- Preserve historical evidence with its original version and artifact hashes. Use [the current version record](docs/PATCH19_VERSION.md) for current packaging guidance.

## Browser testing

The user directed on 2026-10-22: use Google Chrome only for browser testing, including release qualification. Do not launch tests in Edge, Firefox, Safari, WebKit, or other browsers unless the user explicitly changes the instruction.

Scope future test commands and acceptance reports to Chrome. Preserve completed historical results accurately. Record any checks already in flight when this instruction arrives and let them dispose of case data safely. Do not infer new product support claims from this testing preference.
