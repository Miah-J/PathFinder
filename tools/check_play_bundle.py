"""Reads the play release bundle and fails if anything is inside that should not be, or missing that should be.

    python tools/check_play_bundle.py [bundle.aab]

Checks the permissions, that it is not a debug build, that no study code, study server address or key file is in it,
that the R8 mapping is there for crash reports, and its size. Uses only the Python standard library: the manifest is a
protocol buffer, but the names it holds are plain text, so they are read as text.
"""
import pathlib
import re
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
BUNDLE = ROOT / "app/build/outputs/bundle/playRelease/app-play-release.aab"
MANIFEST = "base/manifest/AndroidManifest.xml"
MAPPING = "BUNDLE-METADATA/com.android.tools.build.obfuscation/proguard.map"
ALLOWED = {"android.permission.ACCESS_NETWORK_STATE", "android.permission.DUMP"}  # DUMP guards a receiver, not asked for
MAX_MB = 10
BUILD_NOTES = "gradle/app-metadata.properties"  # the Android plugin writes its version here
STUDY = (b"X-PathFinder-Key", b"study/sync", b"onrender.com")
KEY_FILES = re.compile(r"\.(jks|keystore|p12|pem|properties)$|google-services", re.I)


def main():
    path = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else BUNDLE
    problems = []
    with zipfile.ZipFile(path) as bundle:
        names = bundle.namelist()
        manifest = bundle.read(MANIFEST)
        dex = b"".join(bundle.read(n) for n in names if n.endswith(".dex"))
        mapping = bundle.getinfo(MAPPING).file_size if MAPPING in names else 0
    size = path.stat().st_size / 1e6
    print(f"{path.name}: {size:.2f} MB, dex {len(dex) / 1e6:.2f} MB, R8 mapping {mapping / 1e6:.2f} MB")

    permissions = {p.decode() for p in re.findall(rb"android\.permission\.[A-Z_]+", manifest)}
    print("android permissions named:", ", ".join(sorted(permissions)))
    if permissions - ALLOWED:
        problems.append(f"unexpected permissions: {sorted(permissions - ALLOWED)}")
    if b"debuggable" in manifest:
        problems.append("the manifest mentions debuggable")
    problems += [f"study code: {word.decode()} is in the dex" for word in STUDY if word in dex]
    problems += [f"possible key file: {n}" for n in names if KEY_FILES.search(n) and not n.endswith(BUILD_NOTES)]
    if not mapping:
        problems.append("no R8 mapping")
    if size > MAX_MB:
        problems.append(f"{size:.1f} MB is over {MAX_MB} MB")
    signed = any(n.startswith("META-INF/") and n.endswith((".RSA", ".EC", ".DSA")) for n in names)
    print("signed:", "yes" if signed else "no")
    if problems:
        sys.exit("FAILED:\n  " + "\n  ".join(problems))
    print("PASSED")


if __name__ == "__main__":
    main()
