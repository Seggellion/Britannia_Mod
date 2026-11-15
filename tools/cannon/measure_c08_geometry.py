"""Independent neutral runtime-export vertex measurement; no asset-builder imports."""
from pathlib import Path
import hashlib,itertools,json,math

ROOT=Path(__file__).resolve().parents[2]
def corners(cube):
    pivot=cube.get('pivot',[0,0,0]);a,b,c=map(math.radians,cube.get('rotation',[0,0,0]))
    for bits in itertools.product([0,1],repeat=3):
        x,y,z=[cube['origin'][i]+bits[i]*cube['size'][i]-pivot[i] for i in range(3)]
        y,z=y*math.cos(a)-z*math.sin(a),y*math.sin(a)+z*math.cos(a)
        x,z=x*math.cos(b)+z*math.sin(b),-x*math.sin(b)+z*math.cos(b)
        x,y=x*math.cos(c)-y*math.sin(c),x*math.sin(c)+y*math.cos(c)
        yield [x+pivot[0],y+pivot[1],z+pivot[2]]
def main():
    p=ROOT/'src/main/resources/assets/britannia_mod/geo/cannon.geo.json'
    bones={b['name']:b for b in json.loads(p.read_text())['minecraft:geometry'][0]['bones']}
    ys=[v[1] for n in ['left_wheel','right_wheel'] for c in bones[n]['cubes'] for v in corners(c)]
    axis=bones['barrel_pitch_pivot']['pivot'][1];wheel=max(ys)
    j={'method':'Independent neutral runtime-geo cube-corner rotations, without asset-builder measurements','runtime_geo_sha256':hashlib.sha256(p.read_bytes()).hexdigest(),'wheel_top_units':wheel,'wheel_bottom_units':min(ys),'wheel_diameter_units':max(ys)-min(ys),'barrel_axis_units':axis,'muzzle_socket_units':bones['muzzle_socket']['pivot'],'axis_minus_wheel_top_units':axis-wheel,'axis_minus_wheel_top_blocks':(axis-wheel)/16,'comparison_tolerance_units':1.1e-5,'tolerance_basis':'Existing native-export five-decimal rounding tolerance. This does not alter geometry/intersection assertions.','first_attempt':'Exact agreement at 1e-9 failed: rounded native cube vertices put wheel top at 19.9800017502222 rather than nominal 19.98. Retained here rather than claiming exact nominal equality.','blueprints_reviewed':['C:/projects/cannon/front_view.png','C:/projects/cannon/side_view.png','C:/projects/cannon/top_vew.png'],'scope':'Numeric confirmation only. Fresh game screenshots are a separate required gate.'}
    assert axis==20 and abs((axis-wheel)-.02)<=1.1e-5
    out=ROOT/'docs/cannon/evidence-c08/independent-geometry.json'
    out.write_text(json.dumps(j,indent=2)+'\n',encoding='utf-8');print(json.dumps(j,indent=2))
if __name__=='__main__':main()
