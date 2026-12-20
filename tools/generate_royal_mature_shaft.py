"""Generate the adult Royal Palm's continuous rounded stem and crownshaft."""

from argparse import ArgumentParser
from math import cos, exp, pi, sin
from pathlib import Path
from random import Random
import re

from PIL import Image
from generate_palm_tier1_b1_assets import ASSETS, emit, foliage_model

SPECIES = "royal_palm"
SIDES = 16
SOURCE = Path("src/main/java/com/seggellion/britannia_mod/palm/RoyalShaftBlock.java")


def read_profiles():
    source = SOURCE.read_text(encoding="utf-8")
    result = {}
    for name in ("BARK", "SWOLLEN_BARK", "GREEN"):
        text = re.search(r"double\[\] " + name + r" = \{([^}]+)\}", source)[1]
        values = [float(value) for value in text.split(",")]
        result[name] = list(zip(values[::2], values[1::2]))
    return result


def sample(points, time):
    for (low, a), (high, b) in zip(points, points[1:]):
        if low <= time <= high:
            t = (time - low) / (high - low)
            eased = t * t * (3 - 2 * t)
            return a + (b - a) * eased
    return points[-1][1]


def surface(path, green):
    width, height = 128, 128 if green else 1024
    image = Image.new("RGB", (width, height))
    pixels = image.load()
    rng = Random(1948)
    scars = []
    if not green:
        location = .43
        while location < 7.85:
            scars.append((location, rng.uniform(11, 27), rng.uniform(.010, .019), rng.uniform(0, 2*pi)))
            location += rng.uniform(.115, .19)
    for x in range(width):
        angle = 2*pi*x/width
        shade = 14*cos(angle+2.15) + 1.8*cos(2*angle + .7) - 3
        for y in range(height):
            t=1-(y+.5)/height
            if green:
                wax=8*sin(pi*t)
                transition=max(0,1-11*t)
                base=(105+wax+18*transition, 137+wax+5*transition, 74+wax+15*transition)
                relief=2.5*sin(5*angle+.4*t)+1.3*cos(9*angle-2*t)
            else:
                elevation=t*8
                soil=max(0,1-elevation*1.45)
                base=(167-34*soil,164-29*soil,157-26*soil)
                relief=sum(-strength*exp(-((elevation-mark-.007*sin(2*angle+phase))/span)**2)
                           +9*exp(-((elevation-mark+.022-.007*sin(2*angle+phase))/.012)**2)
                           for mark,strength,span,phase in scars if abs(elevation-mark)<.08)
                relief += 2*sin(11*angle+elevation*2.3)+1.7*cos(7*angle-elevation*4.8)
            grain = rng.uniform(-4,4) if not green else rng.uniform(-1.5,1.5)
            pixels[x,y]=tuple(max(0,min(255,round(v+shade+relief+grain))) for v in base)
    image.save(path)


def write_course(models, bark_courses, course, swollen, points):
    green = bark_courses == 0
    role = "green" if green else f"{bark_courses}_{'swollen' if swollen else 'regular'}_{course}"
    name = f"adult_shaft_{role}"
    material = "adult_crownshaft" if green else "adult_bark"
    lines = [f"o {name}", "mtllib adult_shaft.mtl", f"usemtl {material}"]
    n = 0

    def face(vertices, coordinates, normals):
        nonlocal n
        lines.extend(f"v {x:.7f} {y:.7f} {z:.7f}" for x,y,z in vertices)
        lines.extend(f"vt {u:.7f} {v:.7f}" for u,v in coordinates)
        lines.extend(f"vn {x:.7f} {y:.7f} {z:.7f}" for x,y,z in normals)
        lines.append("f " + " ".join(f"{i}/{i}/{i}" for i in range(n+1,n+5)))
        n += 4

    def radial(i):
        heading=i*2*pi/SIDES
        return cos(heading),sin(heading)
    def radius(y):
        return sample(points,y if green else (course+y)/bark_courses)
    def node(i,y):
        x,z=radial(i)
        r=radius(y)
        return .5+r*x,y,.5+r*z
    def uv_y(y):
        return y if green else (course+y)/bark_courses

    # Four regular rings per course and the actual taper stations give coincident
    # boundary faces and continuous atlas coordinates between independent blocks.
    heights={0,.25,.5,.75,1}
    for time,_ in points:
        y=time if green else time*bark_courses-course
        if 0<y<1:
            heights.add(y)
    rings=sorted(heights)
    for low,high in zip(rings,rings[1:]):
        for i in range(SIDES):
            j=i+1
            normals=[(radial(k)[0],0,radial(k)[1]) for k in (j,i,i,j)]
            face([node(j,low),node(i,low),node(i,high),node(j,high)],
                 [(j/SIDES,uv_y(low)),(i/SIDES,uv_y(low)),(i/SIDES,uv_y(high)),(j/SIDES,uv_y(high))],normals)
    if green:
        for i in range(0,SIDES,2):
            face([(.5,1,.5),node(i+2,1),node(i+1,1),node(i,1)],[(.5,.995)]*4,[(0,1,0)]*4)
    (models/f"{name}.obj").write_text("\n".join(lines)+"\n",encoding="ascii")
    texture=f"britannia_mod:block/palms/tier1/{SPECIES}/{material}"
    model=foliage_model(SPECIES,name,{"upper":texture,material:texture})
    model["shade_quads"]=False
    emit(models/f"{name}.json",model)


def generate(root):
    models=root/"models/block/palms/tier1"/SPECIES
    textures=root/"textures/block/palms/tier1"/SPECIES
    (models/"adult_shaft.mtl").write_text(
        "newmtl adult_bark\nKd 1 1 1\nd 1\nmap_Kd #adult_bark\n"
        "newmtl adult_crownshaft\nKd 1 1 1\nd 1\nmap_Kd #adult_crownshaft\n",encoding="ascii")
    profiles=read_profiles()
    for count in (7,8):
        for swollen in (False,True):
            for course in range(count):
                write_course(models,count,course,swollen,profiles["SWOLLEN_BARK" if swollen else "BARK"])
    write_course(models,0,0,False,profiles["GREEN"])
    surface(textures/"adult_bark.png",False)
    surface(textures/"adult_crownshaft.png",True)


if __name__=="__main__":
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("--output",type=Path,default=ASSETS)
    generate(parser.parse_args().output)
