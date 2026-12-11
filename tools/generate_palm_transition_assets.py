"""Build the Patch 19 palm art revision while keeping the comparison models available."""

import argparse
import copy
import json
import math
import random

from PIL import Image, ImageDraw

from generate_coconut_crown_assets import Mesh, shaped_frond, world_put, crown_mesh
from generate_palm_grove_assets import ASSETS, FACINGS, MODELS, ROLES, TEXTURES, GroveBlades, blockstate, part


ART = MODELS / "transition"
RADII = (.27, .232, .207, .181, .166, .151, .136, .136)


def write_model(name, mesh, materials, render="cutout"):
    (ART / f"{name}.obj").write_text("\n".join(mesh.lines).replace("coconut_crown.mtl", "transition.mtl") + "\n", encoding="ascii")
    for suffix, textures in zip("ab", materials):
        textures = {key: f"britannia_mod:block/palms/{value}" for key, value in textures.items()}
        model = {"loader": "neoforge:obj", "model": f"britannia_mod:models/block/palms/transition/{name}.obj",
                 "render_type": f"minecraft:{render}", "automatic_culling": False, "flip_v": True,
                 "shade_quads": render == "solid", "textures": {**textures, "particle": textures["surface"]}}
        (ART / f"{name}_{suffix}.json").write_text(json.dumps(model, indent=2) + "\n", encoding="ascii")


def stem(key, segment, radii=RADII):
    band, mask = divmod(key - 1, 8)
    before, lateral, after = mask >> 2, (mask >> 1) & 1, mask & 1
    start, end = .22 * (lateral - before), lateral + .22 * (after - lateral)
    start_slope, end_slope = (before + lateral) / 2, (lateral + after) / 2
    mesh = Mesh(f"stem_{key}_{segment}")

    def ring(t):
        t2, t3 = t * t, t * t * t
        center = ((2*t3 - 3*t2 + 1)*start + (t3 - 2*t2 + t)*start_slope
                  + (-2*t3 + 3*t2)*end + (t3 - t2)*end_slope)
        radius = radii[band] + (radii[band + 1] - radii[band]) * t
        return [(.5 + radius * math.cos(a * math.tau / 8), t,
                 .5 - center + (segment == "exit") + radius * math.sin(a * math.tau / 8)) for a in range(8)]

    lower, upper = {"vertical": (0, 4), "enter": (0, 2), "exit": (2, 4)}[segment]
    for step in range(lower, upper):
        t0, t1 = step / 4, (step + 1) / 4
        lo, hi = ring(t0), ring(t1)
        for i in range(8):
            j = (i + 1) % 8
            mesh.face([lo[j], lo[i], hi[i], hi[j]], "bark",
                      (.001 + i*.12475, .005 + t0*.99, .001 + (i+1)*.12475, .005 + t1*.99))
    return mesh


class WidePinnae(GroveBlades):
    def leaflet(self, put, r, y, reach, sweep, hang, sign, width=.065):
        super().leaflet(put, r, y, reach * 1.14, sweep * 1.15, hang, sign, width * 1.38)


def feather(mesh, put, path, positions, width, bend, rng, upright=False, pinna_lift=0, inner_pinna_side=0):
    mesh.tube(path, put)
    for index, r in enumerate(positions):
        a, b = next((a, b) for a, b in zip(path, path[1:]) if r <= b[0])
        y = a[1] + (b[1] - a[1]) * (r - a[0]) / (b[0] - a[0])
        t = index / (len(positions) - 1)
        envelope = .48 + .52 * math.sin(math.pi * (.18 + .78 * t))
        middle = math.sin(math.pi * t)**1.5 if inner_pinna_side and 0 < index < len(positions) - 1 else 0
        for side in (-1, 1):
            # Stagger opposite rows and taper the terminal pinnae away from the rachis.
            stagger = 0 if side == -1 else .022 + .006 * (index % 3)
            fall = (-.035 + .115 * t if upright else .06) + bend * (.35 + .65 * t) * rng.uniform(.82, 1.15)
            # On a rising rachis the leaflets sweep upward as well as outward.
            fall -= pinna_lift * (1 - .69*t)
            anchor = r + stagger
            reach = width * envelope * rng.uniform(.81, 1.14)
            breadth = (.058 + width * .045) * rng.uniform(.87, 1.15)
            pinna_put = put
            if middle > 0:
                # Fill the exposed flank while keeping the inside edges of the two blades apart.
                reach *= 1 + middle * (.06 if side == inner_pinna_side else .42)
                breadth *= 1 + middle * .82
                taper_start = path[-1][1] - .118

                def pinna_put(radius, height, across):
                    x, py, z = put(radius, height, across)
                    py += (radius - anchor) * .47 * middle
                    # Ease raised pinnae into the existing tip height without a flat cap.
                    if py > taper_start:
                        py = taper_start - .11 * math.expm1((taper_start - py) / .11)
                    return x, py, z

            mesh.leaflet(pinna_put, anchor, y + (b[1] - a[1]) * stagger / (b[0] - a[0]),
                         reach, .11 + .16 * t, fall, side, breadth)


def long_feather(role):
    # The outer blocks sit one level lower. Both meshes on a seam use the same ring.
    seams = [(1.50, -.22, .025), (2.50, -.59, .015)]
    specs = {
        "inner": (.5, 0, [(.50, .38, .036), (.76, .51, .032), (1.07, .40, .027),
                         (1.30, .12, .025), seams[0]], (.62, .73, .88, 1.01, 1.14, 1.28, 1.43), .40, .26),
        "outer": (1.5, 1, [seams[0], (1.79, -.39, .020), (2.11, -.68, .015), (2.44, -1.06, .005)],
                  (1.57, 1.68, 1.81, 1.96, 2.09, 2.22, 2.32), .42, .22),
        "extended": (1.5, 1, [seams[0], (1.81, -.34, .022), (2.16, -.43, .019), seams[1]],
                     (1.57, 1.70, 1.80, 1.95, 2.10, 2.21, 2.33, 2.43), .45, .23),
        "tip": (2.5, 1, [seams[1], (2.77, -.76, .013), (3.06, -.97, .008), (3.40, -1.15, .004)],
                (2.59, 2.72, 2.87, 3.00, 3.12, 3.23), .28, .24),
    }
    offset, height, path, positions, width, bend = specs[role]
    mesh = WidePinnae(role)
    base_put = world_put(0, offset + .5)
    feather(mesh, lambda r, y, side: base_put(r, y + height, side), path, positions, width, bend,
            random.Random(4179 + int(offset * 2)))
    return mesh


def upright_center_pose(index, habit, length, crest):
    # Fan the new leaves out in azimuth and roll their blade faces around the rising ribs.
    dx, dz, bend, roll, tilt, tip_drop = (
        (-.53, .29, .08, .30, .29, .004),
        (.65, .20, -.05, -.39, -.32, .019),
        (.03, -.51, .11, 1.31, -.18, .342),
    )[index]
    yaw = habit * .23
    cos_yaw, sin_yaw = math.cos(yaw), math.sin(yaw)
    wing_x, wing_z = math.cos(roll), math.sin(roll)
    end = crest - tip_drop
    path = [(.035, -.021, .058), (length*.23, end*.35, .040),
            (length*.45, end*.68, .026), (length*.73, end*.89, .014),
            (length, end, .004)]

    def put(radius, y, across):
        t = min(1.06, radius / length)
        reach = t * (1 + (.42 + .10 * index) * (1 - t))
        x = dx * reach + bend * t * (1 - t) + wing_x * across
        z = dz * reach + wing_z * across
        bank = tilt * across * min(1, max(0, (1 - t) / .24))
        return .5 + x*cos_yaw - z*sin_yaw, y + bank, .5 + x*sin_yaw + z*cos_yaw

    return put, path


def coconut_collar(mesh):
    for index in range(4):
        put = world_put(index * math.tau / 4)
        mesh.tube([(.01, -.15, .087), (.14, .08, .082), (.30, .22, .054)], put, "sheath")
        mesh.tube([(.15, .11, .061), (.30, .28, .042), (.50, .38, .036)], put)


def layered_coconut(habit):
    mesh = WidePinnae("crown")
    rng = random.Random(6671 + habit * 179)
    coconut_collar(mesh)

    # Keep the selected plant's soil-to-crest height while changing where the leaves fill it.
    crest = (1.01824, 1.03070, 1.01061)[habit]
    ranks = (
        (4, .19, (.73, 1.07), (.69, .79), (.82, .97), .28, .055),
        (5, .52, (1.48, 1.92), (.41, .69), (-.35, .10), .37, .22),
        (4, .87, (1.32, 1.81), (.07, .34), (-1.02, -.64), .41, .28),
    )
    for rank, (count, offset, reaches, rises, ends, width, fall) in enumerate(ranks):
        for index in range(count):
            length, rise, end = (rng.uniform(*bounds) for bounds in (reaches, rises, ends))
            if rank == 0:
                end = crest - (.004, .119, .047, .146)[index]
            angle = (index + offset + habit*.16 + rng.uniform(-.16, .16)) * math.tau / count
            turn = rng.uniform(-.56, .56)
            bank = rng.uniform(-.20, .20) if rank == 0 else rng.uniform(-.35, .35)
            saddle = rng.uniform(.43, .52) if rank == 0 else rng.uniform(.47, .61)

            def put(radius, y, side):
                t = radius / length
                x, _, z = world_put(angle + turn * t * t)(radius, y, side)
                return x, y + bank * side * max(0, 1 - t), z

            path = [(.035, -.021, .058), (length*.23, .34 if rank == 0 else rise*.70, .041),
                    (length*saddle, rise, .027), (length*.78, rise*.35 + end*.65 if rank == 0 else rise*.57 + end*.43, .015),
                    (length, end, .004)]
            positions = [length * (t + rng.uniform(-.016, .016)) for t in (.29, .39, .49, .58, .69, .79, .88)]
            mesh.old = rank == 2 and (index + habit) % 3 == 1
            blade_width = width * rng.uniform(.86, 1.1)
            pinna_lift = 0
            inner_pinna_side = 0
            if rank == 0 and index < 3:
                put, path = upright_center_pose(index, habit, length, crest)
                blade_width *= (.72, .80, .74)[index]
                pinna_lift = (.235, .248, .09)[index]
                inner_pinna_side = (1, -1, 0)[index]
            feather(mesh, put, path, positions, blade_width, fall, rng, upright=rank == 0,
                    pinna_lift=pinna_lift, inner_pinna_side=inner_pinna_side)
    return mesh


def crown(role, habit):
    if role == "crown":
        return layered_coconut(habit)
    if role in ("inner", "outer", "extended", "tip"):
        return long_feather(role)
    if role != "young":
        return crown_mesh(role, WidePinnae)
    mesh = WidePinnae(role)
    rng = random.Random(1319 + 307 * habit)
    for i in range(4):
        put = world_put(i * math.tau / 4)
        mesh.tube([(.01, -.15, .087), (.14, .08, .082), (.30, .22, .054)], put, "sheath")
        mesh.tube([(.15, .11, .061), (.30, .28, .042), (.5, .38, .036)], put)

    def ring(count, offset, reach, height, tip, fold):
        for i in range(count):
            put = world_put((i + offset + rng.uniform(-.19, .19)) * math.tau / count)
            length = reach * rng.uniform(.81, 1.18)
            arch = height * rng.uniform(.83, 1.17)
            end_y = tip + rng.uniform(-.09, .09)
            width = fold * rng.uniform(.90, 1.18)
            path = [(.035, -.015, .066), (length*.26, arch*.53, .038),
                    (length*.55, arch, .025), (length*.79, arch*.42 + end_y*.58, .014), (length, end_y, .004)]
            shaped_frond(mesh, put, path, [length * t for t in (.32, .43, .54, .64, .74, .84, .90)],
                         (width, width*.36), .10 if tip > 0 else .17, length*.083)

    ring(4, .21 + habit*.17, .84, .86, .95, .25)
    ring(3, .55 + habit*.19, 1.17, .53, .21, .36)
    return mesh


def write_coconut_meshes(upright_only=False):
    entries = [("crown", habit) for habit in range(3)]
    if not upright_only:
        entries.extend((role, None) for role in ("inner", "outer", "extended", "tip"))
    for role, habit in entries:
        name = role if habit is None else f"{role}_{habit}"
        mesh = crown(role, habit)
        path = ART / f"{name}.obj"
        path.write_text("\n".join(mesh.lines).replace("coconut_crown.mtl", "transition.mtl") + "\n", encoding="ascii")


def dwarf(habit, pitch):
    mesh = Mesh(f"folded_{habit}_{pitch}")
    mid = pitch == 2
    hub_y = ([.37, .44, .61, .43] if mid else [.39, .31, .58, .40])[habit] + (.16 if pitch == 1 else 0)
    hub_z = .48 if mid else [.46, .51, .53, .38][habit]
    yaw = [0, -.18, .14, .26][habit] * (-1 if pitch == 1 else 1)
    tilt = [.34, .52, .23, .43][habit] + (.19 if pitch == 0 else -.13)
    stalk_y = -.88 if mid else .14
    mesh.lines.append("usemtl petiole")

    def stalk(t, y, width):
        return (.5 + width + yaw*t, y, hub_z + (1-t) * (.02 if mid else .91))

    mesh.tube([(0, stalk_y, .043), (.5, (stalk_y+hub_y)/2, .030), (1, hub_y+.04, .019)], stalk)
    mesh.lines.append("usemtl crown")
    width = [.98, 1.17, .87, 1.10][habit]
    height = [.93, .88, 1.02, .82][habit] * (.91 if pitch == 0 else 1)

    def point(u, top):
        radial = u - .5
        fold = .029 if round(u * 10) % 2 else -.024
        x = .5 + yaw + width*radial
        bottom_y = hub_y - .21 + .19 * abs(radial)
        y = bottom_y + (height * (1 - .18*abs(radial)) if top else 0)
        z = hub_z + (.12*abs(radial) + fold if top else -.12*abs(radial)) - (tilt if top else 0)
        return (x, y, z)

    # Carry the old image's uninterrupted radial ribs over adjoining, pleated strips.
    for i in range(10):
        u, v = i / 10, (i + 1) / 10
        points = [point(u, False), point(v, False), point(v, True), point(u, True)]
        mesh.face(points, "leaf_top", (u, .001, v, .999))
        mesh.face([points[1], points[0], points[3], points[2]], "leaf_top", (v, .001, u, .999))
    return mesh


def fruit_models():
    mesh = Mesh("fruit_peduncle")
    mesh.tube([(0, .89, .024), (.25, 1.02, .025), (.51, 1.35, .020), (.72, 1.78, .012)],
              lambda r, y, across: (.5 + across, y, .69 + r))
    write_model("fruit_peduncle", mesh, [{"surface": "coconut_grove_a"}] * 2)
    template = json.loads((MODELS / "coconut_attached.json").read_text())
    for name, size in (("coconut_attached", 1), ("coconut_developing", .75)):
        model = copy.deepcopy(template)
        model["textures"] = dict.fromkeys(("fruit", "particle"), f"britannia_mod:block/palms/{'coconut_whole' if size == 1 else name}")
        center = (8, 11, 8)
        for element in model["elements"]:
            for bound in ("from", "to"):
                element[bound] = [round(origin + size*(value-origin) + (3 if i == 2 else 0), 4)
                                  for i, (value, origin) in enumerate(zip(element[bound], center))]
        (ART/f"{name}.json").write_text(json.dumps(model, indent=2) + "\n", encoding="ascii")
    rows = []
    for i, facing in enumerate(FACINGS):
        rows.append(part({"facing": facing, "form": "0"}, "transition/coconut_developing", i*90))
        rows.append(part({"facing": facing, "form": "1|2|3|4|5"}, "transition/coconut_attached", i*90))
        rows.append(part({"facing": facing}, "transition/fruit_peduncle_a", i*90))
    blockstate("coconut_attached", rows)


def log_item():
    image = Image.new("RGBA", (64, 64))
    canvas = ImageDraw.Draw(image)
    canvas.polygon([(7, 43), (13, 32), (43, 15), (54, 19), (57, 29), (54, 39), (23, 55), (12, 53)], fill="#604431")
    canvas.polygon([(13, 34), (44, 17), (52, 21), (54, 28), (23, 45)], fill="#987654")
    for i in range(1, 6):
        x, y = 13 + 6*i, 34 - 3*i
        canvas.line([(x, y), (x+5, y+9), (x+6, y+19)], fill="#745238", width=2)
        canvas.line([(x+2, y-1), (x+6, y+7)], fill="#af8f65", width=1)
    canvas.ellipse((6, 34, 26, 56), fill="#503828")
    canvas.ellipse((8, 35, 24, 53), fill="#c39b66")
    canvas.ellipse((11, 38, 21, 50), outline="#936741", width=2)
    canvas.arc((13, 40, 19, 48), 30, 300, fill="#765335", width=1)
    image.save(TEXTURES / "palm_wood_log.png")


def main():
    ART.mkdir(parents=True, exist_ok=True)
    (ART / "transition.mtl").write_text("newmtl crown\nKd 1 1 1\nd 1\nmap_Kd #surface\n"
                                        "newmtl petiole\nKd 1 1 1\nd 1\nmap_Kd #petiole\n", encoding="ascii")
    # The prior generator establishes the reproducible comparison state rows.
    from generate_palm_grove_assets import main as previous
    previous()
    names = ("coconut_palm_trunk", "coconut_palm_frond", "dwarf_palmetto_fan")
    trunk, fronds, dwarf_rows = [json.loads((ASSETS/"blockstates"/f"{name}.json").read_text())["multipart"] for name in names]
    for row in trunk:
        row["when"]["profile"] = "0"
    for row in dwarf_rows:
        row["when"]["folded"] = "0"
    bark = [{"surface": f"coconut_trunk_{m}"} for m in "ab"]
    leaves = [{"surface": f"coconut_grove_{m}"} for m in "ab"]
    fans = [{"surface": f"palmetto_fan_{m}", "petiole": "palmetto_petiole"} for m in "ab"]
    for profile in range(1, 57):
        segments = ("enter", "exit") if (profile - 1) & 2 else ("vertical",)
        for segment in segments:
            name = f"stem_{profile}_{segment}"
            write_model(name, stem(profile, segment), bark, "solid")
            for i, face in enumerate(FACINGS):
                for forms, suffix in (("0|2|4", "a"), ("1|3|5", "b")):
                    trunk.append(part({"facing": face, "form": forms, "segment": segment, "profile": str(profile)},
                                      f"transition/{name}_{suffix}", i*90))
                # Invalid blockstate combinations can still be requested by the resource loader.
                # The appropriate component above exclusively selects placed stems.
                other = "vertical" if segment == "enter" else "enter|exit" if segment == "vertical" else None
                if other:
                    trunk.append(part({"facing": face, "segment": other, "profile": str(profile)}, f"transition/{name}_a", i*90))
    for role in ROLES:
        for habit in (range(3) if role in ("crown", "young") else (None,)):
            name = role if habit is None else f"{role}_{habit}"
            write_model(name, crown(role, habit), leaves)
            for i, face in enumerate(FACINGS):
                for forms, suffix in (("0|2|4", "a"), ("1|3|5", "b")):
                    fields = {"facing": face, "form": forms, "section": role, "art": "refined"}
                    if habit is not None:
                        fields["habit"] = str(habit)
                    fronds.append(part(fields, f"transition/{name}_{suffix}", i*90))
    for habit in range(4):
        for pitch in range(3):
            name = f"folded_{habit}_{pitch}"
            write_model(name, dwarf(habit, pitch), fans)
            for i, face in enumerate(FACINGS):
                for j, suffix in enumerate("ab"):
                    fields = {"facing": face, "form": str(pitch*2+j), "outline": str(habit), "folded": "1"}
                    dwarf_rows.append(part(fields, f"transition/{name}_{suffix}", i*90))
    for name, rows in zip(names, (trunk, fronds, dwarf_rows)):
        blockstate(name, rows)
    fruit_models()
    log_item()


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    scope = parser.add_mutually_exclusive_group()
    scope.add_argument("--coconut-crown-only", action="store_true")
    scope.add_argument("--coconut-upright-only", action="store_true")
    args = parser.parse_args()
    if args.coconut_upright_only:
        write_coconut_meshes(upright_only=True)
    elif args.coconut_crown_only:
        write_coconut_meshes()
    else:
        main()
