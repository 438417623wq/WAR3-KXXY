#!/usr/bin/env python3
"""R6 desktop probe driver.

Runs the desktop launcher against a map with a freshly exported runtime classpath,
capturing evidence (ini, identity, stdout/stderr, diag/, Logs/) into a new directory.

The PowerShell variant (tests/r6_desktop_probe.ps1) is kept for reference, but this
driver is preferred because the harness PowerShell environment can contain
case-duplicate variables (HTTPS_PROXY/https_proxy) that break Start-Process.

Usage:
  python tests/r6_desktop_probe.py <output_dir> <map.w3x> [--ticks 400] [--timeout 300]
                                   [--prop k=v]... [--backend java|storm]
"""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import time

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WAR3DATA = os.path.normpath(os.path.join(ROOT, '..', 'war3data'))


def load_classpath():
    cp_json = os.path.join(ROOT, 'diagnostics', 'desktop-runtime-classpath.json')
    if not os.path.isfile(cp_json):
        sys.exit('Run :desktop:exportRuntimeClasspath first: ' + cp_json)
    with open(cp_json, encoding='utf-8') as handle:
        entries = json.load(handle)
    if isinstance(entries, str):
        entries = [entries]
    existing = [e for e in entries if os.path.exists(e)]
    missing_jars = [e for e in entries if e.lower().endswith('.jar') and not os.path.exists(e)]
    if missing_jars:
        sys.exit('Classpath jars missing: ' + ', '.join(missing_jars))
    if not existing:
        sys.exit('Runtime classpath is empty')
    return existing


def write_ini(path, backend):
    ini = f"""[DataSources]
Count=6
Type00=MPQ
Path00="{WAR3DATA}\\war3.mpq"
Type01=MPQ
Path01="{WAR3DATA}\\War3x.mpq"
Type02=MPQ
Path02="{WAR3DATA}\\War3xLocal.mpq"
Type03=MPQ
Path03="{WAR3DATA}\\war3patch.mpq"
Type04=Folder
Path04="{ROOT}\\resources"
Type05=Folder
Path05="{WAR3DATA}"
[GamingNetwork]
Server=warsmash.net
[Emulator]
MaxPlayers=16
GameVersion=1
CatchCursor=0
EnableMusic=0
InputHotkeyMode=1
"""
    with open(path, 'w', encoding='utf-8', newline='\n') as handle:
        handle.write(ini)


def sha256(path):
    digest = hashlib.sha256()
    with open(path, 'rb') as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b''):
            digest.update(chunk)
    return digest.hexdigest()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('output')
    parser.add_argument('map')
    parser.add_argument('--ticks', type=int, default=300)
    parser.add_argument('--timeout', type=int, default=300)
    parser.add_argument('--prop', action='append', default=[])
    parser.add_argument('--backend', choices=['java', 'storm'], default='java')
    parser.add_argument('--force', action='store_true')
    args = parser.parse_args()

    output = os.path.abspath(args.output)
    if os.path.isdir(output):
        if not args.force:
            sys.exit('Evidence directory already exists: ' + output)
        shutil.rmtree(output)
    os.makedirs(output)

    entries = load_classpath()
    ini_path = os.path.join(output, 'probe.ini')
    write_ini(ini_path, args.backend)

    java = os.path.join(os.environ.get('JAVA_HOME', ''), 'bin', 'java.exe')
    if not os.path.isfile(java):
        java = shutil.which('java')
    if not java:
        sys.exit('JAVA_HOME is not set to a JDK and java is not on PATH')

    props = list(args.prop) or ['warsmash.diag.startup=true']
    cmd = [java, '-Xmx1800m']
    for prop in props:
        cmd += ['-D' + prop]
    cmd += ['-Dwarsmash.probe.exitAtSnapshot=true', f'-Dwarsmash.probe.snapshotTicks={args.ticks}']
    if args.backend == 'storm':
        cmd += ['-Dwarsmash.mpq.backend=storm',
                '-Djava.library.path=' + os.path.join(ROOT, 'native', 'build-windows')]
    cmd += ['-cp', os.pathsep.join(entries), 'com.etheller.warsmash.desktop.DesktopLauncher',
            '-window', '-ini', ini_path, '-loadfile', os.path.abspath(args.map)]

    identity = {
        'map': os.path.abspath(args.map),
        'mapSha256': sha256(args.map),
        'ticks': args.ticks,
        'backend': args.backend,
        'properties': props,
        'command': cmd,
        'startedAt': time.strftime('%Y-%m-%dT%H:%M:%S'),
        'classpathFiles': [
            {'path': e, 'bytes': os.path.getsize(e), 'sha256': sha256(e)}
            for e in entries if os.path.isfile(e)
        ],
    }
    with open(os.path.join(output, 'identity.json'), 'w', encoding='utf-8') as handle:
        json.dump(identity, handle, indent=2)

    env = dict(os.environ)
    if args.backend == 'storm':
        env['PATH'] = os.path.join(ROOT, '.tools', 'llvm-mingw-20261117-ucrt-x86_64', 'bin') + os.pathsep + env.get('PATH', '')

    stdout_path = os.path.join(output, 'stdout.log')
    stderr_path = os.path.join(output, 'stderr.log')
    started = time.time()
    with open(stdout_path, 'wb') as out, open(stderr_path, 'wb') as err:
        process = subprocess.Popen(cmd, cwd=output, stdout=out, stderr=err, env=env)
        try:
            code = process.wait(timeout=args.timeout)
            timed_out = False
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()
            code = None
            timed_out = True

    result = {
        'exitCode': code,
        'timedOut': timed_out,
        'elapsedSeconds': round(time.time() - started, 1),
        'finishedAt': time.strftime('%Y-%m-%dT%H:%M:%S'),
    }
    with open(os.path.join(output, 'exit.json'), 'w', encoding='utf-8') as handle:
        json.dump(result, handle, indent=2)
    print(json.dumps(result))
    return 0


if __name__ == '__main__':
    sys.exit(main())
