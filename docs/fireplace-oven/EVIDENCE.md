# Evidence index

## Run

- Context: branch patch-19, starting HEAD 0efa39ea; clean before carrying approved docs. No reset/switch. Full approved v1.0 playbook read.
- References: `content/appliances/references/manifest.json` inventories both observed original supplied images, hashes, dimensions and their architectural role.
- Versions: Minecraft1.21.1/NeoForge21.1.72/GeckoLib4.6.6, Gradle8.9, JDK Temurin21.0.9+10. No version bump.
- Explicit JDK21 `gradlew.bat --offline tasks --all --no-configuration-cache --console=plain`: PASS, Gradle build successful. Existing user-cache access requires sandbox escalation. Actual task list includes plugin-generated `runData`, correcting historical source-only inference; this feature uses direct resource generation, not runData.

## Pending

Native client startup and current baseline/focused tests. Historical discovery resource defects are recorded in discovery; not claimed rerun/passed.

- Baseline `compileJava processResources --no-configuration-cache --console=plain --stacktrace`: PASS (2m05s), log `build-appliance-baseline.log`; missing server cache artifact resolved by normal Gradle resolution after the first offline launch attempt failed.
- Baseline native client launched in `run/appliance-visual-acceptance` using compiled baseline classes. OpenGL/audio/atlases initialized; actual client window/menu observed through computer-use. No feature rendering claimed. Closed via native Quit Game for feature rebuild.
- Intermediate `compileJava test --tests com.seggellion.britannia_mod.appliance.*`: PASS (2m47s), focused fuel/planner/roof tests. Source integration has advanced since that compile; final runtime/GameTests still pending. Pure planner/fuel also passed 23 isolated JUnit checks and a 69-scenario smoke harness (see build/appliance-pure-junit and build/appliance-pure-smoke).
