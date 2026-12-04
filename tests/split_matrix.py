"""Split a matrix CSV into N round-robin shards."""
import argparse
import csv
from pathlib import Path


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('matrix')
    parser.add_argument('--shards', type=int, required=True)
    parser.add_argument('--outdir', required=True)
    args = parser.parse_args()

    with Path(args.matrix).open(encoding='utf-8-sig') as handle:
        rows = list(csv.DictReader(handle))
        fields = list(rows[0].keys())

    outdir = Path(args.outdir)
    outdir.mkdir(parents=True, exist_ok=True)
    for index in range(args.shards):
        subset = rows[index::args.shards]
        target = outdir / ('shard-%d.csv' % index)
        with target.open('w', newline='', encoding='utf-8-sig') as handle:
            writer = csv.DictWriter(handle, fieldnames=fields)
            writer.writeheader()
            writer.writerows(subset)
        print('%s rows=%d' % (target, len(subset)))


if __name__ == '__main__':
    main()
