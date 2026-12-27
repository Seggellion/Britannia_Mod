"""Generate the mature B1 Bismarckia and Spindle crowns at 64 px material density."""

import argparse
from math import cos, pi, radians, sin
from pathlib import Path
import random

from PIL import Image

from generate_bismarckia_whole_fans import mature_crown
from generate_coconut_crown_assets import Mesh, world_put
from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, emit, foliage_model, write_materials, write_mesh


# Bearing, petiole reach/rise, blade pitch, ray length, half span, droop and roll.
BISMARCKIA_UPPER = (
    (-21, .47, .92, 66, 2.04, 52, .24, -13),
    (111, .59, 1.01, 70, 1.92, 46, .21, 14),
    (231, .57, .84, 62, 2.12, 52, .31, 11),
    (167, .39, .79, 61, 1.76, 51, .18, -14),
)
BISMARCKIA_MIDDLE = (
    (4, 1.17, .58, 29, 2.42, 68, .35, 12),
    (73, 1.13, .60, 40, 2.20, 67, .28, -12),
    (148, 1.20, .65, 32, 2.39, 65, .29, 13),
    (217, 1.27, .53, 23, 2.28, 68, .32, -17),
    (288, 1.24, .67, 33, 2.34, 66, .31, -9),
    # Shorter petioles let these fans close the inner openings between the long leaves.
    (39, .76, .41, 18, 2.06, 70, .37, -13),
    (113, .83, .49, 25, 2.03, 69, .33, 10),
    (259, .79, .39, 13, 2.11, 70, .38, 14),
)
BISMARCKIA_LOWER = (
    (41, 1.24, .22, -23, 2.35, 64, .62, 12),
    (124, 1.34, .18, -27, 2.22, 63, .70, -7),
    (199, 1.25, .27, -29, 2.20, 65, .57, -15),
    (309, 1.20, .31, -21, 2.36, 68, .75, 8),
    # Alternate the long outward leaves with closer blades whose tips fall below them.
    (82, .92, .17, -36, 2.30, 68, .63, 12),
    (166, .99, .19, -39, 2.21, 66, .63, -14),
    (253, .96, .16, -35, 2.29, 69, .61, -16),
)
BISMARCKIA = BISMARCKIA_UPPER + BISMARCKIA_MIDDLE + BISMARCKIA_LOWER
# Distal pitch rise, roll adjustment, fold depth change and bend asymmetry.
# Positive and negative rolls alternate as the old fans wrap around the trunk.
BISMARCKIA_POSES = (
    (.14, -12, .06, 0), (.64, 23, .18, 0), (.36, -22, .08, 0), (-.12, 16, -.06, 0),
    (.23, 22, .16, 0), (-.36, -19, -.06, 0), (.41, 24, .21, 0), (.26, -25, .13, 0),
    (-.29, 30, .08, 0), (.12, -22, .14, 0), (-.14, 25, -.04, 0), (.33, -18, .20, 0),
    (.16, 29, .15, -.65), (-.14, -32, .24, .77), (.30, -23, .30, -.71), (-.18, 31, .18, .70),
    (-.21, 30, -.09, .82), (.14, 27, .28, -.72), (.06, -29, .07, .72),
)

# Bearing, horizontal reach, leaflet reach and heights along the arch.
SPINDLE = (
    (38, 2.31, .70, (0, .68, 1.34, 1.96, 2.36, 2.50, 2.35)),
    (218, 2.42, .69, (0, .59, 1.23, 1.79, 2.18, 2.12, 1.86)),
    (67, 3.37, .74, (0, .48, .96, 1.30, 1.24, .87, .45)),
    (127, 3.33, .75, (0, .34, .67, .96, .87, .49, -.15)),
    (227, 3.56, .82, (0, .39, .81, 1.03, .75, -.02, -.87)),
    (314, 3.27, .75, (0, .53, 1.02, 1.35, 1.32, 1.03, .64)),
    (98, 2.99, .71, (0, .27, .45, .36, -.06, -.91, -1.65)),
    (187, 2.54, .77, (0, .26, .49, .43, .01, -.91, -1.72)),
)
ARCH = (0, .15, .31, .49, .68, .87, 1)


class CrownMesh(Mesh):
    """The B1 crown material is mapped in the leaf's own proximal-to-distal frame."""

    def __init__(self, name):
        super().__init__(name)
        self.lines = [f"o {name}", "mtllib mature_crown.mtl"]
        self.landmarks = []

    def lamina(self, points, uv, *, matched_normals=False, dry=False):
        # The material places its proximal end on the bottom raster rows.
        # OBJ V increases upward, and NeoForge maps the atlas row as 1 - V.
        uv = tuple((u, 1 - image_v) for u, image_v in uv)
        self.lines.append("usemtl dry_top" if dry else "usemtl upper")
        self.face(points, "leaf_top", coordinates=uv)
        self.lines.append("usemtl dry_back" if dry else "usemtl underside")
        if matched_normals and len(points) == 4:
            # Both sides must take their normal from the same three vertices.
            # A full reverse uses the other triangle of a twisted quad.
            self.face(points[2::-1] + points[3:], "leaf_bottom", coordinates=uv[2::-1] + uv[3:])
            return
        self.face(points[::-1], "leaf_bottom", coordinates=uv[::-1])


def palm_frame(bearing, span):
    place = world_put(radians(bearing))

    def put(radius, height, across):
        return place(radius * span, height, across * span)

    return put


def fan_leaf(mesh, rank, index, span):
    bearing, joint_r, joint_y, pitch, length, half_span, curl, roll = rank
    put = palm_frame(bearing, span)
    tilt, twist = radians(pitch), radians(roll)
    slope = sin(tilt)
    lift = index < len(BISMARCKIA_UPPER)
    lower = index >= len(BISMARCKIA_UPPER) + len(BISMARCKIA_MIDDLE)
    half_span = radians(half_span)
    root_y = -.025 if lower else .05
    blade_spread = 1.0 if lift else (1.40 if lower else 1.34)
    costa_fraction = .44
    rise, roll_adjustment, fold_change, bend_asymmetry = BISMARCKIA_POSES[index]
    roll_change = sin(radians(roll + roll_adjustment)) - sin(twist)

    def free_length(fraction):
        return max(0.0, fraction - costa_fraction) / (1 - costa_fraction)

    def blade_height(theta, distance, ridge):
        lateral = sin(theta) * distance
        axial = cos(theta) * distance
        fraction = distance / length
        # The costa and each radial segment originate in the same physical joint.
        # A tapered V and descending segment ends give the underside real depth.
        y = joint_y + axial * slope + abs(lateral) * (.22 if lift else .15)
        y += lateral * sin(twist) + ridge - curl * fraction ** 2
        return y - 1.08 * free_length(fraction) ** 2 if lower else y

    def pose_delta(theta, distance):
        lateral = sin(theta) * distance
        free = free_length(distance / length)
        # Keep the growing point and costa fixed. The two sides of a folded
        # blade can face different directions within the same plan outline.
        roll_fade = min(1, 1.6 * free)
        delta = rise * cos(theta) * free + (lateral * roll_change + abs(lateral) * fold_change) * roll_fade
        if lower:
            # Bend one side sooner than the other across the fan's free rays.
            bend = 2 + bend_asymmetry * sin(theta * 1.5)
            delta += 1.08 * (free ** 2 - free ** bend)
        return delta

    segments = 13 if lift else 15
    step = 2 * half_span / segments
    joined = .62 if lift else .69
    rays = []
    for i in range(segments):
        theta = -half_span + (i + .5) * step
        ray = length * (.83 + .17 * cos(theta)) * (1 - .022 * ((i + index) % 4))
        rays.append((theta, ray))

    tip_correction = 0.0
    if lower:
        # Preserve the deepest hanging tip of each existing lower fan. Share
        # the adjustment across its free blade, fading out at the costa.
        old_floor = min(blade_height(theta, ray, .024) for theta, ray in rays)
        tip_correction = max((old_floor - blade_height(theta, ray, .024) - pose_delta(theta, ray))
                             / free_length(ray / length) ** 2 for theta, ray in rays)

    def blade(theta, distance, ridge):
        lateral = sin(theta) * distance
        axial = cos(theta) * distance
        y = blade_height(theta, distance, ridge) + pose_delta(theta, distance)
        y += tip_correction * free_length(distance / length) ** 2
        return put(joint_r + axial * cos(tilt) * blade_spread, y, lateral * cos(twist) * blade_spread)

    root = blade(0, 0, 0)
    root_r = .12 + .035 * (index % 3)
    petiole = put(root_r, root_y, 0)
    mesh.lines.append("usemtl stalk")
    first_rise = (.62 * joint_y if pitch > 0 else joint_y + .11)
    costa_r = length * costa_fraction * cos(tilt) * blade_spread
    costa_y = joint_y + length * costa_fraction * slope - curl * costa_fraction ** 2
    mesh.tube([(root_r, root_y, .075), (joint_r * .55, first_rise, .054),
               (joint_r, joint_y, .040), (joint_r + costa_r, costa_y, .016)], put)

    # Long radial facets meet at their proximal point. Sharing the two-ray foot
    # keeps the central area joined while each free segment still has its own rim.
    central_tip = None
    for i, (theta, ray) in enumerate(rays):
        lo = theta - step / 2
        hi = theta + step / 2
        shoulder = length * (.83 + .17 * cos(theta)) * joined
        # The UV points keep the proximal end on the costa. The lower
        # pleats have separate planes along the rib so each face can catch light.
        left = blade(lo, shoulder, -.038)
        right = blade(hi, shoulder, -.038)
        tip = blade(theta, ray, .024)
        if i == segments // 2:
            central_tip = tip
        uv = ((.5, .96), (.91, .40), (.5, .035), (.09, .40))
        if lower:
            mesh.lamina([root, right, tip], uv[:3])
            mesh.lamina([root, tip, left], (uv[0], uv[2], uv[3]))
        else:
            mesh.lamina([root, right, tip, left], uv, matched_normals=True)

    mesh.landmarks.append((petiole, root, root, central_tip))


def bismarckia_mesh(name, spread):
    return mature_crown(CrownMesh, name, spread)


def arch_height(t, heights):
    for i, end in enumerate(ARCH[1:], 1):
        if t <= end:
            start = ARCH[i - 1]
            part = (t - start) / (end - start)
            return heights[i - 1] + part * (heights[i] - heights[i - 1])
    return heights[-1]


def spindle_frond(mesh, rank, index, spread):
    bearing, reach, breadth, heights = rank
    put = palm_frame(bearing, spread)
    root = .08 + .025 * (index % 3)
    bow = .10 if index % 2 else -.11

    def center(t):
        return root + reach * t, arch_height(t, heights)

    # Put the stalk tube and leaflet attachments in the same curved frame.
    def curved(radius, y, across):
        t = max(0, (radius - root)/reach)
        return put(radius, y - .03, across + bow * t * t)

    mesh.lines.append("usemtl stalk")
    widths = (.043, .037, .031, .027, .019, .012, .005)
    mesh.tube([(*center(t), w) for t, w in zip(ARCH, widths)], curved)
    for n in range(15):
        for side in (-1, 1):
            t = .15 + .056 * n + .006 * sin(n * 2.37 + index + side)
            r, y = center(t)
            width = breadth * sin(pi * (.10 + .88 * t)) ** .80
            roll = .48 + .15 * ((n + side + index) % 4) + .16 * t
            root_width, outer_join = .075, .105
            if index == 7:
                # Older pinnae keep a leafy surface through the bend without moving the rib.
                through_bend = sin(pi * min(1, max(0, (t - .17) / .83)))
                width *= 1 + through_bend * (.24 if side == 1 else .15)
                roll += .15 * through_bend
                root_width += .025 * through_bend
                outer_join += .035 * through_bend
            tip_reach = width * (.95 if side == 1 else 1.02)
            descent = width * roll
            sweep = .13 + .35 * t
            next_y = center(min(1, t + sweep / reach))[1]
            tip_y = y + .48 * (next_y - y) - descent
            points = [curved(r-root_width, y, 0), curved(r+sweep*.48, y+(tip_y-y)*.38, side*tip_reach*.72),
                      curved(r+sweep, tip_y, side*tip_reach), curved(r+outer_join, y-.024, 0)]
            # Winding follows the actual upper surface on either side of the rachis.
            if side < 0:
                points.reverse()
                uv = ((.86, .96), (.50, .035), (.09, .40), (.14, .96))
            else:
                uv = ((.14, .96), (.09, .40), (.50, .035), (.86, .96))
            mesh.lamina(points, uv)
    mesh.landmarks.append(tuple(curved(*center(t), 0) for t in ARCH))


def spindle_mesh(name, spread):
    mesh = CrownMesh(name)
    for index, rank in enumerate(SPINDLE):
        if spread < 1:
            bearing, reach, width, heights = rank
            if index == 4:
                # A longer oblique shoulder offsets the compact crown's tighter spread.
                bearing += 7
                reach += .50
            rank = (bearing + (7 if index % 2 else -11), reach, width,
                    tuple(y * (.92 if index < 2 else 1.04) for y in heights))
        spindle_frond(mesh, rank, index, spread)
    return mesh


def material(species, upper, flat, diagnostic=False):
    if flat:
        return Image.new("RGBA", (64, 64), (205, 205, 205, 255))
    fan = species == "bismarckia_palm"
    base = ((155, 179, 182) if upper else (144, 169, 170)) if fan else (
        (65, 108, 54) if upper else (83, 119, 69))
    img = Image.new("RGBA", (64, 64))
    rng = random.Random(1169 if fan else 2851)
    for y in range(64):
        for x in range(64):
            if diagnostic and fan:
                rgb = ((245, 196, 34) if y >= 47 else (214, 82, 180) if y <= 17
                       else (76, 191, 211) if upper else (92, 155, 220))
                img.putpixel((x, y), (*rgb, 255))
                continue
            # A lighter central rib, shallow pleat and older-looking free ends.
            # Grain remains local to a segment without placing an opposing rib.
            center = abs(x - 31.5)
            ridge = max(0., 13 - center * 3.3)
            delta = (5 if x < 32 else -7) + ridge + rng.randrange(-4, 5)
            delta -= 8 * min(1, y / 63) if fan else 7 * (1 - y / 63)
            px = [min(255, max(0, int(channel + delta))) for channel in base]
            img.putpixel((x, y), (*px, 255))
    return img


def retained_material(upper):
    image = Image.new("RGBA", (64, 64))
    rng = random.Random(1487)
    for y in range(64):
        for x in range(64):
            straw = 1 - y / 63
            streak = 8 * sin(x * .31) + 4 * sin(x * 1.23 + y * .03)
            wear = streak + rng.uniform(-5, 5) + (8 if x < 32 else -7)
            tone = (126, 104, 76) if upper else (90, 70, 51)
            pixels = tuple(round(c + wear + straw * k) for c, k in zip(tone, (31, 27, 16)))
            image.putpixel((x, y), (*pixels, 255))
    return image


def generate(assets=ASSETS, flat=False, diagnostic=False, *, bismarckia_only=False):
    for species, make, narrow in (("bismarckia_palm", bismarckia_mesh, .82), ("spindle_palm", spindle_mesh, .87)):
        if bismarckia_only and species != "bismarckia_palm":
            continue
        models = assets / "models/block/palms/tier1" / species
        textures = assets / "textures/block/palms/tier1" / species
        models.mkdir(parents=True, exist_ok=True)
        textures.mkdir(parents=True, exist_ok=True)
        paths = {}
        for side in ("upper", "underside"):
            material(species, side == "upper", flat, diagnostic).save(textures / f"mature_{side}.png")
            paths[side] = f"{PREFIX}/{species}/mature_{side}"
        paths["stalk"] = paths["upper"] if flat else f"{PREFIX}/{species}/shaft"
        write_materials(models, "mature_crown")
        if species == "bismarckia_palm":
            with (models / "mature_crown.mtl").open("a", encoding="ascii") as materials:
                for side in ("dry_top", "dry_back"):
                    image = material(species, True, flat, diagnostic) if flat or diagnostic else retained_material(side == "dry_top")
                    image.save(textures / f"mature_{side}.png")
                    paths[side] = f"{PREFIX}/{species}/mature_{side}"
                    materials.write(f"newmtl {side}\nKd 1 1 1\nd 1\nmap_Kd #{side}\n")
        for shape, spread in (("wide", 1), ("compact", narrow)):
            name = f"mature_{shape}"
            mesh = make(name, spread)
            if diagnostic and species == "bismarckia_palm":
                mesh = CrownMesh(name)
                fan_leaf(mesh, BISMARCKIA[2], 2, spread)
            write_mesh(models, name, mesh)
            for facing, angle in FACING.items():
                model = foliage_model(species, name, paths)
                if angle:
                    # The OBJ loader supplies the half-block pivot itself.
                    model["transform"] = {"origin": "corner", "rotation": {"y": -angle}}
                emit(models / f"{name}_{facing}.json", model)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ASSETS)
    parser.add_argument("--flat", action="store_true")
    parser.add_argument("--diagnostic", action="store_true")
    parser.add_argument("--bismarckia-only", action="store_true")
    args = parser.parse_args()
    generate(args.output, args.flat, args.diagnostic, bismarckia_only=args.bismarckia_only)
