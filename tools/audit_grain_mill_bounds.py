"""Bounds of the adapted source, not an exporter/native-render acceptance claim.

Full single-axis turns use analytic per-corner extrema; translations use their
linear keyframe endpoints. Reject unsupported animation topology instead of
silently reporting sampled motion as a conservative bound.
"""
from pathlib import Path
import itertools
import json
import math
import numpy as np

ROOT = Path(__file__).resolve().parents[1]


def rotation(values, order=(2,1,0)):
    x,y,z=np.radians(values)
    rx=np.array([[1,0,0],[0,np.cos(x),-np.sin(x)],[0,np.sin(x),np.cos(x)]])
    ry=np.array([[np.cos(y),0,np.sin(y)],[0,1,0],[-np.sin(y),0,np.cos(y)]])
    rz=np.array([[np.cos(z),-np.sin(z),0],[np.sin(z),np.cos(z),0],[0,0,1]])
    matrices=[rx,ry,rz]
    result=np.identity(3)
    for axis in order: result=result@matrices[axis]
    return result


def extrema(vector, axis, lo, hi):
    angles=[lo,hi]
    quarter=[0,0,0];quarter[axis]=90
    sine=rotation(quarter)@vector
    for component in [i for i in range(3) if i!=axis]:
        first,second=vector[component],sine[component]
        base=math.atan2(second,first)
        for turn in range(-4,5):
            candidate=base+turn*math.pi
            if lo<=candidate<=hi: angles.append(candidate)
    result=[]
    for angle in angles:
        value=[0,0,0];value[axis]=math.degrees(angle)
        result.append(rotation(value)@vector)
    return result


def audit():
    model=json.loads((ROOT/'content/grain_mill/grain_mill.bbmodel').read_text(encoding='utf-8'))
    groups={};parents={}
    def walk(nodes,chain=()):
        for node in nodes:
            if isinstance(node,str): parents[node]=chain;continue
            groups[node['name']]=node
            if any(node.get('rotation',[0,0,0])): raise ValueError('Review nonzero static bone rotations')
            walk(node.get('children',[]),chain+(node['name'],))
    walk(model['outliner'])
    animators={a['name']:a for a in model['animations'][0]['animators'].values()}
    points=[];cases=[];collisions=[]
    def collision(cube,vertices):
        if cube['name'].startswith('fill_') or 'bone4' in parents[cube['uuid']]: return
        bounds=np.array(vertices)+np.array([8,0,8])
        low,high=bounds.min(0)/16,bounds.max(0)/16
        if np.all(high-low>1e-8): collisions.append([round(float(x),9) for x in [*low,*high]])
    for cube in model['elements']:
        start=len(points)
        origin=np.array(cube.get('origin',[0,0,0]))
        corners=np.array(list(itertools.product(*zip(cube['from'],cube['to']))))
        # Conservatively cover every Euler order for multi-axis supplied cubes;
        # native export chooses one, which must be a subset of this envelope.
        vertices=np.concatenate([(corners-origin)@rotation(cube.get('rotation',[0,0,0]),order).T+origin
                                  for order in itertools.permutations(range(3))])
        moving=[name for name in parents[cube['uuid']] if name in animators or name=='mode_lever']
        if len(moving)>1: raise ValueError('Nested moving bones need an interval audit')
        if not moving:
            points.extend(vertices);collision(cube,points[start:]);continue
        name=moving[0];pivot=np.array(groups[name]['origin'])
        if name=='mode_lever':
            for vertex in vertices: points.extend(v+pivot for v in extrema(vertex-pivot,0,-math.pi/6,math.pi/6))
            cases.append('lever +/-30 degrees X');collision(cube,points[start:]);continue
        keys=animators[name]['keyframes'];channels={k['channel'] for k in keys}
        if any(k.get('interpolation')!='linear' for k in keys): raise ValueError('Nonlinear interpolation needs review')
        values=np.array([[float(k['data_points'][0][axis]) for axis in 'xyz'] for k in keys])
        if channels=={'position'}:
            for position in values: points.extend(vertices+position)
            cases.append(name+': linear translation endpoints')
        elif channels=={'rotation'}:
            axes=[axis for axis in range(3) if np.any(values[:,axis]!=0)]
            if len(axes)!=1: raise ValueError('Multi-axis animated rotation needs review')
            axis=axes[0];lo,hi=np.radians([values[:,axis].min(),values[:,axis].max()])
            for vertex in vertices: points.extend(v+pivot for v in extrema(vertex-pivot,axis,lo,hi))
            cases.append(name+': analytic single-axis rotation extrema')
        else: raise ValueError('Unsupported motion channels')
        collision(cube,points[start:])
    # World-local coordinates after the block renderer's centre translation.
    vertices=np.array(points)+np.array([8,0,8])
    low=vertices.min(0);high=vertices.max(0)
    assert np.all(low>=0) and np.all(high<=np.array([32,48,48])),(low,high)
    result={'scope':'adapted Blockbench source; export transforms/native runtime remain separate gates',
            'boundsModelUnits':[low.tolist(),high.tolist()], 'reservedModelUnits':[[0,0,0],[32,48,48]],
            'cubes':len(model['elements']), 'durationSeconds':model['animations'][0]['length'],
            'motionAnalysis':sorted(set(cases)), 'fourFacings':'rigid orthogonal transforms preserve the same reserved local bounds'}
    result['cubeRotationConvention']='conservative union of all six Euler orders; native/export transform still requires verification'
    result['collisionBoxCount']=len(collisions)
    result['collisionScope']='static timber, stone, lever sweep and mechanical sweep; visual fill surfaces/falling grain omitted'
    output=ROOT/'content/grain_mill/source-bounds.json';output.write_text(json.dumps(result,indent=2)+'\n',encoding='utf-8')
    (ROOT/'content/grain_mill/collision-boxes.json').write_text(json.dumps(collisions,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(result,indent=2))


if __name__=='__main__': audit()
