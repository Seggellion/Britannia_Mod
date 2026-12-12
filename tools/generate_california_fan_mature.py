"""Build the adult California Fan crown and retained fans. Juvenile resources keep their B3 art."""
from argparse import ArgumentParser
from dataclasses import dataclass
from math import cos, pi, radians, sin
from pathlib import Path
from random import Random

from PIL import Image

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, emit, foliage_model, write_mesh
from generate_palm_tier1_b2_assets import point, twig
from generate_palm_tier1_habit_assets import CrownMesh


SPECIES = "california_fan_palm"
PALETTE = {
    "adult_fan_top": (98, 129, 75),
    "adult_fan_under": (126, 145, 102),
    "adult_marked_top": (98, 129, 75),
    "adult_marked_under": (126, 145, 102),
    "adult_fading": (147, 144, 87),
    "adult_petiole": (121, 128, 73),
    "adult_dry_straw": (182, 151, 104),
    "adult_dry_brown": (128, 100, 68),
    "adult_dry_inner": (94, 70, 46),
}


@dataclass(frozen=True)
class LivingFan:
    bearing: float
    reach: float
    rise: float
    pitch: float
    roll: float
    length: float
    opening: float
    droop: float
    fading: bool = False


INNER = (
    LivingFan(-26, .29, .68, 65, -16, 1.06, 57, .12),
    LivingFan(86, .52, .53, 55, 19, 1.20, 61, .26),
    LivingFan(185, .44, .58, 56, -12, 1.12, 58, .23),
    LivingFan(247, 1.01, .37, 24, -29, 1.43, 70, .65),
    LivingFan(44, .72, .13, -18, 21, 1.22, 64, .46, True),
    LivingFan(143, .77, .08, -14, -24, 1.26, 62, .48, True),
)

OUTER = {
    "outer": (
        LivingFan(-35, 1.23, .30, 16, -30, 1.55, 68, .66),
        LivingFan(18, 1.12, .05, -17, 24, 1.59, 68, .62),
    ),
    "slant": (
        LivingFan(33, 1.12, .39, 23, 33, 1.50, 69, .57),
        LivingFan(-30, 1.14, -.06, -17, -22, 1.44, 63, .57),
    ),
    "rear": (
        LivingFan(-19, 1.10, .30, 18, 17, 1.57, 65, .49),
        LivingFan(35, 1.15, .08, -15, -31, 1.46, 67, .75),
    ),
}


def film(mesh, points, uv, outside, inside):
    mesh.lines.append(f"usemtl {outside}")
    mesh.face(points, "leaf_top", coordinates=uv)
    mesh.lines.append(f"usemtl {inside}")
    mesh.face(points[::-1], "leaf_bottom", coordinates=uv[::-1])


def lamina(mesh, hub, xyz, width, rays, joined, outside, inside, split_tips=(), knee_width=.34):
    # A shared wedge between each pair of pleats keeps the central blade joined.
    # Distal rays use open gaps and a second bend in the individual tips.
    step = 2*width/rays
    for i in range(rays):
        middle = -width+(i+.5)*step
        left = xyz(middle-step*.5,joined,1)
        trough = xyz(middle,joined,-1)
        right = xyz(middle+step*.5,joined,1)
        film(mesh,[hub,left,trough],[(.5,0),(.02,joined),(.50,joined)],outside,inside)
        film(mesh,[hub,trough,right],[(.5,0),(.50,joined),(.98,joined)],outside,inside)
        knee = .78 + .03*sin(i*2.45)
        left_knee = xyz(middle-step*knee_width,knee,.60)
        right_knee = xyz(middle+step*knee_width,knee,.60)
        valley_knee = xyz(middle,knee,-.84)
        tip_direction = middle+.04*step*sin(i*5)
        tip_reach = .96+.04*cos(i*2.7)
        end_left = end_right = xyz(tip_direction,tip_reach,0)
        if i in split_tips:
            # Each distal half ends on its own tip. The open fork uses the same two triangles.
            end_left = xyz(tip_direction-step*.19,tip_reach-.028+.018*sin(i*3),.12)
            end_right = xyz(tip_direction+step*.22,tip_reach+.024*cos(i*2),-.05)
        film(mesh,[left,left_knee,valley_knee,trough],
             [(.02,joined),(.17,knee),(.50,knee),(.50,joined)],outside,inside)
        film(mesh,[trough,valley_knee,right_knee,right],
             [(.50,joined),(.50,knee),(.83,knee),(.98,joined)],outside,inside)
        film(mesh,[left_knee,end_left,valley_knee],[(.17,knee),(.50,.99),(.50,knee)],outside,inside)
        film(mesh,[valley_knee,end_right,right_knee],[(.50,knee),(.50,.99),(.83,knee)],outside,inside)


def growing(mesh, socket, fan, change, marked):
    bearing = radians(fan.bearing+change)
    angle, roll = radians(fan.pitch), radians(fan.roll)
    start = point(socket,bearing,.25,-.045 if fan.fading else .015,0)
    joint = point(start,bearing,fan.reach,fan.rise,0)
    knee = point(start,bearing,fan.reach*.53,fan.rise*.54+.058,.02)
    mesh.lines.append("usemtl adult_petiole")
    twig(mesh,start,knee,.038,.029)
    twig(mesh,knee,joint,.029,.016)

    def node(ray,t,ridge):
        reach = fan.length*t*(.84+.16*cos(ray))*(1+.022*sin(ray*19))
        forward,side = reach*cos(ray),reach*sin(ray)
        curl = max(0,(t-.48)/.52)
        pleat = .043*ridge*sin(pi*t*.88)
        costa = .175*sin(pi*t*.97)*cos(ray)**3
        lift = costa + .105*abs(side)+pleat
        turned_side = side*cos(roll)-lift*sin(roll)
        turned_lift = lift*cos(roll)+side*sin(roll)
        drop = fan.droop*curl**1.67*(.69+.38*abs(sin(ray*1.55))+.09*sin(ray*9))
        return point(joint,bearing,forward*cos(angle)-turned_lift*sin(angle)-.13*curl**2,
                     forward*sin(angle)+turned_lift*cos(angle)-drop,turned_side)

    upper,under = ("adult_marked_top","adult_marked_under") if marked else ("adult_fan_top","adult_fan_under")
    if fan.fading:
        upper=under="adult_fading"
    lamina(mesh,joint,node,radians(fan.opening),13,.55,upper,under)


def retained(mesh, socket, longer, change):
    rng = Random(9004 if change else 2619)
    # Middle and lower blades carry their width farther down the wrap before the tips turn in.
    # The oldest ranks end at several depths and expose short sections of the shaft between them.
    ranks = (
        (8,.05,.38,.81,1.13,.69,.55),
        (8,.26,.56,.76,1.44,.66,.49),
        (7,.53,.86,.69,1.43,.60,.32),
    )
    for rank,(count,y0,yj,rj,length,width,bulge) in enumerate(ranks):
        for i in range(count):
            bearing = radians(i*360/count+(rank*25)+change+rng.uniform(-7,7))
            span = width*rng.uniform(.89,1.10)
            local_length = length*rng.uniform(.93,1.09)+(0 if rank==0 or not longer else .34)
            tilt = rng.uniform(-.16,.17)
            offset = rng.uniform(-.10,.10)
            if rank == 2:
                # A few weathered lower fans hang farther and twist independently.
                local_length += (.19, -.20, .25, -.12, .12, -.09, .21)[i]
                offset += .13*sin(i*2.21)
                tilt += .20*sin(i*2.7)
            hook = .13*sin(i*2.22+rank) if rank == 2 else .02*sin(i*1.4)
            lower_reach = (0, .14, .36)[rank]
            lower_span = (0, .08, .28)[rank]
            start = point(socket,bearing,.29,-y0+offset,0)
            joint = point(socket,bearing,rj+rng.uniform(-.075,.08),-yj+offset,0)
            knee = point(socket,bearing,(rj+.29)*.49,-(y0+yj)*.48+offset+.052,.027)
            straw = (rank==0 and i%3!=1) or (rank==1 and i%4==1) or (rank==2 and i in (1,4,6))
            face = "adult_dry_straw" if straw else "adult_dry_brown"
            mesh.lines.append(f"usemtl {face}")
            twig(mesh,start,knee,.050,.043)
            twig(mesh,knee,joint,.043,.027)

            def node(ray,t,ridge):
                # A compressed fan opens sideways while its costa turns toward the soil.
                late = max(0,(t-.30)/.70)
                side = span*sin(ray)*t*(1.09-.12*t+lower_span*late)
                broad = bulge*sin(pi*t*.88)
                hold = lower_reach * late**1.16
                lean = broad-(.28-hook)*t*t+hold + .055*sin(pi*t)*cos(3*ray)
                folds = .102*ridge*sin(pi*t*.85)+.081*abs(sin(ray))*sin(pi*t)
                descent = (t*.93-.06*sin(pi*t))*local_length*(.70+.36*cos(ray))
                split_sag = (.10 if rank == 2 else .056)*t*t*t*sin(ray*13+i)
                return point(joint,bearing,lean+folds,-descent+side*tilt+split_sag,side)

            fork = (1,3,5) if rank==2 and i%2==0 else (2,4) if rank==2 or (rank==1 and i%3==1) else ()
            lamina(mesh,joint,node,radians(75),7,.57,face,"adult_dry_inner",fork,
                   knee_width=(.34,.37,.43)[rank])


def surfaces(path):
    for name,base in PALETTE.items():
        # The marked fan uses the same colors and texel pattern as its neighbours.
        identity=name.replace("marked_","fan_")
        rng=Random(370 + sum(ord(ch) for ch in identity))
        image=Image.new("RGB",(64,64))
        pixels=image.load()
        dry="dry" in name
        for x in range(64):
            p=x/63
            fine = (sin(p*38)*2.7 + cos(p*63)*1.7) if dry else sin(p*30)*1.8
            rib = abs(p-.5)*16-5
            for y in range(64):
                t=y/63
                wear=(t-.4)*(8 if dry else 5)
                irregular=sin(p*24+t*7)*2.1 + sin(p*66+t*21)*1.6
                shade=rib+fine+wear+irregular+rng.uniform(-3,3)
                pixels[x,y]=tuple(max(0,min(255,round(channel+shade))) for channel in base)
        image.save(path/f"{name}.png")


def generate(assets):
    models=assets/"models/block/palms/tier1"/SPECIES
    textures=assets/"textures/block/palms/tier1"/SPECIES
    models.mkdir(parents=True,exist_ok=True)
    textures.mkdir(parents=True,exist_ok=True)
    surfaces(textures)
    material_file="california_mature.mtl"
    (models/material_file).write_text("\n".join(f"newmtl {name}\nKd 1 1 1\nd 1\nmap_Kd #{name}"
                                             for name in PALETTE)+"\n",encoding="ascii")
    materials={s:f"{PREFIX}/{SPECIES}/{s}" for s in PALETTE}
    for section in ("short","long","wide_short","wide_long",*OUTER):
        name=f"adult_fans_{section}"
        inner=section not in OUTER
        mesh=CrownMesh(name)
        mesh.lines[1]=f"mtllib {material_file}"
        socket=(.5,.015,.5 if inner else 1.5)
        change=17 if section.startswith("wide_") else 0
        if inner:
            retained(mesh,socket,"long" in section,change)
        for i,fan in enumerate(INNER if inner else OUTER[section]):
            growing(mesh,socket,fan,change,inner and i==3)
        write_mesh(models,name,mesh)
        for facing,angle in FACING.items():
            model=foliage_model(SPECIES,name,{"upper":materials["adult_fan_top"],**materials})
            if angle:
                model["transform"]={"origin":"corner","rotation":{"y":-angle}}
            emit(models/f"{name}_{facing}.json",model)


if __name__ == "__main__":
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("--output",type=Path,default=ASSETS)
    generate(parser.parse_args().output)
