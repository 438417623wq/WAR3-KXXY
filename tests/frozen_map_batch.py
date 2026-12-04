"""Run the standard-map matrix against an immutable copy of the desktop classpath.

Gradle rebuilds `core/build/classes` and `desktop/build/classes` in place, so a batch that
runs while anything invokes `:desktop:classes` starts seeing half-written classes and every
map "fails" with NoClassDefFoundError. This driver snapshots the classpath first and only ever
starts JVMs against the snapshot, which also makes the evidence reproducible after the source
tree moves on.

Usage:
  python tests/frozen_map_batch.py --matrix <csv> --output <dir> --freeze <dir>
                                   [--timeout 300] [--shard i/n]
"""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WAR3DATA = (ROOT.parent / 'war3data').resolve()
CLASSES = ['core/build/classes/java/main', 'desktop/build/classes/java/main',
           'shared/build/classes/java/main', 'jassparser/build/classes/java/main',
           'fdfparser/build/classes/java/main']


def load_classpath():
    entries = json.loads((ROOT / 'diagnostics' / 'desktop-runtime-classpath.json').read_text(encoding='utf-8'))
    if isinstance(entries, str):
        entries = [entries]
    return [Path(e) for e in entries if e and Path(e).exists()]


def tree_digest(path):
    digest = hashlib.sha256()
    for file in sorted(path.rglob('*')):
        if file.is_file():
            digest.update(str(file.relative_to(path)).encode('utf-8'))
            digest.update(file.read_bytes())
    return digest.hexdigest()


def freeze(entries, target: Path):
    """Copy directory/jar entries into `target`; returns the frozen classpath and identity rows."""
    if target.exists():
        shutil.rmtree(target)
    target.mkdir(parents=True)
    frozen = []
    identity = []
    for index, entry in enumerate(entries):
        destination = target / ('%02d-%s' % (index, entry.name))
        if entry.is_dir():
            shutil.copytree(entry, destination)
            sha = tree_digest(destination)
        else:
            shutil.copy2(entry, destination)
            sha = hashlib.sha256(destination.read_bytes()).hexdigest()
        frozen.append(str(destination))
        identity.append({'source': str(entry), 'copy': str(destination), 'sha256': sha})
    return frozen, identity


def write_ini(path: Path):
    ini = '[DataSources]\nCount=6\n'
    for i, name in enumerate(('war3.mpq', 'War3x.mpq', 'War3xLocal.mpq', 'war3patch.mpq')):
        ini += 'Type%02d=MPQ\nPath%02d="%s"\n' % (i, i, WAR3DATA / name)
    ini += 'Type04=Folder\nPath04="%s"\n' % (ROOT / 'resources')
    ini += 'Type05=Folder\nPath05="%s"\n' % WAR3DATA
    ini += ('[GamingNetwork]\nServer=warsmash.net\n[Emulator]\nMaxPlayers=16\nGameVersion=1\n'
            'CatchCursor=0\nEnableMusic=0\nInputHotkeyMode=1\n')
    path.write_text(ini, encoding='utf-8')


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--matrix', required=True)
    parser.add_argument('--output', required=True)
    parser.add_argument('--freeze', required=True)
    parser.add_argument('--timeout', type=int, default=300)
    parser.add_argument('--shard', default=None, help='i/n, round-robin')
    args = parser.parse_args()

    java = Path(os.environ.get('JAVA_HOME', '')) / 'bin' / 'java.exe'
    if not java.is_file():
        java = Path(shutil.which('java') or '')
    if not java.is_file():
        sys.exit('java not found; set JAVA_HOME')

    classpath, identity = freeze(load_classpath(), Path(args.freeze).resolve())
    out = Path(args.output).resolve()
    out.mkdir(parents=True, exist_ok=True)
    (out / 'build-identity.json').write_text(json.dumps({
        'java': str(java),
        'frozenAt': time.strftime('%Y-%m-%dT%H:%M:%S'),
        'entries': identity,
    }, indent=2), encoding='utf-8')

    rows = []
    text = Path(args.matrix).read_text(encoding='utf-8-sig').splitlines()
    header = text[0].split(',')
    import csv
    rows = list(csv.DictReader(text))
    if args.shard:
        index, count = (int(x) for x in args.shard.split('/'))
        rows = rows[index::count]

    env = dict(os.environ)
    env['PATH'] = str(ROOT / '.tools' / 'llvm-mingw-20261117-ucrt-x86_64' / 'bin') + os.pathsep + env.get('PATH', '')

    for row in rows:
        token = hashlib.sha256(row['path'].encode('utf-8')).hexdigest()[:20]
        run = out / token
        result_path = run / 'result.json'
        if result_path.exists():
            continue
        run.mkdir(exist_ok=True)
        write_ini(run / 'probe.ini')
        command = [str(java), '-Xmx1100m', '-Dfile.encoding=UTF-8', '-Dwarsmash.mpq.backend=storm',
                   '-Dwarsmash.probe.exitAfter300=true',
                   '-Djava.library.path=' + str(ROOT / 'native' / 'build-windows'),
                   '-cp', os.pathsep.join(classpath),
                   'com.etheller.warsmash.desktop.DesktopLauncher',
                   '-window', '-nolog', '-ini', 'probe.ini', '-loadfile',
                   (WAR3DATA / row['path']).as_posix()]
        result = {'map': row['path'], 'sha256': row['sha256'], 'status': 'NOT_STARTED'}
        started = time.time()
        try:
            with (run / 'runtime.log').open('wb') as log:
                process = subprocess.Popen(command, cwd=run, env=env, stdout=log, stderr=subprocess.STDOUT)
                try:
                    result['exit_code'] = process.wait(timeout=args.timeout)
                except subprocess.TimeoutExpired:
                    process.kill()
                    result['exit_code'] = process.wait()
                    result['status'] = 'TIMEOUT'
            progress = run / 'diag' / 'maps' / 'latest.json'
            if progress.exists():
                data = json.loads(progress.read_text(encoding='utf-8'))
                result['progress'] = data
                if data.get('map') and data.get('runtime_300_ticks'):
                    result['status'] = 'RUN_300_TICKS'
            if result['status'] == 'NOT_STARTED':
                result['status'] = 'EXIT_WITHOUT_300_TICKS'
        except Exception as error:  # noqa: BLE001 - recorded, never swallowed
            result['status'] = 'HARNESS_ERROR'
            result['error'] = repr(error)
        result['elapsed_s'] = round(time.time() - started, 1)
        result_path.write_text(json.dumps(result, indent=2, ensure_ascii=False), encoding='utf-8')
        with (out / 'results.jsonl').open('a', encoding='utf-8') as handle:
            handle.write(json.dumps(result, ensure_ascii=False) + '\n')
        print(row['path'], result['status'], flush=True)


if __name__ == '__main__':
    main()
