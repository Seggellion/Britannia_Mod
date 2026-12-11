"""Build Pindo's lower adult crown while retaining the legacy blocked-migration art."""

from argparse import ArgumentParser
from math import cos, pi, radians, sin, sqrt
from pathlib import Path
from random import Random

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, emit, foliage_model, write_mesh
from generate_palm_tier1_b2_assets import point, twig
from generate_palm_tier1_b4_assets import STEPS
from generate_palm_tier1_habit_assets import CrownMesh
from generate_pindo_mature import OLD, PINDO, SHOULDER, SURFACES, UPRIGHT, curved_profile, stem


COLLAR_TOP = .72
# Young feathers form a rising center. The middle ranks gain height before
# arching out. The older ranks occupy the space alongside the upper shaft.
RANKS = (
    ((0, .13, .33, .55, .80, 1.02, 1.22), (0, .63, 1.46, 2.33, 3.02, 3.44, 3.55)),
    ((0, .28, .68, 1.17, 1.69, 2.17, 2.49), (0, .49, 1.24, 1.94, 2.15, 1.83, 1.25)),
    ((0, .30, .76, 1.27, 1.83, 2.31, 2.61), (0, .55, 1.21, 1.68, 1.75, 1.30, .56)),
    ((0, .38, .89, 1.45, 2.04, 2.44, 2.47), (0, .29, .65, .75, .33, -.48, -1.47)),
    ((0, .36, .82, 1.40, 2.02, 2.43, 2.30), (0, .24, .56, .62, .03, -.88, -1.61)),
)


def frond(mesh, heel, bearing, rank, reach, lift, size, twist, index, taller):
    along, elevation = RANKS[rank]
    angle = radians(bearing)
    old = rank >= 3

    def rib(t):
        y = curved_profile(elevation,t)*lift
        if taller:
            y *= .723 if y >= 0 else 1.55
        distance = curved_profile(along,t)
        if old:
            # Lead with the shoulder and bring the longest tips back toward
            # the existing outline. The rib still starts at the same heel.
            distance += (.14 if rank==3 else .12)*sin(pi*t)**2
        return point(heel,angle,reach*distance,y,twist*sin(pi*t))

    def radius(t):
        return (.043 if old else .038)*(1-t)**.72+.005

    mesh.lines.append("usemtl stalk")
    for start,end in zip(STEPS,STEPS[1:]):
        twig(mesh,rib(start),rib(end),radius(start),radius(end))

    original_pairs=22 if old else 20 if rank==0 else 19
    pairs=26 if old else 24 if rank==0 else original_pairs
    for pair in range(pairs):
        for side in (-1,1):
            station = pair/(pairs-1)
            sample = station*(original_pairs-1)
            finish = min(1,(1-station)/.18) if rank==0 else 1
            offset=(.24+.12*finish if side>0 else 0) + (.07+.07*finish)*sin(index+pair*1.7)*sin(pi*station)
            fraction=(sample+offset)/(original_pairs-.75)
            # Pack the blade middle more closely while leaving the taper and
            # its terminal spacing intact. Phase the rows off one another.
            spacing = fraction+(.032 if old or rank==0 else .018)*finish*sin(2*pi*fraction)
            t=.16+.819*spacing if old else .195+.778*spacing
            hinge=rib(t)
            start,end=rib(t-.015),rib(t+.015)
            dx,dy,dz=(b-a for a,b in zip(start,end))
            length=sqrt(dx*dx+dy*dy+dz*dz)
            direction=(dx/length,dy/length,dz/length)
            transverse=(cos(angle)*side,0,sin(angle)*side)
            axial=sin(angle)*dx-cos(angle)*dz
            up=(-sin(angle)*dy/length,axial/length,cos(angle)*dy/length)
            envelope=sin(pi*(.1+.85*fraction))**.68
            leaf_length=(.16+.57*envelope)*size*(1+.09*sin(index*1.8+sample*1.85+side*.7))
            if old:
                leaf_length *= 1.11 + .08*sin(pi*fraction)
            width=(.035+.077*envelope)*size
            if old:
                width *= 1.14-.08*fraction
            elif rank==0:
                width *= 1-.05*finish
            row_lift=leaf_length*(.32+side*twist*.63+(.055+.021*finish)*sin(index+sample*.49))
            sweep=leaf_length*(.35+.25*fraction if old else .24+.22*fraction+(.075+.05*fraction)*finish)
            pendant=leaf_length*(.20+.36*fraction if old else .13+.15*fraction)

            def panel_point(across,rise,forward,fall):
                x,y,z=(a+b*across+c*rise+d*forward for a,b,c,d in zip(hinge,transverse,up,direction))
                return x,y-fall,z

            # A fuller base runs into a narrow point through the longer distal
            # panel. Mild roll lets adjacent pinnae overlap at different angles.
            tip_station=(.61+.055*sin(pair*.9+index)) if old else .73+(.055*sin(pair*.9+index)-.09)*finish
            roll = .108*finish*sin(index+pair*.78+side*.55)
            base_half=width*(.17+.13*finish)
            tip_half=width*(.04-.015*finish)
            knee_sweep=sweep*(.57-.02*finish)
            base_left=panel_point(0,0,-base_half,0)
            base_right=panel_point(0,0,base_half,0)
            knee_left=panel_point(leaf_length*tip_station,row_lift*(1+roll),knee_sweep-width*.54,pendant*(.4-.05*finish))
            knee_right=panel_point(leaf_length*tip_station,row_lift*(.91-roll),knee_sweep+width*.54,pendant*(.46-.01*finish))
            tip_left=panel_point(leaf_length,row_lift*.51,sweep-tip_half,pendant)
            tip_right=panel_point(leaf_length,row_lift*.51,sweep+tip_half,pendant)
            panels=((base_left,knee_left,knee_right,base_right),(knee_left,tip_left,tip_right,knee_right))
            uv=(((.32,.96),(.09,.28),(.91,.28),(.68,.96)),((.09,.28),(.44,.04),(.56,.04),(.91,.28)))
            for vertices,texels in zip(panels,uv):
                mesh.lamina(vertices if side<0 else vertices[::-1],
                            texels if side<0 else texels[::-1],matched_normals=True)


def crown(mesh, wide, taller):
    rng=Random(7113 if wide else 1927)
    ranks=(UPRIGHT,SHOULDER,OLD if wide else OLD[1:])
    for layer,bearings in enumerate(ranks):
        for index,azimuth in enumerate(bearings):
            bearing=azimuth+rng.uniform(-8,8)+(0 if wide else 13)
            rank=0 if layer==0 else 1 + 2*(layer-1) + index%2
            heel=point((.5,COLLAR_TOP-1,.5),radians(bearing),.09+.038*layer,
                       .05-.069*layer+rng.uniform(-.055,.054),0)
            reach=rng.uniform(.95,1.06)*(1.073 if wide else .988)
            lift=rng.uniform(.91,1.03) if layer<2 else rng.uniform(.88,1.06)
            if layer == 0 and not wide:
                lift *= .98
            if layer == 2 and index in (1,4,7,9):
                reach *= .86+.041*(index%3)
                lift *= 1.03
            size=rng.uniform(.93,1.09)
            twist=rng.uniform(-.20,.20)+(.13*sin(index*2.1) if layer==2 else 0)
            frond(mesh,heel,bearing,rank,reach,lift,size,twist,index,taller)


def generate(assets):
    models=assets/'models/block/palms/tier1'/PINDO
    models.mkdir(parents=True,exist_ok=True)
    textures={surface:f"{PREFIX}/{PINDO}/adult_{surface}" for surface in SURFACES}
    for section in ('low_compact','low_wide','higher_compact','higher_wide','low_collar_2','low_collar_3'):
        name='adult_'+section
        mesh=CrownMesh(name)
        mesh.lines[1]='mtllib pindo_adult.mtl'
        if section.startswith('low_collar_'):
            stem(mesh,int(section[-1]),True,collar_top=COLLAR_TOP)
        else:
            crown(mesh,section.endswith('wide'),section.startswith('higher'))
        write_mesh(models,name,mesh)
        for direction,angle in FACING.items():
            model=foliage_model(PINDO,name,textures)
            if angle:
                model['transform']={'origin':'corner','rotation':{'y':-angle}}
            emit(models/f'{name}_{direction}.json',model)


if __name__=='__main__':
    parser=ArgumentParser(description=__doc__)
    parser.add_argument('--output',type=Path,default=ASSETS)
    generate(parser.parse_args().output)
