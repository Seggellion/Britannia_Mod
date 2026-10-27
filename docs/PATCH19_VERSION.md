# Patch 19 version policy

The user's 2026-10-27 instruction supersedes earlier Patch 19 records that retained `0.1.8c`: **Patch 19 is version `0.1.9`**. Keep `mod_version=0.1.9` in `gradle.properties` for subsequent Patch 19 changes unless the user explicitly requests another version. [Repository instructions](../AGENTS.md) retain this policy for future work.

Gradle uses that version for the actual built artifact, embedded build properties and NeoForge mod metadata. The deployable filename is **`build/libs/britannia_mod-0.1.9-all.jar`**. The `-thin.jar` remains a separate artifact. A branch-specific configuration check rejects a different declared or effective version on `patch-19`, including `-Pmod_version` overrides; it also tracks branch/properties changes as configuration-cache inputs.

The clean-source packaging check remains in force. Build from a clean local commit with `gradlew.bat build artifactIdentity -x test --no-configuration-cache --console=plain`, then verify the JAR filename, embedded `mod.version=0.1.9`, NeoForge metadata, source commit and dependency bundle. This version-only change reuses the preceding gameplay/native qualification; it does not claim a new native Minecraft launch.

The appliance fuel correction and historical artifacts remain accurately recorded under [the fuel handoff](fireplace-oven/FUEL_CORRECTION_HANDOFF.md). Their original `0.1.8c` JAR identities are historical evidence, not the current Patch 19 packaging target.

Version guard and package verification results will be recorded after the clean version-policy commit.
