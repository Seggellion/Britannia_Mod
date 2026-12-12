"""Generate the six reposed inner fronds of the adult Queen Sago crown."""

from argparse import ArgumentParser
from math import radians
from pathlib import Path

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, emit, foliage_model, write_mesh
from generate_palm_tier1_b2_assets import point
from generate_palm_tier1_b5_assets import frond
from generate_palm_tier1_b6_assets import MATERIALS, PROFILES, SAGO
from generate_palm_tier1_habit_assets import CrownMesh


# Each pose has its own bearing, roll, horizontal run and rise. Changes in
# pitch are carried by the whole leafy blade from the petiole to the tip.
INNER = (
    (-7, .12, (0, .04, .12, .27, .48, .76, 1.03), (0, .43, .98, 1.50, 1.84, 1.94, 1.76)),
    (145, -.17, (0, .05, .17, .35, .59, .88, 1.12), (0, .38, .91, 1.46, 1.73, 1.74, 1.46)),
    (310, .16, (0, .045, .20, .38, .61, .83, 1.10), (0, .43, 1.01, 1.52, 1.89, 2.00, 1.84)),
    (66, -.13, (0, .11, .27, .49, .69, .86, .96), (0, .25, .56, .88, 1.12, 1.07, .74)),
    (194, .10, (0, .11, .28, .51, .72, .88, .96), (0, .29, .62, .91, 1.07, .98, .60)),
    (318, -.18, (0, .12, .29, .50, .69, .85, .95), (0, .24, .55, .81, .94, .82, .49)),
)


def generate(assets):
    directory = assets / "models/block/palms/tier1" / SAGO
    directory.mkdir(parents=True, exist_ok=True)
    name = "mature_crown"
    mesh = CrownMesh(name)
    profile = PROFILES[SAGO]
    for index, (bearing, roll, run, rise) in enumerate(INNER):
        # The original form-2 hub remains at the same point. Keep each frond
        # heel on its original part of the rim as its outward direction changes.
        heel = point((.5, .016, .5), radians(index * 137.5), profile.radius * .40, .025 * (index % 3), 0)
        age = int(index >= profile.upright)
        scale = .79 + (index % 3) * .06
        frond(mesh, profile, heel, bearing, age, scale, roll,
              curve=(run, rise), feather=(1.66 + .10 * age, 1.06, .52, -.045))
    write_mesh(directory, name, mesh)
    textures = {surface: f"{PREFIX}/{SAGO}/{surface}" for surface in MATERIALS}
    for direction, angle in FACING.items():
        model = foliage_model(SAGO, name, textures)
        if angle:
            model["transform"] = {"origin": "corner", "rotation": {"y": -angle}}
        emit(directory / f"{name}_{direction}.json", model)


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ASSETS)
    generate(parser.parse_args().output)
