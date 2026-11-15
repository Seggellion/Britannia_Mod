"""Reuse the original closed appliance fixture for C02 native QA; never a published world."""
import argparse,hashlib,json,shutil
from pathlib import Path
import nbtlib
from prepare_c01_fixture import ROOT,SOURCE
parser=argparse.ArgumentParser();parser.add_argument('--run-name',default='cannon-c02-native');args=parser.parse_args()
assert args.run_name.startswith('cannon-c02-native') and Path(args.run_name).name==args.run_name
run=ROOT/'run'/args.run_name;target=run/'saves/Appliance Cannon C02'
assert SOURCE.is_dir() and SOURCE.resolve().is_relative_to((ROOT/'run').resolve())
assert not run.exists(),'Preserve earlier run/report; use a new reviewed name'
original=hashlib.sha256((SOURCE/'level.dat').read_bytes()).hexdigest()
shutil.copytree(SOURCE,target,ignore=shutil.ignore_patterns('session.lock'))
level=nbtlib.load(target/'level.dat');level['Data']['LevelName']=nbtlib.String('Appliance Cannon C02');level.save()
marker={'scope':'cannon-c02-economy-only','reload':False,'source':str(SOURCE),'source_level_dat_sha256':original,
        'baseline':'624a49d61769c04a61c037ce319a5abc14205dfc','branch':'patch-19','version':'0.1.9'}
(target/'cannon-c02-fixture.json').write_text(json.dumps(marker,indent=2)+'\n')
(run/'options.txt').write_text('fullscreen:false\npauseOnLostFocus:false\nrenderDistance:8\nsimulationDistance:5\nmaxFps:60\nguiScale:3\n')
assert hashlib.sha256((SOURCE/'level.dat').read_bytes()).hexdigest()==original
print(json.dumps(marker,indent=2))
