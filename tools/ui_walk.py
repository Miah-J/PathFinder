"""Small adb driver for repeatable screenshot passes of PathFinder on an emulator or phone.

Usage (from the repo root, emulator running, app installed):
  python tools/ui_walk.py shot NAME [delay_s]   save docs/ui-review/latest/NAME.png after a delay
  python tools/ui_walk.py tap TEXT [index]      tap the element whose text, description or id matches TEXT (regex)
  python tools/ui_walk.py find TEXT             list matching elements with bounds
  python tools/ui_walk.py dump                  list every element that has text, a description or an id
  python tools/ui_walk.py swipe up|down         scroll
  python tools/ui_walk.py back                  system back
  python tools/ui_walk.py backpeek FRACTION     hold a back swipe from the left edge at FRACTION of the width,
                                                screenshot it as backpeek.png, then cancel (predictive back check)

Set ANDROID_SERIAL to pick a device when several are attached.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET  # input is the device's own uiautomator dump
from pathlib import Path

SDK = os.environ.get("ANDROID_HOME") or os.path.join(os.environ.get("LOCALAPPDATA", ""), "Android", "Sdk")
ADB = os.path.join(SDK, "platform-tools", "adb.exe" if os.name == "nt" else "adb")
OUT = Path(__file__).resolve().parent.parent / "docs" / "ui-review" / "latest"


def adb(*args, binary=False):
    serial = ["-s", os.environ["ANDROID_SERIAL"]] if os.environ.get("ANDROID_SERIAL") else []
    r = subprocess.run([ADB, *serial, *args], capture_output=True)
    return r.stdout if binary else r.stdout.decode("utf-8", "replace")


def dump():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    return ET.fromstring(adb("shell", "cat", "/sdcard/ui.xml"))


def centre(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2


def nodes(pattern):
    rx = re.compile(pattern, re.I)
    found = []
    for n in dump().iter("node"):
        rid = (n.get("resource-id") or "").split("/")[-1]
        if any(rx.fullmatch(v or "") for v in (n.get("text"), n.get("content-desc"), rid)):
            found.append(n)
    return found


def screen_size():
    w, h = re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1]
    return int(w), int(h)


def main():
    cmd, *rest = sys.argv[1:]
    if cmd == "shot":
        time.sleep(float(rest[1]) if len(rest) > 1 else 0.8)
        OUT.mkdir(parents=True, exist_ok=True)
        (OUT / f"{rest[0]}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))
        print("saved", OUT / f"{rest[0]}.png")
    elif cmd == "tap":
        found = nodes(rest[0])
        index = int(rest[1]) if len(rest) > 1 else 0
        if len(found) <= index:
            sys.exit(f"not found: {rest[0]}")
        x, y = centre(found[index])
        adb("shell", "input", "tap", str(x), str(y))
    elif cmd == "find":
        for n in nodes(rest[0]):
            print(n.get("text"), "|", n.get("content-desc"), "|", n.get("resource-id"), n.get("bounds"))
    elif cmd == "dump":
        for n in dump().iter("node"):
            rid = (n.get("resource-id") or "").split("/")[-1]
            if n.get("text") or n.get("content-desc") or rid:
                print(repr(n.get("text")), "|", repr(n.get("content-desc")), "|", rid, n.get("bounds"))
    elif cmd == "swipe":
        w, h = screen_size()
        a, b = (int(h * 0.75), int(h * 0.3)) if rest[0] == "up" else (int(h * 0.3), int(h * 0.75))
        adb("shell", "input", "swipe", str(w // 2), str(a), str(w // 2), str(b), "350")
    elif cmd == "back":
        adb("shell", "input", "keyevent", "4")
    elif cmd == "backpeek":
        w, h = screen_size()
        y, x_end = h // 2, int(w * float(rest[0]))
        adb("shell", "input", "motionevent", "DOWN", "2", str(y))
        for x in range(2, x_end, max(1, x_end // 12)):
            adb("shell", "input", "motionevent", "MOVE", str(x), str(y))
        time.sleep(0.4)
        OUT.mkdir(parents=True, exist_ok=True)
        (OUT / "backpeek.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))
        for x in range(x_end, 0, -max(1, x_end // 6)):
            adb("shell", "input", "motionevent", "MOVE", str(x), str(y))
        adb("shell", "input", "motionevent", "UP", "1", str(y))
        print("saved", OUT / "backpeek.png")


if __name__ == "__main__":
    main()
