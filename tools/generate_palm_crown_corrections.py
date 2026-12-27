"""Generate the revised fruit, Sabal leaf geometry, and repaired food sprite."""

import argparse
from collections import deque
import json
import math
import random

from PIL import Image, ImageFilter

from generate_coconut_crown_assets import Mesh
from generate_palm_grove_assets import ASSETS, FACINGS, MODELS, TEXTURES, blockstate, part


ART = MODELS / "crown_corrections"
RADIUS = 3 / 16


def write_model(name, mesh, surface):
    obj = "\n".join(mesh.lines).replace("coconut_crown.mtl", "crown_corrections.mtl")
    (ART / f"{name}.obj").write_text(obj + "\n", encoding="ascii")
    model = model_binding(name, surface)
    (ART / f"{name}.json").write_text(json.dumps(model, indent=2) + "\n", encoding="ascii")


def model_binding(name, surface):
    textures = {"surface": surface, "particle": surface, "petiole": "palmetto_petiole"}
    return {
        "loader": "neoforge:obj",
        "model": f"britannia_mod:models/block/palms/crown_corrections/{name}.obj",
        "render_type": "minecraft:cutout",
        "automatic_culling": False,
        "flip_v": True,
        "shade_quads": True,
        "textures": {key: f"britannia_mod:block/palms/{value}" for key, value in textures.items()},
    }


def fruit_mesh(name, center, size, attached=False):
    mesh = Mesh(name)
    radius = RADIUS * size
    cx, cy, cz = center
    profile = [(-1, .24), (-.66, .77), (-.10, 1), (.49, .84), (.83, .59), (1, .26)]
    if attached:
        profile = [(-1, .15), (-.74, .54), (-.37, .81), (.19, .94), (.63, .73), (1, .26)]
    sides = 12 if attached else 8
    rings = []
    for height, girth in profile:
        ring = []
        for i in range(sides):
            angle = i * math.tau / sides
            rib = (.96 + .065 * math.cos(3 * angle)) if attached else 1
            rake = .21 * height * radius if attached else 0
            ring.append((cx + radius * rib * girth * math.cos(angle), cy + radius * height,
                         cz + radius * rib * girth * math.sin(angle) + rake))
        rings.append(ring)
    for row, (lower, upper) in enumerate(zip(rings, rings[1:])):
        v0, v1 = (row + .05) / 5, (row + .95) / 5
        for i in range(sides):
            j = (i + 1) % sides
            mesh.face([lower[j], lower[i], upper[i], upper[j]], "surface",
                      ((i + .04) / sides, v0, (i + .96) / sides, v1))
    for ring, order in ((rings[0], list(range(sides))), (rings[-1], list(reversed(range(sides))))):
        cap_offset = .21 * (ring[0][1] - cy) if attached else 0
        hub = (cx, ring[0][1], cz + cap_offset)
        for i in range(0, sides, 1 if attached else 2):
            mesh.face([hub, ring[order[i]], ring[order[(i + 1) % sides]], ring[order[(i + 2) % sides]]],
                      "surface", (.09, .06, .34, .20))
    return mesh


def fruit_material():
    for age, base in (("ripe", (111, 128, 52)), ("green", (106, 151, 55))):
        image = Image.new("RGB", (64, 64))
        rng = random.Random(71)
        for y in range(64):
            for x in range(64):
                rib = 9 * math.sin(x * math.tau / 8 + .019 * y)
                cap = max(0, y - 48) * .58
                light = 11 * math.sin(y * .047) + rib - cap + rng.randrange(-6, 7)
                image.putpixel((x, y), tuple(round(c + light) for c in base))
        image.save(TEXTURES / f"coconut_husk_{age}.png")


def fruit_attachment_models():
    for upper, y, z in (("false", 11 / 16, 11 / 16), ("true", 10 / 16, 13 / 16)):
        socket = "upper" if upper == "true" else "previous"
        for age, size in (("green", .75), ("ripe", 1)):
            name = f"{socket}_{age}"
            write_model(name, fruit_mesh(name, (.5, y, z), size, attached=True), f"coconut_husk_{age}")
        stalk = Mesh(socket + "_stem")
        end = .49 if upper == "true" else .72
        rise = .46 if upper == "true" else 1.04
        stalk.tube([(.024, y + .128, .021), (.09, y + .228, .023),
                    (end * .64, y + rise * .62, .034), (end, y + rise, .039)],
                   lambda run, height, width: (.5 + width + .026 * math.sin(math.pi * run / end),
                                               height, z + run), "stalk")
        write_model(socket + "_stem", stalk, "coconut_grove_a")


def fruit_blockstates():
    fruit_material()
    attached, resting = [], []
    write_model("resting", fruit_mesh("resting", (.5, RADIUS, .5), 1), "coconut_husk_ripe")
    fruit_attachment_models()
    for upper in ("false", "true"):
        socket = "upper" if upper == "true" else "previous"
        for i, facing in enumerate(FACINGS):
            match = {"facing": facing, "upper": upper}
            attached += [part({**match, "form": "0"}, f"crown_corrections/{socket}_green", 90 * i),
                         part({**match, "form": "1|2|3|4|5"}, f"crown_corrections/{socket}_ripe", 90 * i),
                         part(match, f"crown_corrections/{socket}_stem", 90 * i)]
    for i, facing in enumerate(FACINGS):
        resting.append(part({"facing": facing}, "crown_corrections/resting", 90 * i))
    blockstate("coconut_attached", attached)
    blockstate("coconut_resting", resting)


def fan_material(suffix):
    old = Image.open(TEXTURES / f"palmetto_fan_{suffix}.png").convert("RGBA")
    pixels = old.load()
    colors = sorted((pixels[x, y][:3] for y in range(old.height) for x in range(old.width)
                     if pixels[x, y][3] > 200), key=sum)
    shade = colors[len(colors) // 4]
    light = colors[3 * len(colors) // 4]
    image = Image.new("RGB", (64, 64))
    rng = random.Random(91)
    for y in range(64):
        for x in range(64):
            fold = 1 - abs((x - 31.5) / 31.5)
            texture = .13 * math.sin(x * 1.7 + y * .05) + rng.uniform(-.075, .075)
            image.putpixel((x, y), tuple(max(0, min(255, round(a + (b-a)*(fold + texture))))
                                        for a, b in zip(shade, light)))
    image.save(TEXTURES / f"palmetto_pleat_{suffix}.png")


# Keep the original leaf for younger plants. These angles vary by habit and
# by position, so the high fan and the two shoulders occupy different planes.
ADULT_POSES = {
    # Lower blade, shoulder, raised blade. Each tuple gives heading, tilt, roll, hub lift.
    1: ((-.47, .39, -.11, .08), (.59, .31, .14, .09), (-.68, .49, .11, -.24)),
    2: ((.43, .37, .14, .05), (-.66, .32, -.13, .10), (.74, .49, -.10, -.24)),
    3: ((-.38, .35, .10, .05), (.60, .33, -.12, .08), (-.62, .50, -.15, -.22)),
}


def fan(habit, pitch, *, adult=False):
    mesh = Mesh(f"fan_{habit}_{pitch}")
    rng = random.Random(228 + 31 * habit + pitch)
    central = pitch == 2
    hub_y = (.43, .52, .38, .48)[habit] + (.14 if pitch == 1 else 0)
    hub_z = (.40, .47, .48, .42)[habit]
    yaw = (0.07, -.19, .20, -.12)[habit] * (-1 if pitch == 1 else 1)
    tilt = (.41, .20, .58)[pitch] + (habit - 1) * .05
    heading = roll = 0
    if adult:
        heading, tilt, roll, lift = ADULT_POSES[habit][pitch]
        hub_y += lift
    # The second habit's raised blade runs edge-on during the turn. Fold both
    # flanks toward the viewer about the median rib, keeping the hub fixed.
    flank_fold = .40 if adult and central and habit == 2 else 0
    radius = (.78, .85, .73, .81)[habit]
    hub = (.5 + yaw, hub_y, hub_z)
    mesh.lines.append("usemtl petiole")
    mesh.tube([(0, -.89 if central else .13, .037), (.55, hub_y - (.45 if central else .13), .026),
               (1, hub_y + .035, .017)],
              lambda t, y, width: (.5 + width + yaw * t, y, hub_z + (1-t) * (.04 if central else .89)))
    mesh.lines.append("usemtl crown")

    def point(theta, r, ridge):
        across, upward = math.sin(theta) * r, math.cos(theta) * r
        fold = ridge * .041 * min(1, r * 2.8)
        short_costa = .061 * max(0, 1 - abs(theta) * 4) * max(0, 1 - r * 2.3)
        side = across * math.cos(roll) - upward * math.sin(roll)
        rise = upward * math.cos(roll) + across * math.sin(roll)
        depth = -rise * math.sin(tilt) + .22 * across * across + fold + short_costa
        depth += flank_fold * abs(across)
        return (hub[0] + side * math.cos(heading) + depth * math.sin(heading),
                hub[1] + rise * math.cos(tilt) + fold,
                hub[2] + depth * math.cos(heading) - side * math.sin(heading))

    def strip(a, b, lo, hi, side):
        corners = [point(*p) for p in (a, b, hi, lo)]
        u0, u1 = (.02, .5) if side == 0 else (.5, .98)
        v0, v1 = .03 + a[1], min(.98, .10 + hi[1])
        mesh.face(corners, "surface", (u0, v0, u1, v1))
        mesh.face([corners[1], corners[0], corners[3], corners[2]], "surface", (u1, v0, u0, v1))

    # The base is joined through roughly half of each flank; the single median split reaches deeper.
    count = 16
    bounds = [-1.79 + 3.45 * i / count for i in range(count + 1)]
    median = count // 2
    bounds[median] += .05 * (habit - 1)
    joins = [radius * (.49 + rng.uniform(-.07, .10)) for _ in bounds]
    joins[median] = radius * .22
    for i, (start, end) in enumerate(zip(bounds, bounds[1:])):
        middle = (start + end) / 2
        silhouette = .73 + .27 * math.cos(middle * .61)
        tip = radius * silhouette * rng.uniform(.88, 1.07)
        join = (joins[i] + joins[i + 1]) / 2
        for side in range(2):
            edge = start if side == 0 else end
            edge_join = joins[i + side]
            slit = .26 if i + side == median else .16
            tip_edge = edge + (middle - edge) * slit * 2
            root = (edge, .012, 0), (middle, .014, 1)
            split = (edge, edge_join, 0), (middle, join, 1)
            endline = (tip_edge, tip * .95, 0), (middle, tip, 1)
            if side == 0:
                strip(*root, *split, side)
                strip(*split, *endline, side)
            else:
                strip(*reversed(root), *reversed(split), side)
                strip(*reversed(split), *reversed(endline), side)
    return mesh


def adult_fans():
    """Bake the posed leaves as standalone models, keeping the original blockstate bindings."""
    ART.mkdir(parents=True, exist_ok=True)
    for habit in ADULT_POSES:
        for pitch in range(3):
            name = f"adult_fan_{habit}_{pitch}"
            mesh = fan(habit, pitch, adult=True)
            obj = "\n".join(mesh.lines).replace("coconut_crown.mtl", "crown_corrections.mtl")
            (ART / f"{name}.obj").write_text(obj + "\n", encoding="ascii")
            for suffix in "ab":
                for i, facing in enumerate(FACINGS):
                    model = model_binding(name, f"palmetto_pleat_{suffix}")
                    if i:
                        model["transform"] = {"origin": "corner", "rotation": {"y": -90 * i}}
                    path = ART / f"{name}_{suffix}_{facing}.json"
                    path.write_text(json.dumps(model, indent=2) + "\n", encoding="ascii")


def fan_blockstate():
    source = ASSETS / "blockstates/dwarf_palmetto_fan.json"
    rows = json.loads(source.read_text(encoding="ascii"))["multipart"]
    rows = [row for row in rows if row["when"]["folded"] != "2"]
    for suffix in "ab":
        fan_material(suffix)
    for habit in range(4):
        for pitch in range(3):
            mesh = fan(habit, pitch)
            for color, suffix in enumerate("ab"):
                name = f"fan_{habit}_{pitch}_{suffix}"
                write_model(name, mesh, f"palmetto_pleat_{suffix}")
                for i, facing in enumerate(FACINGS):
                    fields = {"facing": facing, "form": str(pitch * 2 + color), "outline": str(habit), "folded": "2"}
                    rows.append(part(fields, f"crown_corrections/{name}", 90 * i))
    blockstate("dwarf_palmetto_fan", rows)


def repair_split():
    image = Image.open(TEXTURES / "coconut_split.png").convert("RGBA")
    width, height = image.size
    alpha = image.getchannel("A").point(lambda value: 255 if value >= 128 else 0)
    # Keep canvas borders outside the closing operation, even where husk fibers touch an edge.
    padded = Image.new("L", (width + 8, height + 8))
    padded.paste(alpha, (4, 4))
    closed = padded.filter(ImageFilter.MaxFilter(5)).filter(ImageFilter.MinFilter(5)).crop((4, 4, width + 4, height + 4))
    edge = deque((x, y) for x in range(width) for y in range(height)
                 if x in (0, width-1) or y in (0, height-1))
    exterior = set()
    while edge:
        x, y = edge.popleft()
        if (x, y) in exterior or not (0 <= x < width and 0 <= y < height) or closed.getpixel((x, y)):
            continue
        exterior.add((x, y))
        edge.extend(((x-1, y), (x+1, y), (x, y-1), (x, y+1)))
    repaired = image.copy()
    source = [(x, y, image.getpixel((x, y))) for x in range(width) for y in range(height) if alpha.getpixel((x, y))]
    count = 0
    for x in range(width):
        for y in range(height):
            if (x, y) in exterior or alpha.getpixel((x, y)):
                continue
            nearest = sorted(source, key=lambda p: (x-p[0])**2 + (y-p[1])**2)[:4]
            color = tuple(round(sum(p[2][c] for p in nearest) / len(nearest)) for c in range(3))
            repaired.putpixel((x, y), (*color, 255))
            count += 1
    repaired.save(TEXTURES / "coconut_split_solid.png")
    print(f"Repaired {count} pixels inside the coconut half silhouette.")


def main():
    ART.mkdir(parents=True, exist_ok=True)
    (ART / "crown_corrections.mtl").write_text("newmtl crown\nKd 1 1 1\nd 1\nmap_Kd #surface\n"
                                             "newmtl petiole\nKd 1 1 1\nd 1\nmap_Kd #petiole\n", encoding="ascii")
    fruit_blockstates()
    fan_blockstate()
    adult_fans()
    repair_split()


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    scope = parser.add_mutually_exclusive_group()
    scope.add_argument("--fruit-detail-only", action="store_true")
    scope.add_argument("--adult-fans-only", action="store_true")
    args = parser.parse_args()
    if args.adult_fans_only:
        adult_fans()
    elif args.fruit_detail_only:
        fruit_attachment_models()
    else:
        main()
