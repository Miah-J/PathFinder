"""Kills a flow test run half way and checks that the app's own data survived, on an emulator only.

Seeds a debug install with runs, saved families, feedback and a study code, starts a flow test class, and stops the
process in the middle of its last look (font scale 2.0). Then it checks that:

- the database and the study code are byte for byte as they were, and the app opens on them;
- the next test run puts the device's font scale back.

    python tools/interrupted_run_check.py --flavour play

It installs the APKs of assemble<Flavour>Debug and assemble<Flavour>DebugAndroidTest and clears the app's data first,
so it refuses any device that is not an emulator.
"""
import argparse
import json
import os
import subprocess
import sys
import tempfile
import time

import backup_restore_check as device

FLOWS = "ke.ac.strathmore.pathfinder.flows"
OUTPUTS = os.path.join(device.HERE, "..", "app/build/outputs/apk")
RUNNER = "androidx.test.runner.AndroidJUnitRunner"
TEST_DB = "flow-test-pathfinder.db"
OWN_FILES = ("databases/pathfinder.db", "databases/pathfinder.db-wal", "shared_prefs/study.xml")
STUDY_CODE = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
              '    <string name="participant_code">P00</string>\n</map>\n')


def package_name(folder):
    """The application id the build wrote beside the APK, so this script never has to know it."""
    with open(os.path.join(folder, "output-metadata.json"), encoding="utf-8") as f:
        return json.load(f)["applicationId"]


def wait_for(what, ready, seconds=240):
    deadline = time.time() + seconds
    while time.time() < deadline:
        if ready():
            return
        time.sleep(0.5)
    sys.exit(f"{what} did not happen within {seconds} s")


def font_scale():
    return device.adb("shell", "settings", "get", "system", "font_scale").decode().strip()


def own_files(package):
    return {f: device.run_as(package, f"cat {f} 2>/dev/null || true") for f in OWN_FILES}


def instrument(package, target):
    return [device.ADB, "-s", device.SERIAL, "shell", "am", "instrument", "-w", "-e", "class", f"{FLOWS}.{target}",
            f"{package}.test/{RUNNER}"]


def seed(package, folder):
    path = os.path.join(folder, "seed.db")
    device.seed_database(path)
    device.adb("shell", "pm", "clear", package)
    device.run_as(package, "mkdir -p databases shared_prefs")
    with open(path, "rb") as f:
        device.run_as(package, "cat > databases/pathfinder.db", stdin=f.read())
    device.run_as(package, "cat > shared_prefs/study.xml", stdin=STUDY_CODE.encode())
    return device.counts(path)


def open_app(package):
    """Starts the app the way a person does, gives it time to read its database, and stops it."""
    device.adb("shell", "monkey", "-p", package, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(8)
    device.adb("shell", "am", "force-stop", package)


def check(package, folder):
    problems = []
    expected = seed(package, folder)
    open_app(package)  # upgrades the seeded database, so the comparison starts from this version's own file
    before = own_files(package)
    scale = font_scale()

    run = subprocess.Popen(instrument(package, "FirstRunFlowTest"), stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    wait_for("font scale 2.0", lambda: font_scale() == "2.0")
    time.sleep(4)  # the screen is up and the test is tapping through it
    device.adb("shell", "am", "force-stop", package)
    output = run.communicate(timeout=60)[0].decode(errors="replace")
    print("killed run:", output.strip()[-300:])
    if "OK (" in output:
        problems.append("the run finished before it was killed, so nothing was proved")
    if TEST_DB not in device.files(package):
        problems.append("the killed run left no test database, so it was not in the middle of a test")
    if font_scale() != "2.0":
        problems.append("the killed run did not leave the font scale changed, so its repair was not proved")

    after = own_files(package)
    problems += [f"{f} changed" for f in OWN_FILES if before[f] != after[f]]
    open_app(package)
    rows = device.counts(device.pull_database(package, folder))
    print("rows after the killed run:", {k: v for k, v in rows.items() if k != "uuids"})
    if rows != expected:
        problems.append(f"rows differ: {rows} vs {expected}")

    again = subprocess.run(instrument(package, "FirstRunFlowTest"), capture_output=True, timeout=600).stdout
    print("next run:", again.decode(errors="replace").strip()[-200:])
    if b"OK (" not in again:
        problems.append("the next run did not pass")
    if font_scale() != scale:
        problems.append(f"font scale is {font_scale()}, was {scale}")
    if TEST_DB in device.files(package):
        problems.append("the finished run left its test database")
    after = device.counts(device.pull_database(package, folder))
    if after != expected:
        problems.append(f"rows differ after the next run: {after} vs {expected}")
    return problems


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--flavour", required=True, type=str.lower, choices=("play", "study"))
    ap.add_argument("--serial", default=device.SERIAL)
    args = ap.parse_args()
    if not args.serial.startswith("emulator-"):
        sys.exit(f"refusing {args.serial}: this check clears the app's data, so it runs on an emulator only")
    device.SERIAL = args.serial
    flavour = args.flavour
    package = package_name(f"{OUTPUTS}/{flavour}/debug")
    device.adb("install", "-r", f"{OUTPUTS}/{flavour}/debug/app-{flavour}-debug.apk")
    device.adb("install", "-r", "-t", f"{OUTPUTS}/androidTest/{flavour}/debug/app-{flavour}-debug-androidTest.apk")
    with tempfile.TemporaryDirectory() as folder:
        problems = check(package, folder)
    if problems:
        sys.exit("FAILED:\n  " + "\n  ".join(problems))
    print("PASSED: a killed run left the app's data alone, and the next run put the font scale back")


if __name__ == "__main__":
    main()
