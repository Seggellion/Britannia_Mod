from pathlib import Path
import argparse
import json
import math
import random

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/britannia_mod"
TEXTURES = ASSETS / "textures/block/palms"
MODELS = ASSETS / "models/block/palms"
EVIDENCE = ROOT / "docs/palm-tier0/evidence/crown-revision/material-study"


def material_study():
    EVIDENCE.mkdir(parents=True, exist_ok=True)
    for suffix, light, shade, stem in (
        ("a", "#749241", "#47632d", "#a6ad60"),
        ("b", "#92a052", "#566934", "#b5ab60"),
    ):
        image = Image.new("RGBA", (64, 64))
        draw = ImageDraw.Draw(image)
        for n in range(10):
            t = n / 10
            x, y = 9 + n * 4.6, 55 - n * 4.7
            width = (14 + 10 * math.sin(math.pi * t)) * (1 - .65 * t)
            for sign in (-1, 1):
                end = (x + width * .69 * sign + 6, y + width * .69 * sign - 7)
                draw.polygon(((x-2, y+2), (x+2, y-4),
                              (end[0]-3, end[1]-2), end, (end[0]-3, end[1]+3)),
                             fill=light if sign < 0 else shade)
        draw.line(((4, 62), (16, 48), (31, 29), (47, 13), (60, 3)), fill=stem, width=4)
        image.save(EVIDENCE / f"coconut_frond_{suffix}.png")


def shell():
    # Deliberate round nut silhouette, a dark rim, vertical shell fibers and three pores.
    image = Image.new("RGBA", (64, 64))
    rng = random.Random(5719)
    for y in range(64):
        for x in range(64):
            xx, yy = (x-31.5)/23.5, (y-33)/22
            r2 = xx*xx + yy*yy
            if r2 > 1:
                continue
            light = math.sqrt(1-r2)*39 - xx*15 - yy*13
            fibers = 5*math.sin(x*2.1+y*.21) + 3*math.sin(x*.55-y*.27)
            d = light+fibers+rng.randrange(-5, 6)-(11 if r2 > .86 else 0)
            image.putpixel((x,y), (int(102+d), int(58+d*.78), int(29+d*.55), 255))
    draw = ImageDraw.Draw(image)
    for x, y in ((24, 17), (32, 15), (28, 23)):
        draw.ellipse((x-2, y-1, x+2, y+2), fill="#4c2b18")
        draw.point((x-1, y+2), fill="#c88a55")
    image.save(TEXTURES / "coconut_dehusked.png")


def leaf_materials():
    # 64 px atlas: upper leaflet, lower leaflet, petiole, and dry leaf sheath.
    for suffix, hue in (("a", (70, 100, 43)), ("b", (84, 111, 48))):
        image = Image.new("RGBA", (64, 64))
        rng = random.Random(721)
        for y in range(64):
            for x in range(64):
                if y < 32:
                    # Subtle paired vane shading. The polygon outlines encode the open gaps.
                    d = (5 if x % 32 in range(14, 18) else 0) + rng.randrange(-5, 6)
                    color = tuple(c + d - (12 if x >= 32 else 0) for c in hue)
                elif x < 32:
                    d = rng.randrange(-8, 9) + (6 if x % 7 == 0 else 0)
                    color = (126+d, 136+d, 65+d)
                else:
                    d = rng.randrange(-9, 10) + (12 if x % 6 == 1 else 0)
                    color = (95+d, 79+d, 43+d)
                image.putpixel((x, y), (*color, 255))
        image.save(TEXTURES / f"coconut_crown_{suffix}.png")



MESHES = MODELS / "coconut_crown"
ROLES = ("crown", "young", "short", "inner", "outer", "extended", "tip")
FACINGS = ("north", "east", "south", "west")
UV = {
    "leaf_top": (.045, .545, .455, .955),
    "leaf_bottom": (.545, .545, .955, .955),
    "stalk": (.045, .045, .455, .455),
    "sheath": (.545, .045, .955, .455),
}


class Mesh:
    def __init__(self, role):
        self.lines = [f"o {role}", "mtllib coconut_crown.mtl", "usemtl crown"]
        self.vertices = 0
        self.normals = 0

    def face(self, points, material, rectangle=None, *, coordinates=None):
        if coordinates is None:
            u0, v0, u1, v1 = rectangle or UV[material]
            coordinates = ((u0, v0), (u1, v0), (u1, v1), (u0, v1))
        a, b, c = points[:3]
        p = [b[i]-a[i] for i in range(3)]
        q = [c[i]-a[i] for i in range(3)]
        normal = (p[1]*q[2]-p[2]*q[1], p[2]*q[0]-p[0]*q[2], p[0]*q[1]-p[1]*q[0])
        mag = math.sqrt(sum(n*n for n in normal))
        if mag < 1e-7:
            return
        norm = tuple(n/mag for n in normal)
        for xyz in points:
            self.lines.append("v %.5f %.5f %.5f" % xyz)
        for xy in coordinates:
            self.lines.append("vt %.5f %.5f" % xy)
        self.lines.append("vn %.5f %.5f %.5f" % norm)
        self.normals += 1
        i = self.vertices + 1
        self.lines.append("f " + " ".join(f"{j}/{j}/{self.normals}" for j in range(i, i+len(points))))
        self.vertices += len(points)

    def tube(self, path, put, material="stalk"):
        # A tapered square section with sloped runs meeting on the same ring at every joint.
        for (r0, y0, w0), (r1, y1, w1) in zip(path, path[1:]):
            rings = [[put(r, y+dy*w, dx*w) for dx, dy in
                      ((-1, -1), (1, -1), (1, 1), (-1, 1))]
                     for r, y, w in ((r0, y0, w0), (r1, y1, w1))]
            for i in range(4):
                j = (i+1) % 4
                self.face([rings[0][i], rings[1][i], rings[1][j], rings[0][j]], material)

    def leaflet(self, put, r, y, reach, sweep, hang, sign, width=.065):
        # The root intersects the physical rachis. The opposite side has its own shading.
        points = [put(r-width*.48, y, 0),
                  put(r+sweep*.59, y-hang*.48, sign*reach*.73),
                  put(r+sweep, y-hang, sign*reach),
                  put(r+width, y-.013, 0)]
        a, b, c = points[:3]
        if (b[2]-a[2])*(c[0]-a[0]) - (b[0]-a[0])*(c[2]-a[2]) < 0:
            points.reverse()
        self.face(points, "leaf_top")
        self.face(points[::-1], "leaf_bottom")


def world_put(angle, offset=0):
    def place(radius, y, across):
        return (.5 + radius*math.sin(angle) + across*math.cos(angle),
                y, .5 - radius*math.cos(angle) + across*math.sin(angle) + offset)
    return place


def shaped_frond(mesh, put, path, positions, taper, hang, sweep=.22):
    mesh.tube(path, put)
    for index, r in enumerate(positions):
        for a, b in zip(path, path[1:]):
            if r <= b[0]:
                f = (r-a[0]) / (b[0]-a[0])
                y = a[1]+(b[1]-a[1])*f
                break
        width = taper[0]+(taper[1]-taper[0])*index/max(1,len(positions)-1)
        for sign in (-1, 1):
            mesh.leaflet(put, r, y, width*(.93 if (index+sign) % 3 == 0 else 1),
                         sweep*(.93 if sign < 0 else 1), hang, sign)


def crown_mesh(role, mesh_factory=Mesh):
    mesh = mesh_factory(role)
    if role in ("crown", "young"):
        adult = role == "crown"
        for i in range(4):
            put = world_put(i*math.pi/2)
            mesh.tube([(.02,-.14,.116), (.20,.14,.102), (.32,.27,.062)], put, "sheath")
            mesh.tube([(.14,.09,.070), (.34,.31,.043), (.5,.38,.036)], put)
            shaped_frond(mesh, world_put((i+.39)*math.pi/2),
                         [(.03,.05,.076), (.27,.37,.046), (.48,.58,.035),
                          (.78 if adult else .66,.79,.022), (1.40 if adult else 1.03,.85,.006)],
                         [.40,.53,.66,.79,.91,1.06] if adult else [.37,.53,.67,.81],
                         (.33,.14) if adult else (.25,.105), .11, .20)
        mesh.tube([(.03,.16,.072),(.10,.57,.053),(.33,.92,.008)], world_put(.24))
        for i in range(3):
            mesh.leaflet(world_put(.24), .12+i*.052, .60+i*.09, .14-i*.024, .14, -.07, (-1)**i)
        return mesh

    # Coordinates refer to one continuous north-facing frond. The outer cells sit one block lower.
    specs = {
        "short": (.5, 0, [(.5,.38,.036),(.75,.49,.033),(1.05,.46,.022),(1.47,.18,.008)],
                  [.60,.72,.84,.96,1.10,1.23], (.33,.145), .145, .19),
        "inner": (.5, 0, [(.5,.38,.036),(.74,.45,.033),(1.06,.28,.029),(1.5,-.26,.025)],
                  [.57,.69,.81,.94,1.06,1.19,1.33,1.45], (.31,.39), .175, .22),
        "outer": (1.5, 1, [(1.5,-.26,.025),(1.79,-.38,.02),(2.07,-.60,.016),(2.48,-.89,.005)],
                  [1.57,1.70,1.82,1.94,2.07,2.19,2.31], (.37,.12), .195, .20),
        "extended": (1.5, 1, [(1.5,-.26,.025),(1.8,-.37,.022),(2.14,-.53,.018),(2.5,-.69,.015)],
                     [1.57,1.70,1.84,1.98,2.11,2.23,2.37,2.48], (.40,.27), .21, .22),
        "tip": (2.5, 1, [(2.5,-.69,.015),(2.76,-.80,.013),(3.04,-.91,.008),(3.40,-1.02,.004)],
                [2.59,2.72,2.84,2.96,3.09,3.21], (.27,.095), .14, .17),
    }
    offset, height, path, leaflets, taper, hang, sweep = specs[role]
    p = world_put(0, offset+.5)
    def put(radius, y, across):
        return p(radius, y+height, across)
    shaped_frond(mesh, put, path, leaflets, taper, hang, sweep)
    return mesh


def crown_models():
    MESHES.mkdir(parents=True, exist_ok=True)
    (MESHES/"coconut_crown.mtl").write_text("newmtl crown\nKd 1 1 1\nd 1\nmap_Kd #surface\n", encoding="ascii")
    for role in ROLES:
        mesh = crown_mesh(role)
        (MESHES/f"{role}.obj").write_text("\n".join(mesh.lines)+"\n", encoding="ascii")
        for suffix in "ab":
            texture = f"britannia_mod:block/palms/coconut_crown_{suffix}"
            model = {
                "loader": "neoforge:obj",
                "model": f"britannia_mod:models/block/palms/coconut_crown/{role}.obj",
                "render_type": "minecraft:cutout",
                "textures": {"surface": texture, "particle": texture},
                "automatic_culling": False,
                "flip_v": True,
                "shade_quads": False,
            }
            (MESHES/f"{role}_{suffix}.json").write_text(json.dumps(model, indent=2)+"\n", encoding="ascii")

    def part(facing, form, section, model, rotation):
        apply = {"model": f"britannia_mod:block/palms/{model}"}
        if rotation:
            apply["y"] = rotation
        return {"when": {"facing": facing, "form": form, "section": section}, "apply": apply}

    rows = []
    for i, facing in enumerate(FACINGS):
        for form in range(6):
            rows.append(part(facing, str(form), "legacy", f"coconut_palm_frond_{form}", i*90))
        for role in ROLES:
            for forms, material in (("0|2|4","a"), ("1|3|5","b")):
                rows.append(part(facing, forms, role, f"coconut_crown/{role}_{material}", i*90))
    target = ASSETS/"blockstates/coconut_palm_frond.json"
    target.write_text('{\n  "multipart": [\n' +
                      ",\n".join("    "+json.dumps(row, separators=(",", ":")) for row in rows) +
                      "\n  ]\n}\n", encoding="ascii")


if __name__ == "__main__":
    args = argparse.ArgumentParser()
    args.add_argument("--material-study-only", action="store_true")
    opts = args.parse_args()
    material_study()
    if not opts.material_study_only:
        shell()
        leaf_materials()
        crown_models()
