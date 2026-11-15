"""Versioned C01-R1: lower the unchanged barrel, shorten shoulders, preserve wheel/chassis art."""
import argparse,copy,hashlib,json
import numpy as np
import build_cannon_art as original
from build_cannon_art import ROOT,CONTENT,ASSETS,vertices,rotation,encoded,gecko,source,atlas

REVISION=CONTENT/'revisions/c01-r1'
PIVOT=np.array([0.,20.,-7.]);YAW_PIVOT=original.YAW_PIVOT.copy();MUZZLE=np.array([0.,20.,-35.8])

def roles(m):
    groups={g['name']:g for g in m.groups};result={}
    for g in m.groups:
        names=set();current=g
        while current:names.add(current['name']);current=groups.get(current['parent'])
        for c in g['cubes']:result[c['name']]=names
    return result

def resized(c,lo=None,hi=None):
    """Retain identifiers/material while regenerating size-appropriate UV spans through C01's factory."""
    temp=original.Model();group=temp.group('temporary')
    updated=temp.cube(group,c['name'],lo or c['from_'],hi or c['to'],c['material'],c['rotation'])
    c.clear();c.update(updated)

def build():
    m=original.build();r=roles(m)
    for g in m.groups:
        if g['name'] in {'barrel_pitch_pivot','barrel_recoil','barrel','ignition_point','muzzle_socket','projectile_spawn','muzzle_flash'}:g['pivot'][1]-=6
    for c in m.elements:
        if 'barrel_pitch_pivot' in r[c['name']]:
            for key in ['from_','to','origin']:c[key][1]-=6
        elif c['name'].endswith('_cheek'):
            hi=c['to'].copy();hi[1]=17.5;resized(c,hi=hi)
        elif c['name'].endswith('_cheek_bolster'):
            lo=c['from_'].copy();hi=c['to'].copy();lo[1]=17.3;hi[1]=21;resized(c,lo,hi)
        elif c['name'].endswith('_trunnion_cap'):
            lo=c['from_'].copy();hi=c['to'].copy();lo[1]-=6;hi[1]-=6;resized(c,lo,hi)
        elif '_cheek_plate_' in c['name']:
            lo=c['from_'].copy();hi=c['to'].copy();lo[1]=14;hi[1]=17;resized(c,lo,hi)
        elif '_bolt_' in c['name']:
            old=(c['from_'][1]+c['to'][1])/2;new=14.7 if old==16 else 16.5
            for key in ['from_','to','origin']:c[key][1]+=new-old
        elif c['name']=='rotating_saddle':
            # A front bridge supports both cheeks but leaves the descending breech's path open.
            hi=c['to'].copy();hi[2]=-8;resized(c,hi=hi)
        elif c['name'].startswith('traverse_bearing_'):
            # The upper bearing must be open behind the trunnions for the lowered breech sweep.
            # Keep sixteen iron pads, their height/radius/section and the unchanged lower chassis.
            index=int(c['name'].rsplit('_',1)[1]);c['rotation'][1]=60+index*16
    return m

def posed(m,cube,yaw=0,pitch=0):return original.posed(m,cube,yaw,pitch,PIVOT,YAW_PIVOT)

def measurements(m):
    allv=np.concatenate([vertices(c) for c in m.elements]);tyre=np.concatenate([vertices(c) for c in m.elements if 'iron_tyre_' in c['name']])
    byname={c['name']:c for c in m.elements};pivot=next(g['pivot'] for g in m.groups if g['name']=='barrel_pitch_pivot')
    values={'wheel_diameter':float(np.ptp(tyre[:,1])),'wheel_radius':float(np.ptp(tyre[:,1])/2),'wheel_axle_y':10.,'wheel_top_y':float(tyre[:,1].max()),'barrel_centerline_y':pivot[1],'trunnion_pivot_y':pivot[1],'wood_cheek_bottom_y':byname['left_cheek']['from_'][1],'wood_cheek_top_y':byname['left_cheek']['to'][1],'wood_cheek_height':byname['left_cheek']['to'][1]-byname['left_cheek']['from_'][1],'wood_shoulder_top_y':byname['left_cheek_bolster']['to'][1],'bearing_cap_top_y':byname['left_trunnion_cap']['to'][1],'model_bottom_y':float(allv[:,1].min()),'model_top_y':float(allv[:,1].max()),'total_height':float(np.ptp(allv[:,1])),'overall_length':float(np.ptp(allv[:,2])),'overall_width':float(np.ptp(allv[:,0]))}
    values['barrel_minus_wheel_top']=values['barrel_centerline_y']-values['wheel_top_y']
    return {'model_units':values,'blocks':{k:v/16 for k,v in values.items()}}

def main():
    p=argparse.ArgumentParser();p.add_argument('--check',action='store_true');args=p.parse_args()
    m=build();old=original.build();oldroles=roles(old);new={c['name']:c for c in m.elements}
    for c in old.elements:
        if 'aim_yaw' not in oldroles[c['name']] and not c['name'].startswith('traverse_bearing_'):assert new[c['name']]==c,'Fixed wheel/chassis changed: '+c['name']
        if 'barrel_pitch_pivot' in oldroles[c['name']]:
            expected=copy.deepcopy(c)
            for key in ['from_','to','origin']:expected[key][1]-=6
            assert new[c['name']]==expected,'Barrel shape/UV changed: '+c['name']
    _,texture=atlas();assert (CONTENT/'cannon.png').read_bytes()==texture
    report=original.audit(m,PIVOT,YAW_PIVOT,MUZZLE);report['revision']='c01-r1';report['measurements']={'before':measurements(old),'after':measurements(m)}
    report['validation_poses_only']['warning']='Approved C04 gameplay limits; geometric bound audit. Runtime obstruction rules remain unchanged.'
    expected=gecko(m);native=REVISION/'cannon-native.geo.json';runtime=encoded(expected);native_check=None
    if native.exists():native_check=original.verify_native(expected,json.loads(native.read_text(encoding='utf-8')));runtime=native.read_bytes()
    outputs={CONTENT/'cannon.bbmodel':encoded(source(m,texture)),REVISION/'cannon-r1.bbmodel':encoded(source(m,texture)),CONTENT/'export/cannon.geo.json':encoded(expected),CONTENT/'geometry-audit.json':encoded(report),ASSETS/'geo/cannon.geo.json':runtime,REVISION/'measurements.json':encoded(report['measurements'])}
    if native_check:outputs[CONTENT/'export/cannon-native.geo.json']=runtime
    manifest={'revision':'c01-r1','accepted_baseline':'ef1f3bb0d237d84fa752c446a4afb5a4749ea281','generator':'tools/cannon/build_c01_r1_assets.py','native_export':native_check,'outputs':{n.relative_to(ROOT).as_posix():hashlib.sha256(data).hexdigest() for n,data in outputs.items()},'preserved_textures':{n.relative_to(ROOT).as_posix():hashlib.sha256(n.read_bytes()).hexdigest() for n in [CONTENT/'cannon.png',ASSETS/'textures/block/cannon.png']},'historical_manifest':'content/cannon/art-manifest.json','baseline_archive':'content/cannon/revisions/c01-baseline/baseline.json'}
    outputs[REVISION/'manifest.json']=encoded(manifest)
    for path,data in outputs.items():
        if args.check:assert path.read_bytes()==data,path
        else:path.parent.mkdir(parents=True,exist_ok=True);path.write_bytes(data)
    print(json.dumps({'check':args.check,'revision':'c01-r1','cubes':len(m.elements),'native_export':native_check,'measurements':report['measurements']},indent=2))
if __name__=='__main__':main()
