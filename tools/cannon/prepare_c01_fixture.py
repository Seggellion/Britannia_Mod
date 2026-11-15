"""Clone the existing closed appliance fixture for C01; never touch the owner world."""
from pathlib import Path
import argparse
import hashlib
import json
import shutil
import nbtlib

ROOT=Path(__file__).resolve().parents[2]
SOURCE=ROOT/"run/appliance-three-manual-final-20261104/saves/Appliance Three Fixes Manual"
RUN=ROOT/"run/cannon-c01-native"
TARGET=RUN/"saves/Appliance Cannon C01"


def main():
    global RUN,TARGET
    parser=argparse.ArgumentParser();parser.add_argument("--run-name",default="cannon-c01-native");args=parser.parse_args()
    assert args.run_name.startswith("cannon-c01-native") and Path(args.run_name).name==args.run_name
    RUN=ROOT/"run"/args.run_name;TARGET=RUN/"saves/Appliance Cannon C01"
    assert SOURCE.is_dir() and SOURCE.resolve().is_relative_to((ROOT/"run").resolve())
    assert not RUN.exists(), "Preserve prior fixture/report; use an explicit reviewed rerun procedure"
    original=hashlib.sha256((SOURCE/"level.dat").read_bytes()).hexdigest()
    shutil.copytree(SOURCE,TARGET,ignore=shutil.ignore_patterns("session.lock"))
    level=nbtlib.load(TARGET/"level.dat")
    level["Data"]["LevelName"]=nbtlib.String("Appliance Cannon C01")
    level["Data"]["GameType"]=nbtlib.Int(3)
    level.save()
    marker={"scope":"cannon-c01-art-only","reload":False,"source":str(SOURCE),"source_level_dat_sha256":original,
            "baseline":"624a49d61769c04a61c037ce319a5abc14205dfc","target_branch":"patch-19","mod_version":"0.1.9"}
    (TARGET/"cannon-art-fixture.json").write_text(json.dumps(marker,indent=2)+"\n")
    (RUN/"options.txt").write_text("fullscreen:false\npauseOnLostFocus:false\nrenderDistance:8\nsimulationDistance:5\nmaxFps:60\nfov:0.0\ngamma:0.5\nclouds:false\n")
    assert hashlib.sha256((SOURCE/"level.dat").read_bytes()).hexdigest()==original
    print(json.dumps(marker,indent=2))


if __name__=="__main__":main()
