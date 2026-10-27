"""Geometry6: shallow full-depth oven vault and a roof-seated chimney neck."""
from pathlib import Path
import argparse
import copy
import json
import math
import generate_compact_oven_assets as compact
import generate_corrective_assets as legacy

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT/'content/appliances/dome-join/geometry-v6.json'


def initial_source():
    old = json.loads((ROOT/'content/appliances/compact/geometry-v5.json').read_text())
    source = copy.deepcopy(old)
    source['geometry_contract'] = 6
    oven = source['body']['oven']
    vault = [s for s in oven if s['type']=='prism' and s['texture'].startswith('arch_')]
    # A broad superellipse preserves a complete one-block content cell. A 20%
    # reduction from the old 1.125 clearance would leave only .9 blocks.
    outer = [vault[0]['polygon_xy'][1]]+[s['polygon_xy'][2] for s in vault]
    outer.sort()
    def roof(x):
        for a,b in zip(outer,outer[1:]):
            if a[0]-1e-8<=x<=b[0]+1e-8:
                return a[1]+(b[1]-a[1])*(x-a[0])/(b[0]-a[0])
        raise ValueError(x)
    # Subdivide on shared X coordinates. These convex trapezoids preserve the
    # exact outer silhouette and avoid concave cut-stone wedges at the shoulder.
    xs=sorted({*[round(x,12) for x,y in outer],-.125,-.0625,0,.125,.25,.375,.5,.625,.75,.875,1,1.0625,1.125})
    def inner(x):
        if x<-.125 or x>1.125:return 1.375
        radius=min(1,abs((x-.5)/.625))
        return 1.5+.546875*(max(0,1-radius**5)**(1/5))
    oven[:]=[s for s in oven if s not in vault and not (s['type']=='box' and s['from'][1]==2.125)]
    for i,(a,b) in enumerate(zip(xs,xs[1:])):
        oven.append(legacy.prism([[a,inner(a)],[a,roof(a)],[b,roof(b)],[b,inner(b)]],
                                 .25,2,'arch_'+str(i),side_0='stone',side_1='stone',side_2='stone',side_3='inner'))
    # Each convex strip follows the unchanged outer roof facets. A 1/256-block
    # buried overlap makes a closed union without a visible shelf or flange.
    neck=[]
    for left,right,z0,z1 in [(-.25,1.25,.75,1.125),(-.25,1.25,1.875,2.25),
                             (-.25,.125,1.125,1.875),(.875,1.25,1.125,1.875)]:
        xs=sorted({left,right,*[x for x,y in outer if left<x<right]})
        for a,b in zip(xs,xs[1:]):
            neck.append(legacy.prism([[a,roof(a)-1/256],[b,roof(b)-1/256],[b,4],[a,4]],z0,z1,
                                     north='inner' if z0==1.875 else 'stone',
                                     south='inner' if z1==1.125 else 'stone'))
    oven.extend(neck)
    source['arch'].update(spring=1.5,inner_rise=.546875,inner_exponent=5,
                          outer_spring=1.5,inner_crown_y=2.046875)
    source['chimney_policy']='Same geometry4 shaft/route and 1.5-square neck; lower neck follows outer roof with 1/256 buried overlap, no flange.'
    source['inner_crown_y']=2.046875
    source['crown_thickness']=.203125
    source['inner_clear_height']=1.046875
    source['neck_overlap']=1/256
    return source


def verify_join(source):
    # Check solid containment directly, independently of tessellated rendering.
    import numpy as np
    solids=[legacy.solid_geometry(s) for s in source['body']['oven']]
    def inside(point):
        p=np.array(point)
        return any(all(p@n<=d+1e-7 for n,d in s['planes']) for s in solids)
    count=0
    for z in (.751,1.124,1.126,1.5,1.874,1.876,2.249):
        for x in (-.249,-.125,0,.124,.876,1,1.125,1.249):
            if 1.125<z<1.875 and .125<x<.875:continue
            # Every vertical column under a neck wall remains masonry from
            # y=2.0625 through its entire join; no disconnected flat underside.
            for y in (2.0625,2.09375,2.125,2.15625,2.1875,2.21875,2.25,2.3):
                assert inside((x,y,z)),('Open join',x,y,z)
                count+=1
    return count


def main():
    args=argparse.ArgumentParser(description=__doc__)
    args.add_argument('--verify',action='store_true')
    options=args.parse_args()
    if not SOURCE.exists():
        if options.verify:raise SystemExit('Missing editable geometry6 source')
        SOURCE.parent.mkdir(parents=True,exist_ok=True)
        SOURCE.write_bytes(legacy.json_bytes(initial_source()))
    source=json.loads(SOURCE.read_text())
    count=verify_join(source)
    outputs,report=compact.build(source,source_path=SOURCE)
    report['solid_join_samples']=count
    outputs['content/appliances/dome-join/validation.json']=legacy.json_bytes(report)
    different=[]
    for name,data in outputs.items():
        path=ROOT/name
        if options.verify:
            if not path.exists() or path.read_bytes()!=data:different.append(name)
        else:
            path.parent.mkdir(parents=True,exist_ok=True)
            path.write_bytes(data)
    print(json.dumps({**report,'different_files':different},indent=2))
    if different:raise SystemExit(1)


if __name__=='__main__':main()
