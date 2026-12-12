"""Generate the adult Spindle Palm using the selection curves and existing eight-frond mesh."""
from math import cos, exp, pi, sin
from pathlib import Path
from random import Random
import re

from PIL import Image

from generate_palm_tier1_b1_assets import ASSETS, PREFIX, emit, foliage_model, write_mesh
from generate_palm_tier1_habit_assets import spindle_mesh

SPECIES = "spindle_palm"
SIDES = 16
PROFILE_SOURCE = Path(__file__).resolve().parents[1] / "src/main/java/com/seggellion/britannia_mod/palm/SpindleShaftBlock.java"


def read_profile(source, key):
    series = re.search(rf"double\[\] {key} = \{{([^}}]+)}}", source).group(1)
    values = [float(value) for value in series.split(",")]
    return list(zip(values[::2], values[1::2]))


def sample(profile, t):
    for (y0, r0), (y1, r1) in zip(profile, profile[1:]):
        if t <= y1:
            fraction = (t - y0) / (y1 - y0)
            smooth = fraction * fraction * (3 - 2 * fraction)
            return r0 + (r1 - r0) * smooth
    return profile[-1][1]


def surface(path, green):
    height = 128 if green else 768
    image = Image.new("RGB", (128, height))
    pixels = image.load()
    rng = Random(80721)
    scars = [(i/32+rng.uniform(-.007,.007), rng.uniform(6,14), rng.uniform(.0018,.0030),
              rng.uniform(0,2*pi)) for i in range(1,32)]
    for y in range(height):
        t = 1 - (y+.5)/height
        nearby = [scar for scar in scars if abs(t-scar[0])<.016]
        for x in range(128):
            angle = 2*pi*x/128
            around = 10*cos(angle+2.17) + 2*cos(2*angle-.5)
            if green:
                fade = max(0,1-9*t)
                base = (106+28*fade, 137-7*fade, 91+31*fade)
                relief = 4*sin(pi*t) + 2*sin(5*angle-t)
            else:
                soil = max(0,1-11*t)
                base = (135-9*soil, 130-8*soil, 122-7*soil)
                relief = 0
                for mark, contrast, width, phase in nearby:
                    bend = mark + .0015*sin(2*angle+phase)
                    relief -= contrast*exp(-((t-bend)/width)**2)
                    relief += contrast*.26*exp(-((t-bend-.003)/.0025)**2)
            shade = around + relief + rng.uniform(-2,2)
            pixels[x, y] = tuple(round(channel+shade) for channel in base)
    image.save(path)


def write_course(models, name, count, course, curve):
    green = name == "green"
    material = "adult_green" if green else "adult_ringed_bark"
    filename = "adult_shaft_"+name
    lines = [f"o {filename}", "mtllib adult_shaft.mtl", f"usemtl {material}"]
    offset = 0

    def add_face(points, uv, normals):
        nonlocal offset
        lines.extend(f"v {x:.7f} {y:.7f} {z:.7f}" for x,y,z in points)
        lines.extend(f"vt {u:.7f} {v:.7f}" for u,v in uv)
        lines.extend(f"vn {x:.7f} {y:.7f} {z:.7f}" for x,y,z in normals)
        lines.append("f " + " ".join(f"{i}/{i}/{i}" for i in range(offset+1,offset+5)))
        offset += 4

    def radial(index):
        angle = index * 2*pi/SIDES
        return cos(angle), sin(angle)

    def height(y):
        return y if green else (course+y)/count

    def node(index, y):
        x,z = radial(index)
        r = sample(curve,height(y))
        return .5+r*x, y, .5+r*z

    rings = (0,.25,.55,.80,1) if green or course==0 else (0,1/3,2/3,1)
    for bottom, top in zip(rings,rings[1:]):
        for i in range(SIDES):
            j = i+1
            u,v = i/SIDES,j/SIDES
            normals = [(radial(k)[0],0,radial(k)[1]) for k in (j,i,i,j)]
            add_face([node(j,bottom),node(i,bottom),node(i,top),node(j,top)],
                     [(v,height(bottom)),(u,height(bottom)),(u,height(top)),(v,height(top))],normals)
    if green:
        for i in range(0,SIDES,2):
            add_face([(.5,1,.5)] + [node(k,1) for k in (i+2,i+1,i)],[(.5,.995)]*4,[(0,1,0)]*4)

    (models/f"{filename}.obj").write_text("\n".join(lines)+"\n",encoding="ascii")
    texture = f"{PREFIX}/{SPECIES}/{material}"
    model = foliage_model(SPECIES,filename,{"upper":texture,material:texture})
    model["shade_quads"] = False
    emit(models/f"{filename}.json",model)


def generate():
    models = ASSETS/"models/block/palms/tier1"/SPECIES
    textures = ASSETS/"textures/block/palms/tier1"/SPECIES
    source = PROFILE_SOURCE.read_text(encoding="utf-8")
    bark,green = (read_profile(source,part) for part in ("BARK","GREEN"))
    assert bark[-1][1] == green[0][1]
    (models/"adult_shaft.mtl").write_text(
        "newmtl adult_ringed_bark\nKd 1 1 1\nd 1\nmap_Kd #adult_ringed_bark\n"
        "newmtl adult_green\nKd 1 1 1\nd 1\nmap_Kd #adult_green\n",encoding="ascii")
    for count in range(5,8):
        for course in range(count):
            write_course(models,f"{count}_{course}",count,course,bark)
    write_course(models,"green",1,0,green)
    surface(textures/"adult_ringed_bark.png",False)
    surface(textures/"adult_green.png",True)
    for name,spread in (("mature_wide",1),("mature_compact",.87)):
        write_mesh(models,name,spindle_mesh(name,spread))


if __name__ == "__main__":
    generate()
