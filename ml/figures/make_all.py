"""Make every Deliverable 3 figure. Run from ml/:  python figures/make_all.py [--metrics PATH] [--out DIR]"""
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
SCRIPTS = ["model_comparison.py", "experience_bands.py", "per_family_f1.py"]

if __name__ == "__main__":
    for script in SCRIPTS:
        subprocess.run([sys.executable, str(HERE / script), *sys.argv[1:]], check=True)
