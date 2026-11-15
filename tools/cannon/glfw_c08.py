"""Run a bounded GLFW-only diagnostic with existing retail libraries, never new dependencies."""
from pathlib import Path
import argparse
import hashlib
import json
import os
import shutil
import subprocess
from datetime import datetime, timezone

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'build/cannon-c08-glfw'
JAVA = Path('C:/Program Files/Eclipse Adoptium/jdk-21.0.9.10-hotspot/bin')
RETAIL = ROOT / 'run/cannon-c08-retail-qualified'


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def write_json(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    with path.open('x', encoding='utf-8', newline='\n') as stream:
        json.dump(value, stream, indent=2)
        stream.write('\n')


def libraries():
    return [RETAIL / f'libraries/org/lwjgl/{name}/3.3.3/{name}-3.3.3.jar'
            for name in ('lwjgl', 'lwjgl-glfw')]


def prepare():
    assert not OUT.exists(), 'Preserve previous diagnostic attempts'
    OUT.mkdir(parents=True)
    artifact = ROOT / 'build/libs/britannia_mod-0.1.9-all.jar'
    shutil.copy2(artifact, OUT / artifact.name)
    tracked = ['docs/cannon/C08_RESULT.md', 'docs/cannon/C08_FINDINGS.md',
               'docs/cannon/evidence-c08/evidence-manifest.json', 'gradle.properties',
               'build.gradle']
    prior_crashes = sorted((ROOT / 'docs/cannon/evidence-c08').rglob('hs_err_pid*.log'))
    files = [ROOT / p for p in tracked] + libraries() + prior_crashes
    files += [RETAIL / 'C08Owner/natives' / n for n in ('glfw.dll', 'lwjgl.dll')]
    write_json(OUT / 'preflight.json', {
        'created_utc': datetime.now(timezone.utc).isoformat(),
        'head': subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip(),
        'branch': subprocess.check_output(['git', 'branch', '--show-current'], cwd=ROOT, text=True).strip(),
        'version': '0.1.9', 'artifact_sha256': digest(artifact),
        'files': {str(p.relative_to(ROOT)).replace('\\', '/'): {
            'bytes': p.stat().st_size, 'sha256': digest(p)} for p in files},
        'changes': 'Diagnostic source/harness only. No runtime dependencies, global graphics, production classes or existing evidence changed.'})
    classes = OUT / 'classes'
    classes.mkdir()
    subprocess.run([str(JAVA / 'javac.exe'), '-cp', os.pathsep.join(map(str, libraries())),
                    '-d', str(classes), str(ROOT / 'tools/cannon/glfw/C08GlfwProbe.java')], check=True)
    print(json.dumps({'prepared': str(OUT), 'artifact_sha256': digest(artifact)}))


def launch(attempt, seconds):
    assert attempt.replace('-', '').isalnum() and 30 <= seconds <= 1800
    dest = OUT / attempt
    assert OUT.exists() and not dest.exists(), 'Preserve previous diagnostic attempts'
    dest.mkdir()
    classpath = os.pathsep.join(map(str, [OUT / 'classes'] + libraries()))
    env = {k: v for k, v in os.environ.items() if k not in
           ('JAVA_TOOL_OPTIONS', 'JDK_JAVA_OPTIONS', '_JAVA_OPTIONS', 'MOD_CLASSES')
           and not k.startswith('ULTIMACRAFT_')}
    launches = []
    for label in ('A', 'B'):
        game = dest / label
        game.mkdir()
        command = [str(JAVA / 'java.exe'), '-Xmx128M',
                   '-Dorg.lwjgl.librarypath=' + str(RETAIL / 'C08Owner/natives'),
                   '-cp', classpath, 'C08GlfwProbe', label, str(seconds * 1000)]
        with (game / 'stdout.log').open('x', encoding='utf-8') as log:
            process = subprocess.Popen(command, cwd=game, env=env, stdin=subprocess.DEVNULL,
                                       stdout=log, stderr=subprocess.STDOUT,
                                       creationflags=subprocess.CREATE_NO_WINDOW)
        launches.append({'label': label, 'pid': process.pid, 'command': command})
    write_json(dest / 'launch.json', {'utc': datetime.now(timezone.utc).isoformat(),
                                     'seconds': seconds, 'processes': launches})
    print(json.dumps(launches))


def bridge(attempt):
    assert attempt.replace('-', '').isalnum()
    dest = OUT / attempt
    assert OUT.exists() and not dest.exists()
    dest.mkdir()
    subprocess.run([str(JAVA / 'javac.exe'), '-d', str(dest),
                    str(ROOT / 'tools/cannon/glfw/C08FocusBridge.java')], check=True)
    command = [str(JAVA / 'java.exe'), '-Xmx128M', '-cp', str(dest),
               'C08FocusBridge', '3600000']
    with (dest / 'stdout.log').open('x', encoding='utf-8') as log:
        process = subprocess.Popen(command, cwd=dest, stdin=subprocess.DEVNULL,
                                   stdout=log, stderr=subprocess.STDOUT,
                                   creationflags=subprocess.CREATE_NO_WINDOW)
    write_json(dest / 'launch.json', {'pid': process.pid, 'command': command,
                                     'scope': 'Owned neutral Swing window; no GLFW, external input or process access.'})
    print(json.dumps({'bridge_pid': process.pid}))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(__doc__)
    parser.add_argument('action', choices=('prepare', 'launch', 'bridge'))
    parser.add_argument('--attempt', default='baseline-01')
    parser.add_argument('--seconds', type=int, default=180)
    args = parser.parse_args()
    if args.action == 'prepare':
        prepare()
    elif args.action == 'bridge':
        bridge(args.attempt)
    else:
        launch(args.attempt, args.seconds)
