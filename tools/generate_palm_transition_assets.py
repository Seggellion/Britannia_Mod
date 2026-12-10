"""Build the Patch 19 palm art revision while keeping the comparison models available."""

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


def stem(key, segment):
    band, mask = divmod(key - 1, 8)
    before, lateral, after = mask >> 2, (mask >> 1) & 1, mask & 1
    start, end = .22 * (lateral - before), lateral + .22 * (after - lateral)
    start_slope, end_slope = (before + lateral) / 2, (lateral + after) / 2
    mesh = Mesh(f"stem_{key}_{segment}")

    def ring(t):
        t2, t3 = t * t, t * t * t
        center = ((2*t3 - 3*t2 + 1)*start + (t3 - 2*t2 + t)*start_slope
                  + (-2*t3 + 3*t2)*end + (t3 - t2)*end_slope)
        radius = RADII[band] + (RADII[band + 1] - RADII[band]) * t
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


def crown(role, habit):
    if role not in ("young", "crown"):
        return crown_mesh(role, WidePinnae)
    mesh = WidePinnae(role)
    adult = role == "crown"
    rng = random.Random(1319 + 307 * habit)
    for i in range(4):
        put = world_put(i * math.tau / 4)
        mesh.tube([(.01, -.15, .087), (.14, .08, .082), (.30, .22, .054)], put, "sheath")
        mesh.tube([(.15, .11, .061), (.30, .28, .042), (.5, .38, .036)], put)

    def ring(count, offset, reach, height, tip, fold, old=False):
        for i in range(count):
            put = world_put((i + offset + rng.uniform(-.19, .19)) * math.tau / count)
            length = reach * rng.uniform(.81, 1.18)
            arch = height * rng.uniform(.83, 1.17)
            end_y = tip + rng.uniform(-.09, .09)
            width = fold * rng.uniform(.90, 1.18)
            mesh.old = old and (i + habit) % 3 != 0
            path = [(.035, -.015, .066), (length*.26, arch*.53, .038),
                    (length*.55, arch, .025), (length*.79, arch*.42 + end_y*.58, .014), (length, end_y, .004)]
            shaped_frond(mesh, put, path, [length * t for t in (.32, .43, .54, .64, .74, .84, .90)],
                         (width, width*.36), .10 if tip > 0 else .17, length*.083)

    ring(4, .21 + habit*.17, 1.02 if adult else .84, .86, .95, .25)
    ring(5 if adult else 3, .55 + habit*.19, 1.72 if adult else 1.17, .53, -.16 if adult else .21, .36)
    if adult:
        ring(4, .52 - habit*.15, 1.63, .25, -.87, .35, old=True)
    return mesh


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
    main()
