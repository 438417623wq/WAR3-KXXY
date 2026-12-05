"""Run already-built debug APK scenarios on one explicitly selected Android device."""
import argparse
import hashlib
import json
from pathlib import Path
import shlex
import subprocess
import time

ROOT = Path(__file__).resolve().parents[1]
MAPS = {
    "worm": ("Maps/FrozenThrone/Scenario/(12)WormWar.w3x", "worm-gameplay"),
    "td": ("Maps/FrozenThrone/Scenario/(6)BlizzardTD.w3x", "blizzardtd-gameplay"),
    "chasers": ("Maps/Scenario/(4)WarChasers.w3m", "warchasers-gameplay"),
}
PACKAGE = "com.war3.mobile"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("--adb", required=True)
    parser.add_argument("--serial", required=True)
    parser.add_argument("--map", choices=MAPS, action="append", dest="maps")
    parser.add_argument("--timeout", type=int, default=240)
    args = parser.parse_args()
    output = args.output.resolve()
    output.mkdir(parents=True, exist_ok=False)
    adb = [args.adb, "-s", args.serial]

    def run(*command, check=True):
        process = subprocess.run(adb + list(command), capture_output=True, timeout=30)
        if check and process.returncode:
            raise RuntimeError(process.stderr.decode("utf-8", errors="replace") + process.stdout.decode("utf-8", errors="replace"))
        return process.stdout

    def shell(*command, check=True):
        return run("shell", " ".join(shlex.quote(str(part)) for part in command), check=check).decode("utf-8", errors="replace").strip()

    package_info = shell("dumpsys", "package", PACKAGE)
    (output / "package.txt").write_text(package_info, encoding="utf-8")
    all_results = []
    for key in args.maps or MAPS:
        map_path, scenario_name = MAPS[key]
        evidence = output / key
        evidence.mkdir()
        config = ROOT / "tests" / "scenarios" / (scenario_name + ".json")
        token = hashlib.sha256(config.read_bytes()).hexdigest()[:20]
        stage = "/data/local/tmp/war3-scenario-" + token + ".json"
        target = "files/diag/scenario-input/" + scenario_name + ".json"
        shell("am", "force-stop", PACKAGE)
        shell("run-as", PACKAGE, "mkdir", "-p", "files/diag/scenario-input")
        run("push", str(config), stage)
        shell("run-as", PACKAGE, "cp", stage, target)
        actual = shell("run-as", PACKAGE, "sha256sum", target).split()[0]
        if actual != hashlib.sha256(config.read_bytes()).hexdigest():
            raise RuntimeError("Device scenario hash mismatch")
        map_hash = shell("run-as", PACKAGE, "sha256sum", "files/War3/" + map_path).split()[0]
        local_map_hash = hashlib.sha256((ROOT.parent / "war3data" / map_path).read_bytes()).hexdigest()
        if map_hash != local_map_hash:
            raise RuntimeError("Device map differs from original: " + map_path)
        previous = set(shell("run-as", PACKAGE, "ls", "files/diag/scenario", check=False).splitlines())
        launched = shell("am", "start", "-W", "-n", PACKAGE + "/.AndroidLauncher", "--es", "map", map_path,
                         "--es", "scenario", scenario_name)
        (evidence / "launch.txt").write_text(launched, encoding="utf-8")
        pid = shell("pidof", PACKAGE, check=False)
        deadline = time.monotonic() + args.timeout
        rows = []
        directory = None
        while time.monotonic() < deadline:
            current = set(shell("run-as", PACKAGE, "ls", "files/diag/scenario", check=False).splitlines())
            matches = [name for name in current - previous if name.startswith(scenario_name + ".json-")]
            if len(matches) > 1:
                raise RuntimeError("Ambiguous scenario evidence directories")
            if matches:
                directory = "files/diag/scenario/" + matches[0]
                text = shell("run-as", PACKAGE, "cat", directory + "/results.jsonl", check=False)
                try:
                    rows = [json.loads(line) for line in text.splitlines() if line.strip()]
                except json.JSONDecodeError:
                    rows = []
                if any(row.get("event") == "summary" for row in rows):
                    break
            if not shell("pidof", PACKAGE, check=False):
                break
            time.sleep(2)
        (evidence / "results.jsonl").write_text("".join(json.dumps(row, ensure_ascii=False) + "\n" for row in rows), encoding="utf-8")
        if directory:
            files = shell("run-as", PACKAGE, "ls", directory).splitlines()
            for filename in files:
                if filename.endswith(".png") and "/" not in filename:
                    (evidence / filename).write_bytes(run("exec-out", "run-as", PACKAGE, "cat", directory + "/" + filename))
        if pid.isdigit():
            logs = run("logcat", "-d", "--pid=" + pid, check=False)
            (evidence / "logcat.txt").write_bytes(logs)
        else:
            logs = b""
        summaries = [row for row in rows if row.get("event") == "summary"]
        passed = (len(summaries) == 1 and summaries[0].get("status") == "PASS"
                  and not any(row.get("status") == "FAIL" for row in rows)
                  and b"FATAL EXCEPTION" not in logs)
        result = {"map": map_path, "status": "PASS" if passed else "FAIL", "mapSha256": map_hash,
                  "configSha256": actual, "pid": pid, "summary": summaries,
                  "failures": [row for row in rows if row.get("status") == "FAIL"]}
        all_results.append(result)
        (output / "results.json").write_text(json.dumps(all_results, ensure_ascii=False, indent=2), encoding="utf-8")
        print(json.dumps(result, ensure_ascii=False), flush=True)
        shell("am", "force-stop", PACKAGE)
    return 0 if all(row["status"] == "PASS" for row in all_results) else 1


if __name__ == "__main__":
    raise SystemExit(main())
