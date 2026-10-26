#!/usr/bin/env python3
"""Prepare a fresh, closed-world qualification copy, or use its loopback RCON.

Standard library only. Preparation does not start Minecraft, Gradle or a network connection.
The RCON password stays in the disposable run's server.properties and is never printed.
"""
from __future__ import annotations

import argparse
from contextlib import contextmanager
from datetime import datetime, timezone
import hashlib
import json
import os
from pathlib import Path
import secrets
import shutil
import socket
import stat
import struct
import sys
import time
import uuid

WORKSPACE = Path(__file__).resolve().parents[2]
WORLD_NAME = "Appliance Dedicated Acceptance"
MARKER = "APPLIANCE_DISPOSABLE_TEST_WORLD"
MANIFEST = "appliance-qualification.json"
MOTD_PREFIX = "Appliance disposable qualification"
HOST = "127.0.0.1"
SERVER_PORT = 25577
RCON_PORT = 25578
MAX_JSON_BYTES = 2 * 1024 * 1024
MAX_PACKET_BYTES = 16 * 1024
MAX_RESPONSE_BYTES = 4 * 1024 * 1024
MAX_RESPONSE_PACKETS = 1024
MAX_COMMAND_BYTES = 1400  # Minecraft's inbound RCON buffer is 1460 including framing.
WORLD_FILES = frozenset({"level.dat", "level.dat_old", "icon.png", "appliance-fixture.json"})
WORLD_DIRS = frozenset({"region", "entities", "poi", "data", "playerdata", "advancements",
                        "stats", "DIM-1", "DIM1", "dimensions", "datapacks"})
PRIVATE_NAMES = frozenset({"launcher_accounts.json", "launcher_profiles.json", "accounts.json",
                           "credentials.json", "usercache.json", "ops.json", "whitelist.json"})


class QualificationError(Exception):
    """A refusal or bounded protocol failure with a safe, non-secret diagnostic."""


def offline_uuid(name: str) -> uuid.UUID:
    """Java UUID.nameUUIDFromBytes(('OfflinePlayer:' + name).getBytes(UTF_8))."""
    digest = hashlib.md5(("OfflinePlayer:" + name).encode("utf-8"), usedforsecurity=False).digest()
    return uuid.UUID(bytes=digest, version=3)


def reject_link(path: Path) -> None:
    info = path.lstat()
    if stat.S_ISLNK(info.st_mode) or getattr(info, "st_file_attributes", 0) & 0x400:
        raise QualificationError("Symlinks, junctions and reparse points are refused: " + str(path))


def checked_path(value: str | Path, workspace: Path = WORKSPACE, *, must_exist: bool = True) -> Path:
    """Check lexical containment and every existing component before resolving links."""
    raw = Path(value).expanduser()
    if not raw.is_absolute():
        raw = workspace / raw
    path = Path(os.path.abspath(raw))
    try:
        relative = path.relative_to(workspace)
    except ValueError:
        raise QualificationError("Path must stay inside the selected Patch 19 workspace") from None
    current = workspace
    reject_link(current)
    for part in relative.parts:
        current = current / part
        if os.path.lexists(current):
            reject_link(current)
        elif must_exist:
            raise QualificationError("Required path is missing: " + str(current))
    resolved = path.resolve(strict=must_exist)
    if not resolved.is_relative_to(workspace):
        raise QualificationError("Resolved path escapes the selected Patch 19 workspace")
    return resolved


def checked_run(value: str | Path, *, fresh: bool) -> Path:
    path = checked_path(value, must_exist=not fresh)
    if path.parent != WORKSPACE / "run" or not path.name.startswith("appliance-dedicated"):
        raise QualificationError("Run directory must be a direct run/appliance-dedicated… child")
    if fresh and os.path.lexists(path):
        raise QualificationError("Refusing to replace an existing run directory")
    if not path.parent.is_dir() or (not fresh and not path.is_dir()):
        raise QualificationError("Run directory parent must already exist")
    return path


def read_json(path: Path) -> dict:
    checked_path(path)
    if not path.is_file() or path.stat().st_size > MAX_JSON_BYTES:
        raise QualificationError("Required JSON document is missing or too large: " + path.name)
    try:
        value = json.loads(path.read_text(encoding="utf-8"))
    except (ValueError, UnicodeError):
        raise QualificationError("Malformed JSON document: " + path.name) from None
    if not isinstance(value, dict):
        raise QualificationError("Expected a JSON object: " + path.name)
    return value


def fixture_owner(source: Path) -> uuid.UUID:
    fixture = read_json(source / "appliance-fixture.json")
    if fixture.get("fixture_schema") != 1 or fixture.get("dimension") != "minecraft:overworld":
        raise QualificationError("Source must contain a schema1 Overworld appliance fixture")
    if not isinstance(fixture.get("world"), str) or not fixture["world"].startswith("Appliance"):
        raise QualificationError("Source metadata must identify an Appliance… disposable world")
    try:
        owner = uuid.UUID(fixture["fixture_owner"])
    except (ValueError, KeyError, TypeError, AttributeError):
        raise QualificationError("Source fixture has no valid owner UUID") from None
    if owner != offline_uuid("Dev"):
        raise QualificationError("Source fixture owner must be the offline Dev identity; ownership is never rewritten")
    return owner


@contextmanager
def closed_source_lock(source: Path, acknowledged: bool):
    # A readable session.lock proves nothing about an active Minecraft process. The caller must
    # explicitly confirm closure; a non-blocking, Java-compatible file lock catches live users too.
    if not acknowledged:
        raise QualificationError("Close the source client/server, then supply --source-closed")
    path = source / "session.lock"
    handle = None
    locked = False
    try:
        if path.exists():
            checked_path(path)
            if not path.is_file():
                raise QualificationError("Source session.lock is not a regular file")
            handle = path.open("r+b")
            try:
                if os.name == "nt":
                    import msvcrt
                    msvcrt.locking(handle.fileno(), msvcrt.LK_NBLCK, 1)
                else:
                    import fcntl
                    fcntl.lockf(handle.fileno(), fcntl.LOCK_EX | fcntl.LOCK_NB, 1, 0)
                locked = True
            except OSError:
                raise QualificationError("Source world is locked or unavailable; close Minecraft before copying") from None
        yield
    finally:
        if handle is not None:
            if locked:
                handle.seek(0)
                if os.name == "nt":
                    import msvcrt
                    msvcrt.locking(handle.fileno(), msvcrt.LK_UNLCK, 1)
                else:
                    import fcntl
                    fcntl.lockf(handle.fileno(), fcntl.LOCK_UN, 1, 0)
            handle.close()


def world_inventory(source: Path) -> tuple[list[Path], list[Path], list[str]]:
    """Snapshot only world data, never sibling client folders or world configuration files."""
    files, directories, excluded = [], [], []
    for child in sorted(source.iterdir()):
        reject_link(child)
        if child.is_file() and child.name in WORLD_FILES:
            files.append(child)
        elif child.is_dir() and child.name in WORLD_DIRS:
            directories.append(child)
            for directory, names, filenames in os.walk(child, followlinks=False):
                parent = Path(directory)
                for name in sorted(names):
                    item = parent / name
                    reject_link(item)
                    directories.append(item)
                for name in sorted(filenames):
                    item = parent / name
                    reject_link(item)
                    if not item.is_file() or name.lower() in PRIVATE_NAMES:
                        raise QualificationError("Non-world or credential-like file inside copied world data")
                    files.append(item)
        else:
            excluded.append(child.name)
    return files, directories, excluded


def write_new(path: Path, content: str) -> None:
    descriptor = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
    with os.fdopen(descriptor, "w", encoding="utf-8", newline="\n") as output:
        output.write(content)


def json_text(value: object) -> str:
    return json.dumps(value, indent=2, ensure_ascii=True) + "\n"


def prepare(source_value: str, run_value: str, acknowledged: bool) -> dict:
    source = checked_path(source_value)
    run_dir = checked_run(run_value, fresh=True)
    if not source.is_dir() or not source.name.startswith("Appliance"):
        raise QualificationError("Select the explicit native Appliance… world save directory")
    if source.is_relative_to(run_dir) or run_dir.is_relative_to(source):
        raise QualificationError("Source and destination must not contain one another")
    if not (WORKSPACE / "docs/ULTIMACRAFT_PATCH19_FIREPLACE_OVEN_PROJECT_PLAYBOOK.md").is_file():
        raise QualificationError("Helper is not in the selected appliance Patch 19 workspace")
    checked_path(source / "level.dat")
    if not (source / "level.dat").is_file():
        raise QualificationError("Source has no regular level.dat")
    with closed_source_lock(source, acknowledged):
        owner = fixture_owner(source)
        files, directories, excluded = world_inventory(source)
        before = {path: (path.stat().st_size, path.stat().st_mtime_ns) for path in files}
        # Everything above is read-only. Exclusive creation below never replaces prior test data.
        run_dir.mkdir(mode=0o700)
        world = run_dir / WORLD_NAME
        world.mkdir(mode=0o700)
        for directory in sorted(directories, key=lambda p: len(p.parts)):
            (world / directory.relative_to(source)).mkdir(mode=0o700)
        for path in files:
            checked_path(path)
            shutil.copy2(path, world / path.relative_to(source))
        if any((path.stat().st_size, path.stat().st_mtime_ns) != before[path] for path in files):
            raise QualificationError("Source changed while copying; incomplete destination retained, not launchable")
        after_files, _, _ = world_inventory(source)
        if set(after_files) != set(files):
            raise QualificationError("Source file set changed while copying; destination retained without completion marker")
        guest = offline_uuid("ApplianceGuest")
        run_id = str(uuid.uuid4())
        password = secrets.token_urlsafe(32)
        properties = {
            "server-ip": HOST, "server-port": str(SERVER_PORT), "online-mode": "false",
            "enforce-secure-profile": "false", "level-name": WORLD_NAME,
            "motd": MOTD_PREFIX + " | loopback only", "difficulty": "peaceful",
            "spawn-protection": "0", "gamemode": "adventure", "force-gamemode": "false",
            "max-players": "2", "allow-flight": "true", "view-distance": "6",
            "simulation-distance": "4", "enable-rcon": "true", "rcon.port": str(RCON_PORT),
            "rcon.password": password, "broadcast-rcon-to-ops": "false",
            "broadcast-console-to-ops": "false", "enable-query": "false",
            "white-list": "true", "enforce-whitelist": "true", "sync-chunk-writes": "true",
        }
        write_new(run_dir / "server.properties", "# Disposable local appliance qualification only.\n"
                  + "".join(f"{key}={value}\n" for key, value in properties.items()))
        write_new(run_dir / "eula.txt", "# Local disposable qualification under the project playbook.\neula=true\n")
        write_new(run_dir / "ops.json", json_text([
            {"uuid": str(owner), "name": "Dev", "level": 4, "bypassesPlayerLimit": False}]))
        write_new(run_dir / "whitelist.json", json_text([
            {"uuid": str(owner), "name": "Dev"}, {"uuid": str(guest), "name": "ApplianceGuest"}]))
        manifest = {"schema": 1, "workspace": str(WORKSPACE), "run_directory": str(run_dir),
                    "source_world": str(source), "world_name": WORLD_NAME, "run_id": run_id,
                    "created_utc": datetime.now(timezone.utc).isoformat(),
                    "source_closed_acknowledged": True, "fixture_owner": str(owner),
                    "guest_name": "ApplianceGuest", "guest_uuid": str(guest),
                    "copied_files": len(files), "excluded_top_entries": excluded}
        write_new(run_dir / MANIFEST, json_text(manifest))
        # Marker is last: a failed/incomplete preparation never qualifies for the fixture guard.
        write_new(world / MARKER, MARKER + "\nrun_id=" + run_id + "\n")
    return {"status": "PREPARED_NOT_STARTED", "run_directory": str(run_dir),
            "world_directory": str(world), "server": f"{HOST}:{SERVER_PORT}",
            "rcon": f"{HOST}:{RCON_PORT}", "copied_files": len(files),
            "owner": str(owner), "guest": str(guest)}


def unescape_property(value: str) -> str:
    result, index = [], 0
    escapes = {"t": "\t", "r": "\r", "n": "\n", "f": "\f"}
    while index < len(value):
        char = value[index]
        index += 1
        if char != "\\":
            result.append(char)
            continue
        if index == len(value):
            raise QualificationError("Incomplete Java property escape")
        char = value[index]
        index += 1
        if char == "u":
            digits = value[index:index + 4]
            if len(digits) != 4 or any(c not in "0123456789abcdefABCDEF" for c in digits):
                raise QualificationError("Malformed Java property Unicode escape")
            result.append(chr(int(digits, 16)))
            index += 4
        else:
            result.append(escapes.get(char, char))
    return "".join(result)


def parse_properties(text: str) -> dict[str, str]:
    # Minecraft rewrites server.properties with Java Properties.store, which escapes colons
    # in ordinary values such as minecraft:normal. Decode that format before checking settings.
    values, pending = {}, None
    for raw in text.split("\n"):
        line = raw.lstrip(" \t\f")
        if pending is None and (not line or line.startswith(("#", "!"))):
            continue
        line = (pending or "") + line
        slashes = len(line) - len(line.rstrip("\\"))
        if slashes % 2:
            pending = line[:-1]
            continue
        pending = None
        index = 0
        while index < len(line):
            if line[index] == "\\":
                index += 2
            elif line[index] in "=: \t\f":
                break
            else:
                index += 1
        key = unescape_property(line[:index])
        rest = line[index:].lstrip(" \t\f")
        if rest.startswith(("=", ":")):
            rest = rest[1:].lstrip(" \t\f")
        value = unescape_property(rest)
        if not key or key in values or "\0" in key or "\0" in value:
            raise QualificationError("Duplicate, empty or NUL-containing qualification property")
        values[key] = value
    if pending is not None:
        raise QualificationError("Incomplete Java property continuation")
    return values


def read_properties(path: Path) -> dict[str, str]:
    checked_path(path)
    if not path.is_file() or path.stat().st_size > 64 * 1024:
        raise QualificationError("Missing or oversized qualification server.properties")
    try:
        text = path.read_text(encoding="utf-8")
    except UnicodeError:
        raise QualificationError("Qualification properties must be plain UTF-8") from None
    return parse_properties(text)


def rcon_settings(run_value: str) -> tuple[str, int]:
    run_dir = checked_run(run_value, fresh=False)
    manifest = read_json(run_dir / MANIFEST)
    if (manifest.get("schema") != 1 or manifest.get("workspace") != str(WORKSPACE)
            or manifest.get("run_directory") != str(run_dir) or manifest.get("world_name") != WORLD_NAME):
        raise QualificationError("Not this workspace's prepared appliance qualification run")
    world = checked_path(run_dir / WORLD_NAME)
    marker = checked_path(world / MARKER)
    expected_marker = MARKER + "\nrun_id=" + str(manifest.get("run_id")) + "\n"
    if not marker.is_file() or marker.stat().st_size > 256 or marker.read_text(encoding="utf-8") != expected_marker:
        raise QualificationError("Disposable appliance world marker does not match this run")
    properties = read_properties(run_dir / "server.properties")
    required = {"server-ip": HOST, "server-port": str(SERVER_PORT), "rcon.port": str(RCON_PORT),
                "enable-rcon": "true", "online-mode": "false", "spawn-protection": "0",
                "level-name": WORLD_NAME}
    if any(properties.get(key) != value for key, value in required.items()):
        raise QualificationError("RCON refused: local-only disposable qualification settings changed")
    if not properties.get("motd", "").startswith(MOTD_PREFIX):
        raise QualificationError("RCON refused: qualification MOTD prefix missing")
    password = properties.get("rcon.password", "")
    if not 32 <= len(password) <= 128 or any(c not in "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_-" for c in password):
        raise QualificationError("Qualification RCON credential is missing or malformed")
    return password, RCON_PORT


class RconProtocol:
    def __init__(self, connection, deadline: float):
        self.connection = connection
        self.deadline = deadline
        self.received_bytes = 0
        self.received_packets = 0

    def remaining(self) -> float:
        seconds = self.deadline - time.monotonic()
        if seconds <= 0:
            raise QualificationError("RCON response exceeded its time bound")
        self.connection.settimeout(seconds)
        return seconds

    def send(self, request_id: int, kind: int, body: str) -> None:
        self.remaining()
        data = body.encode("utf-8")
        if b"\0" in data or len(data) > MAX_COMMAND_BYTES:
            raise QualificationError("RCON request is too large or contains NUL")
        self.connection.sendall(struct.pack("<iii", len(data) + 10, request_id, kind) + data + b"\0\0")

    def exact(self, count: int) -> bytes:
        value = bytearray()
        while len(value) < count:
            self.remaining()
            chunk = self.connection.recv(count - len(value))
            if not chunk:
                raise QualificationError("RCON closed before a complete response")
            value.extend(chunk)
        return bytes(value)

    def receive(self) -> tuple[int, int, bytes]:
        size = struct.unpack("<i", self.exact(4))[0]
        if not 10 <= size <= MAX_PACKET_BYTES:
            raise QualificationError("RCON returned an invalid packet length")
        self.received_packets += 1
        self.received_bytes += size + 4
        if self.received_packets > MAX_RESPONSE_PACKETS or self.received_bytes > MAX_RESPONSE_BYTES:
            raise QualificationError("RCON response exceeded its packet or byte bound")
        data = self.exact(size)
        if data[-2:] != b"\0\0":
            raise QualificationError("RCON packet has invalid terminators")
        request_id, kind = struct.unpack("<ii", data[:8])
        return request_id, kind, data[8:-2]

    def authenticate(self, request_id: int, password: str) -> None:
        self.send(request_id, 3, password)
        for _ in range(2):
            found_id, kind, body = self.receive()
            if found_id == -1:
                raise QualificationError("RCON authentication was refused")
            if found_id != request_id or body:
                raise QualificationError("RCON authentication response did not match its request")
            if kind == 2:
                return
            if kind != 0:
                break
        raise QualificationError("RCON authentication response had an unexpected type")

    def command(self, request_id: int, password: str, command: str) -> str:
        self.send(request_id, 2, command)
        found_id, kind, body = self.receive()
        if found_id != request_id or kind != 0:
            raise QualificationError("RCON command response did not match its request")
        chunks = [body]
        if command.strip().lstrip("/") == "stop":
            # Stop can close RCON immediately; its single acknowledgement is sufficient here.
            return body.decode("utf-8", errors="replace").replace(password, "[redacted]")
        # Minecraft has no response terminator, even at an exact 4096-byte boundary. Send a
        # separate valid authentication request AFTER the first command response. Its distinct
        # ID fences all command fragments, without executing a second Minecraft command or
        # coalescing two inbound requests into Minecraft's single-read 1460-byte request buffer.
        fence_id = request_id + 1
        self.send(fence_id, 3, password)
        while True:
            found_id, kind, body = self.receive()
            if found_id == fence_id and kind == 2 and not body:
                break
            if found_id == fence_id and kind == 0 and not body:
                continue  # Optional empty response before an authentication acknowledgement.
            if found_id == request_id and kind == 0:
                chunks.append(body)
            else:
                raise QualificationError("RCON multipart response had an unexpected request ID or type")
        return b"".join(chunks).decode("utf-8", errors="replace").replace(password, "[redacted]")


def rcon(run_value: str, command: str) -> str:
    password, port = rcon_settings(run_value)
    if not command.strip() or any(c in command for c in "\0\r\n") or len(command.encode("utf-8")) > MAX_COMMAND_BYTES:
        raise QualificationError("Supply one nonempty Minecraft command of at most 1400 UTF-8 bytes")
    request_id = secrets.randbelow(1 << 30) + 1
    with socket.create_connection((HOST, port), timeout=3) as connection:
        protocol = RconProtocol(connection, time.monotonic() + 20)
        protocol.authenticate(request_id, password)
        return protocol.command(request_id + 1, password, command)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="action", required=True)
    create = commands.add_parser("prepare", help="Copy only a closed native fixture world into a fresh run")
    create.add_argument("--source-world", required=True)
    create.add_argument("--run-dir", required=True)
    create.add_argument("--source-closed", action="store_true", help="Confirm its Minecraft client/server has fully closed")
    remote = commands.add_parser("rcon", help="Use only this tool's marked loopback qualification server")
    remote.add_argument("--run-dir", required=True)
    remote.add_argument("--command", required=True)
    args = parser.parse_args()
    try:
        if args.action == "prepare":
            print(json_text(prepare(args.source_world, args.run_dir, args.source_closed)), end="")
        else:
            print(rcon(args.run_dir, args.command))
        return 0
    except QualificationError as failure:
        print("Qualification refused: " + str(failure), file=sys.stderr)
    except OSError as failure:
        print("Qualification I/O failed (" + type(failure).__name__ + "); check local paths/server logs", file=sys.stderr)
    return 2


if __name__ == "__main__":
    raise SystemExit(main())
