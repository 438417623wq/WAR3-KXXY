"""Builds a runtime matrix CSV for the shipped standard melee/scenario maps.

Categories:
  standard-classic  -> Maps/*.w3m|*.w3x          (classic melee, 1.27 data)
  standard-tft      -> Maps/FrozenThrone/**      (TFT melee)
  standard-scenario -> Maps/Scenario/**          (Blizzard scenarios)

Campaign maps are handled by the campaign batch, not here.
"""
import argparse
import csv
import hashlib
from pathlib import Path


def sha256(path):
    digest = hashlib.sha256()
    with path.open('rb') as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b''):
            digest.update(chunk)
    return digest.hexdigest()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--maps', required=True)
    parser.add_argument('--output', required=True)
    args = parser.parse_args()

    root = Path(args.maps).resolve()
    rows = []
    for path in sorted(root.rglob('*'), key=lambda p: str(p).lower()):
        if not path.is_file() or path.suffix.lower() not in ('.w3x', '.w3m'):
            continue
        relative = path.relative_to(root).as_posix()
        parts = relative.lower().split('/')
        if 'campaign' in parts or 'download' in parts:
            continue
        if parts[0] == 'frozenThrone'.lower():
            category = 'standard-tft'
        elif parts[0] == 'scenario':
            category = 'standard-scenario'
        elif len(parts) == 1:
            category = 'standard-classic'
        else:
            continue
        rows.append({
            'path': 'Maps/' + relative,
            'bytes': path.stat().st_size,
            'sha256': sha256(path),
            'category': category,
            'desktop_stage': 'PENDING',
            'android_stage': 'PENDING',
            'runtime_300_ticks': 'NOT_TESTED',
            'failure_class': '',
        })

    out = Path(args.output)
    out.parent.mkdir(parents=True, exist_ok=True)
    with out.open('w', newline='', encoding='utf-8-sig') as handle:
        writer = csv.DictWriter(handle, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)

    counts = {}
    for row in rows:
        counts[row['category']] = counts.get(row['category'], 0) + 1
    print('maps=%d %s' % (len(rows), counts))


if __name__ == '__main__':
    main()
