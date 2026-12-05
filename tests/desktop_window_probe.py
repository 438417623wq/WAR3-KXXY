"""Bounded native desktop menu checks, restricted to the process launched for this run."""
import argparse
import ctypes
from ctypes import wintypes
import json
import os
from pathlib import Path
import subprocess
import time

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("action", choices=["start", "capture", "click", "key", "wheel"])
    parser.add_argument("directory", type=Path)
    parser.add_argument("values", nargs="*")
    args = parser.parse_args()
    directory = args.directory.resolve()
    if args.action == "start":
        directory.mkdir(parents=True, exist_ok=False)
        entries = json.loads((ROOT / "diagnostics/desktop-runtime-classpath.json").read_text())
        game = ROOT.parent / "war3data"
        sources = [("MPQ", game / name) for name in ("war3.mpq", "War3x.mpq", "War3xLocal.mpq", "war3patch.mpq")]
        sources += [("Folder", ROOT / "resources"), ("Folder", game)]
        text = "[DataSources]\nCount=6\n"
        for i, (kind, path) in enumerate(sources):
            text += f'Type{i:02d}={kind}\nPath{i:02d}="{path}"\n'
        text += "[GamingNetwork]\nServer=warsmash.net\n[Emulator]\nMaxPlayers=16\nGameVersion=1\nCatchCursor=0\nEnableMusic=0\nInputHotkeyMode=1\n"
        ini = directory / "probe.ini"
        ini.write_text(text, encoding="utf-8")
        env = dict(os.environ)
        env["PATH"] = str(ROOT / ".tools/llvm-mingw-20261117-ucrt-x86_64/bin") + os.pathsep + env.get("PATH", "")
        command = ["java", "-Xmx1800m", "-Dwarsmash.mpq.backend=storm", "-Djava.library.path=" + str(ROOT / "native/build-windows"),
                   "-Dwarsmash.probe.exitAtSnapshot=true", "-Dwarsmash.probe.snapshotTicks=600",
                   "-cp", os.pathsep.join(entries), "com.etheller.warsmash.desktop.DesktopLauncher", "-window", "-ini", str(ini)]
        with (directory / "launcher.log").open("wb") as log:
            process = subprocess.Popen(command, cwd=directory, env=env, stdout=log, stderr=subprocess.STDOUT)
            (directory / "process.json").write_text(json.dumps({"pid": process.pid, "command": command}), encoding="utf-8")
            if args.values == ["td"]:
                import sys
                def action(kind, *values):
                    subprocess.run([sys.executable, "-I", str(Path(__file__).resolve()), kind, str(directory),
                                    *map(str, values)], check=True, timeout=15)
                time.sleep(12)
                action("capture", "main-menu")
                action("click", 974, 170)
                time.sleep(2)
                action("capture", "single-player")
                action("click", 973, 457)
                time.sleep(5)
                action("click", 714, 162)
                time.sleep(1)
                action("capture", "map-list")
                action("click", 499, 106)
                time.sleep(3)
                action("capture", "td-selected")
                action("click", 979, 594)
            try:
                code = process.wait(timeout=600)
                result = {"exitCode": code, "timedOut": False}
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()
                result = {"exitCode": process.returncode, "timedOut": True}
            (directory / "exit.json").write_text(json.dumps(result), encoding="utf-8")
            print(json.dumps(result))
        return

    pid = json.loads((directory / "process.json").read_text())["pid"]
    user = ctypes.WinDLL("user32", use_last_error=True)
    user.SetProcessDPIAware()
    callback_type = ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HWND, wintypes.LPARAM)
    user.GetWindowThreadProcessId.argtypes = [wintypes.HWND, ctypes.POINTER(wintypes.DWORD)]
    user.IsWindowVisible.argtypes = [wintypes.HWND]
    user.GetClientRect.argtypes = [wintypes.HWND, ctypes.POINTER(wintypes.RECT)]
    user.ClientToScreen.argtypes = [wintypes.HWND, ctypes.POINTER(wintypes.POINT)]
    user.SetForegroundWindow.argtypes = [wintypes.HWND]
    user.GetForegroundWindow.restype = wintypes.HWND
    user.ShowWindow.argtypes = [wintypes.HWND, ctypes.c_int]
    found = []

    @callback_type
    def visit(hwnd, data):
        owner = wintypes.DWORD()
        user.GetWindowThreadProcessId(hwnd, ctypes.byref(owner))
        if owner.value == pid and user.IsWindowVisible(hwnd):
            found.append(hwnd)
        return True

    user.EnumWindows(visit, 0)
    if len(found) != 1:
        raise RuntimeError(f"Expected exactly one visible window owned by {pid}, found {len(found)}")
    hwnd = found[0]
    user.ShowWindow(hwnd, 9)
    user.SetForegroundWindow(hwnd)
    time.sleep(0.25)
    if user.GetForegroundWindow() != hwnd:
        raise RuntimeError("Game window did not acquire focus; no input or screenshot taken")
    rect = wintypes.RECT()
    origin = wintypes.POINT(0, 0)
    user.GetClientRect(hwnd, ctypes.byref(rect))
    user.ClientToScreen(hwnd, ctypes.byref(origin))
    if args.action == "capture":
        from PIL import ImageGrab
        name = args.values[0] if args.values else "screen"
        if not name.replace("-", "").isalnum():
            raise ValueError("Invalid screenshot name")
        ImageGrab.grab((origin.x, origin.y, origin.x + rect.right, origin.y + rect.bottom)).save(directory / (name + ".png"))
    elif args.action == "click":
        x, y = map(int, args.values)
        if not (0 <= x < rect.right and 0 <= y < rect.bottom):
            raise ValueError("Click outside game client area")
        user.SetCursorPos(origin.x + x, origin.y + y)
        time.sleep(0.2)
        user.mouse_event(0x0002, 0, 0, 0, 0)
        time.sleep(0.08)
        user.mouse_event(0x0004, 0, 0, 0, 0)
    elif args.action == "wheel":
        x, y, steps = map(int, args.values)
        if not (0 <= x < rect.right and 0 <= y < rect.bottom):
            raise ValueError("Wheel outside game client area")
        user.SetCursorPos(origin.x + x, origin.y + y)
        user.mouse_event(0x0800, 0, 0, steps * 120, 0)
    else:
        keys = {"ESC": 0x1B, "ENTER": 0x0D, "F10": 0x79, "F9": 0x78, "DOWN": 0x28, "UP": 0x26}
        key = keys[args.values[0]]
        user.keybd_event(key, 0, 0, 0)
        time.sleep(0.08)
        user.keybd_event(key, 0, 2, 0)
    with (directory / "input.jsonl").open("a", encoding="utf-8") as log:
        log.write(json.dumps({"action": args.action, "values": args.values, "pid": pid, "time": time.time()}) + "\n")
    print(json.dumps({"action": args.action, "clientSize": [rect.right, rect.bottom], "pid": pid}))


if __name__ == "__main__":
    main()
