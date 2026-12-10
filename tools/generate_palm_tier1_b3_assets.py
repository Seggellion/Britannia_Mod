"""Generate the six B3 solitary fan palettes, connected blades and sectional models."""
from argparse import ArgumentParser
from dataclasses import dataclass
from math import cos, pi, radians, sin
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, color, emit, foliage_model, write_mesh
from generate_palm_tier1_b2_assets import point, sprite_seed, twig
from generate_palm_tier1_habit_assets import CrownMesh


@dataclass(frozen=True)
class Fan:
    radius: float
    stalk: float
    blade: float
    opening: int
    costa: float
    droop: float
    pitch: int
    upper: tuple[int, int, int]
    lower: tuple[int, int, int]
    bark: tuple[int, int, int]


THATCH, CHINESE, WINDMILL, SABAL, MEXICAN, CALIFORNIA = (
    "florida_thatch_palm", "chinese_fan_palm", "windmill_palm", "sabal_palm",
    "mexican_fan_palm", "california_fan_palm",
)
FANS = {
    THATCH: Fan(.114, .64, 1.25, 71, .12, .38, 22, (93, 141, 73), (130, 157, 100), (137, 125, 104)),
    CHINESE: Fan(.194, .86, 1.91, 80, .28, .99, 28, (76, 127, 66), (114, 148, 88), (122, 110, 93)),
    WINDMILL: Fan(.181, .61, 1.24, 64, .10, .16, 37, (76, 112, 64), (115, 132, 92), (82, 62, 47)),
    SABAL: Fan(.231, .89, 1.63, 68, .57, .47, 18, (81, 122, 73), (111, 141, 104), (122, 110, 93)),
    MEXICAN: Fan(.138, .61, 1.15, 70, .19, .27, 33, (75, 122, 56), (114, 143, 79), (135, 113, 93)),
    CALIFORNIA: Fan(.325, 1.01, 1.76, 76, .23, .35, 26, (91, 123, 76), (124, 149, 108), (143, 128, 108)),
}
SURFACES = ("upper", "underside", "stalk", "bark", "old_leaf")


def blade(mesh, profile, origin, bearing, pitch, roll, size, old=False):
    """The blade starts at the exact end of a two-run petiole."""
    angle, slope = radians(bearing), radians(pitch)
    first_run = profile.stalk * size
    hub = point(origin, angle, first_run*cos(slope), first_run*sin(slope)+.06*size, 0)
    elbow = point(origin, angle, first_run*.54*cos(slope), first_run*.62*sin(slope)+.06*size, 0)
    mesh.lines.append("usemtl stalk")
    twig(mesh, origin, elbow, .032*size, .023*size)
    twig(mesh, elbow, hub, .023*size, .015*size)
    count = 15 if profile.droop > .7 else 13
    spread = radians(profile.opening)
    step = 2 * spread / count
    length = profile.blade * size
    tip_bend = profile.droop * (1.18 if old else .6) * size
    fold = sin(radians(roll))
    blade_pitch = min(slope*.58, radians(34))

    def tip(theta, t, edge=0):
        ray = length*(.78+.22*cos(theta))*(1+.027*cos(theta*19))
        forward, side = ray*t*cos(theta), ray*t*sin(theta)
        midrib = profile.costa * sin(t*pi*.84) * cos(theta)**2 * size
        drop = tip_bend * max(0, (t-.40)/.60)**2
        rise = forward*sin(blade_pitch) + midrib - drop + side*fold + abs(side)*.10 + edge
        return point(hub, angle, forward*cos(blade_pitch), rise, side)

    for i in range(count):
        theta = -spread + (i+.5)*step
        t = .62 if profile.droop > .7 else .71
        # Adjacent shoulders meet before the narrow free segments separate.
        l = tip(theta + step*.5,t,-.022*size)
        r = tip(theta - step*.5,t,-.022*size)
        peak = tip(theta,t,.034*size)
        root_uv = (.50,.97)
        mesh.lamina([hub,l,peak], [root_uv,(.06,.38),(.50,.38)])
        mesh.lamina([hub,peak,r], [root_uv,(.50,.38),(.94,.38)])
        bend = .86
        left = tip(theta + step*.19,bend,-.011*size)
        right = tip(theta - step*.19,bend,-.011*size)
        edge = tip(theta+(i%3-1)*.07*step,1,.012*size)
        mesh.lamina([l,left,edge,peak],[(.06,.38),(.20,.16),(.50,.025),(.50,.38)],matched_normals=True)
        mesh.lamina([peak,edge,right,r],[(.50,.38),(.50,.025),(.80,.16),(.94,.38)],matched_normals=True)


def crown(mesh, profile, form, single=False, overlap=False):
    if single:
        blade(mesh, profile, (.5,.13,.5), 22, profile.pitch, -14, .91, True)
    elif overlap:
        blade(mesh, profile, (.5,.13,.5), 22, profile.pitch, -14, .91, True)
        blade(mesh, profile, (.56,.09,.54), -25, profile.pitch-11, 15, .86, True)
    elif form in (3, 4):
        # Outer blocks sit one cell from the trunk. In local coordinates the same
        # growing point is one block behind their centers.
        for bearing,pitch,roll,size in ((-22,-6,-16,.95),(21,-15,12,.78)) if form == 3 else (
                (-34,-9,-19,1.0),(17,-17,17,.88)):
            angle=radians(bearing)
            blade(mesh,profile,point((.5,-.02,1.5),angle,profile.radius*.65,0,0),
                  bearing,profile.pitch+pitch,roll,size,True)
    else:
        layout = ((-30,44,-8,.56),(42,38,16,.50),(166,53,10,.46)) if form == 0 else (
            (-36,35,-13,.78),(42,42,19,.72),(135,55,-13,.64),(213,30,11,.70)) if form == 1 else (
            (-8,64,-14,.66),(108,52,14,.82),(218,56,-15,.72))
        if form == 5:
            layout += ((166,48,8,.84),)
        elif form == 2 and profile.radius >= .19:
            # Fill the inside of the broader crowns with a short rising blade.
            layout += ((164,62,6,.57),)
        for bearing,pitch,roll,size in layout:
            angle=radians(bearing)
            blade(mesh,profile,point((.5,.025,.5),angle,profile.radius*.48,.05,0),
                  bearing,pitch,roll,size)


def ring(radius, y):
    return [( .5+radius*cos(i*pi/4),y,.5+radius*sin(i*pi/4)) for i in range(8)]


def stem(mesh, species, profile, form, base):
    radius = profile.radius
    rings = ((radius*(1.52 if species==MEXICAN else 1.26),0),
             (radius*1.10,.28),(radius,1)) if base else (
             (radius,0),(radius*(1.12 if species==MEXICAN and form==2 else 1),.27),(radius,1))
    if base and form < 2:
        rings = ((radius*.87,0),(radius*.75,.13),(radius*.54,.20))
    mesh.lines.append("usemtl bark")
    # Full height UV wraps use the same texel pattern and radius at repeated joins.
    for (r0,y0),(r1,y1) in zip(rings,rings[1:]):
        low,high = ring(r0,y0),ring(r1,y1)
        for i in range(8):
            j=(i+1)%8
            mesh.face([low[j],low[i],high[i],high[j]],"stalk",
                      coordinates=(( (i+1)/8,y0),(i/8,y0),(i/8,y1),((i+1)/8,y1)))
    if base and form < 2:
        mesh.lines.append("usemtl bark")
        cap = ring(rings[-1][0],rings[-1][1])
        for i in range(0,8,2):
            mesh.face([(.5,.20,.5),cap[(i+2)%8],cap[(i+1)%8],cap[i]],"stalk")
        for angle,pitch,scale,roll in ((-26,58,.35,-10),(68,48,.3,15),(193,52,.35,-13))[:form+2]:
            blade(mesh,profile,(.5,.17,.5),angle,pitch,roll,scale)
    elif (species==SABAL and form==2 and not base) or (species==SABAL and base and form==3):
        mesh.lines.append("usemtl old_leaf")
        for tier in range(3):
            for i in range(5):
                direction=radians(72*i+33*tier)
                y=.14+.25*tier
                # Forked, recurved stubs radiate from the woody stem.
                for sign in (-1,1):
                    a=point((.5,y,.5),direction,radius*.79,-.10,sign*.078)
                    b=point((.5,y,.5),direction,radius*1.18,.05,sign*.040)
                    c=point((.5,y,.5),direction,radius*1.38,.17,sign*.129)
                    twig(mesh,a,b,.063,.051)
                    twig(mesh,b,c,.051,.020)
    elif species in (MEXICAN,CALIFORNIA) and not base and (form==3 or form==4):
        mesh.lines.append("usemtl old_leaf")
        for i in range(17 if species==CALIFORNIA else 7):
            direction=radians(i*137.508)
            y=.87-(i%3)*.19
            span=(.25 if species==MEXICAN else .49)+(i%4)*.06
            skirt=(.42 if species==MEXICAN else .81)+(i%3)*.14
            for j in range(3):
                bearing=direction+(j-1)*.135
                hub=point((.5,y,.5),direction,radius*.90,0,0)
                middle_l=point((.5,y,.5),bearing,radius+span*.63,-skirt*.36,-.082)
                middle_r=point((.5,y,.5),bearing,radius+span*.63,-skirt*.36,.082)
                tip=point((.5,y,.5),bearing,radius+span*.72,-skirt,0)
                front=[hub,middle_l,tip,middle_r]
                uv=((.50,.96),(.08,.53),(.50,.04),(.92,.53))
                mesh.face(front,"stalk",coordinates=uv)
                mesh.face(front[::-1],"stalk",coordinates=uv[::-1])


def materials(species, profile, destination, neutral):
    palettes=(profile.upper,profile.lower,(112,126,69),profile.bark,(139,114,78))
    for surface, base in zip(SURFACES,palettes):
        image=Image.new("RGB",(64,64))
        rng=Random(sprite_seed(species,surface))
        for y in range(64):
            for x in range(64):
                if neutral:
                    pixel=(181,181,181) if surface in ("bark","old_leaf") else (213,213,213)
                else:
                    period=y*pi/32
                    if surface in ("upper","underside"):
                        delta=(12-max(0,min(12,abs(x-32)*1.22)))+(4 if x<32 else -3)+3*cos(y*.14)
                        if species==CALIFORNIA and x in (3,59):
                            delta+=11
                    elif surface=="bark" and species==WINDMILL:
                        delta=12*sin(x*2*pi/13+sin(period*2))+9*cos(x*.77+sin(period*3)*2)+5*sin(x*2.4-period)
                    elif surface=="bark":
                        wobble=.18*sin(x*pi/16)
                        scar=(1+cos(period*(3 if species==THATCH else 4)+wobble))**11 / 2048
                        delta=5*sin(x*pi/8+sin(period)) - scar*22
                    else:
                        delta=9*sin(x*.90+sin(period))+5*cos(x*1.77)
                    grain=Random(sprite_seed(species,surface)+64*(y%63)+x).randint(-7,7) if surface=="bark" else rng.randint(-5,5)
                    pixel=color(base,delta+grain)
                image.putpixel((x,y),pixel)
        if surface=="bark":
            image.paste(image.crop((0,0,64,1)),(0,63))
        image.save(destination/f"{surface}.png")


def sabal_retained_courses(profile):
    courses = [CrownMesh(f"retained_{course}") for course in range(4)]
    for mesh in courses:
        stem(mesh, SABAL, profile, 0, False)
        mesh.lines.append("usemtl old_leaf")

    # Lay out one ascending series across the four courses. A ribbon belongs
    # to the block containing its insertion and can overlap the next block.
    rng = Random(2741)
    for index in range(52):
        bearing = radians(index*137.508 + rng.uniform(-10, 10))
        height = .055 + index*.068 + rng.uniform(-.022, .022)
        height += max(0, 1-index/12)*.20*(.5+.5*cos(bearing-.9))
        if index == 0:
            height = .015
        course = int(height)
        mesh = courses[course]
        twist = rng.uniform(-.19, .19)
        width = rng.uniform(.063, .103) * min(1, .58 + height*.86)
        for side in (-1, 1):
            rise = rng.uniform(.26, .51) * min(1, .70 + height*.68)
            tip_y = min(3.823, height+rise)
            yaw = rng.uniform(.36, .62)*side + twist
            bulge = rng.uniform(1.11, 1.30)
            radius = profile.radius
            shape = (
                (bearing+side*.07, radius*.84, height, width*.59),
                (bearing+yaw*.43, radius*bulge, height+(tip_y-height)*.52, width),
                (bearing+yaw, radius*(bulge+rng.uniform(.02,.18)), tip_y, width*rng.uniform(.28,.68)),
            )
            rings = [[point((.5, y-course, .5), direction, reach+ridge, 0, across*half_width)
                      for across,ridge in ((-1,0),(0,.012),(1,0))]
                     for direction,reach,y,half_width in shape]
            shift = rng.uniform(-.09, .09)
            us = (.12+shift,.50+shift,.88+shift)
            vs = (.96,.48,.07+rng.uniform(0,.16))
            # The ridge carries the light through a bend. The separate back
            # face keeps the ribbon legible when seen from below.
            for row in range(2):
                for edge in range(2):
                    a,b = rings[row],rings[row+1]
                    vertices = [a[edge],b[edge],b[edge+1],a[edge+1]]
                    uv = [(us[edge],vs[row]),(us[edge],vs[row+1]),
                          (us[edge+1],vs[row+1]),(us[edge+1],vs[row])]
                    mesh.face(vertices,"stalk",coordinates=uv)
                    mesh.face(vertices[::-1],"stalk",coordinates=uv[::-1])
    return courses


def sapling(species, profile, path):
    image=Image.new("RGBA",(64,64))
    draw=ImageDraw.Draw(image)
    for i,(x,y) in enumerate(((17,34),(45,30),(31,17))):
        draw.line((32,59,x,y),fill=color(profile.bark,-9),width=3)
        width=radians(profile.opening)
        for j in range(8):
            theta=-width+(j+.5)*width/4
            length=(15 if species in (CHINESE,SABAL,CALIFORNIA) else 12)+i
            tip=(x+length*sin(theta),y-length*cos(theta))
            droop=3 if species==CHINESE and abs(theta)>.6 else 0
            draw.polygon(((x,y),(x+length*.65*sin(theta+.15),y-length*.65*cos(theta+.15)),
                          (tip[0],tip[1]+droop),(x+length*.65*sin(theta-.15),y-length*.65*cos(theta-.15))),
                         fill=color(profile.upper,8*(j%2)+i*4))
    image.save(path)


def generate(assets, neutral, studies):
    for species, profile in FANS.items():
        root=f"{PREFIX}/{species}"
        models=assets/"models/block/palms/tier1"/species
        textures=assets/"textures/block/palms/tier1"/species
        models.mkdir(parents=True,exist_ok=True)
        textures.mkdir(parents=True,exist_ok=True)
        (assets/"textures/item").mkdir(parents=True,exist_ok=True)
        (models/"mature_crown.mtl").write_text("\n".join(
            f"newmtl {surface}\nKd 1 1 1\nd 1\nmap_Kd #{surface}" for surface in SURFACES
        )+"\n",encoding="ascii")
        materials(species,profile,textures,neutral)
        paths={s:f"{root}/{s}" for s in SURFACES}
        for role in ("base","stem","leaf"):
            variants={}
            for form in range(6):
                name=f"{role}_{form}"
                mesh=CrownMesh(name)
                if role=="leaf":
                    crown(mesh,profile,form,single=studies and form==0,overlap=studies and form==1)
                else:
                    stem(mesh,species,profile,form,role=="base")
                write_mesh(models,name,mesh)
                for facing,angle in FACING.items():
                    oriented=f"{name}_{facing}"
                    model=foliage_model(species,name,paths)
                    if angle:
                        model["transform"]={"origin":"corner","rotation":{"y":-angle}}
                    emit(models/f"{oriented}.json",model)
                    variants[f"facing={facing},form={form}"]={"model":f"{root}/{oriented}"}
            emit(assets/"blockstates"/f"{species}_{role}.json",{"variants":variants})
        if species == SABAL:
            for course,mesh in enumerate(sabal_retained_courses(profile)):
                name = f"retained_{course}"
                write_mesh(models,name,mesh)
                for facing,angle in FACING.items():
                    model = foliage_model(species,name,paths)
                    if angle:
                        model["transform"]={"origin":"corner","rotation":{"y":-angle}}
                    emit(models/f"{name}_{facing}.json",model)
        sapling(species,profile,assets/"textures/item"/f"{species}_sapling.png")
        emit(assets/"models/item"/f"{species}_sapling.json",{"parent":"minecraft:item/generated",
             "textures":{"layer0":f"britannia_mod:item/{species}_sapling"}})


if __name__=="__main__":
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("--output",type=Path,default=ASSETS)
    parser.add_argument("--neutral",action="store_true")
    parser.add_argument("--leaf-studies",action="store_true")
    args=parser.parse_args()
    generate(args.output,args.neutral,args.leaf_studies)
