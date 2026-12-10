"""Author the two coconut trials, paired bend meshes, and dwarf fan variants."""
import json
import math
import random

from PIL import Image

from generate_coconut_crown_assets import (
    ASSETS, FACINGS, MODELS, ROLES, TEXTURES, UV, Mesh, crown_mesh, world_put, shaped_frond,
)

GROVE = MODELS / "grove"
UV.update({
    "old_top": (.53, .26, .96, .46),
    "old_bottom": (.53, .06, .96, .23),
    "bark": (.005, .005, .995, .995),
    "sheath_grove": (.54, .47, .96, .49),
})


class GroveBlades(Mesh):
    old = False

    def face(self, points, material):
        super().face(points, "sheath_grove" if material == "sheath" else material)

    def leaflet(self, put, r, y, reach, sweep, hang, sign, width=.065):
        # Each blade has a raised midrib and two sloped halves. Keep the tip narrow
        # and broad mid-blades near each other without burying the gaps between fronds.
        pitch = 1.04 if sign > 0 else .89
        reach *= 1.16 * pitch
        sweep *= .79 if sign < 0 else .93
        hang *= pitch
        breadth = 1.54 * width
        root = put(r, y, 0)
        tip = put(r + sweep, y - hang, sign * reach)
        mid = put(r + sweep * .53, y - hang * .41 + .024, sign * reach * .57)
        leading = put(r + sweep * .53 - breadth * .66, y - hang * .49, sign * reach * .55)
        trailing = put(r + sweep * .53 + breadth * .66, y - hang * .53, sign * reach * .62)
        for vane in ([root, leading, tip, mid], [root, mid, tip, trailing]):
            a, b, c = vane[:3]
            if (b[2]-a[2])*(c[0]-a[0]) - (b[0]-a[0])*(c[2]-a[2]) < 0:
                vane.reverse()
            self.face(vane, "old_top" if self.old else "leaf_top")
            self.face(vane[::-1], "old_bottom" if self.old else "leaf_bottom")


def coconut(role, layered):
    mesh = crown_mesh(role, GroveBlades)
    if not layered or role not in ("crown", "young"):
        return mesh

    # Uneven rings of upright and low, arching leaves between the existing four
    # full-length runs. The low tips stop above the fruit interaction level.
    adult = role == "crown"
    for i, angle in enumerate((.33, 1.81, 3.18, 4.76, 5.75)):
        end = (1.10, 1.35, 1.31, 1.18, 1.02)[i] if adult else .81
        high = (.73, .60, .66, .53, .83)[i]
        put = world_put(angle)
        shaped_frond(mesh, put, [(.08,.10,.064),(.30,.41,.046),(.61,high,.026),(end,high-.14,.008)],
                     [.37,.48,.58,.69,.78] if adult else [.35,.44,.53,.62],
                     (.27,.12), .11, .14)
    if adult:
        for i, angle in enumerate((.79, 2.28, 3.98, 5.43)):
            mesh.old = i in (1, 3)
            end = (1.49,1.43,1.58,1.38)[i]
            put = world_put(angle)
            shaped_frond(mesh, put, [(.09,.045,.068),(.37,.20,.047),(.78,.05,.028),
                                    (1.12,-.27,.019),(end,-.64-.05*i,.007)],
                         [.45,.55,.65,.75,.85,.95,1.06,1.17,1.28], (.33,.15), .14, .16)
    return mesh


def grove_textures():
    for suffix, color in (("a", (65,103,42)), ("b", (86,117,51))):
        image = Image.new("RGBA", (64,64))
        rng = random.Random(214)
        for y in range(64):
            for x in range(64):
                noise = rng.randrange(-4,5) + 3 * math.sin(y/5 + x/7)
                if y < 32:
                    # Longitudinal fibers and a brighter rib on top, a cooler underside.
                    fiber = 4 * math.sin(x * 1.44 + y * .14)
                    rib = 9 if 14 <= (x % 32) <= 17 else 0
                    side = (9, 11, 6) if x >= 32 else (0, 0, 0)
                    rgb = tuple(round(c + noise + fiber + rib + d) for c,d in zip(color,side))
                elif x < 32:
                    rgb = (round(125+noise), round(144+noise), round(73+noise))
                else:
                    rgb = tuple(round(k+noise+(x%5==0)*4) for k in
                                ((101, 81, 47) if y in (32,33,34) else (133,115,58) if y < 47 else (111,96,57)))
                image.putpixel((x,y),(*rgb,255))
        image.save(TEXTURES / f"coconut_grove_{suffix}.png")


def bend_mesh(enter):
    mesh = Mesh("enter" if enter else "exit")
    y0, y1, z0, z1 = (0,.5,.5,0) if enter else (.5,1,1,.5)
    ring = ((-.25,-.25),(.25,-.25),(.25,.25),(-.25,.25))
    for i, (x0,d0) in enumerate(ring):
        x1,d1 = ring[(i+1)%4]
        mesh.face([(.5+x1,y0,z0+d1),(.5+x0,y0,z0+d0),
                   (.5+x0,y1,z1+d0),(.5+x1,y1,z1+d1)], "bark")
    return mesh


def dwarf_fan(habit, pitch):
    mesh = Mesh(f"fan_{habit}_{pitch}")
    central = pitch == 2
    y = (.46,.59,.43)[habit-1] + (0,.15)[pitch] if not central else (.25,.42,.31)[habit-1]
    base_y = .1 if not central else -.96
    hinge = (.5,y,.47 if not central else .50)
    # Stalks lean from a shared foot into the blade. Central fans occupy the
    # block above the crown and reach into the base.
    def put(r, rise, across):
        if central:
            return (.50+across+(habit-2)*r*.12, rise, .59-r*.26)
        return (.50+across+(habit-2)*r*.055, rise, 1.39-r)
    mesh.tube([(0,base_y,.046),(.52, (base_y+y)*.47,.033),(.92 if not central else .35,y,.023)],put)
    ox, oy, oz = hinge
    half = (1.25, 1.04, 1.37)[habit-1]
    length = (.59, .65, .58)[habit-1]
    for side in (-1,1):
        spacing = (7,6,6)[habit-1] + (habit == 3 and side > 0)
        split = (.085,.16,.11)[habit-1]
        for finger in range(spacing):
            start = split + half * finger/spacing
            end = split + half * (finger+1)/spacing
            middle = (start+end)*.5 + .018*math.sin(finger*3+habit+side)
            blade = length*(1-.22*finger/spacing) * (1+.11*math.sin(finger*2+habit))
            ridge = .042 if finger%2==0 else .025
            def point(a, distance, pleat=0):
                dx = side * math.sin(a)*distance
                rise = math.cos(a)*distance
                tilt = (.45,.23,.61)[habit-1] + (.16 if pitch == 0 else -.10)
                return (ox+dx, oy+rise*(1-tilt*.45)-.17*distance**2, oz-rise*tilt+pleat)
            low = point(start, .075)
            high = point(end, .075)
            pleat = point(middle, blade*.60, ridge)
            tip = point(middle, blade)
            inner = length * (.44 if finger == 0 else .57)
            for face in ([low,point(start,inner),tip,pleat],
                         [pleat,tip,point(end,length*.57),high],
                         [low,pleat,high,(ox,oy,oz)]):
                mesh.face(face,"leaf_top")
                mesh.face(face[::-1],"leaf_bottom")
    return mesh


def write_mesh(name, mesh, textures):
    (GROVE/f"{name}.obj").write_text("\n".join(mesh.lines).replace(
        "mtllib coconut_crown.mtl", "mtllib grove.mtl")+"\n", encoding="ascii")
    for suffix, texture in zip("ab",textures):
        texture = f"britannia_mod:block/palms/{texture}"
        model = {"loader": "neoforge:obj", "model": f"britannia_mod:models/block/palms/grove/{name}.obj",
                 "render_type": "minecraft:cutout", "textures": {"surface": texture, "particle": texture},
                 "automatic_culling": False, "flip_v": True, "shade_quads": False}
        (GROVE/f"{name}_{suffix}.json").write_text(json.dumps(model,indent=2)+"\n", encoding="ascii")


def part(fields, model, rotation):
    result = {"model": f"britannia_mod:block/palms/{model}"}
    if rotation:
        result["y"] = rotation
    return {"when": fields, "apply": result}


def blockstate(name, parts):
    target = ASSETS/"blockstates"/f"{name}.json"
    target.write_text('{\n  "multipart": [\n'+",\n".join(
        "    "+json.dumps(row,separators=(",",":")) for row in parts)+"\n  ]\n}\n", encoding="ascii")


def main():
    GROVE.mkdir(parents=True,exist_ok=True)
    (GROVE/"grove.mtl").write_text("newmtl crown\nKd 1 1 1\nd 1\nmap_Kd #surface\n", encoding="ascii")
    grove_textures()
    for role in ROLES:
        write_mesh(f"cover_{role}", coconut(role,False), ("coconut_grove_a","coconut_grove_b"))
    for role in ("young","crown"):
        write_mesh(f"layer_{role}", coconut(role,True), ("coconut_grove_a","coconut_grove_b"))
    for end in ("enter","exit"):
        write_mesh(f"bend_{end}", bend_mesh(end=="enter"), ("coconut_trunk_a","coconut_trunk_b"))
    # Dwarf fans use the same native 64px palette density, with original geometry.
    for habit in range(1,4):
        for pitch in range(3):
            write_mesh(f"dwarf_{habit}_{pitch}", dwarf_fan(habit,pitch), ("dwarf_grove_a","dwarf_grove_b"))
    for suffix, values in zip("ab",((62,101,64),(75,111,63))):
        im=Image.new("RGBA",(64,64))
        for y in range(64):
            for x in range(64):
                d=round(6*math.sin(x*1.8)+4*math.sin(y/6)+.25*(16-x%32))
                rgb = (87+d,115+d,61+d) if y >= 32 else tuple(v+d+(8 if x < 32 else -5) for v in values)
                im.putpixel((x,y),(*rgb,255))
        im.save(TEXTURES/f"dwarf_grove_{suffix}.png")

    crown, trunk, dwarf = [], [], []
    for i, facing in enumerate(FACINGS):
        for form in map(str,range(6)):
            f={"facing":facing,"form":form}
            crown.append(part({**f,"section":"legacy"},f"coconut_palm_frond_{form}",i*90))
            trunk.append(part({**f,"segment":"vertical"},f"coconut_palm_trunk_{int(form) if int(form) < 4 else int(form)%2}",i*90))
            dwarf.append(part({**f,"outline":"0"},f"dwarf_palmetto_fan_{form}",i*90))
        for forms,suffix in (("0|2|4","a"),("1|3|5","b")):
            f={"facing":facing,"form":forms}
            for end in ("enter","exit"):
                trunk.append(part({**f,"segment":end},f"grove/bend_{end}_{suffix}",i*90))
            for role in ROLES:
                crown.append(part({**f,"section":role,"art":"classic"},f"coconut_crown/{role}_{suffix}",i*90))
                if role in ("young","crown"):
                    crown.append(part({**f,"section":role,"art":"coverage"},f"grove/cover_{role}_{suffix}",i*90))
                    crown.append(part({**f,"section":role,"art":"layered"},f"grove/layer_{role}_{suffix}",i*90))
                else:
                    crown.append(part({**f,"section":role,"art":"coverage|layered"},f"grove/cover_{role}_{suffix}",i*90))
        for habit in range(1,4):
            for form in range(6):
                suffix="ab"[form%2]
                dwarf.append(part({"facing":facing,"form":str(form),"outline":str(habit)},
                                  f"grove/dwarf_{habit}_{form//2}_{suffix}",i*90))
    blockstate("coconut_palm_frond",crown)
    blockstate("coconut_palm_trunk",trunk)
    blockstate("dwarf_palmetto_fan",dwarf)


if __name__ == "__main__":
    main()
