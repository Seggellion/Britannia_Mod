"""Produce the adult Bismarckia shaft only. The existing crown and young forms use their original assets."""
from argparse import ArgumentParser
from math import cos, exp, pi, sin
from pathlib import Path
from random import Random
import re

from PIL import Image

from generate_foxtail_mature_shaft import write_course
from generate_palm_tier1_b1_assets import ASSETS

SPECIES = "bismarckia_palm"
SOURCE = Path("src/main/java/com/seggellion/britannia_mod/palm/BismarckiaShaftBlock.java")
COURSES = 9


def surface(path):
    # A single unwrapped strip keeps each scar and fissure continuous through block joins.
    width, height = 128, 64 * COURSES
    image = Image.new("RGB", (width, height))
    pixels = image.load()
    rng = Random(841)
    scars = []
    elevation = .18
    while elevation < COURSES:
        scars.append((elevation, rng.uniform(12, 34), rng.uniform(.010, .027), rng.uniform(0, 2*pi)))
        elevation += rng.uniform(.16, .39)
    splits = [(rng.uniform(0, 2*pi), rng.uniform(.2, 8.7), rng.uniform(.22, .85),
               rng.uniform(9, 21), rng.uniform(0, 2*pi)) for _ in range(34)]
    for x in range(width):
        angle = (x+.5) * 2*pi / width
        rounding = 20*cos(angle+2.15) + 3*cos(2*angle+.4) - 6
        for y in range(height):
            h = (height-y-.5)/64
            wash = 3*sin(3*angle+h*.7) + 2*cos(9*angle-h*2.2) + 3*sin(h*3.1)
            relief = 0
            for center, strength, span, phase in scars:
                if abs(h-center) > .14:
                    continue
                offset = h-center-.019*sin(angle+phase)-.011*cos(3*angle-phase)
                worn = .73+.27*cos(2*angle+phase)
                relief += worn*strength*(-exp(-(offset/span)**2) + .43*exp(-((offset+.033)/.017)**2))
            for bearing, center, length, strength, phase in splits:
                if abs(h-center) > length:
                    continue
                shift = angle-bearing+.034*sin(h*7+phase)+.015*sin(h*19+phase)
                distance = (shift+pi) % (2*pi)-pi
                relief -= strength*exp(-(distance/.036)**2) * (1-((h-center)/length)**2)
            soil = max(0, 1-h/.65)
            light = rounding + wash + relief + rng.uniform(-4, 4) - 23*soil
            pixels[x,y] = tuple(round(channel+light) for channel in (144, 143, 136))
    image.save(path)


def generate(root):
    models = root/"models/block/palms/tier1"/SPECIES
    textures = root/"textures/block/palms/tier1"/SPECIES
    profiles = re.findall(r"^        ([A-Z_]+)\(([0-8]), ([\d., ]+)\)[,;]$", SOURCE.read_text(), re.M)
    if [int(index) for _, index, _ in profiles] != list(range(COURSES)):
        raise ValueError("Expected nine consecutive shaft courses")
    models.mkdir(parents=True, exist_ok=True)
    textures.mkdir(parents=True, exist_ok=True)
    (models/"adult_shaft.mtl").write_text("newmtl adult_bark\nKd 1 1 1\nd 1\nmap_Kd #adult_bark\n", encoding="ascii")
    for role, index, points in profiles:
        numbers = [float(t) for t in points.split(", ")]
        profile = list(zip(numbers[::2], numbers[1::2]))
        write_course(models, role.lower(), int(index), profile, species=SPECIES, bark_courses=COURSES)
    surface(textures/"adult_bark.png")


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ASSETS)
    generate(parser.parse_args().output)
