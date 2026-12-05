"""Run the three original Scenario maps and require completed gameplay assertions.

Run after :desktop:exportRuntimeClasspath. Output must be a new directory.
"""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]
MAPS = {
    "worm": ("Maps/FrozenThrone/Scenario/(12)WormWar.w3x", "worm-gameplay.json", 2000),
    "td": ("Maps/FrozenThrone/Scenario/(6)BlizzardTD.w3x", "blizzardtd-gameplay.json", 4200),
    "chasers": ("Maps/Scenario/(4)WarChasers.w3m", "warchasers-gameplay.json", 1200),
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--map", choices=MAPS, action="append", dest="maps")
    parser.add_argument("--timeout", type=int, default=240)
    args = parser.parse_args()
    output = args.output.resolve()
    output.mkdir(parents=True, exist_ok=False)
    results = []
    for key in args.maps or MAPS:
        relative, config_name, fallback_tick = MAPS[key]
        map_path = ROOT.parent / "war3data" / relative
        config = ROOT / "tests" / "scenarios" / config_name
        evidence = output / key
        before = hashlib.sha256(map_path.read_bytes()).hexdigest()
        command = [sys.executable, "-I", str(ROOT / "tests" / "r6_desktop_probe.py"),
                   str(evidence), str(map_path), "--backend", "storm", "--ticks", str(fallback_tick),
                   "--timeout", str(args.timeout), "--prop", "warsmash.diag.scenario=" + str(config)]
        process = subprocess.run(command, cwd=ROOT)
        rows = []
        for path in evidence.glob("diag/scenario/*/results.jsonl"):
            rows.extend(json.loads(line) for line in path.read_text(encoding="utf-8").splitlines() if line.strip())
        summaries = [row for row in rows if row.get("type") == "summary" or row.get("event") == "summary"]
        failures = [row for row in rows if row.get("status") == "FAIL"]
        text = "\n".join(path.read_text(encoding="utf-8", errors="replace") for path in evidence.glob("Logs/*.err.log"))
        exit_path = evidence / "exit.json"
        exit_result = json.loads(exit_path.read_text(encoding="utf-8")) if exit_path.is_file() else {}
        unchanged = before == hashlib.sha256(map_path.read_bytes()).hexdigest()
        passed = (process.returncode == 0 and exit_result.get("exitCode") == 0
                  and len(summaries) == 1 and summaries[0].get("status") == "PASS"
                  and not failures and not exit_result.get("timedOut", True) and unchanged)
        result = {"map": relative, "status": "PASS" if passed else "FAIL", "mapSha256": before,
                  "originalUnchanged": unchanged, "scenario": str(config), "evidence": str(evidence),
                  "summary": summaries, "failures": failures, "process": exit_result,
                  "missingNatives": sorted(set(re.findall(r"no native implementation: ([^\s]+)", text))),
                  "missingAbilities": sorted(set(re.findall(r"MISSING_ABILITY code=([^\r\n]+)", text)))}
        results.append(result)
        print(json.dumps({"map": key, "status": result["status"], "failures": failures}, ensure_ascii=False), flush=True)
        (output / "results.json").write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding="utf-8")
    return 0 if all(result["status"] == "PASS" for result in results) else 1


if __name__ == "__main__":
    raise SystemExit(main())
