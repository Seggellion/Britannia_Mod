import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile, ZIP_DEFLATED

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from palm_runtime import Runtime, StorageError, sha256, filesystem, native_path

WORKSPACE = Path(__file__).resolve().parents[3]
TEST_ROOT = WORKSPACE / 'tmp/palm-runtime-unit-tests'


class RuntimeTests(unittest.TestCase):
    def setUp(self):
        TEST_ROOT.mkdir(parents=True, exist_ok=True)
        self.root = Path(tempfile.mkdtemp(prefix='case-', dir=TEST_ROOT)).resolve()
        self.env = patch.dict(os.environ, {'PALM_TEST_PROFILE': '', 'PALM_PREPARE_ONLY': '', 'PALM_TEST_EVIDENCE': ''})
        self.env.start()
        self.limits = dict(min_free_bytes=0, output_reserve_bytes=0,
                           max_cache_bytes=8 * 1024 ** 2, max_profile_bytes=8 * 1024 ** 2)
        self.libs = self.root / 'installed/libraries'
        args = self.libs / 'net/neoforged/neoforge/21.1.72/win_args.txt'
        args.parent.mkdir(parents=True)
        args.write_text('-cp libraries/lib.jar\n')
        (self.libs / 'lib.jar').write_bytes(b'original library bytes')
        self.base = self.root / 'candidate-0.1.9.jar'
        with ZipFile(self.base, 'w', ZIP_DEFLATED) as z:
            z.writestr('production.class', b'production class bytes')
            z.writestr('britannia_mod_build.properties', b'mod.version=0.1.9\n')

    def tearDown(self):
        self.env.stop()
        assert self.root.parent == TEST_ROOT.resolve() and self.root.name.startswith('case-')
        if os.name == 'nt':
            env = dict(os.environ, PALM_UNIT_DIR=str(self.root), PALM_UNIT_PARENT=str(TEST_ROOT.resolve()))
            command = "$p=$env:PALM_UNIT_DIR;$r=(Resolve-Path -LiteralPath $p).ProviderPath;if($r -ne $p -or [IO.Path]::GetDirectoryName($r) -ne $env:PALM_UNIT_PARENT){throw 'Unsafe unit cleanup'};if((Get-Item -LiteralPath $r).Attributes -band [IO.FileAttributes]::ReparsePoint){throw 'Linked unit cleanup'};Remove-Item -LiteralPath $r -Recurse -Force -ErrorAction Stop"
            subprocess.run(['pwsh', '-NoProfile', '-Command', command], env=env, check=True, capture_output=True)
        else:
            shutil.rmtree(self.root)

    def runtime(self, **limits):
        return Runtime(self.root, limits=dict(self.limits, **limits), library_source=self.libs)

    def profile(self, runtime, name):
        return runtime.create_profile(self.root / 'run' / name)

    def overlay(self, runtime, profile, fixture):
        jar = profile / 'mods/candidate-0.1.9.jar'
        runtime.copy_candidate(self.base, jar)
        with ZipFile(jar, 'a', ZIP_DEFLATED) as z:
            runtime.write_fixture(z, fixture, 'fixture.class')
        runtime.finalize_jar(jar)
        return jar

    def test_identical_runtime_uses_one_protected_library_object(self):
        a = self.runtime(); ap = self.profile(a, 'a')
        a.copy_runtime_tree(self.libs, ap / 'libraries')
        b = self.runtime(); bp = self.profile(b, 'b')
        b.copy_runtime_tree(self.libs, bp / 'libraries')
        first, second = ap / 'libraries/lib.jar', bp / 'libraries/lib.jar'
        self.assertTrue(os.path.samefile(first, second))
        self.assertFalse(os.path.samefile(first, self.libs / 'lib.jar'))
        with self.assertRaises(PermissionError):
            first.open('wb')
        if os.name == 'nt':
            first.chmod(0o666)
            with self.assertRaises(PermissionError):
                first.write_bytes(b'force-style overwrite must not modify shared bytes')
        (self.libs / 'lib.jar').write_bytes(b'changed installed library')
        self.assertEqual(first.read_bytes(), b'original library bytes')
        self.assertEqual(second.read_bytes(), b'original library bytes')

    def test_deterministic_overlay_ignores_compile_file_timestamp(self):
        fixture = self.root / 'fixture.class'; fixture.write_bytes(b'fixture class bytes')
        a = self.runtime(); ap = self.profile(a, 'a'); first = self.overlay(a, ap, fixture)
        os.utime(fixture, (1800000000, 1800000000))
        b = self.runtime(); bp = self.profile(b, 'b'); second = self.overlay(b, bp, fixture)
        self.assertTrue(os.path.samefile(first, second))
        self.assertEqual(sha256(first), sha256(second))
        with ZipFile(self.base) as original, ZipFile(first) as overlay:
            for member in original.namelist():
                self.assertEqual(original.read(member), overlay.read(member))
        a.before_launch(ap); b.before_launch(bp)
        manifest = json.loads((ap / 'palm-runtime.json').read_text())
        self.assertEqual(manifest['inputs']['mods/candidate-0.1.9.jar'], sha256(first))

    def test_world_copies_remain_independent_and_skip_session_lock(self):
        source = self.root / 'gallery'; source.mkdir()
        (source / 'level.dat').write_bytes(b'original world')
        (source / 'session.lock').write_bytes(b'closed world lock')
        a = self.runtime(); ap = self.profile(a, 'a'); a.copy_world(source, ap / 'saves/world')
        b = self.runtime(); bp = self.profile(b, 'b'); b.copy_world(source, bp / 'saves/world')
        first, second = ap / 'saves/world/level.dat', bp / 'saves/world/level.dat'
        self.assertFalse(os.path.samefile(first, second))
        first.write_bytes(b'changed test world')
        self.assertEqual(second.read_bytes(), b'original world')
        self.assertEqual((source / 'level.dat').read_bytes(), b'original world')
        self.assertFalse((ap / 'saves/world/session.lock').exists())

    def test_existing_profile_is_never_reused(self):
        old = self.root / 'run/old'; old.mkdir(parents=True)
        evidence = old / 'evidence.log'; evidence.write_bytes(b'unique evidence')
        with self.assertRaises(StorageError):
            self.profile(self.runtime(), 'old')
        self.assertEqual(evidence.read_bytes(), b'unique evidence')

    def test_candidate_identity_is_rechecked_before_copying(self):
        runtime = self.runtime(); profile = self.profile(runtime, 'a')
        with self.assertRaises(StorageError):
            runtime.copy_candidate(self.base, profile / 'mods/mod.jar', expected_sha256='0' * 64)
        self.assertFalse((profile / 'mods/mod.jar').exists())

    def test_prepare_only_records_inputs_without_launching(self):
        runtime = self.runtime(); profile = self.profile(runtime, 'a')
        with patch.dict(os.environ, {'PALM_PREPARE_ONLY': '1'}):
            with self.assertRaises(SystemExit) as exit:
                runtime.before_launch(profile)
        self.assertEqual(exit.exception.code, 0)
        state = json.loads((runtime.root / 'state.json').read_text())
        self.assertEqual(state['profiles'][str(profile)]['status'], 'prepared')

    def test_parent_traversal_cannot_escape_profile(self):
        runtime = self.runtime(); self.profile(runtime, 'a')
        with self.assertRaises(StorageError):
            runtime.copy_candidate(self.base, self.root / 'run/a/../../source.jar')
        self.assertFalse((self.root / 'source.jar').exists())

    def test_low_disk_rejects_new_run_before_creation(self):
        with patch('palm_runtime.shutil.disk_usage', return_value=shutil._ntuple_diskusage(100, 100, 0)):
            with self.assertRaises(StorageError):
                self.runtime(min_free_bytes=1)
        self.assertFalse((self.root / 'run/a').exists())

    def test_world_budget_fails_before_copying_and_preserves_source(self):
        source = self.root / 'gallery'; source.mkdir(); (source / 'level.dat').write_bytes(b'x' * 100)
        runtime = self.runtime(max_profile_bytes=90); profile = self.profile(runtime, 'a')
        with self.assertRaises(StorageError):
            runtime.copy_world(source, profile / 'world')
        self.assertFalse((profile / 'world').exists())
        self.assertEqual((source / 'level.dat').stat().st_size, 100)

    def test_cache_quota_rejects_a_new_library_version(self):
        runtime = self.runtime(max_cache_bytes=1); profile = self.profile(runtime, 'a')
        with self.assertRaises(StorageError):
            runtime.copy_runtime_tree(self.libs, profile / 'libraries')
        self.assertFalse(list(runtime.objects.glob('*.jar')))

    def test_long_windows_library_paths_share_the_same_object(self):
        source = self.libs / 'lib.jar'
        target = self.root / 'run/a/libraries' / ('long-dependency-' * 5) / ('long-version-' * 5) / source.name
        filesystem(target.parent).mkdir(parents=True)
        self.assertGreater(len(str(target)), 260)
        Runtime.link(source, target)
        self.assertTrue(os.path.samefile(native_path(source), native_path(target)))

    def test_copy_fallback_is_not_allowed_and_private_artifact_survives(self):
        runtime = self.runtime(); profile = self.profile(runtime, 'a'); jar = profile / 'mods/mod.jar'
        runtime.copy_candidate(self.base, jar)
        with patch('palm_runtime.os.link', side_effect=OSError('unsupported filesystem')):
            with self.assertRaises(StorageError):runtime.finalize_jar(jar)
        self.assertEqual(sha256(jar), sha256(self.base))

    def test_corrupted_cached_object_is_not_silently_replaced(self):
        runtime = self.runtime(); profile = self.profile(runtime, 'a'); jar = profile / 'mods/mod.jar'
        runtime.copy_candidate(self.base, jar)
        wrong = runtime.objects / (sha256(self.base) + '.jar'); wrong.write_bytes(b'corrupted data')
        with self.assertRaises(StorageError):runtime.finalize_jar(jar)
        self.assertEqual(wrong.read_bytes(), b'corrupted data')
        self.assertEqual(sha256(jar), sha256(self.base))


if __name__ == '__main__':
    unittest.main()
