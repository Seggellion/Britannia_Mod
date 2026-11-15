"""Clone the existing closed appliance fixture for C03; disable integrated-owner operator rights."""
import argparse,hashlib,json,shutil
from pathlib import Path
import nbtlib
from prepare_c01_fixture import ROOT,SOURCE
parser=argparse.ArgumentParser();parser.add_argument('--run-name',default='cannon-c03-native');args=parser.parse_args()
assert args.run_name.startswith('cannon-c03-native') and Path(args.run_name).name==args.run_name
run=ROOT/'run'/args.run_name;target=run/'saves/Appliance Cannon C03'
assert SOURCE.is_dir() and not run.exists(),'Preserve prior evidence; choose a new run name'
original=hashlib.sha256((SOURCE/'level.dat').read_bytes()).hexdigest()
shutil.copytree(SOURCE,target,ignore=shutil.ignore_patterns('session.lock'))
level=nbtlib.load(target/'level.dat');level['Data']['LevelName']=nbtlib.String('Appliance Cannon C03');level['Data']['allowCommands']=nbtlib.Byte(0);level.save()
marker={'scope':'cannon-c03-placement-only','reload':False,'source':str(SOURCE),'source_level_dat_sha256':original,'branch':'patch-19','version':'0.1.9'}
(target/'cannon-c03-fixture.json').write_text(json.dumps(marker,indent=2)+'\n')
(run/'options.txt').write_text('fullscreen:false\npauseOnLostFocus:false\nrenderDistance:8\nsimulationDistance:5\nmaxFps:60\nguiScale:3\ntutorialStep:none\nclouds:false\n')
assert hashlib.sha256((SOURCE/'level.dat').read_bytes()).hexdigest()==original
print(json.dumps(marker,indent=2))
