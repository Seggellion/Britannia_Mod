"""Bounded, immutable runtime inputs; isolated mutable worlds. Standard library only."""
from contextlib import contextmanager
import ctypes
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import threading
import time
import uuid
from zipfile import ZipInfo

GIB = 1024 ** 3
DEFAULTS = dict(min_free_bytes=8 * GIB, max_cache_bytes=4 * GIB,
                max_profile_bytes=6 * GIB, output_reserve_bytes=512 * 1024 ** 2,
                max_profile_path_chars=160)
_THREAD_LOCK = threading.RLock()
_SID = None


class StorageError(RuntimeError):
    pass


def sha256(path):
    with filesystem(path).open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def native_path(path):
    value = str(Path(path).absolute())
    if os.name == 'nt' and not value.startswith('\\\\?\\'):
        return '\\\\?\\UNC\\' + value[2:] if value.startswith('\\\\') else '\\\\?\\' + value
    return value


def filesystem(path):
    return Path(native_path(path))


def logical_path(path):
    text = str(path)
    if text.startswith('\\\\?\\UNC\\'):
        text = '\\\\' + text[8:]
    elif text.startswith('\\\\?\\'):
        text = text[4:]
    return Path(text)


def atomic_json(path, value):
    temp = path.with_name(path.name + '.' + uuid.uuid4().hex + '.tmp')
    temp.write_text(json.dumps(value, indent=2) + '\n', encoding='utf-8')
    os.replace(temp, path)


def ordinary(path):
    """Reject traversal through symlinks/junctions before touching local inputs."""
    path = Path(os.path.abspath(logical_path(path)))
    for item in (path, *path.parents):
        try:
            stat = filesystem(item).lstat()
        except FileNotFoundError:
            continue
        if filesystem(item).is_symlink() or getattr(stat, 'st_file_attributes', 0) & 0x400:
            raise StorageError(f'Reparse point is not a runtime input: {item}')
    return path


def files_in(root):
    root = ordinary(root)
    result = []
    for directory, dirs, files in os.walk(native_path(root), followlinks=False):
        directory = logical_path(directory)
        for name in dirs:
            ordinary(Path(directory) / name)
        for name in files:
            path = ordinary(Path(directory) / name)
            if not filesystem(path).is_file():
                raise StorageError(f'Not an ordinary file: {path}')
            result.append(path)
    return sorted(result)


def read_only(path):
    """Deny file-data writes, including force-copy over a shared Windows JAR."""
    global _SID
    if os.name == 'nt':
        if _SID is None:
            output = subprocess.check_output(['whoami.exe', '/user', '/fo', 'csv', '/nh'], text=True)
            _SID = re.search(r'S-1-[0-9-]+', output).group()
        subprocess.run(['icacls.exe', str(path), '/deny', f'*{_SID}:(WD,AD)'], check=True, capture_output=True)
    else:
        path.chmod(0o444)


class Runtime:
    def __init__(self, workspace, *, limits=None, library_source=None):
        self.workspace = ordinary(workspace)
        self.run = self.workspace / 'run'
        self.root = ordinary(self.run / '.palm-runtime')
        self.root.mkdir(parents=True, exist_ok=True)
        self.objects = self.root / 'objects'
        self.objects.mkdir(exist_ok=True)
        self.limits = dict(DEFAULTS)
        policy = self.root / 'policy.json'
        config = json.loads(policy.read_text()) if policy.exists() else {}
        self.limits.update({k: config[k] for k in DEFAULTS if k in config})
        self.limits.update(limits or {})
        if any(not isinstance(v, int) or v < 0 for v in self.limits.values()):
            raise StorageError('Storage limits must be nonnegative integer byte counts')
        default = self.run / 'cannon-c08-retail-qualified/server/libraries'
        self.library_source = Path(library_source or config.get('server_libraries', default))
        if not self.library_source.is_absolute():
            self.library_source = self.workspace / self.library_source
        self.profile = None
        self.inputs = {}
        self.pending = set()
        self.sources = {}
        self.session = uuid.uuid4().hex
        with self.locked() as state:
            self.guard(state)

    @contextmanager
    def locked(self):
        with _THREAD_LOCK:
            with (self.root / 'prepare.lock').open('a+b') as lock:
                lock.seek(0, 2)
                if lock.tell() == 0:
                    lock.write(b'\0'); lock.flush()
                deadline = time.monotonic() + 30
                while True:
                    try:
                        lock.seek(0)
                        if os.name == 'nt':
                            import msvcrt
                            msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
                        else:
                            import fcntl
                            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
                        break
                    except OSError:
                        if time.monotonic() >= deadline:
                            raise StorageError('Another palm runtime is being prepared; retry shortly') from None
                        time.sleep(0.05)
                try:
                    path = self.root / 'state.json'
                    state = json.loads(path.read_text()) if path.exists() else {'objects': {}, 'profiles': {}}
                    # Count interrupted publications too; a failed launch cannot evade the quota.
                    state['objects'] = {p.name.removesuffix('.jar'): p.stat().st_size
                                        for p in self.objects.iterdir() if p.is_file()}
                    yield state
                    atomic_json(path, state)
                finally:
                    lock.seek(0)
                    if os.name == 'nt':
                        msvcrt.locking(lock.fileno(), msvcrt.LK_UNLCK, 1)
                    else:
                        fcntl.flock(lock, fcntl.LOCK_UN)

    def mutable_bytes(self, state):
        total = 0
        for name, record in state['profiles'].items():
            profile = ordinary(name)
            if not profile.exists():
                continue
            linked = set(record['inputs'])
            for path in files_in(profile):
                if path.relative_to(profile).as_posix() not in linked:
                    total += filesystem(path).stat().st_size
        return total

    def guard(self, state, *, cache=0, mutable=0, check_profiles=True):
        if sum(state['objects'].values()) + cache > self.limits['max_cache_bytes']:
            raise StorageError('Palm shared-JAR cache budget reached. Preserve/archive completed runs before extending the budget.')
        if check_profiles and self.mutable_bytes(state) + mutable > self.limits['max_profile_bytes']:
            raise StorageError('Palm world/evidence budget reached. No existing evidence was deleted; archive completed runs before continuing.')
        need = self.limits['min_free_bytes'] + self.limits['output_reserve_bytes'] + cache + mutable
        if shutil.disk_usage(self.root).free < need:
            raise StorageError(f'Insufficient free disk space for a palm run: need {need / GIB:.2f} GiB including the protected reserve')

    def create_profile(self, requested):
        if self.profile is not None:
            raise StorageError('One runtime profile per launcher process is supported')
        override = os.environ.get('PALM_TEST_PROFILE')
        profile = Path(override) if override else Path(requested)
        if not profile.is_absolute():
            profile = self.workspace / profile
        profile = ordinary(profile)
        if not profile.is_relative_to(self.run) or profile == self.root or self.root in profile.parents:
            raise StorageError('A new palm profile must be inside this checkout\'s run directory')
        if os.name == 'nt' and len(str(profile)) > self.limits['max_profile_path_chars']:
            raise StorageError('Use a short --profile path under run/ so Java fixture tools avoid Windows path limits')
        with self.locked() as state:
            self.guard(state)
            if profile.exists():
                raise StorageError(f'Preserving existing test profile: {profile}. Choose a new phase or --profile.')
            profile.mkdir(parents=True, exist_ok=False)
            self.profile = profile
            state['profiles'][str(profile)] = {'session': self.session, 'inputs': {}, 'status': 'preparing'}
        return profile

    def destination(self, path):
        path = ordinary(path)
        if self.profile is None or not path.is_relative_to(self.profile) or path == self.profile:
            raise StorageError('Runtime output must belong to the newly created profile')
        return path

    def record(self, state, path, digest):
        relative = path.relative_to(self.profile).as_posix()
        self.inputs[relative] = digest
        state['profiles'][str(self.profile)]['inputs'][relative] = digest

    def publish(self, source, state):
        source = ordinary(source)
        before = filesystem(source).stat()
        digest = sha256(source)
        target = self.objects / (digest + '.jar')
        if target.exists():
            if sha256(target) != digest:
                raise StorageError(f'Shared runtime object is damaged: {target}. Existing evidence was not changed.')
        else:
            self.guard(state, cache=before.st_size, check_profiles=False)
            temp = self.objects / (uuid.uuid4().hex + '.tmp')
            try:
                shutil.copyfile(native_path(source), native_path(temp))
                after = filesystem(source).stat()
                if sha256(temp) != digest or (before.st_size, before.st_mtime_ns) != (after.st_size, after.st_mtime_ns):
                    raise StorageError(f'Input changed while staging: {source}')
                os.replace(temp, target)
            finally:
                if temp.exists():
                    temp.unlink()
        state['objects'][digest] = target.stat().st_size
        read_only(target)
        return target, digest

    @staticmethod
    def link(source, target):
        try:
            os.link(native_path(source), native_path(target))
        except OSError as error:
            raise StorageError('Shared palm runtimes require same-volume hard links; no full-copy fallback was made: ' + str(error)) from error

    def copy_candidate(self, source, destination, *, expected_sha256=None):
        destination = self.destination(destination)
        digest = sha256(source)
        if expected_sha256 is not None and digest != expected_sha256:
            raise StorageError('Selected production candidate no longer matches its required SHA-256')
        with self.locked() as state:
            self.guard(state, mutable=filesystem(source).stat().st_size)
            if destination.exists():
                raise StorageError('Refusing to replace an existing candidate JAR')
            filesystem(destination.parent).mkdir(parents=True, exist_ok=True)
            shutil.copyfile(native_path(ordinary(source)), native_path(destination))
            if sha256(destination) != digest or sha256(source) != digest:
                raise StorageError('Selected candidate changed during copying')
            self.sources[destination.relative_to(self.profile).as_posix()] = {'path': str(Path(source).absolute()), 'sha256': digest}
            self.pending.add(destination)

    def finalize_jar(self, path):
        path = self.destination(path)
        if path not in self.pending:
            raise StorageError('Only the new private fixture JAR may be finalized')
        with self.locked() as state:
            obj, digest = self.publish(path, state)
            temporary = path.with_name(path.name + '.link-' + uuid.uuid4().hex)
            try:
                self.link(obj, temporary)
                os.replace(native_path(temporary), native_path(path))
            finally:
                if temporary.exists():
                    temporary.unlink()
            self.record(state, path, digest)
            self.pending.remove(path)
        return digest

    def copy_runtime_tree(self, source, destination):
        destination = self.destination(destination)
        source = ordinary(source)
        libraries = destination.name == 'libraries'
        if libraries and self.library_source.exists():
            original_args = source / 'net/neoforged/neoforge/21.1.72/win_args.txt'
            shared_args = self.library_source / 'net/neoforged/neoforge/21.1.72/win_args.txt'
            if not shared_args.is_file() or (original_args.exists() and sha256(original_args) != sha256(shared_args)):
                raise StorageError('Shared server libraries do not match the existing NeoForge 21.1.72 argument file')
            source = ordinary(self.library_source)
        rows = files_in(source)
        if libraries:
            args = source / 'net/neoforged/neoforge/21.1.72/win_args.txt'
            if args.exists():
                for relative in set(re.findall(r'libraries[/\\][^;:\s\"]+\.jar', args.read_text())):
                    if not (source.parent / relative.replace('\\', '/')).is_file():
                        raise StorageError('Installed server dependency is missing: ' + relative)
        with self.locked() as state:
            self.guard(state, mutable=sum(filesystem(p).stat().st_size for p in rows if not (libraries and p.suffix == '.jar')))
            if destination.exists():
                raise StorageError('Refusing to overwrite an existing runtime tree')
            filesystem(destination).mkdir(parents=True)
            for path in rows:
                target = destination / path.relative_to(source)
                filesystem(target.parent).mkdir(parents=True, exist_ok=True)
                if libraries and path.suffix == '.jar':
                    obj, digest = self.publish(path, state)
                    self.link(obj, target)
                    self.record(state, target, digest)
                else:
                    shutil.copy2(native_path(path), native_path(target))

    def copy_world(self, source, destination):
        source = ordinary(source)
        destination = self.destination(destination)
        lock = source / 'session.lock'
        if os.name == 'nt' and lock.exists():
            kernel = ctypes.WinDLL('kernel32', use_last_error=True)
            kernel.CreateFileW.argtypes = [ctypes.c_wchar_p, ctypes.c_ulong, ctypes.c_ulong, ctypes.c_void_p, ctypes.c_ulong, ctypes.c_ulong, ctypes.c_void_p]
            kernel.CreateFileW.restype = ctypes.c_void_p
            kernel.CloseHandle.argtypes = [ctypes.c_void_p]
            handle = kernel.CreateFileW(str(lock), 0x80, 0, None, 3, 0, None)
            if handle == ctypes.c_void_p(-1).value:
                raise StorageError('Source world is in use; preserve it and stop its client before copying')
            kernel.CloseHandle(handle)
        rows = [p for p in files_in(source) if p.name != 'session.lock']
        before = {p.relative_to(source).as_posix(): (filesystem(p).stat().st_size, filesystem(p).stat().st_mtime_ns) for p in rows}
        with self.locked() as state:
            self.guard(state, mutable=sum(v[0] for v in before.values()))
            if destination.exists():
                raise StorageError('Refusing to overwrite a test world')
            shutil.copytree(native_path(source), native_path(destination), ignore=shutil.ignore_patterns('session.lock'))
            hashes = {}
            for p in rows:
                relative = p.relative_to(source).as_posix()
                digest = sha256(p)
                if before[relative] != (filesystem(p).stat().st_size, filesystem(p).stat().st_mtime_ns) or sha256(destination / relative) != digest:
                    raise StorageError('Source world changed while copying; incomplete new profile retained for inspection')
                hashes[relative] = digest
            atomic_json(self.profile / 'world-input.json', {'source': str(source), 'files': hashes, 'mutable_copy': True})

    @staticmethod
    def write_fixture(archive, path, member):
        info = ZipInfo(str(member), date_time=(1980, 1, 1, 0, 0, 0))
        info.compress_type = archive.compression
        info.create_system = 3
        info.external_attr = 0o100644 << 16
        archive.writestr(info, filesystem(path).read_bytes())

    def before_launch(self, profile):
        if Path(profile) != self.profile or self.pending:
            raise StorageError('All new fixture JARs must be finalized before launching')
        with self.locked() as state:
            self.guard(state)
            for relative, expected in self.inputs.items():
                if sha256(self.profile / relative) != expected:
                    raise StorageError('Runtime input changed before launch: ' + relative)
            record = state['profiles'][str(profile)]
            prepare_only = os.environ.get('PALM_PREPARE_ONLY') == '1'
            record['status'] = 'prepared' if prepare_only else 'launched'
            atomic_json(self.profile / 'palm-runtime.json', {
                'schema': 1, 'policy': self.limits, 'shared_store': str(self.root),
                'profile': str(profile), 'inputs': self.inputs,
                'selected_candidates': self.sources,
                'worlds': 'independent mutable copies', 'evidence': 'never automatically deleted',
            })
        if prepare_only:
            print(json.dumps({'prepared_only': True, 'profile': str(profile), 'shared_jar_inputs': len(self.inputs)}), flush=True)
            raise SystemExit(0)

    def evidence_folder(self, original):
        override = os.environ.get('PALM_TEST_EVIDENCE')
        if not override:
            return original
        path = self.destination(override)
        if path.exists():
            raise StorageError('Preserving existing evidence directory; choose a new profile')
        path.mkdir(parents=True, exist_ok=False)
        return path
