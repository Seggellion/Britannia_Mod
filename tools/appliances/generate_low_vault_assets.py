"""Geometry7: a low elliptical barrel vault with genuine short-block content."""
from pathlib import Path
import argparse, copy, json, math
import generate_compact_oven_assets as compact
import generate_corrective_assets as legacy
import generate_oven_dome_join_assets as join

ROOT=Path(__file__).resolve().parents[2]
SOURCE=ROOT/'content/appliances/low-vault/geometry-v7.json'

def initial_source():
    source=json.loads((ROOT/'content/appliances/dome-join/geometry-v6.json').read_text())
    source['geometry_contract']=7
    oven=source['body']['oven']
    vault=[s for s in oven if s['type']=='prism' and s['texture'].startswith('arch_')]
    outer=sorted([vault[0]['polygon_xy'][1]]+[s['polygon_xy'][2] for s in vault])
    # Preserve the exact existing exterior piecewise-linear surface, not a new
    # approximation of it. The geometry6 neck solids remain untouched.
    def roof(x):
        for a,b in zip(outer,outer[1:]):
            if a[0]-1e-9<=x<=b[0]+1e-9:
                return a[1]+(b[1]-a[1])*(x-a[0])/(b[0]-a[0])
        raise ValueError(x)
    profile=sorted([[.5+.625*math.cos(i*math.pi/12),1.1875+.5625*math.sin(i*math.pi/12)] for i in range(13)])
    def inner(x):
        if x<-.125 or x>1.125:return 1.1875
        for a,b in zip(profile,profile[1:]):
            if a[0]-1e-9<=x<=b[0]+1e-9:
                return a[1]+(b[1]-a[1])*(x-a[0])/(b[0]-a[0])
        raise ValueError(x)
    oven[:]=[s for s in oven if s not in vault]
    for solid in oven:
        if solid['type']=='box' and solid['from'][1]==1 and solid['to'][1]==1.5:
            solid['to'][1]=1.1875
    xs=sorted(set([x for x,y in outer]+[x for x,y in profile]))
    for i,(a,b) in enumerate(zip(xs,xs[1:])):
        oven.append(legacy.prism([[a,inner(a)],[a,roof(a)],[b,roof(b)],[b,inner(b)]],
            .25,2,'arch_'+str(i),side_0='stone',side_1='stone',side_2='stone',side_3='inner'))
    source['arch'].update(spring=1.1875,inner_rise=.5625,inner_exponent=2,inner_crown_y=1.75)
    source.update(inner_crown_y=1.75,crown_thickness=.5,inner_clear_height=.75,
        oven_upper_clear=[.0625,1,.25,.9375,1.5,2],
        content_policy='Real independent short blocks; union of prospective outline/collision must fit masonry. Full cubes refused without consumption.',
        inner_profile_xy=profile,content_roof_host='Content/access roof fragments belong to the masonry directly below, with y in [1,2]; no content-cell membership.')
    return source

def sections(source, report):
    # Dimensioned sections derive from authored polygons, not a concept sketch.
    import matplotlib
    matplotlib.use('Agg')
    import matplotlib.pyplot as plt
    matplotlib.rcParams['svg.hashsalt']='britannia-low-vault-sections'
    old=json.loads((ROOT/'content/appliances/dome-join/geometry-v6.json').read_text())
    fig,axes=plt.subplots(1,2,figsize=(12,5),layout='constrained')
    for index,(ax,title) in enumerate(zip(axes,['Transverse section, z=1.5','Longitudinal section, x=0.5'])):
        for data,color,label in [(old,'#c68130','Geometry6 baseline'),(source,'#305a87','Geometry7 low vault')]:
            prisms=[s for s in data['body']['oven'] if s['type']=='prism' and s['texture'].startswith('arch_')]
            if index==0:
                points=sorted(set(tuple(p) for s in prisms for p in (s['polygon_xy'][0],s['polygon_xy'][3])))
                points=[p for p in points if -.125-1e-8<=p[0]<=1.125+1e-8]
                ax.plot(*zip(*points),color=color,label=label,marker='.',markersize=3)
            else:ax.plot([.25,2],[data['inner_crown_y']]*2,color=color,label=label)
        ax.axhline(1,color='#514638',label='Baking floor y=1')
        ax.axhline(2.25,color='#777777',linestyle=':',label='Exterior crown y=2.25')
        ax.set(xlabel='x (blocks)' if index==0 else 'z (blocks)',ylabel='y above root (blocks)',title=title,ylim=(.9,2.4))
        ax.grid(alpha=.2);ax.legend(fontsize=8)
    axes[0].annotate('Spring y=1.1875\nBase opening 1.25',(-.125,1.1875),(-.07,1.03),fontsize=8)
    axes[0].annotate('Crown y=1.75\nClear height 0.75\nMasonry 0.5',(.5,1.75),(.27,1.85),fontsize=8)
    axes[1].text(.75,1.35,'Continuous low barrel vault\nUsable depth 1.75 blocks',fontsize=9)
    for suffix in ('png','svg'):
        path=SOURCE.parent/('measured-sections.'+suffix)
        fig.savefig(path,dpi=160,metadata={'Date':None} if suffix=='svg' else None)
        if suffix=='svg':path.write_bytes(('\n'.join(line.rstrip() for line in path.read_text().splitlines())+'\n').encode())
    plt.close(fig)

def main():
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--verify',action='store_true');args=parser.parse_args()
    if not SOURCE.exists():
        if args.verify:raise SystemExit('Missing editable geometry7')
        SOURCE.parent.mkdir(parents=True,exist_ok=True);SOURCE.write_bytes(legacy.json_bytes(initial_source()))
    source=json.loads(SOURCE.read_text());samples=join.verify_join(source)
    outputs,report=compact.build(source,source_path=SOURCE,rehome_content=True)
    profile=source['inner_profile_xy'];height=1+source['inner_clear_height']*.75
    intercept=[]
    for a,b in zip(profile,profile[1:]):
        if min(a[1],b[1])<=height<=max(a[1],b[1]):intercept.append(a[0]+(b[0]-a[0])*(height-a[1])/(b[1]-a[1]))
    width=max(intercept)-min(intercept)
    assert width/1.25<=.8
    report.pop("content_and_access_cells_clear")
    report.update(content_and_access_cells_unowned=True,short_content_clear=True,full_cube_clear=False,inner_clear_height=.75,crown_thickness=.5,solid_join_samples=samples,
        width_at_three_quarters_height=width,width_fraction_at_three_quarters_height=width/1.25,
        topmost_flat_span=0,content_policy=source['content_policy'],inner_profile_xy=profile)
    outputs['content/appliances/low-vault/validation.json']=legacy.json_bytes(report)
    different=[]
    for name,data in outputs.items():
        path=ROOT/name
        if args.verify:
            if not path.exists() or path.read_bytes()!=data:different.append(name)
        else:path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(data)
    if not args.verify:sections(source,report)
    print(json.dumps({**report,'different_files':different},indent=2))
    if different:raise SystemExit(1)

if __name__=='__main__':main()
