# Server heartbeat: setup and operation for shard developers

A dedicated server running this mod reports a small signed heartbeat to the UltimaCraft website every
60 seconds. The website's **Shard Manager → Overview → Server health** card shows each server as
**Online** while reports keep arriving, and **Offline** once the last accepted report is more than
180 seconds old. A server that has never reported shows **Unknown**.

The authoritative contract is the website's `docs/shard_server_health.md` (heartbeat contract v1.1).
This page covers what a shard developer configures and observes.

## Requirements

| | |
| --- | --- |
| Website | Heartbeat contract v1.1, live on www.ultimacraft.com since 2026-10-24 (release v271). Older website revisions answer v1.1 reports with 422 `fields:["payload"]`. |
| Server | A **dedicated** server (`DedicatedServer`). Single-player and LAN worlds never send heartbeats. |
| Credentials | The same shard credentials the mod already uses for every website call, plus this server's own server key. |
| Fabric | Not included. The Fabric build has no heartbeat, so a Fabric-only shard stays Unknown. |

## Configuration

The heartbeat reads only the existing server credential settings, which load **once at startup**.
Use either environment variables or `config/britannia_mod-server.properties` in the server directory.
These are the established keys; there is no separate heartbeat setting.

| Environment variable | Properties key | Value |
| --- | --- | --- |
| `ULTIMACRAFT_SHARD_NAME` | `shard_name` | Your shard's **protocol name**, exactly as stored on the website. This is not the slug, display name or address. |
| `ULTIMACRAFT_SHARD_SECRET` | `shard_secret` | The shard secret issued by a global administrator. |
| `ULTIMACRAFT_MINECRAFT_SERVER_KEY` | `minecraft_server_key` | **This server's** key (a UUID), from Admin → Shards → *shard* → Server credentials. |
| `ULTIMACRAFT_API_BASE_URL` | `api_base_url` | `https://www.ultimacraft.com`. Plain `http` is accepted only for loopback test hosts. |

Example `config/britannia_mod-server.properties` for two servers of one shard and one server of
another shard. All values below are dummies; never commit real secrets:

```properties
# Server 1 of shard "Britannia"
shard_name=Britannia
shard_secret=<britannia shard secret>
minecraft_server_key=11111111-2222-4333-8444-555555555555
api_base_url=https://www.ultimacraft.com
```

```properties
# Server 2 of shard "Britannia": same name and secret, its own key
shard_name=Britannia
shard_secret=<britannia shard secret>
minecraft_server_key=66666666-7777-4888-9999-000000000000
api_base_url=https://www.ultimacraft.com
```

```properties
# A different shard: its own name, secret and key
shard_name=Appalachia
shard_secret=<appalachia shard secret>
minecraft_server_key=aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee
api_base_url=https://www.ultimacraft.com
```

Rules:

- Every server instance needs its **own** server key. Two running servers sharing one key overwrite
  each other's row on the website.
- Unknown properties keys are rejected and disable website authentication entirely. Keep the file to
  the documented keys.
- Restrict the file to the server's service account. It contains the shard secret.
- The connection address players use is **not** configured here. The heartbeat never sends, derives
  or changes it (see *Connection address* below).

## What is reported

| Field | Source |
| --- | --- |
| `player_count` | Players connected at that moment. 0 is reported as 0. |
| `max_players` | `max-players` from `server.properties` |
| `version` | This mod's version (e.g. `0.1.8c`) |
| `build` | First 12 hex characters of the commit the jar was built from (`britannia_mod_build.properties`). A jar built from a dirty tree reports `<sha>-dirty`. Missing metadata is omitted. |
| `minecraft_version`, `neoforge_version` | The running Minecraft and NeoForge versions |
| `uptime_seconds` | Seconds since this server process started (monotonic) |

No player names or UUIDs, IP addresses, TPS, logs or history are sent. Versions, build, capacity and
uptime appear only to the shard's owners, managers and global admins. The public shard page shows
only Online/Offline/Unknown and a complete player count.

## Behaviour

- **First report** goes out on the first server tick after the server has fully started.
- **Cadence:** every 60 s of real (monotonic) time, not game ticks, so a lagging server still
  reports on time.
- **Stalled server:** reports are captured on the game thread. If the game loop hangs, reports stop
  and the website shows Offline within 3 minutes. That is intended.
- **One request at a time.** Nothing is queued and nothing is retried immediately. Each attempt is
  freshly signed with a new timestamp and nonce, and carries current values.
- **Back-off:** 60 s after success, a network error, a 5xx or a replay; at least 120 s after 429
  (longer if `Retry-After` says so); 300 s after 401, 403, 400, 404, 413 or 422. A random 0-3 s is
  added so many servers do not report in lockstep.
- **Shutdown:** nothing is sent when the server stops. The website marks it Offline once its last
  report is 180 s old.
- **Network calls** run on the shared `britannia-server-http-*` threads with 5 s connect, 10 s read and
  15 s overall timeouts. A slow or unreachable website never blocks the game thread.

## Secret rotation and clocks

- Credentials are read only at startup. After a global admin rotates the shard secret, update the
  configuration and **restart every server of that shard within 24 hours**. During that grace period
  the website accepts both the old and the new secret.
- Signatures carry Unix time, and the website accepts ±90 s of clock skew. Keep server clocks
  NTP-synchronised. If a clock jumps backwards, the website treats reports as older than the last one
  it accepted ("superseded") until the clock catches up.

## Reading the log

All lines start with `UltimaCraft server heartbeat`. Repeated identical failures are logged at DEBUG,
so a WARN means something new.

| Log line | Meaning / action |
| --- | --- |
| `started: shard=…, every 60 s, build=…` | Enabled; `build` should match the commit you deployed. |
| `is disabled: not_a_dedicated_server` | Single-player/LAN; expected. |
| `is disabled: credentials_unavailable (…)` | Shard name/secret/URL missing or invalid; see the authentication line just before it. |
| `is disabled: minecraft_server_key_missing` / `_invalid` | Add this server's key. |
| `accepted: shard=…` | Working. The website now shows Online. |
| `failed: authentication_rejected` | 401: wrong shard name or secret, or a rotation older than 24 h. Fix and restart. |
| `failed: server_not_authorized` | 403: the key is not an active key **of this shard**. |
| `failed: invalid_fields:payload` | The website predates contract v1.1. |
| `failed: invalid_fields:<names>` / `invalid_json` / `payload_too_large` | 422/400/413. Report it with the log; this should not happen. |
| `failed: rate_limited` | 429: too many servers behind one IP for one shard (limit 12/min). |
| `failed: connect_timeout`, `read_timeout`, `transport_error`, `server_error_5xx` | The website is unreachable or erroring; retried every 60 s. |
| `recovered after …` | Back to normal. |

## Connection address

The address players connect to belongs to the shard on the website, not to the server or the
heartbeat. Owners and managers change it in **Railpress → (shard) → Connection**:

- Enter a hostname or public IPv4 address, optionally with `:port`. Without a port, 25565 is used.
  IPv6, private or LAN addresses, URLs and spaces are not supported.
- The launcher picks up the new address the next time a player presses Play. Connected players and
  signed launcher packs are not affected, and no server restart is needed.

## Testing locally

- Unit tests: `.\gradlew.bat test --tests com.seggellion.britannia_mod.server.health.* --no-configuration-cache`
- In-game wiring: `.\gradlew.bat runGameTestServer --no-configuration-cache`. Under GameTest the
  production gate correctly logs `disabled: not_a_dedicated_server`, and `ServerHeartbeatGameTests`
  exercises a loopback endpoint through the explicit test seam.
- Against a local website: run Rails on a loopback port and set `api_base_url=http://127.0.0.1:<port>`.
  On Windows with Rails inside WSL2, use `127.0.0.1`, **not** `localhost`: Java may resolve
  `localhost` to `::1`, which WSL does not forward. The symptom is `failed: transport_error`.
- Release build: from a clean tree, run
  `.\gradlew.bat clean build artifactIdentity runGameTestServer --no-configuration-cache --console=plain`.
  `verifyDeployableJar` refuses dirty trees unless `-PallowDirty` is passed, and such a jar is not a
  release.

## Signing reference

Requests use the mod's existing `RequestSignature`. The website and `ServerHeartbeatSigningVectorTest`
both pin this vector:

```
secret    test-only-secret-sentinel
canonical POST\n/api/server_heartbeat\n1793011200\n6f1d2c0e-5b8a-4c1e-9f7a-2d3b4c5e6f70\n<sha256 of body>
body      {"player_count":0,"max_players":20,"version":"0.1.8c","build":"0123456789ab","minecraft_version":"1.21.1","neoforge_version":"21.1.72","uptime_seconds":5412}
sha256    1e56de5a3e920dba7a25d0855e661fa78e9f631d775555d59f9f35ec09933064
signature e115996b69c5b59f00b9964e11303e70eb7894df2f631462937216b58b2d724d
```
