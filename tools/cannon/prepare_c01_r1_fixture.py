"""Fresh marked C01-R1 loopback gallery/firing fixture, reusing the existing appliance world copy."""
from pathlib import Path
import argparse,hashlib,json,sys
from prepare_c01_fixture import ROOT,SOURCE
sys.path.insert(0,str(ROOT/'tools/appliances'))
import qualification_server as qa

def main():
    p=argparse.ArgumentParser();p.add_argument('--run-name',default='appliance-dedicated-cannon-c01-r1');a=p.parse_args()
    assert a.run_name.startswith('appliance-dedicated-cannon-c01-r1') and Path(a.run_name).name==a.run_name
    original=hashlib.sha256((SOURCE/'level.dat').read_bytes()).hexdigest();result=qa.prepare(str(SOURCE),str(ROOT/'run'/a.run_name),True)
    run=Path(result['run_directory']);(run/'ops.json').write_text('[]\n',encoding='utf-8')
    marker={'scope':'cannon-c01-r1-two-native-clients','source':str(SOURCE),'source_level_dat_sha256':original,'version':'0.1.9','restart':False}
    (run/qa.WORLD_NAME/'cannon-c01-r1-fixture.json').write_text(json.dumps(marker,indent=2)+'\n',encoding='utf-8')
    for name in ['dev','guest']:
        client=ROOT/'run'/(a.run_name+'-'+name);assert not client.exists();client.mkdir()
        (client/'options.txt').write_text('fullscreen:false\npauseOnLostFocus:false\nrenderDistance:12\nsimulationDistance:5\nmaxFps:60\nguiScale:3\ntutorialStep:none\nclouds:false\n',encoding='utf-8')
    assert hashlib.sha256((SOURCE/'level.dat').read_bytes()).hexdigest()==original;print(json.dumps(result,indent=2))
if __name__=='__main__':main()
