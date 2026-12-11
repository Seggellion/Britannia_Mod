"""Build the mature Butia odorata stem and layered feather crown."""

from argparse import ArgumentParser
from math import cos, pi, radians, sin, sqrt
from pathlib import Path
from random import Random

from PIL import Image

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, color, emit, foliage_model, write_mesh
from generate_palm_tier1_b2_assets import point, twig
from generate_palm_tier1_b4_assets import STEPS, interpolate
from generate_palm_tier1_habit_assets import CrownMesh


PINDO = "pindo_palm"
SURFACES = {
    "upper": (140, 157, 130),
    "underside": (160, 173, 146),
    "stalk": (148, 153, 108),
    "bark": (116, 107, 94),
    "boot_worn": (130, 118, 101),
    "boot_fresh": (153, 132, 103),
    "boot_shadow": (99, 88, 72),
    "boot_rim": (166, 147, 120),
}

# A narrow upright spear, two offset shoulder arches, and two older returns.
# Each pair describes radial advance and lift along the same continuous rib.
RANKS = (
    ((0, .13, .32, .56, .79, 1.02, 1.24), (0, .33, .64, .96, 1.23, 1.39, 1.39)),
    ((0, .30, .71, 1.17, 1.72, 2.18, 2.54), (0, .31, .65, .84, .74, .38, -.23)),
    ((0, .33, .76, 1.29, 1.88, 2.29, 2.62), (0, .29, .56, .63, .43, -.04, -.64)),
    ((0, .39, .87, 1.48, 2.10, 2.54, 2.43), (0, .20, .40, .30, -.34, -1.36, -2.55)),
    ((0, .35, .82, 1.42, 2.05, 2.45, 2.29), (0, .14, .25, .10, -.61, -1.67, -2.89)),
)
UPRIGHT = (3, 71, 154, 221, 289)
SHOULDER = (16, 54, 91, 137, 171, 215, 254, 294, 334)
OLD = (9, 40, 74, 110, 144, 180, 218, 249, 281, 316, 347)
# The radius is structural wood. The standalone bases add decorative relief.
WOOD = (.326, .282, .276, .274, .270, .265, .248)


def frond(mesh, bearing, grade, length, height, spread, roll, origin, seed):
    forward, lift = RANKS[grade]
    angle = radians(bearing)

    def rib(t):
        return point(origin, angle, length*interpolate(forward,t), height*interpolate(lift,t), roll*sin(pi*t))

    mesh.lines.append("usemtl stalk")
    rib_radius = .039 if grade < 3 else .045
    for a, b in zip(STEPS, STEPS[1:]):
        twig(mesh, rib(a), rib(b), rib_radius*(1-a)+.003, rib_radius*(1-b)+.003)

    # Start both rows on the rachis. Their proximal halves lift into a V in
    # the local leaf plane before the thin distal halves turn down.
    row_pairs = 17 if grade < 3 else 18
    for i in range(row_pairs):
        for side in (-1, 1):
            s = (i + (.26 if side > 0 else 0)) / row_pairs
            t = .225 + .73*s
            taper = .82 if grade < 3 else .77
            envelope = sin(pi*(.10+taper*s))**.77
            variation = 1 + .085*sin(i*2.41 + seed + side)
            reach = spread*(.15+.54*envelope)*variation
            if grade >= 3:
                reach *= 1.05 + .14*sin(pi*s)
            start = rib(t)
            ahead = rib(min(1, t+.026))
            dx,dy,dz = (b-a for a,b in zip(start,ahead))
            horizontal = sqrt(dx*dx + dz*dz)
            slope = sqrt(horizontal*horizontal + dy*dy)
            # The return can reverse radial travel near the oldest tip. The
            # leaf's left/right axis continues to use its original bearing.
            direction=(dx/slope,dy/slope,dz/slope)
            across=(cos(angle)*side,0,sin(angle)*side)
            up=(-sin(angle)*dy/slope, horizontal/slope, cos(angle)*dy/slope)
            row_lift = reach*(.39 + side*roll*.37 + .046*sin(i*.81 + seed))
            droop = reach*(.36 if grade < 3 else .49)
            width = (.027+.069*envelope)*spread*(1-.21*s)
            if grade >= 3:
                width *= 1.19 - .11*s

            def offset(extend, rise, travel):
                return tuple(a+u*extend+v*rise+w*travel for a,u,v,w in zip(start,across,up,direction))

            left = offset(reach*.48, row_lift, -.48*width+.06*reach)
            right = offset(reach*.48, row_lift*.88, .52*width+.06*reach)
            ridge = offset(reach*.51, row_lift*1.13, .06*reach)
            tip = offset(reach, row_lift*.77-droop, (.26+.16*s)*reach)
            panels = ((start,left,tip,ridge), (start,ridge,tip,right))
            uv = (((.5,.94),(.06,.54),(.5,.05),(.5,.49)), ((.5,.94),(.5,.49),(.5,.05),(.94,.54)))
            for vertices, texels in zip(panels,uv):
                mesh.lamina(vertices if side < 0 else vertices[::-1],
                            texels if side < 0 else texels[::-1], matched_normals=True)


def crown(mesh, wide):
    rng = Random(7113 if wide else 1927)
    ranks = (UPRIGHT, SHOULDER, OLD if wide else OLD[1:])
    for layer, bearings in enumerate(ranks):
        for index, azimuth in enumerate(bearings):
            bearing = azimuth + rng.uniform(-8,8) + (0 if wide else 13)
            grade = 0 if layer == 0 else 1 + 2*(layer-1) + index%2
            origin = point((.5,-.055,.5), radians(bearing), .095+.029*layer,
                           (.12-.073*layer) + rng.uniform(-.058,.071), 0)
            reach = rng.uniform(.91,1.03) * (1 if wide else .954)
            if layer > 0:
                reach *= 1.075
            height = rng.uniform(.85, 1.00) if layer < 2 else rng.uniform(.87,1.06)
            # A few older feathers descend nearer the shaft. The full outer
            # returns remain between them to carry the broad shoulder.
            if layer == 2 and index in (1,4,7,9):
                reach *= .83 + .035*(index%3)
                height *= 1.18 + .025*(index%2)
            frond(mesh,bearing,grade,reach,height, rng.uniform(.90,1.10), rng.uniform(-.22,.22), origin,index)
    return sum(map(len,ranks))


def ring(radius,y):
    return [(.5+radius*cos(i*pi/6),y,.5+radius*sin(i*pi/6)) for i in range(12)]


def stem(mesh, course, collar=False):
    low, high = WOOD[course:course+2]
    if collar:
        high = .251
    mesh.lines.append("usemtl bark")
    rings = (ring(low,0), ring((low+high)/2,.51), ring(high,1))
    for level, (lower, upper) in enumerate(zip(rings,rings[1:])):
        for i in range(12):
            j = (i+1)%12
            uv = ((i/12,level/2),((i+1)/12,level/2),((i+1)/12,(level+1)/2),(i/12,(level+1)/2))
            mesh.face([lower[j],lower[i],upper[i],upper[j]], "stalk",
                      coordinates=(uv[1],uv[0],uv[3],uv[2]))

    # Alternate both phyllotaxis and wear through the joins. Boots can extend
    # into the next visual course. They never create woody or leaf claims.
    rng = Random(12949 + 193*course)
    boots = 16
    for index in range(boots):
        bearing = radians(137.508*(course*boots+index)+rng.uniform(-10,10))
        y = .014 + index/boots + rng.uniform(-.040,.040)
        if not course:
            y = max(.086,y)
        side = rng.uniform(.133,.176)
        drop = rng.uniform(.21,.31)
        front = rng.uniform(.424,.473) + (.018 if collar else 0)
        height = rng.uniform(.096,.182) + (.016 if collar else 0)
        tilt = rng.uniform(-.085,.085)
        def surface(r, dy, u):
            return point((.5,y,.5), bearing, r, dy+u*tilt, u)
        heel = surface(low*.97, -min(y,drop), 0)
        left = surface((low+high)*.50,-.041,-side)
        right = surface((low+high)*.50,-.035,side*.88)
        knee_left = surface(front-.080, -.080, -side*.69)
        knee_center = surface(front-.038, -.109, side*.01)
        knee_right = surface(front-.078, -.061, side*.73)
        lip_left = surface(front-.045,height*.72,-side*.62)
        lip_center = surface(front,height*.95,side*.05)
        lip_right = surface(front-.027,height*.66,side*.74)
        socket = surface(high*.86,height+.026,0)
        fresh = (collar and index > 2) or (course >= 3 and index % 4 == 1)
        material = "boot_fresh" if fresh else "boot_worn"
        mesh.lines.append("usemtl "+material)
        mesh.face([heel,left,knee_left,knee_center], "stalk", coordinates=((.48,0),(0,.26),(.12,.40),(.55,.48)))
        mesh.face([heel,knee_center,knee_right,right], "stalk", coordinates=((.48,0),(.55,.48),(.92,.40),(.99,.25)))
        mesh.face([knee_center,knee_left,lip_left,lip_center], "stalk", coordinates=((.55,.48),(.12,.40),(.12,.87),(.55,1)))
        mesh.face([knee_center,lip_center,lip_right,knee_right], "stalk", coordinates=((.55,.48),(.55,1),(.92,.86),(.92,.40)))
        mesh.lines.append("usemtl boot_shadow")
        mesh.face([left,socket,lip_left,knee_left], "stalk", coordinates=((0,.18),(.43,1),(.12,.86),(.12,.40)))
        mesh.face([right,knee_right,lip_right,socket], "stalk", coordinates=((.9,0),(.92,.40),(.93,.86),(.40,1)))
        mesh.face([socket,lip_right,lip_center,lip_left], "stalk", coordinates=((.5,1),(.92,.86),(.55,.74),(.12,.86)))
        mesh.lines.append("usemtl boot_rim")
        mesh.face([lip_left,lip_center,lip_right],"stalk",coordinates=((0,.79),(.5,.94),(1,.76)))


def texture(path, surface, palette):
    image = Image.new("RGB", (64,64))
    rng = Random("pindo mature " + surface)
    for y in range(63):
        for x in range(63):
            if surface in ("upper","underside","stalk"):
                v = -10*cos(x*2*pi/63)**2 + 9*max(0,1-abs(x-31)/4)
                v += 7*sin(x*.61) + 3*sin(y*.19)
            elif surface == "bark":
                wave = (4*y/63 + .21*sin(x*2*pi/63) + .16*sin(x*6*pi/63))%1
                v = -19 if wave < .15 else 4
                v += 6*cos(x*16*pi/63)+5*sin(x*38*pi/63+y*.36)
            else:
                # Individual boot UVs run from the attached heel to its lip.
                v = .37*y-11+7*cos(x*.35)+7*sin(x*1.13+y*.12)
                v -= 14*max(0,1-abs(x-31)/9)
            image.putpixel((x,y),color(palette,int(v)+rng.randint(-5,5)))
    for x in range(63):
        image.putpixel((x,63), image.getpixel((x,0)))
    for y in range(64):
        image.putpixel((63,y), image.getpixel((0,y)))
    image.save(path)


def generate(assets):
    folder = f"block/palms/tier1/{PINDO}"
    models = assets / "models" / folder
    materials = assets / "textures" / folder
    models.mkdir(parents=True,exist_ok=True)
    materials.mkdir(parents=True,exist_ok=True)
    material_name = "pindo_adult.mtl"
    (models/material_name).write_text("".join(f"newmtl {name}\nKd 1 1 1\nd 1\nmap_Kd #{name}\n" for name in SURFACES), encoding="ascii")
    refs = {surface: f"{PREFIX}/{PINDO}/adult_{surface}" for surface in SURFACES}
    for surface,palette in SURFACES.items():
        texture(materials/f"adult_{surface}.png",surface,palette)
    sections = ["compact","wide", "base", "stem_1", "stem_2", "stem_3", "stem_4", "collar_4", "collar_5"]
    for section in sections:
        name = "adult_" + section
        mesh = CrownMesh(name)
        mesh.lines[1] = "mtllib " + material_name
        if section in ("compact","wide"):
            print(section, crown(mesh,section=="wide"),"complete fronds")
        else:
            stem(mesh, int(section[-1]) if section != "base" else 0, section.startswith("collar"))
        write_mesh(models,name,mesh)
        for direction,angle in FACING.items():
            model = foliage_model(PINDO,name,refs)
            if angle:
                model["transform"] = {"origin": "corner", "rotation": {"y":-angle}}
            emit(models/f"{name}_{direction}.json",model)


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ASSETS)
    generate(parser.parse_args().output)
