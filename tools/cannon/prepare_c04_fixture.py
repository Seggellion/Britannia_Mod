"""C04 opt-in native QA in a fresh unpublished copy of the existing appliance fixture."""
import argparse,hashlib,json,shutil
from pathlib import Path
import nbtlib
from prepare_c01_fixture import ROOT,SOURCE
p=argparse.ArgumentParser();p.add_argument('--run-name',default='cannon-c04-native');a=p.parse_args()
assert a.run_name.startswith('cannon-c04-native') and Path(a.run_name).name==a.run_name
run=ROOT/'run'/a.run_name;target=run/'saves/Appliance Cannon C04';assert not run.exists()
sha=hashlib.sha256((SOURCE/'level.dat').read_bytes()).hexdigest();shutil.copytree(SOURCE,target,ignore=shutil.ignore_patterns('session.lock'))
level=nbtlib.load(target/'level.dat');level['Data']['LevelName']=nbtlib.String('Appliance Cannon C04');level['Data']['allowCommands']=nbtlib.Byte(0);level.save()
marker={'scope':'cannon-c04-loading-aiming','reload':False,'source':str(SOURCE),'source_level_dat_sha256':sha,'branch':'patch-19','version':'0.1.9'}
(target/'cannon-c04-fixture.json').write_text(json.dumps(marker,indent=2)+'\n')
(run/'options.txt').write_text('fullscreen:false\npauseOnLostFocus:false\nrenderDistance:8\nsimulationDistance:5\nmaxFps:60\nguiScale:3\ntutorialStep:none\nclouds:false\n')
assert hashlib.sha256((SOURCE/'level.dat').read_bytes()).hexdigest()==sha;print(json.dumps(marker,indent=2))
