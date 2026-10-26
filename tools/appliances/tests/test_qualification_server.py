"""Pure file guards and an in-memory RCON peer; never prepare a world or open a socket."""
import importlib.util
from contextlib import contextmanager
from pathlib import Path
import stat
import struct
import tempfile
import time
from types import SimpleNamespace
import unittest
from unittest.mock import patch

SPEC = importlib.util.spec_from_file_location(
    "qualification_server", Path(__file__).resolve().parents[1] / "qualification_server.py")
qualification = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(qualification)


@contextmanager
def scratch_directory():
    # Keep disposable test directories in the writable worktree, including cleanup targets.
    parent = qualification.WORKSPACE / "run"
    with tempfile.TemporaryDirectory(prefix="appliance-qualification-unit-", dir=parent) as directory:
        path = Path(directory).resolve()
        if not path.is_relative_to(parent):
            raise AssertionError("Temporary cleanup target escaped the worktree run directory")
        yield path


def packet(request_id, kind, body=b""):
    return struct.pack("<iii", len(body) + 10, request_id, kind) + body + b"\0\0"


class MemoryPeer:
    def __init__(self, incoming, fragment=7):
        self.incoming = bytearray(incoming)
        self.fragment = fragment
        self.sent = []

    def settimeout(self, seconds):
        self.timeout = seconds

    def sendall(self, data):
        self.sent.append(data)

    def recv(self, count):
        amount = min(count, self.fragment, len(self.incoming))
        data = bytes(self.incoming[:amount])
        del self.incoming[:amount]
        return data


class RconQualificationTests(unittest.TestCase):
    def protocol(self, incoming, fragment=7):
        peer = MemoryPeer(incoming, fragment)
        return qualification.RconProtocol(peer, time.monotonic() + 3), peer

    def test_java_offline_identities_match_native_fixture_and_guest(self):
        self.assertEqual("380df991-f603-344c-a090-369bad2a924a", str(qualification.offline_uuid("Dev")))
        self.assertEqual("d96ac714-6815-35ac-a0c9-7b6e6fdf47e2", str(qualification.offline_uuid("ApplianceGuest")))

    def test_authentication_handles_fragmented_transport_and_optional_empty_reply(self):
        protocol, peer = self.protocol(packet(17, 0) + packet(17, 2), fragment=1)
        protocol.authenticate(17, "not-a-real-credential")
        self.assertEqual(1, len(peer.sent))
        self.assertEqual((17, 3), struct.unpack("<ii", peer.sent[0][4:12]))

    def test_authentication_failure_and_wrong_identity_are_refused(self):
        for response in (packet(-1, 2), packet(99, 2), packet(17, 2, b"secret")):
            protocol, _ = self.protocol(response)
            with self.assertRaises(qualification.QualificationError):
                protocol.authenticate(17, "not-a-real-credential")

    def test_exact_4096_boundary_needs_completion_fence_and_preserves_all_fragments(self):
        response = b"a" * 4096 + b"b" * 4096
        protocol, peer = self.protocol(packet(31, 0, response[:4096])
                                      + packet(31, 0, response[4096:]) + packet(32, 2))
        self.assertEqual(response.decode(), protocol.command(31, "test-password", "list"))
        self.assertEqual([(31, 2), (32, 3)], [struct.unpack("<ii", data[4:12]) for data in peer.sent])
        self.assertFalse(peer.incoming)

    def test_multipart_response_redacts_a_password_split_across_frames(self):
        protocol, _ = self.protocol(packet(9, 0, b"message test-")
                                   + packet(9, 0, b"password done") + packet(10, 0) + packet(10, 2))
        self.assertEqual("message [redacted] done", protocol.command(9, "test-password", "list"))

    def test_empty_output_and_utf8_response_fragments_are_preserved(self):
        protocol, _ = self.protocol(packet(9, 0) + packet(10, 2))
        self.assertEqual("", protocol.command(9, "secret", "list"))
        encoded = "oven \u2603".encode()
        protocol, _ = self.protocol(packet(9, 0, encoded[:-1]) + packet(9, 0, encoded[-1:]) + packet(10, 2))
        self.assertEqual("oven \u2603", protocol.command(9, "secret", "list"))

    def test_stop_accepts_its_single_acknowledgement_without_sending_another_request(self):
        protocol, peer = self.protocol(packet(9, 0, b"Stopping the server"))
        self.assertEqual("Stopping the server", protocol.command(9, "secret", "stop"))
        self.assertEqual(1, len(peer.sent))

    def test_wrong_id_or_type_and_truncated_response_never_claim_command_success(self):
        for response in (packet(8, 0), packet(9, 2), packet(9, 0) + packet(18, 2), packet(9, 0)[:-1]):
            protocol, _ = self.protocol(response)
            with self.assertRaises(qualification.QualificationError):
                protocol.command(9, "secret", "list")

    def test_malformed_lengths_and_terminators_are_refused_before_unbounded_reads(self):
        for response in (struct.pack("<i", -1), struct.pack("<i", qualification.MAX_PACKET_BYTES + 1),
                         packet(9, 0)[:-2] + b"xx"):
            protocol, _ = self.protocol(response)
            with self.assertRaises(qualification.QualificationError):
                protocol.receive()

    def test_total_packet_byte_and_time_budgets_are_enforced(self):
        protocol, _ = self.protocol(packet(9, 0))
        protocol.received_packets = qualification.MAX_RESPONSE_PACKETS
        with self.assertRaises(qualification.QualificationError):
            protocol.receive()
        protocol, _ = self.protocol(packet(9, 0))
        protocol.received_bytes = qualification.MAX_RESPONSE_BYTES
        with self.assertRaises(qualification.QualificationError):
            protocol.receive()
        protocol, _ = self.protocol(packet(9, 0))
        protocol.deadline = time.monotonic() - 1
        with self.assertRaises(qualification.QualificationError):
            protocol.receive()

    def test_oversized_or_nul_request_is_refused_without_sending(self):
        for command in ("x" * (qualification.MAX_COMMAND_BYTES + 1), "list\0stop"):
            protocol, peer = self.protocol(b"")
            with self.assertRaises(qualification.QualificationError):
                protocol.send(1, 2, command)
            self.assertFalse(peer.sent)


class QualificationGuardTests(unittest.TestCase):
    def test_actual_java_properties_rewrite_and_continuations_decode_before_validation(self):
        properties = qualification.parse_properties(
            "# Minecraft rewrites defaults\nlevel-type=minecraft\\:normal\n"
            "server-ip : 127.0.0.1\nlevel-name=Appliance Dedicated Acceptance\n"
            "motd=Appliance disposable \\\n  qualification\nkey\\ with\\ space:value\\=text\n")
        self.assertEqual("minecraft:normal", properties["level-type"])
        self.assertEqual("127.0.0.1", properties["server-ip"])
        self.assertEqual("Appliance disposable qualification", properties["motd"])
        self.assertEqual("value=text", properties["key with space"])

    def test_escaped_duplicate_loopback_key_and_malformed_properties_are_refused(self):
        for value in ("server-ip=127.0.0.1\nserver\\u002dip=0.0.0.0\n",
                      "key=\\u12XY\n", "key=unfinished\\", "key=value\0\n"):
            with self.assertRaises(qualification.QualificationError):
                qualification.parse_properties(value)

    def test_escape_outside_selected_workspace_is_refused_even_when_it_does_not_exist(self):
        with scratch_directory() as root:
            self.assertEqual(root / "new", qualification.checked_path("new", root, must_exist=False))
            with self.assertRaises(qualification.QualificationError):
                qualification.checked_path(root / ".." / "outside", root, must_exist=False)

    def test_windows_reparse_points_are_refused_without_following_them(self):
        with patch.object(Path, "lstat", return_value=SimpleNamespace(
                st_mode=stat.S_IFDIR, st_file_attributes=0x400)):
            with self.assertRaises(qualification.QualificationError):
                qualification.reject_link(Path("junction"))

    def test_symlink_escape_is_refused_where_platform_allows_test_links(self):
        with scratch_directory() as root, scratch_directory() as outside:
            link = root / "escape"
            try:
                link.symlink_to(outside, target_is_directory=True)
            except OSError:
                self.skipTest("OS does not grant symlink creation to this test process")
            with self.assertRaises(qualification.QualificationError):
                qualification.checked_path(link, root)

    def test_session_lock_readability_never_substitutes_for_explicit_closure(self):
        with self.assertRaises(qualification.QualificationError):
            with qualification.closed_source_lock(Path("not-read"), False):
                self.fail("closure acknowledgement must precede any copy")

    def test_inventory_selects_world_data_without_reading_configuration_or_credentials(self):
        with scratch_directory() as root:
            (root / "data").mkdir()
            (root / "data/appliances.dat").write_bytes(b"world data")
            (root / "region").mkdir()
            (root / "region/r.0.0.mca").write_bytes(b"world chunk")
            for name in ("config", "serverconfig", "logs", "resourcepacks"):
                (root / name).mkdir()
                (root / name / "not-world.txt").write_text("must not copy")
            (root / "accounts.json").write_text("not read")
            (root / "session.lock").write_bytes(b"not copied")
            files, _, excluded = qualification.world_inventory(root)
            self.assertEqual({"data/appliances.dat", "region/r.0.0.mca"},
                             {path.relative_to(root).as_posix() for path in files})
            self.assertEqual({"config", "serverconfig", "logs", "resourcepacks", "accounts.json", "session.lock"},
                             set(excluded))
            self.assertTrue((root / "accounts.json").is_file())


if __name__ == "__main__":
    unittest.main()
