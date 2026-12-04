"""Summarize desktop batch shards: pass/fail counts and failure classification."""
import argparse
import glob
import json
import re
from pathlib import Path

FAILURE_PATTERNS = [
    ('NATIVE_MISSING', re.compile(r'no native implementation')),
    ('JASS_ERROR', re.compile(r'(Syntax error|Unable to spawn jass thread|Undefined function)', re.I)),
    ('OUT_OF_MEMORY', re.compile(r'OutOfMemoryError')),
    ('GL_ERROR', re.compile(r'(GL_INVALID|glGetError)', re.I)),
    ('NULL_POINTER', re.compile(r'NullPointerException')),
    ('INDEX_OOB', re.compile(r'(IndexOutOfBoundsException|ArrayIndexOutOfBounds)')),
    ('IO_ERROR', re.compile(r'IOException')),
    ('FATAL', re.compile(r'FATAL EXCEPTION|Exception in thread')),
]


def classify(run_dir):
    log = Path(run_dir) / 'runtime.log'
    if not log.is_file():
        return 'NO_LOG'
    text = log.read_text(encoding='utf-8', errors='replace')
    for name, pattern in FAILURE_PATTERNS:
        match = pattern.search(text)
        if match:
            return name
    return 'UNKNOWN'


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--glob', default='diagnostics/r8/batch-shard*/results.jsonl')
    parser.add_argument('--matrix', default='diagnostics/r7/standard-matrix.csv')
    parser.add_argument('--out', default='diagnostics/r8/standard-summary.json')
    args = parser.parse_args()

    seen = {}
    for path in sorted(glob.glob(args.glob)):
        batch = Path(path).parent
        for line in Path(path).read_text(encoding='utf-8-sig').splitlines():
            line = line.strip()
            if not line:
                continue
            row = json.loads(line)
            run_dir = batch / __import__('hashlib').sha256(row['map'].encode()).hexdigest()[:20]
            if row['status'] != 'RUN_300_TICKS':
                row['failure_class'] = classify(run_dir)
            seen[row['map']] = row

    total = sum(1 for _ in Path(args.matrix).read_text(encoding='utf-8-sig').splitlines()) - 1
    passed = sum(1 for r in seen.values() if r['status'] == 'RUN_300_TICKS')
    failures = {k: v for k, v in seen.items() if v['status'] != 'RUN_300_TICKS'}
    classes = {}
    for row in failures.values():
        classes[row['failure_class']] = classes.get(row['failure_class'], 0) + 1

    summary = {
        'matrix_total': total,
        'tested': len(seen),
        'passed_300_ticks': passed,
        'failed': len(failures),
        'pass_rate_of_tested': round(100.0 * passed / len(seen), 2) if seen else 0.0,
        'pass_rate_of_matrix': round(100.0 * passed / total, 2) if total else 0.0,
        'failure_classes': classes,
        'failures': [{'map': k, 'status': v['status'], 'class': v.get('failure_class')}
                     for k, v in sorted(failures.items())],
        'note': 'RUN_300_TICKS means the map reached MAIN_INITIALIZED and simulated 300 ticks without a fatal error. It is not a claim of full gameplay correctness.',
    }
    Path(args.out).write_text(json.dumps(summary, indent=2, ensure_ascii=False), encoding='utf-8')
    print(json.dumps(summary, indent=2, ensure_ascii=False))


if __name__ == '__main__':
    main()
