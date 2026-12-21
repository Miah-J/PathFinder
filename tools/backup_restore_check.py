"""Backup and restore check (track F review focus 4), on the emulator only.

Seeds a debug install with a 0.5.0-shaped database (runs, saved families, feedback), a study code and WorkManager's
queue, backs the app up with bmgr through the local transport, clears it, restores it, and checks what came back:
the database must, the study code and the sync queue must not. Exits 1 on any failed check.

    python tools/backup_restore_check.py --apk app/build/outputs/apk/play/debug/app-play-debug.apk \
        --package ke.ac.strathmore.pathfinder.play

It talks to emulator-5554 unless --serial names another device. It installs, clears and restores the given package's
data, so it refuses the study app's id (a participant's data lives there); use a debug build of play. It switches the
device to the local backup transport for the check and always switches back to the transport it found. The database
is built from Room's exported schema (app/schemas/.../2.json), so it is exactly what 0.5.0 wrote.
"""
import argparse
import json
import os
import re
import sqlite3
import subprocess
import sys
import tempfile
import time

SERIAL = "emulator-5554"
ADB = os.path.join(os.environ.get("ANDROID_HOME", r"C:/Users/njwkt/AppData/Local/Android/Sdk"), "platform-tools", "adb")
HERE = os.path.dirname(os.path.abspath(__file__))
SCHEMA = os.path.join(HERE, "..", "app", "schemas", "ke.ac.strathmore.pathfinder.data.AppDatabase", "2.json")
LOCAL_TRANSPORT = "com.android.localtransport/.LocalTransport"
STUDY_APP = "ke.ac.strathmore.pathfinder"   # participants' data: never cleared by this check


def adb(*args, stdin=None, check=True):
    result = subprocess.run([ADB, "-s", SERIAL, *args], input=stdin, capture_output=True)
    if check and result.returncode != 0:
        sys.exit(f"adb {' '.join(args)} failed: {result.stderr.decode(errors='replace')}")
    return result.stdout


def run_as(package, command, stdin=None):
    """Runs [command] as the app (debug builds only). adb joins its arguments into one remote shell line, so the
    command is quoted as a whole; it never contains a single quote."""
    assert "'" not in command
    return adb("exec-in" if stdin is not None else "exec-out", f"run-as {package} sh -c '{command}'", stdin=stdin)


def seed_database(path):
    """A version 2 database as 0.5.0 wrote it, with three runs, two saved families and two feedback answers."""
    schema = json.load(open(SCHEMA, encoding="utf-8"))["database"]
    db = sqlite3.connect(path)
    for entity in schema["entities"]:
        db.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
        for index in entity.get("indices", []):
            db.execute(index["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
    for query in schema["setupQueries"]:
        db.execute(query)
    results = '[{"label":"Data/AI","score":64,"reasons":["Python","SQL"]},{"label":"Web Developer","score":21,"reasons":[]}]'
    profile = '{"educationId":"some","years":2,"skills":["Python","SQL","Pandas"]}'
    version = "2026-10-13-hgb-sqrt-2023-25-allq"
    db.executemany(
        "INSERT INTO runs (id, uuid, createdAt, skillCount, topLabel, topScore, resultsJson, profileJson, modelVersion,"
        " participantCode, syncedAt) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
        [(1, "a" * 32, 1762300000000, 3, "Data/AI", 64, results, profile, version, None, None),
         (2, "b" * 32, 1762400000000, 3, "Data/AI", 64, results, profile, version, "P00", 1762400100000),
         (3, "c" * 32, 1762500000000, 3, "Data/AI", 64, results, profile, version, "P00", None)])
    db.executemany("INSERT INTO saved_families (label, score, savedAt) VALUES (?,?,?)",
                   [("Data/AI", 64, 1762400200000), ("Web Developer", 21, 1762400300000)])
    db.executemany(
        "INSERT INTO feedback (id, uuid, runId, runUuid, label, fits, reason, createdAt, participantCode, deletedAt,"
        " syncedAt) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
        [(1, "d" * 32, 2, "b" * 32, "Data/AI", 1, None, 1762400400000, "P00", None, 1762400500000),
         (2, "e" * 32, 3, "c" * 32, "Data/AI", 0, "I am missing too many of the skills", 1762500100000, "P00",
          1762500200000, None)])
    db.execute("PRAGMA user_version = 2")
    db.commit()
    db.close()


def counts(path):
    db = sqlite3.connect(path)
    out = {t: db.execute(f"SELECT COUNT(*) FROM {t}").fetchone()[0] for t in ("runs", "saved_families", "feedback")}
    out["uuids"] = sorted(r[0] for r in db.execute("SELECT uuid FROM runs UNION ALL SELECT uuid FROM feedback"))
    db.close()
    return out


def files(package):
    listing = run_as(package, "ls databases shared_prefs 2>/dev/null").decode(errors="replace")
    return sorted(f for f in listing.split() if f and not f.endswith(":"))


def pull_database(package, folder):
    path = os.path.join(folder, "pulled.db")
    # Fold the write-ahead log into the main file first, as the app would on close.
    open(path, "wb").write(run_as(package, "cat databases/pathfinder.db"))
    wal = run_as(package, "cat databases/pathfinder.db-wal 2>/dev/null")
    if wal:
        open(path + "-wal", "wb").write(wal)
    return path


def main():
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("--apk", required=True)
    ap.add_argument("--package", required=True)
    ap.add_argument("--serial", default=SERIAL, help="adb serial of the device (default: emulator-5554)")
    args = ap.parse_args()
    package = args.package
    if package == STUDY_APP:
        sys.exit(f"refusing {STUDY_APP}: this check clears the app's data")
    globals()["SERIAL"] = args.serial
    devices = subprocess.run([ADB, "devices"], capture_output=True, text=True).stdout
    if f"{SERIAL}\tdevice" not in devices:
        sys.exit(f"{SERIAL} is not connected")

    current = re.search(r"^\s*\*\s*(\S+)", adb("shell", "bmgr", "list", "transports").decode(), re.M)
    original_transport = current.group(1) if current else None
    print("backup transport before the check:", original_transport)
    try:
        problems = check(package, args.apk)
    finally:
        if original_transport and original_transport != LOCAL_TRANSPORT:
            adb("shell", "bmgr", "transport", original_transport)
        now = re.search(r"^\s*\*\s*(\S+)", adb("shell", "bmgr", "list", "transports").decode(), re.M)
        print("backup transport after the check:", now.group(1) if now else None)

    if problems:
        print("FAILED:\n  " + "\n  ".join(problems))
        sys.exit(1)
    print("PASSED: runs, saved families and feedback came back; the study code and sync queue did not")


def check(package, apk):
    """Seeds, backs up, clears, restores and checks; returns the problems found."""
    problems = []
    with tempfile.TemporaryDirectory() as folder:
        seed = os.path.join(folder, "seed.db")
        seed_database(seed)
        expected = counts(seed)

        adb("install", "-r", apk)
        adb("shell", "pm", "clear", package)
        run_as(package, "mkdir -p databases shared_prefs")
        run_as(package, "cat > databases/pathfinder.db", stdin=open(seed, "rb").read())
        study = ('<?xml version=\'1.0\' encoding=\'utf-8\' standalone=\'yes\' ?>\n<map>\n'
                 '    <string name="participant_code">P00</string>\n</map>\n')
        run_as(package, "cat > shared_prefs/study.xml", stdin=study.encode())
        # Opening the app makes Room read the database. Then Home, not force-stop: Android does not back up an app in
        # the stopped state.
        adb("shell", "monkey", "-p", package, "-c", "android.intent.category.LAUNCHER", "1")
        time.sleep(6)
        adb("shell", "input", "keyevent", "KEYCODE_HOME")
        time.sleep(1)
        # The study flavour's WorkManager keeps its sync queue here; the play flavour may not have one, so a stand-in
        # (written after start-up, which would discard a file that is not a database) checks that it stays behind.
        run_as(package, "test -e databases/androidx.work.workdb || echo queue > databases/androidx.work.workdb")
        before = files(package)
        print("before backup:", before)
        for needed in ("pathfinder.db", "study.xml", "androidx.work.workdb"):
            if needed not in before:
                problems.append(f"seeding did not leave {needed}")

        adb("shell", "bmgr", "enable", "true")
        transports = adb("shell", "bmgr", "list", "transports").decode()
        if LOCAL_TRANSPORT not in transports:
            sys.exit(f"no local backup transport: {transports}")
        adb("shell", "bmgr", "transport", LOCAL_TRANSPORT)
        backup = adb("shell", "bmgr", "backupnow", package).decode(errors="replace")
        print(backup.strip())
        if "Success" not in backup:
            problems.append("bmgr backupnow did not report success")

        adb("shell", "pm", "clear", package)
        if "pathfinder.db" in files(package):
            problems.append("pm clear left the database")
        sets = adb("shell", "bmgr", "list", "sets").decode()
        token = re.search(r"^\s*([0-9a-f]+)\s*:", sets, re.M)
        if not token:
            sys.exit(f"no restore set: {sets}")
        restore = adb("shell", "bmgr", "restore", token.group(1), package).decode(errors="replace")
        print(restore.strip())
        time.sleep(3)

        after = files(package)
        print("after restore:", after)
        if "pathfinder.db" not in after:
            problems.append("the database did not come back")
        else:
            restored = counts(pull_database(package, folder))
            print("rows:", {k: v for k, v in restored.items() if k != "uuids"})
            if restored != expected:
                problems.append(f"restored rows differ: {restored} vs {expected}")
        for absent in ("study.xml", "androidx.work.workdb"):
            if absent in after:
                problems.append(f"{absent} was restored but must stay behind")
    return problems


if __name__ == "__main__":
    main()
