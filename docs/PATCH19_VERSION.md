# Patch 19 version policy

Latest local 0.1.9 package: appliance confirmation/permissions correction, clean source `a070fae8a61aa15301777580b926f83648c46e02`, 37,641,200 bytes, SHA256 `aac71c94fc13eed1692f259ac0aa5dbf1f3bca0d16ad23b99b0418028c50f03b`. See [the current correction handoff](fireplace-oven/CONFIRMATION_PERMISSIONS_HANDOFF.md) and [exact package record](fireplace-oven/evidence/confirmation-permissions/package.json). The earlier version-only package qualification below remains historical; the release/version policy is unchanged.

The user's 2026-10-27 instruction supersedes earlier Patch 19 records that retained `0.1.8c`: **Patch 19 is version `0.1.9`**. Keep `mod_version=0.1.9` in `gradle.properties` for subsequent Patch 19 changes unless the user explicitly requests another version. [Repository instructions](../AGENTS.md) retain this policy for future work.

Gradle uses that version for the actual built artifact, embedded build properties and NeoForge mod metadata. The deployable filename is **`build/libs/britannia_mod-0.1.9-all.jar`**. The `-thin.jar` remains a separate artifact. A branch-specific configuration check rejects a different declared or effective version on `patch-19`, including `-Pmod_version` overrides; it also tracks branch/properties changes as configuration-cache inputs.

The clean-source packaging check remains in force. Build from a clean local commit with `gradlew.bat build artifactIdentity -x test --no-configuration-cache --console=plain`, then verify the JAR filename, embedded `mod.version=0.1.9`, NeoForge metadata, source commit and dependency bundle. This version-only change reuses the preceding gameplay/native qualification; it does not claim a new native Minecraft launch.

The appliance fuel correction and historical artifacts remain accurately recorded under [the fuel handoff](fireplace-oven/FUEL_CORRECTION_HANDOFF.md). Their original `0.1.8c` JAR identities are historical evidence, not the current Patch 19 packaging target.

Validated on `patch-19`: correct-version `help` passed, an attempted `-Pmod_version=0.1.8c` was rejected with the Patch 19 policy error, and the correct configuration-cache entry was successfully reused. The version/policy source commit is `cc794c0d918d61d210b938dd1843a99c638474a3`.

The clean-source packaging command above completed **BUILD SUCCESSFUL**, including `verifyDeployableJar` and `artifactIdentity`. The new `britannia_mod-0.1.9-all.jar` is **37,625,839 bytes**, SHA256 **`e0324cc0fee9d282bd6942c140dda438f2e58b96714a795fbcbd6bf1003984ce`**. Embedded build properties identify that source commit, `patch-19`, `mod.version=0.1.9` and `git.dirty=false`; NeoForge metadata also declares `0.1.9`. GeckoLib4.6.6 and nanohttpd2.2.0 remain bundled.

An exhaustive comparison with the previously qualified `0.1.8c` JAR found exactly two changed entries: `META-INF/neoforge.mods.toml` and `britannia_mod_build.properties`. Every other entry is identical, including all64 qualified production appliance classes and179 appliance resources. Gameplay/native tests were not repeated for this version-only change. Historical artifacts and their identities remain preserved; no push or deployment occurred. The subsequent local record commit changes documentation only. [Exact package and validation record](PATCH19_VERSION_PACKAGE.json).
