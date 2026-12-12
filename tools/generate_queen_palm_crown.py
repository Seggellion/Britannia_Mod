"""Generate Queen Palm's mature crown with a staggered crest and descending arches."""
from argparse import ArgumentParser
from math import radians
from pathlib import Path

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, emit, foliage_model, write_mesh
from generate_palm_tier1_b2_assets import point
from generate_palm_tier1_b5_assets import frond
from generate_palm_tier1_b6_assets import MATERIALS, OUTER, PROFILES, QUEEN, REACH
from generate_palm_tier1_habit_assets import CrownMesh


# Two emerging rachises turn outward at different heights. The flatter tracks
# at their ends keep the crest leafy through the bend.
CREST = (
    (38, (0, .05, .15, .32, .61, .91, 1.17), (0, .65, 1.47, 2.38, 3.24, 3.39, 2.95)),
    (219, (0, .09, .23, .47, .75, .99, 1.16), (0, .53, 1.14, 1.72, 1.91, 1.82, 1.58)),
)


def blades(mesh, section):
    profile = PROFILES[QUEEN]
    if section == "core":
        origin = (.5, .016, .5)
        poses = tuple((i * 137.5, 0 if i < profile.upright else 1, .79 + (i % 3) * .06)
                      for i in range(profile.inner))
    else:
        origin = (.5, .016, 1.5)
        poses = OUTER[QUEEN]
        if section == "compact":
            poses = tuple((bearing + 7, age, .78 * scale) for bearing, age, scale in poses)
    for index, (bearing, age, scale) in enumerate(poses):
        heel = point(origin, radians(bearing), profile.radius * .40, .025 * (index % 3), 0)
        roll = (-1)**index * .11
        if age == 0:
            heading, reach, rise = CREST[index]
            frond(mesh, profile, heel, heading, age, scale, roll, curve=(reach, rise),
                  feather=(1.38, 1.00, .75, -.11))
            continue
        if age == 1:
            rise = (0, .25, .49, .57, .41, .04, -.65)
            feather = (1.56, 1.06, .97, -.63)
        else:
            rise = (0, .19, .35, .32, -.16, -.86, -1.51)
            feather = (1.58, 1.04, .97, -.82)
        frond(mesh, profile, heel, bearing, age, scale, roll, curve=(REACH[age], rise), feather=feather)


def generate(assets):
    directory = assets / "models/block/palms/tier1" / QUEEN
    directory.mkdir(parents=True, exist_ok=True)
    textures = {surface: f"{PREFIX}/{QUEEN}/{surface}" for surface in MATERIALS}
    for section in ("core", "wide", "compact"):
        name = f"adult_crown_{section}"
        mesh = CrownMesh(name)
        mesh.lines[1] = "mtllib mature_crown.mtl"
        blades(mesh, section)
        write_mesh(directory, name, mesh)
        for facing, angle in FACING.items():
            model = foliage_model(QUEEN, name, textures)
            if angle:
                model["transform"] = {"origin": "corner", "rotation": {"y": -angle}}
            emit(directory / f"{name}_{facing}.json", model)


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ASSETS)
    generate(parser.parse_args().output)
