"""Build mature Foxtail plumes with tapered, radial leaflet ranks."""

from argparse import ArgumentParser
from dataclasses import dataclass
from math import cos, exp, hypot, pi, radians, sin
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


UP = (0, .069, .19, .37, .60, .85, 1)
SHOULDER = (0, .14, .35, .59, .79, .94, 1)
LOW = (0, .19, .39, .64, .85, .97, 1)
UPPER = (
    Plume(38, 2.64, .64, UP, (0, .54, 1.20, 2.05, 2.60, 2.58, 2.07)),
    Plume(158, 2.02, .57, UP, (0, .53, 1.11, 1.73, 2.12, 2.13, 1.85)),
    Plume(274, 1.95, .53, UP, (0, .42, .98, 1.62, 1.97, 1.95, 1.69)),
)

# A side pair carries a high outward arch and a lower, longer descending plume.
# Vary the crest, falling section and direction around the trunk.
SIDES = {
    'north': (
        Plume(-32, 3.47, .64, SHOULDER, (0, .32, .74, 1.08, 1.10, .81, .31)),
        Plume(14, 2.88, .70, LOW, (0, .21, .37, .14, -.73, -1.88, -2.69)),
    ),
    'east': (
        Plume(-24, 3.52, .69, SHOULDER, (0, .39, .89, 1.24, 1.18, .78, .11)),
        Plume(21, 2.84, .74, LOW, (0, .17, .34, .16, -.71, -1.92, -2.81)),
    ),
    'south': (
        Plume(-36, 3.18, .61, SHOULDER, (0, .29, .72, 1.00, .88, .49, -.13)),
        Plume(24, 2.90, .65, LOW, (0, .17, .36, .03, -.91, -2.08, -2.97)),
    ),
    'west': (
        Plume(-29, 3.67, .68, SHOULDER, (0, .36, .81, 1.15, 1.08, .63, -.04)),
        Plume(16, 3.03, .71, LOW, (0, .15, .27, .18, -.66, -1.82, -2.79)),
    ),
}

STATIONS = 18
PINNA_RANKS = 5
STAGGER = (.08, .59, .24, .76, .41)


def plume(mesh, crown, pose, *, direction_offset=0, scale=1, descending=False):
    angle = radians(pose.heading + direction_offset)
    root = point(crown, angle, .081, 0, 0)

    def axis(t):
        return interpolate(pose.radial_steps, t) * pose.reach * scale, interpolate(pose.heights, t) * scale

    def rail(t):
        reach, rise = axis(t)
        return point(root, angle, reach, rise, 0)

    def blade_point(t, theta, distance, sag=0):
        t = min(t, 1)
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
            t = .17 + .80*(station+STAGGER[rank])/STATIONS
            envelope = sin(pi*(t-.12)/.88)**.60
            theta = 2*pi*rank/PINNA_RANKS + radians(20*sin(station*1.59+rank)+station*14)
            length = pose.pinna_length*scale*envelope*(1+.09*sin(rank*1.32+station*2.4))
            # The long side of the bend carries overlapping pinnae before the
            # taper. Vary axial sweep by rank so adjacent leaflets do not align.
            length *= 1 + (.30 if descending else .12)*exp(-((t-.64)/.24)**2)
            sweep = .049 + (.062 + .018*sin(rank*1.62+station*.83))*envelope
            waist = t + sweep*.39
            half_width = (.020 if descending else .017)*envelope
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
                          direction_offset=7 if compact else 0, scale=.84 if compact else 1,
                          descending=rank==1)
                write_mesh(folder, mesh_name, mesh)
            model = foliage_model(FOX, mesh_name, textures)
            if angle:
                model["transform"] = {"origin": "corner", "rotation": {"y": -angle}}
            emit(folder/f"{name}.json", model)


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ASSETS)
    generate(parser.parse_args().output)
