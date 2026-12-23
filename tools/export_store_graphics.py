"""Copies the Google Play pictures out of the screenshot goldens into docs/store/graphics, in the formats Play takes.

PlayStoreGraphicsTest draws them (app/src/test/snapshots/store_*.png) and every test run compares them with the app, so
they cannot fall behind it. Play wants the screenshots and the feature graphic without an alpha channel and the icon
with one. Run it after re-recording the goldens; with --check it only says whether the copies are current.

    python tools/export_store_graphics.py [--check]
"""
import pathlib
import sys

from PIL import Image, ImageChops

ROOT = pathlib.Path(__file__).resolve().parent.parent
GOLDENS = ROOT / "app/src/test/snapshots"
OUT = ROOT / "docs/store/graphics"
SCREENS = 8


def pictures():
    """(golden, name in docs/store/graphics, size, colour mode)."""
    yield GOLDENS / "store_icon.png", "icon-512.png", (512, 512), "RGBA"
    yield GOLDENS / "store_feature.png", "feature-1024x500.png", (1024, 500), "RGB"
    screens = sorted(GOLDENS.glob("store_[0-9]_*.png"))
    if len(screens) != SCREENS:
        sys.exit(f"expected {SCREENS} store screens, found {len(screens)}")
    for path in screens:
        number, name = path.stem.split("_")[1:3]
        yield path, f"phone-{number}-{name}.png", (1080, 1920), "RGB"


def main():
    check = "--check" in sys.argv[1:]
    OUT.mkdir(parents=True, exist_ok=True)
    stale = []
    for golden, name, size, mode in pictures():
        image = Image.open(golden).convert("RGBA")
        if image.size != size:
            sys.exit(f"{golden.name} is {image.size}, Play needs {size}")
        if image.getchannel("A").getextrema() != (255, 255):
            sys.exit(f"{golden.name} has see-through pixels")
        image = image.convert(mode)
        target = OUT / name
        if check:
            same = target.exists() and ImageChops.difference(
                image.convert("RGB"), Image.open(target).convert("RGB")).getbbox() is None
            if not same:
                stale.append(name)
        else:
            image.save(target, optimize=True)
            print(f"{name}: {target.stat().st_size // 1024} KB")
    if stale:
        sys.exit("out of date, run tools/export_store_graphics.py: " + ", ".join(stale))


if __name__ == "__main__":
    main()
