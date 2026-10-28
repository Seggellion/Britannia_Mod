"""Geometry5 compact ovens; immutable geometry2/3/4 and chimney assets stay intact."""
from pathlib import Path
import argparse
import copy
import hashlib
import json
import math
import generate_corrective_assets as legacy

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / 'content/appliances/compact/geometry-v5.json'
GEOMETRY = 'src/main/resources/assets/britannia_mod/appliance/geometry_v5.json'


def initial_source():
    oven = [
        legacy.box((-.5, 0, .25), (1.5, .1875, 2.25), up='fire_floor'),
        legacy.box((-.5, .1875, .25), (-.125, .8125, 2.25), east='inner'),
        legacy.box((1.125, .1875, .25), (1.5, .8125, 2.25), west='inner'),
        legacy.box((-.125, .1875, 2), (1.125, .8125, 2.25), north='inner'),
        legacy.box((-.5, .8125, .25), (1.5, 1, 2.25), up='baking_floor', down='inner'),
        legacy.box((-.5, 1, .25), (-.125, 1.5, 2), east='inner'),
        legacy.box((1.125, 1, .25), (1.5, 1.5, 2), west='inner'),
    ]
    # A rounded, slightly squared inner vault keeps a complete real content cell
    # below y=2, while the visible crown stays close to the player's head height.
    inner, outer = [], []
    for i in range(10):
        angle = i * math.pi / 9
        c, s = math.cos(angle), math.sin(angle)
        inner.append([.5 + .625 * math.copysign(math.sqrt(abs(c)), c),
                      1.5 + .625 * math.sqrt(max(0, s))])
        outer.append([.5 + math.cos(angle), 1.5 + .75 * math.sin(angle)])
    # Explicit crown vertex gives an exact 2.25-block external dome height.
    inner.insert(5, [.5, 2.125])
    outer.insert(5, [.5, 2.25])
    for i in range(len(inner) - 1):
        oven.append(legacy.prism([inner[i], outer[i], outer[i+1], inner[i+1]],
                                 .25, 2, 'arch_'+str(i), side_0='stone', side_1='stone', side_2='stone', side_3='inner'))
    oven.append(legacy.prism([[-.5, 1], [1.5, 1]] + outer, 2, 2.25, north='inner'))
    # This is the unchanged 1.5-square chimney cross-section, extended down to
    # meet the shorter vault. Its existing y=4 shaft/roof route stays unchanged.
    oven.extend([
        legacy.box((-.25, 2.125, .75), (1.25, 4, 1.125), south='inner'),
        legacy.box((-.25, 2.125, 1.875), (1.25, 4, 2.25), north='inner'),
        legacy.box((-.25, 2.125, 1.125), (.125, 4, 1.875), east='inner'),
        legacy.box((.875, 2.125, 1.125), (1.25, 4, 1.875), west='inner'),
    ])
    for i in range(6):
        x = -.0625 + i * .21875
        oven.append(legacy.box((x, .25, .3125), (x+.0625, .75, .375), 'iron'))
    oven.extend([
        legacy.box((-.125, .1875, .28125), (1.125, .25, .40625), 'iron'),
        legacy.box((-.125, .75, .28125), (1.125, .8125, .40625), 'iron'),
    ])
    return {'schema': 1, 'geometry_contract': 5, 'units': 'blocks',
            'oven_body_bounds': [-.5, 0, .25, 1.5, 2.25, 2.25],
            'baking_floor_y': 1, 'dome_crown_y': 2.25,
            'upper_opening_width': 1.25, 'lower_opening_width': 1.25,
            'oven_content': [0, 1, 1], 'oven_access': [0, 1, 0],
            'baking_support': [0, 0, 1], 'oven_upper_clear': [0, 1, .25, 1, 2, 2],
            'oven_lower_clear_except_grille': [-.125, .1875, .4375, 1.125, .8125, 2],
            'arch': {'spring': 1.5, 'outer_half_width': 1, 'outer_rise': .75,
                     'inner_half_width': .625, 'inner_rise': .625, 'inner_exponent': 4},
            'chimney_policy': 'Reuse geometry4 shaft, outlet, roof profiles, anchor and fireplace unchanged; extend the same chimney neck down to y=2.125.',
            'body': {'oven': oven}}


def build(source, *, source_path=SOURCE, rehome_content=False):
    version = source['geometry_contract']
    previous = json.loads((ROOT/'src/main/resources/assets/britannia_mod/appliance/geometry_v4.json').read_text())
    # Shared layouts deliberately keep p4 IDs. Only new oven pieces get p5 IDs.
    library = copy.deepcopy(previous)
    library['pieces'] = {}
    library['geometry_contract'] = version
    pieces = library['pieces']
    oven = source['body']['oven']
    library['body']['oven'] = legacy.split_library(oven, f'p{version}_oven', pieces)
    old_source = json.loads((ROOT/'content/appliances/polish/geometry-v4.json').read_text())
    profiles = {'flat': old_source['flat'], **{
        facing: legacy.rotate_solids(old_source['slope_north'], turns)
        for turns, facing in enumerate(('north', 'east', 'south', 'west'))}}
    library['low_roof']['oven'] = {}
    for facing, profile in profiles.items():
        joined = oven + legacy.translate_solids(profile, old_source['low_roof']['profile_anchor'])
        library['low_roof']['oven'][facing] = legacy.split_library(
            joined, f'p{version}_low_oven_'+facing, pieces, (old_source['low_roof']['top_continuation_y'],))
    offsets = {}
    for rows in [library['body']['oven'], *library['low_roof']['oven'].values()]:
        for row in rows:
            offsets[row['piece']] = row['offset']
    arch_quads={solid['texture']:solid['polygon_xy'] for solid in oven
                if solid['type']=='prism' and solid['texture'].startswith('arch_')}
    for name, piece in pieces.items():
        offset = offsets[name]
        for face in piece['faces']:
            if face['texture'].startswith('arch_'):
                # Map the original entire wedge, not each clipped cell. A polar
                # projection collapses extruded roof UVs onto an atlas edge.
                stone=int(face['texture'].split('_')[1])
                quad=arch_quads[face['texture']]
                for v in face['vertices']:
                    u,w=inverse_wedge(quad,v[0]+offset[0],v[1]+offset[1])
                    v[3]=round((u if stone%2==0 else 1-u)*16,7)
                    v[4]=round(w*16,7)
                face['texture']='arch'
            face['texture'] = 'polish_'+face['texture']
    if rehome_content:
        # The content and entrance remain ordinary independent world cells.
        # Keep their clipped roof geometry on the supporting masonry below,
        # with identical world coordinates and a bounded one-cell overhang.
        for rows in [library['body']['oven'], *library['low_roof']['oven'].values()]:
            for offset in (source['oven_content'], source['oven_access']):
                row=next(r for r in rows if r['offset']==offset)
                below=[offset[0],offset[1]-1,offset[2]]
                host=next(r for r in rows if r['offset']==below)
                incoming=pieces.pop(row['piece']);target=pieces[host['piece']]
                for box in incoming['boxes']:
                    box[1]+=1;box[4]+=1
                for face in incoming['faces']:
                    for vertex in face['vertices']:vertex[1]+=1
                target['boxes'].extend(incoming['boxes']);target['faces'].extend(incoming['faces'])
                rows.remove(row)
    library['metadata'].update({key: value for key, value in source.items() if key not in ('body','schema','units','geometry_contract')})
    library['metadata']['source_sha256'] = hashlib.sha256(source_path.read_bytes()).hexdigest()
    report = verify(library, previous, source)
    data = legacy.json_bytes(library)
    report['output_sha256'] = hashlib.sha256(data).hexdigest()
    geometry = GEOMETRY.replace('_v5.json', f'_v{version}.json')
    directory = source_path.parent.relative_to(ROOT).as_posix()
    return {geometry: data, directory+'/validation.json': legacy.json_bytes(report),
            directory+'/generated-manifest.json': legacy.json_bytes({geometry:report['output_sha256']})}, report


def inverse_wedge(quad,x,y):
    a,d,c,b=quad
    cross=[a[i]-b[i]+c[i]-d[i] for i in range(2)]
    u,w=.5,.5
    for _ in range(20):
        delta=[target-(a[i]+(b[i]-a[i])*u+(d[i]-a[i])*w+cross[i]*u*w)
               for i,target in enumerate((x,y))]
        ju=[b[i]-a[i]+cross[i]*w for i in range(2)]
        jw=[d[i]-a[i]+cross[i]*u for i in range(2)]
        det=ju[0]*jw[1]-ju[1]*jw[0]
        assert abs(det)>1e-12,'Degenerate source wedge'
        du=(delta[0]*jw[1]-delta[1]*jw[0])/det
        dw=(ju[0]*delta[1]-ju[1]*delta[0])/det
        u+=du;w+=dw
        if abs(du)+abs(dw)<1e-12:break
    assert -.00001<=u<=1.00001 and -.00001<=w<=1.00001,(x,y,u,w)
    return max(0,min(1,u)),max(0,min(1,w))


def verify(library, previous, source):
    clear = source['oven_upper_clear']
    for rows in [library['body']['oven'], *library['low_roof']['oven'].values()]:
        assert (0,0,0) in {tuple(r['offset']) for r in rows}
        for cell in source['oven_content'], source['oven_access']:
            assert tuple(cell) not in {tuple(r['offset']) for r in rows}, ('Occupied content/access cell', cell)
        for row in rows:
            for box in library['pieces'][row['piece']]['boxes']:
                assert all(0 <= v <= (2 if source['geometry_contract']>=7 and i in (1,4) else 1) for i,v in enumerate(box))
                overlap = [min(box[i+3]+row['offset'][i],clear[i+3])-max(box[i]+row['offset'][i],clear[i]) for i in range(3)]
                assert not all(v > legacy.EPS for v in overlap), ('Blocked content', row)
    for section in ('shaft','outlet','flat','slope'):
        assert library[section] == previous[section], section
    assert library['body']['fireplace'] == previous['body']['fireplace']
    assert library['low_roof']['fireplace'] == previous['low_roof']['fireplace']
    for piece in library['pieces'].values():
        for face in piece['faces']:
            if face['texture']!='polish_arch':continue
            vs=face['vertices']
            assert max(v[2] for v in vs)-min(v[2] for v in vs)<1e-7,'Cut-stone UV on an extruded roof face'
            area=abs(sum(vs[i][3]*vs[(i+1)%4][4]-vs[(i+1)%4][3]*vs[i][4] for i in range(4)))/2
            assert area>1e-8,'Collapsed cut-stone UV'
    return {'geometry_contract':source['geometry_contract'], 'body_width':2, 'body_depth':2, 'dome_crown_y':2.25,
            'baking_floor_y':1, 'upper_opening_width':1.25, 'lower_opening_width':1.25,
            'body_cells':len(library['body']['oven']), 'pieces':len(library['pieces']),
            'coplanar_pairs_without_positive_area_overlap':legacy.coplanar_overlap_check(library['pieces']),
            'chimney_and_fireplace_layouts_unchanged':True, 'content_and_access_cells_clear':True,
            'native_acceptance':'Requires review of the new packaged runtime; old oversized oven is not accepted.'}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--verify', action='store_true')
    args = parser.parse_args()
    if not SOURCE.exists():
        if args.verify: raise SystemExit('Missing compact oven source')
        SOURCE.parent.mkdir(parents=True,exist_ok=True)
        SOURCE.write_bytes(legacy.json_bytes(initial_source()))
    outputs, report = build(json.loads(SOURCE.read_text()))
    different = []
    for name, data in outputs.items():
        path = ROOT/name
        if args.verify:
            if not path.is_file() or path.read_bytes()!=data: different.append(name)
        else:
            path.parent.mkdir(parents=True,exist_ok=True)
            path.write_bytes(data)
    print(json.dumps({**report,'different_files':different},indent=2))
    if different: raise SystemExit(1)


if __name__ == '__main__': main()
