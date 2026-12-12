"""Build mature Foxtail plumes with tapered, radial leaflet ranks."""

from argparse import ArgumentParser
from dataclasses import dataclass
from math import cos, hypot, pi, radians, sin
from pathlib import Path

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, emit, foliage_model, write_mesh
from generate_palm_tier1_b2_assets import point, twig
from generate_palm_tier1_b4_assets import STEPS, interpolate
from generate_palm_tier1_b6_assets import FOX, MATERIALS, UV_LEFT
from generate_palm_tier1_habit_assets import CrownMesh


@dataclass(frozen=True)
class Plume:
    heading: float
    reach: float
    pinna_length: float
    radial_steps: tuple[float, ...]
    heights: tuple[float, ...]


UP = (0, .075, .20, .41, .67, .88, 1)
SHOULDER = (0, .14, .35, .59, .79, .94, 1)
LOW = (0, .20, .41, .66, .86, .98, 1)
UPPER = (
    Plume(32, 1.85, .64, UP, (0, .54, 1.20, 2.03, 2.61, 2.65, 2.37)),
    Plume(158, 2.02, .57, UP, (0, .53, 1.11, 1.73, 2.12, 2.13, 1.85)),
    Plume(274, 1.95, .53, UP, (0, .42, .98, 1.62, 1.97, 1.95, 1.69)),
)

# A side pair carries a high outward arch and a lower, longer descending plume.
# Vary the crest, falling section and direction around the trunk.
SIDES = {
    'north': (
        Plume(-32, 3.10, .64, SHOULDER, (0, .32, .74, 1.08, 1.10, .81, .31)),
        Plume(14, 2.43, .70, LOW, (0, .23, .42, .34, -.24, -1.16, -1.90)),
    ),
    'east': (
        Plume(-24, 3.16, .69, SHOULDER, (0, .39, .89, 1.24, 1.18, .78, .11)),
        Plume(21, 2.42, .74, LOW, (0, .16, .35, .36, -.23, -1.21, -2.05)),
    ),
    'south': (
        Plume(-36, 2.85, .61, SHOULDER, (0, .29, .72, 1.00, .88, .49, -.13)),
        Plume(24, 2.47, .65, LOW, (0, .20, .39, .23, -.47, -1.40, -2.16)),
    ),
    'west': (
        Plume(-29, 3.29, .68, SHOULDER, (0, .36, .81, 1.15, 1.08, .63, -.04)),
        Plume(16, 2.63, .71, LOW, (0, .15, .30, .31, -.28, -1.12, -1.88)),
    ),
}

STATIONS = 18
PINNA_RANKS = 5


def plume(mesh, crown, pose, *, direction_offset=0, scale=1):
    angle = radians(pose.heading + direction_offset)
    root = point(crown, angle, .081, 0, 0)

    def axis(t):
        return interpolate(pose.radial_steps, t) * pose.reach * scale, interpolate(pose.heights, t) * scale

    def rail(t):
        reach, rise = axis(t)
        return point(root, angle, reach, rise, 0)

    def blade_point(t, theta, distance, sag=0):
        r, h = axis(t)
        r0, h0 = axis(max(0, t-.025))
        r1, h1 = axis(min(1, t+.025))
        norm = hypot(r1-r0, h1-h0)
        # Rotate the leaflet planes with the local slope through the arch.
        perpendicular = distance * sin(theta)
        return point(root, angle, r - perpendicular*(h1-h0)/norm,
                     h + perpendicular*(r1-r0)/norm - sag, distance*cos(theta))

    mesh.lines.append("usemtl stalk")
    for start, end in zip(STEPS, STEPS[1:]):
        twig(mesh, rail(start), rail(end), .038*scale*(1-.81*start), .038*scale*(1-.89*end))

    for station in range(STATIONS):
        for rank in range(PINNA_RANKS):
            t = .17 + .80*(station+.16*rank+.10)/STATIONS
            envelope = sin(pi*(t-.12)/.88)**.60
            theta = 2*pi*rank/PINNA_RANKS + radians(16*sin(station*1.69+rank)+station*8)
            length = pose.pinna_length*scale*envelope*(1+.09*sin(rank*1.32+station*2.4))
            sweep = .045 + .055*envelope
            waist = t + sweep*.39
            half_width = .016*envelope
            points = (
                rail(t),
                blade_point(waist-half_width, theta, length*.39, .017*envelope),
                blade_point(t+sweep, theta, length, .095*envelope),
                blade_point(waist+half_width, theta, length*.39, .017*envelope),
            )
            mesh.lamina(points, UV_LEFT, matched_normals=True)


def generate(assets):
    folder = assets/"models/block/palms/tier1"/FOX
    folder.mkdir(parents=True, exist_ok=True)
    textures = {surface: f"{PREFIX}/{FOX}/{surface}" for surface in MATERIALS}
    core = CrownMesh("adult_crown_core")
    for i, pose in enumerate(UPPER):
        plume(core, (.5, .05+i*.03, .5), pose)
    write_mesh(folder, "adult_crown_core", core)
    for facing, angle in FACING.items():
        for section in ("core", "wide", "compact"):
            name = f"adult_crown_{section}_{facing}"
            if section == "core":
                mesh_name = "adult_crown_core"
            else:
                mesh_name = name
                mesh = CrownMesh(mesh_name)
                compact = section == "compact"
                for rank, pose in enumerate(SIDES[facing]):
                    plume(mesh, (.5, .025-.085*rank, 1.5), pose,
                          direction_offset=7 if compact else 0, scale=.81 if compact else 1)
                write_mesh(folder, mesh_name, mesh)
            model = foliage_model(FOX, mesh_name, textures)
            if angle:
                model["transform"] = {"origin": "corner", "rotation": {"y": -angle}}
            emit(folder/f"{name}.json", model)


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ASSETS)
    generate(parser.parse_args().output)
