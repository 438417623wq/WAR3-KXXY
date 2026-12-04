#!/usr/bin/env python3
"""Device acceptance driver: launch the app with diag switches, screenshot, collect logcat.

The glue/menu UI is GL-drawn and its hit-testing uses a different coordinate space than
`screencap`, so adb `input tap` cannot address widgets reliably. This driver uses the
debug-only intent bridge in AndroidLauncher instead, which sets the engine's existing
`warsmash.diag.*` properties before the first screen is built.

Usage:
  python tests/device_driver.py --out <dir> --shot <name.png> [--sleep 30]
                                [--ez KEY true]... [--es KEY value]... [--expect-regex RE]
"""
import argparse
import re
import subprocess
import sys
import time
from pathlib import Path

ADB = r'C:\Users\Administrator\AppData\Local\Android\Sdk\platform-tools\adb.exe'
SERIAL = '2d77a485'
PKG = 'com.war3.mobile'


def adb(*args, capture=True, timeout=120):
    command = [ADB, '-s', SERIAL] + list(args)
    if capture:
        return subprocess.run(command, capture_output=True, timeout=timeout)
    return subprocess.run(command, timeout=timeout)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--out', required=True)
    parser.add_argument('--shot', required=True)
    parser.add_argument('--sleep', type=int, default=30)
    parser.add_argument('--ez', action='append', default=[])
    parser.add_argument('--es', action='append', default=[])
    parser.add_argument('--activity', default='.AndroidLauncher')
    parser.add_argument('--expect', action='append', default=[],
                        help='regex that must appear in logcat (repeatable)')
    parser.add_argument('--forbid', action='append', default=['FATAL EXCEPTION'])
    parser.add_argument('--keep-logcat', default=None)
    parser.add_argument('--no-force-stop', action='store_true')
    args = parser.parse_args()

    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)

    if not args.no_force_stop:
        adb('shell', 'am', 'force-stop', PKG, capture=False)
        adb('logcat', '-c', capture=False)
        time.sleep(2)

    extras = []
    for item in args.ez:
        key, _, value = item.partition('=')
        extras += ['--ez', key, value or 'true']
    for item in args.es:
        key, _, value = item.partition('=')
        extras += ['--es', key, value]
    start = adb('shell', 'am', 'start', '-n', '%s/%s' % (PKG, args.activity), *extras)
    print(start.stdout.decode('utf-8', 'replace').strip())

    time.sleep(args.sleep)

    shot_path = out / args.shot
    if shot_path.exists():
        shot_path.unlink()
    with shot_path.open('wb') as handle:
        subprocess.run([ADB, '-s', SERIAL, 'exec-out', 'screencap', '-p'], stdout=handle, timeout=90)

    logcat = adb('logcat', '-d', timeout=180).stdout.decode('utf-8', 'replace')
    log_path = out / (args.keep_logcat or (args.shot.replace('.png', '') + '.logcat.txt'))
    log_path.write_text(logcat, encoding='utf-8')

    pid_result = adb('shell', 'pidof', PKG).stdout.decode('utf-8', 'replace').strip()
    report = {
        'shot': str(shot_path),
        'shot_bytes': shot_path.stat().st_size if shot_path.exists() else 0,
        'logcat': str(log_path),
        'pid': pid_result,
        'alive': bool(pid_result),
        'fatals': [pat for pat in args.forbid if re.search(pat, logcat)],
        'expected_found': {pat: bool(re.search(pat, logcat)) for pat in args.expect},
    }
    print(report)
    return 0


if __name__ == '__main__':
    sys.exit(main())
