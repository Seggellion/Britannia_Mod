"""Preserve motion roles and rotated source vertices for bounded runtime collision poses."""
import argparse,json,hashlib
from build_cannon_art import ROOT,vertices
from build_c01_r1_assets import build
from audit_cannon_clearance import roles
def main():
    p=argparse.ArgumentParser();p.add_argument('--check',action='store_true');args=p.parse_args()
    model=build();ancestors=roles(model);rows=[]
    for c in model.elements:
        names=ancestors[c['name']];role=2 if 'barrel_pitch_pivot' in names else 1 if 'aim_yaw' in names else 0
        rows.append({'role':role,'vertices':[[round(float(x),10) for x in v] for v in vertices(c)]})
    data={'schema':1,'source_sha256':hashlib.sha256((ROOT/'content/cannon/cannon.bbmodel').read_bytes()).hexdigest(),'cubes':rows}
    target=ROOT/'src/main/resources/data/britannia_mod/cannon/collision-source.json';encoded=(json.dumps(data,separators=(',',':'))+'\n').encode()
    if args.check:assert target.read_bytes()==encoded
    else:target.parent.mkdir(parents=True,exist_ok=True);target.write_bytes(encoded)
    print(json.dumps({'cubes':len(rows),'roles':{str(n):sum(r['role']==n for r in rows) for n in range(3)},'bytes':len(encoded),'sha256':hashlib.sha256(encoded).hexdigest()}))
if __name__=='__main__':main()
