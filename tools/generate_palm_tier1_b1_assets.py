"""Generate the B1 originals and the 64 px texture comparisons."""

from math import cos, pi, radians, sin, tan
from pathlib import Path
import json
import random

from PIL import Image, ImageDraw

from generate_coconut_crown_assets import Mesh, world_put

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/britannia_mod"
PREFIX = "britannia_mod:block/palms/tier1"
PALETTES = {
    "areca_palm": ((91, 109, 52), (186, 172, 100), (137, 155, 55), (65, 120, 42), (190, 178, 70)),
    "bismarckia_palm": ((109, 101, 87), (166, 149, 126), (119, 139, 133), (133, 172, 178), (185, 200, 193)),
    "spindle_palm": ((130, 118, 107), (185, 168, 153), (80, 126, 72), (39, 84, 55), (117, 147, 72)),
}
FACING = {"north": 0, "east": 90, "south": 180, "west": 270}


def emit(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, separators=(",", ":")) + "\n", encoding="utf-8")


def color(rgb, delta):
    return tuple(max(0, min(255, c + int(delta))) for c in rgb)


def bark(base, scar, interval, seed, shaft=False):
    out = Image.new("RGBA", (64, 64))
    rnd = random.Random(seed)
    for y in range(64):
        for x in range(64):
            light = 7 * sin((x + 2) * pi / 32) + 4 * sin(x * pi / 8)
            ring = (y + int(1.3 * sin(x * pi / 32))) % interval
            rgb = scar if ring == 0 and not shaft else base
            shadow = -11 if ring == interval - 1 and not shaft else 0
            streak = rnd.choice((-8, -4, 0, 2, 7))
            if shaft:
                light += 10 * cos(x * pi / 32) - y / 18
            out.putpixel((x, y), (*color(rgb, light + shadow + streak), 255))
    return out


def feathers(base, rib, areca, tip=False, underside=False):
    image = Image.new("RGBA", (64, 64))
    draw = ImageDraw.Draw(image)
    rnd = random.Random(70 if areca else 87)
    count = 13 if areca else 11
    for row in range(count):
        t = row / count
        y = int(54 - t * 49)
        width = int((22 if areca else 25) * (sin(pi * (.16 + t * .83)) ** .78))
        if tip:
            width = int(width * (.95 - .52 * t))
        lift = 5 + int(13 * t) if areca else 7 + int(19 * t)
        for direction in (-1, 1):
            x = 32 + direction * (width + rnd.randrange(-2, 3))
            edge = color(base, rnd.randrange(-12, 13) - (15 if underside else 3))
            draw.polygon([(31, y + 2), (33, y - 3), (x - direction * 5, y - lift + 1),
                          (x, y - lift), (x - direction * 5, y - lift + 4)], fill=(*edge, 255))
            draw.line((32, y, x, y - lift), fill=(*color(rib, -32 if underside else -12), 255))
    draw.line((32, 63, 32, 0 if not tip else 5), fill=(*color(rib, -17 if underside else 0), 255), width=2)
    return image


def fan(base, rib, cut, underside=False):
    image = Image.new("RGBA", (64, 64))
    draw = ImageDraw.Draw(image)
    birth = (32, 54)
    for i in range(19):
        a = (-1.35 + i * .15)
        length = 34 + 6 * cos(a) - (i % 3) * 1.2
        x, y = 32 + sin(a) * length, 54 - cos(a) * length
        split = .66 if cut else .76
        inner_a = a - .08
        c = color(base, (i % 4 - 1) * 4 - (15 if underside else 0))
        draw.polygon([birth, (32+sin(inner_a)*length*split,54-cos(inner_a)*length*split),
                      (x-2,y), (x,y+2), (x+2,y-1),
                      (32+sin(a+.09)*length*split,54-cos(a+.09)*length*split)], fill=(*c,255))
        draw.line((32,53,x,y+1),fill=(*color(rib,-21 if underside else 0),255))
        draw.line((32,53,(32+x)*.5,(53+y)*.5),fill=(*color(c,-30),255))
    draw.line((32,63,32,32),fill=(*color(rib,-14 if underside else 0),255),width=3)
    return image


def icon(leaf, base):
    image = Image.new("RGBA",(64,64))
    draw = ImageDraw.Draw(image)
    draw.polygon([(20,53),(27,47),(39,47),(46,53),(43,59),(22,59)], fill=(*base,255))
    for angle, offset in ((-34,(23,7)),(33,(9,13)),(0,(17,3))):
        frond = leaf.resize((32,48), Image.Resampling.NEAREST).rotate(angle, Image.Resampling.NEAREST)
        image.alpha_composite(frond, offset)
    return image


def box(lo, hi, texture, faces=("north","south","west","east","up","down"), rotation=None):
    row = {"from":list(lo),"to":list(hi),"faces":{face:{"texture":"#"+texture} for face in faces}}
    if rotation:
        row["rotation"] = rotation
    return row


def stem(widths, surface):
    result = []
    for step in range(8):
        b, t = 2*step, 2*(step+1)
        width = widths[0] + (widths[1]-widths[0]) * step/7
        faces = ("north","east","south","west","up","down")
        element = box((8-width/2,b,8-width/2),(8+width/2,t,8+width/2),surface,faces)
        for face in ("north","east","south","west"):
            element["faces"][face]["uv"] = [0,16-t,16,16-b]
        result.append(element)
        radius = width*.394
        octagon = box((8-radius,b,8-radius),(8+radius,t,8+radius),surface,faces,
                      {"origin":[8,8,8],"axis":"y","angle":45,"rescale":False})
        for face in ("north","east","south","west"):
            octagon["faces"][face]["uv"] = [0,16-t,16,16-b]
        result.append(octagon)
    return result


def plane(at, width, z, depth, tilt, facing, leaf="leaf", back="back", anchor=8):
    # The north plane grows away from the south edge. Rotate about model center
    # before assigning tilt so each frond's pitch follows its direction.
    x0, x1 = 8-width/2, 8+width/2
    z0, z1 = z, z+depth
    corners = [(x0,z0),(x1,z0),(x1,z1),(x0,z1)]
    pivot_x, pivot_z = 8, anchor
    for _ in range(facing//90):
        corners = [(16-k,x) for x,k in corners]
        pivot_x, pivot_z = 16-pivot_z, pivot_x
    lo = (min(x for x,_ in corners),at,min(k for _,k in corners))
    hi = (max(x for x,_ in corners),at+.06,max(k for _,k in corners))
    axis = "x" if facing % 180 == 0 else "z"
    angle = tilt if facing in (0,270) else -tilt
    element = box(lo,hi,leaf,("up","down"),
                  {"origin":[pivot_x,at,pivot_z],"axis":axis,"angle":angle,"rescale":False} if tilt else None)
    element["faces"]["up"].update(uv=[0,0,16,16],rotation=facing)
    element["faces"]["down"].update(texture="#"+back,uv=[0,16,16,0],rotation=(-facing)%360)
    return element


def crown(species, form):
    broad = species == "bismarckia_palm"
    areca = species == "areca_palm"
    if form < 3:
        width = (11,14,15)[form] if broad else (9,12,15)[form]
        axis = (0,90,180,270)
        result = [box((6.7,0,6.7),(9.3,8,9.3),"shaft")]
        for direction in axis:
            result.append(plane(6, width, 0, 8, 0, direction))
            pitch = 45 if broad or direction in (0,180) else 22.5
            result.append(plane(6.1, width, 0, 8, pitch, direction))
            if form > 0:
                result.append(plane(5.9, width, 0, 8, -22.5, direction))
        return result
    if form == 3:
        width = 16 if broad else 14 if areca else 15
        result = [plane(6, width, 0, 16, 0, 0)]
        if broad:
            result.append(plane(6.1, width, 5, 11, 45, 0, anchor=16))
            result.append(plane(5.9, width, 1, 15, -22.5, 0, anchor=16))
        else:
            result.append(plane(6.1, width-1, 2, 14, -22.5 if areca else 22.5, 0, anchor=16))
        return result
    if form == 4:
        return [plane(6, 13 if broad else 10, 3, 13, -22.5, 0, "tip", "tip_back", anchor=16)]
    return [plane(10.5, 16 if broad else 12, 0, 16, -22.5, 0, "tip", "tip_back", anchor=16)]


def adult_fan(underside):
    image = Image.new("RGBA", (64, 64))
    draw = ImageDraw.Draw(image)
    base = (161, 186, 192) if underside else (166, 195, 198)
    root = (31.5, 61)

    def ray(bearing, distance):
        return (root[0] + 33 * sin(bearing) * distance / 46,
                root[1] - cos(bearing) * distance)

    # Preserve the joined portion of the blade and leave the tips split.
    for index in range(21):
        angle = (index - 10) * .139
        length = 30 + 26 * cos(angle) - (index % 4) * 1.45
        dx, dy = 1.35 * cos(angle), 1.35 * sin(angle)
        split = length * (.70 + .027 * (index % 3))
        x, y = ray(angle, length)
        shoulder_left = ray(angle - .071, split)
        shoulder_right = ray(angle + .071, split)
        left = (x - dx, y - dy)
        notch = ray(angle, length - 2.1)
        right = (x + dx, y + dy)
        draw.polygon([root, shoulder_left, left, notch], fill=(*color(base, -12 + index % 5), 255))
        draw.polygon([root, notch, right, shoulder_right], fill=(*color(base, 10 + index % 4), 255))
        draw.line([root, ray(angle - .02, length * .79)], fill=(*color(base, 20 if underside else 24), 255))
    draw.line([(31.5, 63), root, (31.5, 26)], fill=(*color(base, 28), 255), width=3)
    return image


def write_mesh(models, name, mesh):
    (models / f"{name}.obj").write_text("\n".join(mesh.lines) + "\n", encoding="ascii")


def write_materials(models, name):
    (models / f"{name}.mtl").write_text("\n".join(
        f"newmtl {name}\nKd 1 1 1\nd 1\nmap_Kd #{name}" for name in ("upper", "underside", "stalk")
    ) + "\n", encoding="ascii")


def foliage_model(species, name, textures):
    return {"loader": "neoforge:obj", "model": f"britannia_mod:models/block/palms/tier1/{species}/{name}.obj",
            "render_type": "minecraft:cutout", "automatic_culling": False, "flip_v": True, "shade_quads": True,
            "ambientocclusion": False, "textures": {**textures, "particle": textures["upper"]}}


def folded_blade(mesh, put, center, width, fold, roll, joint):
    twist = radians(roll)

    def point(across, along):
        radius, height = center(along)
        side = across * width
        return put(radius, height + side * sin(twist) + abs(side) * fold * (1 - .28 * along),
                   side * cos(twist))

    for start, end in ((0, joint), (joint, 1)):
        for left, right in ((-.5, 0), (0, .5)):
            points = [point(left, start), point(right, start), point(right, end), point(left, end)]
            u0, u1 = left + .5, right + .5
            mesh.lines.append("usemtl upper")
            mesh.face(points, "leaf_top", (u0, 1 - start, u1, 1 - end))
            mesh.lines.append("usemtl underside")
            mesh.face([points[1], points[0], points[3], points[2]], "leaf_bottom",
                      (u1, 1 - start, u0, 1 - end))


def bismarckia_rank(variant, facing=0):
    name = "adult_rank"
    mesh = Mesh(name)
    mesh.lines = [f"o {name}", f"mtllib {name}.mtl"]
    # Each tuple describes the attachment, petiole joint and costa of one leaf.
    # Fans open from their own petiole, with the older costa curving down.
    ranks = (
        (-38, .48, .77, 62, .63, 1.20, .48, -14, .26),
        (13, .54, .61, 37, .93, 1.69, .41, 16, .24),
        (39, .77, .50, 34, 1.20, 1.96, .33, -9, .46),
        (-8, 1.02, .32, -11, 1.23, 1.64, .31, 11, .34),
    ) if not variant else (
        (-22, .45, .72, 66, .56, 1.25, .49, 18, .23),
        (26, .61, .63, 38, .94, 1.73, .41, -16, .29),
        (-42, .71, .47, 37, 1.24, 1.91, .34, 11, .46),
        (5, 1.10, .29, -17, 1.27, 1.54, .33, -16, .31),
    )
    for yaw, reach, rise, pitch, length, width, fold, roll, curl in ranks:
        slope = tan(radians(pitch))
        elbow = reach - min(.16, reach * .33)

        def center(along):
            return reach + along * length, rise + along * length * slope - curl * along**2

        north = world_put(radians(yaw), offset=2)

        def put(radius, height, across):
            x, y, z = north(radius, height, across)
            for _ in range(facing // 90):
                x, z = 1 - z, x
            return x, y, z

        # Use the first blade segment's slope at the joint. The petiole
        # continues into the same fold, including the curve break.
        join = .48
        c_r, c_y = center(join)
        tangent = (c_y - rise) / (c_r - reach)
        mesh.lines.append("usemtl stalk")
        path = [(.10, .045 if pitch > 0 else .015, .071)]
        near_rise = rise - (reach - elbow) * tangent
        if pitch < 0:
            path.append((reach * .47, near_rise * .78, .059))
        path.extend([(elbow, near_rise, .049), (reach, rise, .035), (c_r, c_y, .011)])
        mesh.tube(path, put)
        folded_blade(mesh, put, center, width, fold, roll, join)
    return mesh


def bismarckia_adult_crown(models, textures, texture_refs):
    # The mature terminal is two cells out. Its inverse placement offset puts
    # the meshes at the original growing point without moving any claimed cells.
    write_mesh(models, "adult_rank", bismarckia_rank(False))
    write_materials(models, "adult_rank")
    paths = {side: f"{PREFIX}/bismarckia_palm/adult_{side}" for side in ("upper", "underside")}
    for side in paths:
        adult_fan(side == "underside").save(textures / f"adult_{side}.png")
    paths["stalk"] = texture_refs["shaft"]
    for direction, facing in FACING.items():
        name = f"adult_rank_{direction}"
        write_mesh(models, name, bismarckia_rank(True, facing))
        emit(models / f"{name}.json", foliage_model("bismarckia_palm", name, paths))
    return foliage_model("bismarckia_palm", "adult_rank", paths)


def feather_extension(models, species, form, texture_refs):
    areca = species == "areca_palm"
    name = "outer_feathers" if form == 3 else "long_feather"
    mesh = Mesh(name)
    mesh.lines = [f"o {name}", "mtllib feathers.mtl"]
    if form == 3:
        leaves = ((-19, .44, .36, 1.04, .60, .39), (31, .43, .22, .88, .52, .56)) if areca else (
            (8, .51, .36, 1.36, .66, .49), (-25, .51, .28, .94, .49, .45))
    else:
        leaves = ((-6, .54, .31, 1.52, .60, .65),) if areca else ((-18, .68, .29, 1.62, .70, .67),)
    for yaw, root, lift, length, width, curl in leaves:
        put = world_put(radians(yaw), offset=form - 2)

        def center(along):
            return root + length * along, lift + .27 * along - curl * along**2

        joint = .53
        radius, height = center(joint)
        mesh.lines.append("usemtl stalk")
        mesh.tube([(.075, .035, .038), (root*.53, lift*.83, .030), (root, lift, .020),
                   (radius, height, .009)], put)
        folded_blade(mesh, put, center, width, -.50 if areca else -.36, yaw*.46, joint)
    write_materials(models, "feathers")
    write_mesh(models, name, mesh)
    faces = ("leaf", "back") if form == 3 else ("tip", "tip_back")
    return foliage_model(species, name, {"upper": texture_refs[faces[0]], "underside": texture_refs[faces[1]],
                                         "stalk": texture_refs["shaft"]})


def production():
    sheet = Image.new("RGB", (844, 516), "#182327")
    sheet_draw = ImageDraw.Draw(sheet)
    sheet_draw.text((22,13),"PATCH 19  /  B1 BOTANICAL MATERIALS   /   ORIGINAL 64 PX TEXTURES",fill="#ecf1e6")
    for row, (species, (base,scar,green,leaf_color,rib)) in enumerate(PALETTES.items()):
        textures = ASSETS/"textures/block/palms/tier1"/species
        textures.mkdir(parents=True,exist_ok=True)
        broad = species == "bismarckia_palm"
        areca = species == "areca_palm"
        sample = {"bark":bark(base,scar,13 if areca else 18,44),
                  "bark_alt":bark(color(base,9),scar,18 if areca else 23,90),
                  "shaft":bark(green,rib,11,70,True)}
        for name, alt, under in (("leaf",False,False),("back",False,True),
                                 ("tip",True,False),("tip_back",True,True)):
            sample[name] = fan(leaf_color,rib,alt,under) if broad else feathers(leaf_color,rib,areca,alt,under)
        sample["sapling"] = icon(sample["leaf"],base)
        for name, image in sample.items():
            image.save(textures/(name+".png"))
        y = 42 + 156*row
        sheet_draw.text((22,y+5),species.replace("_"," ").title(),fill="#e4ede8")
        for i,name in enumerate(("bark","bark_alt","shaft","leaf","back","sapling")):
            x = 22+i*137
            scaled=sample[name].resize((104,104),Image.Resampling.NEAREST)
            sheet.paste(scaled,(x,y+23),scaled)
            sheet_draw.text((x,y+132),name.replace("_"," "),fill="#bbc8c2")

        models = ASSETS/"models/block/palms/tier1"/species
        texture_refs = {name:f"{PREFIX}/{species}/{name}" for name in sample}
        texture_refs["particle"] = texture_refs["bark"]
        if species == "spindle_palm":
            profiles = [(5,5),(5,7),(7,9),(9,7),(7,5),(5,4)]
        elif broad:
            profiles = [(10,10),(10,10),(11,10),(10,10),(10,10),(8,8)]
        else:
            profiles = [(3.4,3.4),(3.4,3.4),(4,3.4),(3.4,3.4),(3.4,3.4),(3.4,3.0)]
        for part in ("base","stem","leaf"):
            variants = {}
            for form in range(6):
                if part == "base":
                    size = (8 if broad else 6) + min(form,3)
                    top = (1.7,3,5,9,10,11)[form]
                    elements = [box((8-size/2,0,8-size/2),(8+size/2,top,8+size/2),"bark")]
                    if form >= 2:
                        radius = 5 if broad else 1.7 if areca else 2.5
                        elements.append(box((8-radius,top,8-radius),(8+radius,16,8+radius),"bark"))
                    if form < 3:
                        elements += [plane(3+form,7+form*2,1,12,45,i*90) for i in range(4)]
                        elements += [box((7.5,1,7.5),(8.5,8+form,8.5),"shaft")]
                elif part == "stem":
                    surface = "shaft" if form == 5 else "bark_alt" if form == 1 and species != "spindle_palm" else "bark"
                    elements = stem(profiles[form],surface)
                else:
                    elements = crown(species,form)
                key=f"{part}_{form}"
                if broad and part == "leaf" and form == 4:
                    model = bismarckia_adult_crown(models, textures, texture_refs)
                elif not broad and part == "leaf" and form in (3, 4):
                    model = feather_extension(models, species, form, texture_refs)
                else:
                    model = {"ambientocclusion":False,"render_type":"minecraft:cutout",
                             "textures":texture_refs,"elements":elements}
                emit(models/(key+".json"),model)
                for direction,angle in FACING.items():
                    variants[f"facing={direction},form={form}"] = {"model":f"{PREFIX}/{species}/{key}","y":angle}
            emit(ASSETS/"blockstates"/f"{species}_{part}.json",{"variants":variants})
        emit(ASSETS/"models/item"/f"{species}_sapling.json",
             {"parent":"minecraft:item/generated","textures":{"layer0":texture_refs["sapling"]}})

    evidence = ROOT/"docs/palm-tier1/evidence"
    evidence.mkdir(parents=True,exist_ok=True)
    sheet.save(evidence/"b1-material-trials.png")


if __name__ == "__main__":
    production()
