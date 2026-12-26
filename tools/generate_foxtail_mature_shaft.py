"""Generate only the adult Foxtail's rounded courses and original surface art."""
from argparse import ArgumentParser
from math import cos, exp, pi, sin
from pathlib import Path
from random import Random
import re

from PIL import Image

from generate_palm_tier1_b1_assets import ASSETS, emit, foliage_model

SPECIES = "foxtail_palm"
SIDES = 16
SOURCE = Path("src/main/java/com/seggellion/britannia_mod/palm/FoxtailShaftBlock.java")


def surface(path, crownshaft):
    width, height = (128, 128 if crownshaft else 768)
    image = Image.new("RGB", (width, height))
    pixels = image.load()
    noise = Random(879)
    scars = []
    if not crownshaft:
        elevation = .72
        while elevation < 5.95:
            scars.append((elevation, noise.uniform(8, 23), noise.uniform(.010, .021), noise.uniform(0, 2*pi)))
            elevation += noise.uniform(.145, .25)
    for x in range(width):
        angle = x / width * 2*pi
        longitudinal = 16*cos(angle + 2.15) + 2*cos(2*angle+.4) + 1.15*sin(4*angle+.7) - 7
        for y in range(height):
            t = 1 - (y+.5) / height
            if crownshaft:
                # Powdery pale green sheath, with residual grey directly above the last scar.
                wax = 8*sin(pi*t)
                fade = max(0, 1-8*t)
                base = (111 + 28*fade + wax, 129 + 10*fade + wax, 91 + 39*fade + wax)
                relief = 2*sin(5*angle+t) + 1.1*sin(11*angle-2*t)
            else:
                elevation = t*6
                soil = max(0, 1-2*elevation)
                base = (144-21*soil, 143-18*soil, 133-16*soil)
                relief = sum(
                    -strength*exp(-((elevation-scar-.014*sin(2*angle+phase))/span)**2)
                    + strength*.28*exp(-((elevation-scar+.021-.014*sin(2*angle+phase))/.015)**2)
                    for scar, strength, span, phase in scars if abs(elevation-scar) < .10
                )
                relief += 1.5*sin(6*angle + elevation*2)
            shade = longitudinal + relief + noise.uniform(-3 if not crownshaft else -2, 3 if not crownshaft else 2)
            pixels[x, y] = tuple(max(0, min(255, round(channel+shade))) for channel in base)
    image.save(path)


def write_course(models, role, atlas_course, profile, *, species=SPECIES, bark_courses=6):
    name = f"adult_shaft_{role}"
    is_green = role == "crownshaft"
    material = "adult_crownshaft" if is_green else "adult_bark"
    lines = [f"o {name}", "mtllib adult_shaft.mtl", f"usemtl {material}"]
    n = 0

    def face(vertices, uvs, normals):
        nonlocal n
        lines.extend(f"v {x:.7f} {y:.7f} {z:.7f}" for x, y, z in vertices)
        lines.extend(f"vt {u:.7f} {v:.7f}" for u, v in uvs)
        lines.extend(f"vn {x:.7f} {y:.7f} {z:.7f}" for x, y, z in normals)
        lines.append("f " + " ".join(f"{i}/{i}/{i}" for i in range(n+1, n+5)))
        n += 4

    def radial(index):
        theta = index * 2*pi / SIDES
        return cos(theta), sin(theta)

    def node(index, y, radius):
        x, z = radial(index)
        return .5+radius*x, y, .5+radius*z

    def tex_y(y):
        return y if is_green else (atlas_course + y)/bark_courses

    for (bottom, r0), (top, r1) in zip(profile, profile[1:]):
        for i in range(SIDES):
            j = i+1
            normals = [(radial(k)[0], 0, radial(k)[1]) for k in (j, i, i, j)]
            u, v = i/SIDES, j/SIDES
            face([node(j,bottom,r0), node(i,bottom,r0), node(i,top,r1), node(j,top,r1)],
                 [(v,tex_y(bottom)), (u,tex_y(bottom)), (u,tex_y(top)), (v,tex_y(top))], normals)
    if is_green:
        height, radius = profile[-1]
        for i in range(0, SIDES, 2):
            face([(.5, height, .5)] + [node(k,height,radius) for k in (i+2,i+1,i)],
                 [(.5,.995)]*4, [(0,1,0)]*4)
    (models/f"{name}.obj").write_text("\n".join(lines)+"\n", encoding="ascii")
    tex = f"britannia_mod:block/palms/tier1/{species}/{material}"
    definition = foliage_model(species, name, {"upper": tex, material: tex})
    definition["shade_quads"] = False
    emit(models/f"{name}.json", definition)


def generate(root):
    models = root/"models/block/palms/tier1"/SPECIES
    textures = root/"textures/block/palms/tier1"/SPECIES
    models.mkdir(parents=True, exist_ok=True)
    textures.mkdir(parents=True, exist_ok=True)
    (models/"adult_shaft.mtl").write_text(
        "newmtl adult_bark\nKd 1 1 1\nd 1\nmap_Kd #adult_bark\n"
        "newmtl adult_crownshaft\nKd 1 1 1\nd 1\nmap_Kd #adult_crownshaft\n", encoding="ascii"
    )
    profiles = re.findall(r"^        ([A-Z_]+)\(([0-5]), ([\d., ]+)\)[,;]$", SOURCE.read_text(), re.M)
    if len(profiles) != 8:
        raise ValueError("Expected eight adult shaft course profiles")
    for role, course, points in profiles:
        numbers = [float(t) for t in points.split(", ")]
        write_course(models, role.lower(), int(course), list(zip(numbers[::2], numbers[1::2])))
    surface(textures/"adult_bark.png", False)
    surface(textures/"adult_crownshaft.png", True)


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ASSETS)
    generate(parser.parse_args().output)
