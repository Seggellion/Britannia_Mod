# Server heartbeat: verification record (2026-10-24)

The website side shipped to production first, as Heroku v270 (`a9325080`) and v271 (`11548aa6`). See the
website repository's `docs/server_heartbeat/RECORD.md`. This file records the NeoForge side.

## Unit tests and GameTests (feature commit `9204e590`)

| Gate | Result |
| --- | --- |
| `gradlew.bat test --tests server.health.* + ServerHeartbeatSigningVectorTest + RailsApiUrlResolverTest` | 62 tests, 0 failures. Payload 5, build identity 4, client 10, service 15, signing vector 2, resolver 26. |
| `gradlew.bat runGameTestServer --no-configuration-cache` | "All 1422 required tests passed". The log shows the production gate inert (`not_a_dedicated_server`) and the seam-started service `accepted` by the loopback endpoint. |
| Cross-language signing vector | The Rails verifier and the mod's `RequestSignature` produce the same signature for the published body: `e115996b…724d`. |

The full release gate (`clean build artifactIdentity runGameTestServer`, clean tree, no `-PallowDirty`) is run on the
exact commit that is published. Its results, the JAR checksum and the published SHA are recorded outside this
commit, in the website repository's `docs/server_heartbeat/RECORD.md`, so the record cannot change the source it describes.

## Local end-to-end run: real Rails endpoint and a real dedicated server

Setup:

- **Website:** the deployed v271 source, running locally in the development environment (CSRF
  protection on, real Redis nonce store) on `127.0.0.1:3105`, against the isolated test database
  `ultimacraft_test-24104`.
- **Fixtures:** two shards, each with its own generated test secret.
  - *Integration Alpha* has servers Alpha One and Alpha Two.
  - *Integration Beta* has Beta One and a server that never reports.
- **Server:** this branch run with `gradlew.bat runServer` (a real `DedicatedServer`) from
  `run/heartbeat-integration`, which is gitignored and holds test-only credentials. It ran
  sequentially as each identity and was stopped gracefully through loopback RCON.

| Check | Observed |
| --- | --- |
| First report after `ServerStarted` | 14:09:58, the same second as `Done` / `heartbeat started` |
| Cadence | 14:09:58, 14:11:00, 14:12:00 (60 s plus bounded jitter) |
| Reported values | players 0, max 12 (from `server.properties`), version 0.1.8c, build `9204e5900b26` (the packaged `git.head` of the committed source), Minecraft 1.21.1, NeoForge 21.1.72, uptime 0→122 s |
| Graceful stop | RCON `stop` at 14:12:26. No request at or after shutdown; the last one was 14:12:00. |
| Exact boundary (controlled Rails clock on the real recorded heartbeat 21:12:00.605624Z) | `+180 s` Online, `+180 s + 1 µs` Offline |
| Running since | 21:09:58Z, the server's actual start time |
| Second instance of one shard (Alpha Two) | only its own row changed. Aggregate Online with players 0: Alpha One Offline plus Alpha Two Online, no Unknown peer. |
| Second shard (Beta One, own secret and key) | Online. Its never-reporting sibling stays Unknown, so the aggregate is Online with players suppressed. |
| Restart (Alpha One again) | Offline→Online, uptime 0, accepted immediately. A build from an uncommitted tree reported `9204e5900b26-dirty`. |
| Environment note | Java resolved `localhost` to `::1`, which WSL2 does not forward (`transport_error`). Using `127.0.0.1` fixed it. Documented in README. |

Signed adversarial requests against the same running endpoint (Ruby `Net::HTTP`, real middleware and
Redis):

| Request | Answer |
| --- | --- |
| Valid signed report (Beta One) | 200 accepted |
| The identical request replayed | 409 signature_replayed |
| Older signed timestamp | 200 superseded; snapshot unchanged |
| Beta credentials with Alpha One's key | 403 server_not_authorized |
| Alpha name with Beta's secret | 401 |
| Body `{"shard":"Integration Alpha"}` sent with Beta headers | 401 (conflicting selectors) |
| Unsigned | 401 |
| Racing newer/older pairs | rounds 1–3: the newer report always stood. Rounds 4–6: 429, the real 12/min limit. |

Connection address (same database, real sign-in and CSRF tokens):

- A manager saved `  Play.Alpha-Integration.Example:24445 `, and `play.alpha-integration.example:24445` was stored.
- The launcher document (`Cache-Control: no-store`) changed from host `alpha.integration.example:24444` to
  `play.alpha-integration.example:24445`, with a new revision.
- There is one `shard_connection.updated` audit, and the shard name, slug, secret digest and every server row
  (heartbeats included) are unchanged.

What this does **not** establish: a production heartbeat from a real shard. No live server was
installed or authorised for that (see the release notes).

## Outgoing history secret scan

The scan covers every line added by the 51 commits in `origin/patch-19..task/server-heartbeat-patch19`. It
uses the UltimaCraft harness's credential detector plus the provider-token, entropy and credential-file
rules from the harness publication scanner, and prints values redacted.

No third-party scanner is installed, and none was downloaded, following the established practice.

| Layer | Hits | Resolution |
| --- | --- | --- |
| Credential file names added | 0 | — |
| Harness detector | 22 | 3 are the established `test-only-secret-sentinel` fixture; 19 are code lines such as `UUID token = UUID.randomUUID()` |
| Provider-token / PEM / password rules | 0 | — |
| High entropy (≥32 chars, ≥4.3 bits) | 275 tokens | 271 Java identifiers, 12 file paths, 45 documentation paths |

No credential was found, so no rotation is indicated.
