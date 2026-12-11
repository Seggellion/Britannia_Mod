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
    ((0, .41, .94, 1.60, 2.19, 2.52, 2.42), (0, .21, .43, .48, .03, -1.00, -2.39)),
    ((0, .37, .91, 1.54, 2.14, 2.43, 2.25), (0, .15, .33, .24, -.26, -1.23, -2.63)),
)
UPRIGHT = (3, 71, 154, 221, 289)
SHOULDER = (16, 54, 91, 137, 171, 215, 254, 294, 334)
OLD = (9, 40, 74, 110, 144, 180, 218, 249, 281, 316, 347)
# The radius is structural wood. The standalone bases add decorative relief.
WOOD = (.326, .282, .276, .274, .270, .265, .248)
# The collar ends within its original occupied block. The crown and its
# woody support share this junction without adding a state or wood course.
COLLAR_TOP = .43


def curved_profile(samples, t):
    """Interpolate the older rachis without overshooting its crest or return."""
    slopes = [(b - a) / (end - start) for a, b, start, end in
              zip(samples, samples[1:], STEPS, STEPS[1:])]

    def tangent(left, right):
        return 2 * left * right / (left + right) if left * right > 0 else 0

    for i, (start, end) in enumerate(zip(STEPS, STEPS[1:])):
        if t <= end:
            span = end - start
            u = (t - start) / span
            m0 = tangent(slopes[max(0, i - 1)], slopes[i])
            m1 = tangent(slopes[i], slopes[min(i + 1, len(slopes) - 1)])
            return ((1-u)**2*((1+2*u)*samples[i] + u*span*m0)
                    + u**2*((3-2*u)*samples[i+1] + (u-1)*span*m1))
    return samples[-1]


def frond(mesh, bearing, grade, length, height, spread, roll, origin, seed):
    forward, lift = RANKS[grade]
    angle = radians(bearing)
    old = grade >= 3
    profile = curved_profile if old else interpolate

    def rib(t):
        return point(origin, angle, length*profile(forward,t), height*profile(lift,t), roll*sin(pi*t))

    def radius(t):
        return .042*(1-t)**.74+.006 if old else .039*(1-t)+.003

    mesh.lines.append("usemtl stalk")
    for a, b in zip(STEPS, STEPS[1:]):
        twig(mesh, rib(a), rib(b), radius(a), radius(b))

    # Start both rows on the rachis. Their proximal halves lift into a V in
    # the local leaf plane before the thin distal halves turn down.
    row_pairs = 17 if grade < 3 else 18
    for i in range(row_pairs):
        for side in (-1, 1):
            row_progress = i + (.26 if side > 0 else 0)
            s = row_progress / (row_pairs - .74 if old else row_pairs)
            # Carry the last pairs down the returning rachis so the blade
            # remains leafy where the tip was previously a bare line.
            t = .182 + .800*(s + .12*s*(1-s)) if old else .225 + .73*s
            taper = .73 if old else .82
            envelope = sin(pi*(.10+taper*s))**.77
            variation = 1 + .085*sin(i*2.41 + seed + side)
            reach = spread*(.15+.54*envelope)*variation
            if old:
                reach *= 1.06 + .16*sin(pi*s)
            start = rib(t)
            ahead = rib(min(1, t+(.018 if old else .026)))
            behind = rib(max(0,t-.018)) if old else start
            dx,dy,dz = (b-a for a,b in zip(behind,ahead))
            horizontal = sqrt(dx*dx + dz*dz)
            slope = sqrt(horizontal*horizontal + dy*dy)
            # The return can reverse radial travel near the oldest tip. The
            # leaf's left/right axis continues to use its original bearing.
            direction=(dx/slope,dy/slope,dz/slope)
            across=(cos(angle)*side,0,sin(angle)*side)
            up=(-sin(angle)*dy/slope, horizontal/slope, cos(angle)*dy/slope)
            row_lift = reach*(.39 + side*roll*.37 + .046*sin(i*.81 + seed))
            droop = reach*.36
            width = (.027+.069*envelope)*spread*(1-.21*s)
            sweep = .26+.16*s
            if old:
                # Roll the paired banks through the bend and retain width on
                # their descending section. The narrower ends still separate.
                row_lift = reach*(.37 + side*roll*.64 + .06*sin(i*.47 + seed))
                droop = reach*(.35 + .16*s)
                width = (.056+.098*envelope)*spread*(1-.18*s)
                sweep = .31+.18*s
                axial = sin(angle)*dx - cos(angle)*dz
                up = (-sin(angle)*dy/slope, axial/slope, cos(angle)*dy/slope)

            def offset(extend, rise, travel):
                return tuple(a+u*extend+v*rise+w*travel for a,u,v,w in zip(start,across,up,direction))

            blade_station = .36 if old else .48
            left = offset(reach*blade_station, row_lift, -.48*width+.06*reach)
            right = offset(reach*blade_station, row_lift*.88, .52*width+.06*reach)
            ridge = offset(reach*(blade_station+.03), row_lift*1.13, .06*reach)
            tip = offset(reach, row_lift*.77-droop, sweep*reach)
            hinge_left = offset(0, 0, -width*.21) if old else start
            hinge_right = offset(0, 0, width*.21) if old else start
            panels = ((hinge_left,left,tip,ridge), (hinge_right,ridge,tip,right))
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
            origin = point((.5,COLLAR_TOP-1-.055,.5), radians(bearing), .095+.029*layer,
                           (.12-.073*layer) + rng.uniform(-.058,.071), 0)
            reach = rng.uniform(.91,1.03) * (1 if wide else .954)
            if layer > 0:
                reach *= 1.075
            height = rng.uniform(.85, 1.00) if layer < 2 else rng.uniform(.87,1.06)
            if layer == 0:
                height *= 1.20
            elif layer == 1:
                height *= 1.08
            # A few older feathers descend nearer the shaft. The full outer
            # returns remain between them to carry the broad shoulder.
            if layer == 2 and index in (1,4,7,9):
                reach *= .83 + .035*(index%3)
                height *= 1.18 + .025*(index%2)
            spread, roll = rng.uniform(.90,1.10), rng.uniform(-.22,.22)
            if layer == 2:
                roll += .16*sin(index*2.1)
            frond(mesh,bearing,grade,reach,height,spread,roll,origin,index)
    return sum(map(len,ranks))


def ring(radius,y):
    return [(.5+radius*cos(i*pi/6),y,.5+radius*sin(i*pi/6)) for i in range(12)]


def stem(mesh, course, collar=False, *, collar_top=COLLAR_TOP):
    low, high = WOOD[course:course+2]
    if collar:
        high = .251
    mesh.lines.append("usemtl bark")
    top = collar_top if collar else 1
    rings = (ring(low,0), ring((low+high)/2,top*.51), ring(high,top))
    for level, (lower, upper) in enumerate(zip(rings,rings[1:])):
        for i in range(12):
            j = (i+1)%12
            uv = ((i/12,level/2),((i+1)/12,level/2),((i+1)/12,(level+1)/2),(i/12,(level+1)/2))
            mesh.face([lower[j],lower[i],upper[i],upper[j]], "stalk",
                      coordinates=(uv[1],uv[0],uv[3],uv[2]))

    # Alternate both phyllotaxis and wear through the joins. Boots can extend
    # into the next visual course. They never create woody or leaf claims.
    rng = Random(12949 + 193*course)
    boots = 12 if collar else 16
    for index in range(boots):
        bearing = radians(137.508*(course*16+index)+rng.uniform(-10,10))
        y = .014 + index/boots + rng.uniform(-.040,.040)
        if not course:
            y = max(.086,y)
        side = rng.uniform(.133,.176)
        drop = rng.uniform(.21,.31)
        front = rng.uniform(.424,.473) + (.018 if collar else 0)
        height = rng.uniform(.096,.182) + (.016 if collar else 0)
        tilt = rng.uniform(-.085,.085)
        if collar:
            band = .38 if collar_top == COLLAR_TOP else collar_top - .05
            y = max(.021, min(band, y*band + .031*sin(index*2.4)))
            height *= .63 + .17*sin(index*1.7)
            drop *= .78 + .18*cos(index*2.1)
            front += .025*sin(index*1.9)
            tilt += .13*sin(index*3.0+.3)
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
        fresh = (collar and index > 2 and index%4 != 2) or (not collar and course >= 3 and index%4 == 1)
        material = "boot_fresh" if fresh else "boot_worn"
        lip_material = "boot_worn" if collar and index%3 == 0 else "boot_rim"
        mesh.lines.append("usemtl "+material)
        mesh.face([heel,left,knee_left,knee_center], "stalk", coordinates=((.48,0),(0,.26),(.12,.40),(.55,.48)))
        mesh.face([heel,knee_center,knee_right,right], "stalk", coordinates=((.48,0),(.55,.48),(.92,.40),(.99,.25)))
        mesh.face([knee_center,knee_left,lip_left,lip_center], "stalk", coordinates=((.55,.48),(.12,.40),(.12,.87),(.55,1)))
        mesh.face([knee_center,lip_center,lip_right,knee_right], "stalk", coordinates=((.55,.48),(.55,1),(.92,.86),(.92,.40)))
        mesh.lines.append("usemtl boot_shadow")
        mesh.face([left,socket,lip_left,knee_left], "stalk", coordinates=((0,.18),(.43,1),(.12,.86),(.12,.40)))
        mesh.face([right,knee_right,lip_right,socket], "stalk", coordinates=((.9,0),(.92,.40),(.93,.86),(.40,1)))
        mesh.face([socket,lip_right,lip_center,lip_left], "stalk", coordinates=((.5,1),(.92,.86),(.55,.74),(.12,.86)))
        mesh.lines.append("usemtl " + lip_material)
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
