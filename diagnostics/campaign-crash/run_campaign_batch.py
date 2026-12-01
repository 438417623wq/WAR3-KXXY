"""Batch desktop compatibility run over the Frozen Throne campaign maps.

Runs the desktop probe (Storm MPQ backend) on every map, forces a snapshot at
N ticks and exits, then classifies the outcome. Evidence is written under
diagnostics/campaign-crash/batch/ so that it can be cited in the delivery doc.
"""
import json
import os
import re
import shutil
import subprocess
import sys
import time

ROOT = os.path.dirname(os.path.abspath(__file__))
WARSMASH = os.path.abspath(os.path.join(ROOT, "..", ".."))
WORK = os.path.join(ROOT, "desktop-run")
# The output directory is overridable so a new round of evidence never overwrites
# previous (cited) evidence. Default keeps the historical location.
OUT = os.path.join(ROOT, os.environ.get("BATCH_OUT", "batch"))
JAVA = r"C:\Program Files\Eclipse Adoptium\jdk-21.0.13.9-hotspot\bin\java.exe"
LIBPATH = os.path.join(WARSMASH, "native", "build-windows")
TOOLBIN = os.path.join(WARSMASH, ".tools", "llvm-mingw-20261117-ucrt-x86_64", "bin")
CP = open(os.path.join(WORK, "cp.txt"), encoding="utf-8").read().strip()
INI = os.path.join(WORK, "probe.ini")

SNAPSHOT_TICKS = int(os.environ.get("SNAPSHOT_TICKS", "300"))
TIMEOUT = int(os.environ.get("MAP_TIMEOUT", "240"))

FATAL_PATTERNS = (
    'FATAL EXCEPTION',
    'Exception in thread',
    'OutOfMemoryError',
)
# Exceptions that the engine logs and recovers from (for example a missing
# ReplaceableTextures\\.blp in the menu skin). They are recorded but never
# counted as a crash.
BENIGN_HINTS = ('input == null!',)


def classify(log, timed_out, returncode):
    if timed_out:
        return "TIMEOUT", "did not finish within %ds" % TIMEOUT
    reached = "SNAPSHOT_%d" % SNAPSHOT_TICKS in log or "RUN_300_TICKS" in log
    fatal = [p for p in FATAL_PATTERNS if p in log]
    if fatal:
        return ("CRASH_AFTER_RUN" if reached else "CRASH"), fatal[0]
    if reached:
        return "PASS", "reached snapshot %d" % SNAPSHOT_TICKS
    return "NO_SNAPSHOT", "exit=%s, never reached snapshot" % returncode


def first_error(log):
    lines = log.splitlines()
    for i, line in enumerate(lines):
        if "Exception in thread" in line or "FATAL EXCEPTION" in line:
            cause = ""
            for follow in lines[i:i + 40]:
                if follow.startswith("Caused by"):
                    cause = follow.strip()
                    break
            return (line.strip() + (" | " + cause if cause else ""))[:400]
    return ""


def main():
    os.makedirs(OUT, exist_ok=True)
    maps = [l.strip() for l in open(os.path.join(ROOT, "campaign-maps.txt"), encoding="utf-8") if l.strip()]
    if len(sys.argv) > 1:
        maps = [m for m in maps if any(a.lower() in m.lower() for a in sys.argv[1:])]
    env = dict(os.environ)
    env["PATH"] = TOOLBIN + os.pathsep + env.get("PATH", "")
    results = []
    for index, map_path in enumerate(maps, 1):
        name = os.path.basename(map_path).rsplit(".", 1)[0]
        log_path = os.path.join(OUT, name + ".log")
        print("[%d/%d] %s" % (index, len(maps), map_path), flush=True)
        cmd = [
            JAVA, "-cp", CP,
            "-Djava.library.path=" + LIBPATH,
            "-Dwarsmash.mpq.backend=storm",
            "-Dwarsmash.probe.snapshotTicks=%d" % SNAPSHOT_TICKS,
            "-Dwarsmash.probe.exitAtSnapshot=true",
            "com.etheller.warsmash.desktop.DesktopLauncher",
            "-ini", INI, "-loadfile", map_path, "-nolog",
        ]
        started = time.time()
        timed_out = False
        try:
            proc = subprocess.run(cmd, cwd=WORK, env=env, capture_output=True, text=True,
                                  encoding="utf-8", errors="replace", timeout=TIMEOUT)
            out, code = proc.stdout + "\n" + proc.stderr, proc.returncode
        except subprocess.TimeoutExpired as exc:
            timed_out = True
            out = (exc.stdout or "") + "\n" + (exc.stderr or "")
            if isinstance(out, bytes):
                out = out.decode("utf-8", "replace")
            code = None
        open(log_path, "w", encoding="utf-8").write(out)
        status, reason = classify(out, timed_out, code)
        png = os.path.join(WORK, "diag", "maps", "probe.png")
        if os.path.exists(png) and status in ("PASS", "CRASH_AFTER_RUN"):
            shutil.copyfile(png, os.path.join(OUT, name + ".png"))
        row = {
            "map": map_path,
            "status": status,
            "reason": reason,
            "first_error": first_error(out),
            "seconds": round(time.time() - started, 1),
        }
        results.append(row)
        print("    -> %s (%s) %ss" % (status, reason, row["seconds"]), flush=True)
        with open(os.path.join(OUT, "results.jsonl"), "w", encoding="utf-8") as fh:
            for r in results:
                fh.write(json.dumps(r, ensure_ascii=False) + "\n")
    passed = sum(1 for r in results if r["status"] == "PASS")
    print("\n%d/%d PASS" % (passed, len(results)))
    for r in results:
        if r["status"] != "PASS":
            print("  %-22s %-16s %s" % (os.path.basename(r["map"]), r["status"], r["first_error"] or r["reason"]))


if __name__ == "__main__":
    main()
