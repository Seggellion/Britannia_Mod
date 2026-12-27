"""Generate the original B4 feather-palm meshes and 64 px materials."""
from argparse import ArgumentParser
from dataclasses import dataclass, replace
from math import cos, pi, radians, sin
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, color, emit, foliage_model, write_mesh
from generate_palm_tier1_b2_assets import point, twig
from generate_palm_tier1_habit_assets import CrownMesh


@dataclass(frozen=True)
class Profile:
    radius: float
    length: float
    pinna: float
    pairs: int
    spacing: float
    arch: float
    hanging: float
    bark: tuple[int, int, int]
    leaf: tuple[int, int, int]
    under: tuple[int, int, int]
    scar: float


CANARY = "canary_island_date_palm"
SYLVESTER = "sylvester_date_palm"
MEDJOOL = "medjool_palm"
ROEBELENII = "roebelenii_palm"
PINDO = "pindo_palm"
PROFILES = {
    CANARY: Profile(.38, 3.74, .76, 14, 1.10, 1.27, 1.55, (118, 93, 69), (76, 121, 43), (110, 139, 74), .10),
    SYLVESTER: Profile(.244, 2.87, .58, 12, .79, .97, .81, (134, 103, 73), (104, 134, 99), (138, 156, 121), .20),
    MEDJOOL: Profile(.263, 2.56, .62, 12, 1.04, 1.30, .73, (138, 117, 88), (86, 124, 77), (122, 148, 102), .13),
    ROEBELENII: Profile(.131, 1.83, .36, 13, .77, .79, .74, (101, 83, 64), (68, 125, 49), (109, 149, 84), .058),
    PINDO: Profile(.322, 2.91, .64, 12, .83, .98, 1.63, (119, 108, 91), (98, 136, 120), (139, 160, 142), .16),
}
SURFACES = ("upper", "underside", "stalk", "bark", "old_leaf")
STEPS = (0, .18, .37, .57, .76, .90, 1)
# Distance and height at successive points along the emerging, intermediate and old rachises.
RANKS = (
    ((0,.12,.31,.53,.74,.89,1), (0,.61,1.11,1.50,1.75,1.81,1.77)),
    ((0,.18,.37,.57,.76,.90,1), (0,.28,.59,.76,.74,.59,.37)),
    ((0,.21,.44,.65,.82,.93,1), (0,.13,.25,.19,-.10,-.52,-1)),
)
PINDO_OLD = ((0,.25,.52,.73,.86,.88,.79), (0,.23,.42,.34,-.09,-.62,-1))
# Mature Roebelenii's older leaves turn down while the blade is still broad.
# The two outer sections begin their descent at different points on the arch.
ROEBELENII_OLD = {
    3: ((0,.23,.45,.65,.79,.87,.93), (0,.13,.25,.12,-.43,-1.05,-1.75), .90),
    4: ((0,.22,.43,.63,.78,.90,.96), (0,.16,.28,.23,-.20,-.78,-1.50), .90),
}
# Rachises for the shorter adult. The shoulder reaches full width before
# older fronds fall through the front and sides of the crown.
ROEBELENII_SHAGGY = (
    ((0,.10,.26,.45,.65,.83,1), (0,.46,.92,1.22,1.43,1.48,1.44), .69),
    ((0,.23,.49,.78,1.03,1.18,1.24), (0,.28,.54,.65,.59,.29,-.23), 1.04),
    ((0,.24,.50,.71,.87,.96,.99), (0,.11,.19,.00,-.49,-1.12,-1.74), 1.02),
    ((0,.22,.48,.73,.95,1.10,1.12), (0,.17,.36,.36,.03,-.53,-1.19), 1.00),
)
ROEBELENII_HEART = (
    (-25,0,.91,-.11), (107,0,.99,.16), (217,0,.90,-.13),
    (24,1,.84,.17), (152,1,.77,-.13), (287,1,.88,.12),
)
ROEBELENII_SHOULDER = ((-27,1,1.00,.11), (19,2,.99,-.16), (-5,3,.91,.14))
ROEBELENII_SHOULDER_TURN = ((-21,1,.99,-.13), (31,2,.86,.19), (1,3,.94,-.10))
# These arches retain the long lower ranks. Upper feathers rise through the
# leafy middle and begin bending at different distances from the growing point.
ROEBELENII_RISING_HEART = {
    0: ((0,.15,.34,.56,.78,.96,1.12), (0,.56,1.00,1.43,1.79,1.83,1.62), .78),
    1: ((0,.16,.37,.62,.88,1.06,1.19), (0,.60,1.11,1.55,1.74,1.59,1.23), .78),
    3: (ROEBELENII_SHAGGY[1][0], (0,.54,1.03,1.52,1.66,1.10,.26), 1.04),
    4: (ROEBELENII_SHAGGY[1][0], (0,.40,.86,1.13,1.42,1.14,.35), 1.04),
    5: (ROEBELENII_SHAGGY[1][0], (0,.53,1.05,1.55,1.46,.95,.17), 1.04),
}
ROEBELENII_RISING_SHOULDERS = {
    (3,False): (0,.48,.98,1.37,1.24,.70,-.32),
    (3,True): (0,.38,.74,1.06,1.19,.79,-.26),
    (4,False): (0,.46,.88,1.26,1.49,.94,-.38),
    (4,True): (0,.55,1.10,1.57,1.00,.37,-.45),
}
# The rear feather rises inside the crests. Its shorter oblique neighbor
# overlaps the center at a lower elevation and leaves openings at the tips.
ROEBELENII_INNER_LAYERS = {
    2: (-22, -.12, .50, ((0,.14,.36,.61,.91,1.04,1.11), (0,.51,.93,1.37,1.72,1.58,1.02), .86)),
    3: (76, .22, .53, ((0,.16,.37,.57,.78,.91,1.04), (0,.41,.87,1.27,1.52,1.45,.79), .86)),
}
# Medjool's upright center, high shoulders and curled older fronds.
# Each tuple supplies the normalized reach, lift and radial scale of one rank.
MEDJOOL_MATURE_CURVES = (
    ((0,.07,.20,.37,.56,.74,.87), (0,.58,1.15,1.68,1.99,2.13,2.12), .72),
    ((0,.10,.31,.67,1.00,1.28,1.39), (0,.53,1.02,1.39,1.59,1.51,1.24), .92),
    ((0,.14,.41,.78,1.13,1.37,1.45), (0,.38,.70,.94,.99,.85,.42), 1.03),
    ((0,.19,.43,.67,.83,.91,.90), (0,.17,.43,.56,.40,.12,-.26), .90),
)
MEDJOOL_CENTER = (
    (-22,0,.94,-.13), (79,0,.87,.18), (167,0,.95,.09), (257,0,.90,-.17),
    (60,1,.91,.23), (227,1,.94,-.25), (311,1,.91,.18),
)
MEDJOOL_OUTER = (
    (-24,1,.89,-.27), (8,2,.99,.20), (33,3,.76,-.13),
)
MEDJOOL_OUTER_ACROSS = (
    (-12,1,.81,.20), (17,2,.95,-.30), (37,3,.82,.15),
)
# The widest crosswise middle fronds carry the spread. The other middle
# and lower fronds turn down at different points along their existing bearings.
MEDJOOL_OUTER_DEPTH = {
    2: ((0,.14,.41,.78,1.13,1.32,1.38), (0,.38,.70,.94,.83,.33,-.47), 1.03),
    3: ((0,.19,.46,.86,1.23,1.50,1.62), (0,.17,.51,.66,.30,-.77,-2.25), .90),
}
MEDJOOL_ACROSS_DEPTH = {
    3: ((0,.19,.54,1.01,1.32,1.40,1.33), (0,.17,.63,.58,-.20,-1.29,-2.60), .90),
}


# Sylvester keeps a low rounded center with gently arched shoulders. The older
# rachises occupy the underside without the long hanging sweep on Medjool.
SYLVESTER_CROWN_CURVES = (
    ((0,.15,.36,.58,.76,.90,1), (0,.39,.77,1.06,1.29,1.41,1.42), .65),
    ((0,.19,.39,.59,.79,.94,1.04), (0,.20,.48,.66,.69,.56,.31), 1.00),
    ((0,.20,.41,.61,.81,.94,1.02), (0,.10,.26,.24,.04,-.41,-1.21), .91),
    # Shorter rising feathers cross the center without extending the shoulders.
    ((0,.11,.28,.50,.72,.88,1), (0,.46,.76,.97,1.08,1.02,.87), .58),
    # The older inner rachises turn down at different distances. Most of the
    # descent takes place while the rib still carries full-length leaflets.
    ((0,.23,.46,.60,.70,.77,.84), (0,.09,.10,-.53,-1.53,-2.53,-2.98), .76),
    ((0,.22,.43,.61,.74,.80,.87), (0,.12,.18,-.33,-1.02,-1.92,-2.66), .78),
    ((0,.19,.42,.63,.76,.84,.89), (0,.14,.20,-.09,-.81,-1.58,-2.30), .83),
)
SYLVESTER_CROWN = (
    (-24,3,.96,.30), (119,0,.83,.24), (242,3,.90,-.32),
    (22,1,.94,.21), (90,1,.99,-.31), (159,1,.91,.27),
    (230,1,.92,-.23), (301,1,.97,.28),
    (64,6,.88,-.24), (131,4,.85,.37), (210,5,.90,-.39), (274,2,.92,.30),
    (183,3,.92,-.31),
)


def interpolate(values, t):
    for i, end in enumerate(STEPS[1:]):
        if t <= end:
            fraction = (t - STEPS[i]) / (end - STEPS[i])
            return values[i] + (values[i+1] - values[i]) * fraction
    return values[-1]


def frond(mesh, species, profile, origin, bearing, age, scale, roll, *, mature_curve=None, pendant=0, pinna_planes=0):
    """Run the petiole and leaflets along the same curved centerline."""
    if mature_curve is None:
        horizontal, height = PINDO_OLD if species == PINDO and age == 2 else RANKS[age]
        radial_scale = (.67, 1, .90)[age]
    else:
        horizontal, height, radial_scale = mature_curve
    advance = radial_scale * profile.length * scale
    angle = radians(bearing)

    def frame(t, extension=0, lift=0):
        vertical = interpolate(height, t)
        vertical *= profile.hanging if vertical < 0 else profile.arch
        return point(origin, angle, interpolate(horizontal, t) * advance,
                     vertical * scale + lift + extension * roll, extension)

    mesh.lines.append("usemtl stalk")
    radius = (.03 + profile.radius * .07) * scale
    for i, (a, b) in enumerate(zip(STEPS, STEPS[1:])):
        twig(mesh, frame(a), frame(b), radius*(1-i/7), radius*(1-(i+1)/7))

    for i in range(profile.pairs):
        for side in (-1, 1):
            t = .24 + .71 * (i + (.25 if side == 1 else 0)) / profile.pairs
            envelope = sin(pi * (t-.18)/.82)**.72
            reach = profile.pinna * scale * envelope * (1 + .07*sin(i*2.4 + side))
            width = advance / profile.pairs * profile.spacing * envelope
            sweep = (.175 if species == MEDJOOL else .119) * envelope
            angle_shift = (.045 * sin(i*2.8) if species in (MEDJOOL, SYLVESTER) else .025)
            tip_drop = (-.31 if species == ROEBELENII else -.20) * reach + reach*angle_shift
            tip_drop -= pendant * reach
            if pinna_planes:
                # Stagger neighboring pinnae around the rib while keeping their forward sweep.
                phase = i*2.41 + side*.68 + angle
                tip_drop += reach * pinna_planes * sin(phase)
                sweep *= 1 + .16*cos(phase)
            hinge = frame(t)
            left = frame(t+sweep*.46-width/advance*.45, side*reach*.49, tip_drop*.55)
            right = frame(t+sweep*.46+width/advance*.55, side*reach*.49, tip_drop*.55)
            rib = frame(t+sweep*.46, side*reach*.49, tip_drop*.56-.077*reach)
            tip = frame(t+sweep, side*reach*(1-.20*pendant), tip_drop)
            panels = ((hinge,left,tip,rib), (hinge,rib,tip,right))
            texels = (((.5,.96),(.08,.56),(.50,.07),(.50,.51)), ((.5,.96),(.50,.51),(.50,.07),(.92,.56)))
            for panel, uv in zip(panels, texels):
                mesh.lamina(panel if side < 0 else panel[::-1], uv if side < 0 else uv[::-1], matched_normals=True)


def crown(mesh, species, p, form, study, *, adult_roebelenii=False):
    sylvester_crown = species == SYLVESTER and form in (2, 5)
    if study and form in (0, 1):
        leaves = [(22, 1, 1, -.13)]
        if form == 1:
            leaves += [(-16, 2, .91, .15)]
        origin = (.5, .16, .5)
    elif form in (3, 4):
        normal = ((-22, 1, .96, -.13), (19, 2, .99, .16))
        layouts = {
            CANARY: ((-28,1,1.00,-.12), (24,1,.91,.16), (11,2,1.00,.17), (-15,2,.79,-.16)),
            SYLVESTER: ((-28,1,1,.24), (25,2,.85,-.20)),
            MEDJOOL: ((-30,1,.86,.16), (1,1,.77,-.19), (32,2,.71,.24)),
            ROEBELENII: ((-26,1,.98,.19), (19,2,.93,-.10), (3,1,.69,-.18)),
            PINDO: ((-23,1,.99,-.19), (19,2,1,.17), (-9,2,.87,-.21)),
        }
        leaves = layouts[species] if form == 3 else [
            (a+9, age, size*.91, -roll) for a,age,size,roll in (layouts[species] if species != CANARY else normal)]
        origin = (.5, .026, 1.5)
    elif form == 0:
        count = 7 if species == CANARY else 5
        leaves = [(i*137.5, i%2, .38+(i%3)*.03, (-1)**i*.16) for i in range(count)]
        origin = (.5, -.77, .5)
    elif form == 1:
        count = 8 if species == CANARY else 6
        leaves = [(i*137.5, i%3 if species in (PINDO,CANARY) else i%2, .54+(i%3)*.045, (-1)**i*.15)
                  for i in range(count)]
        origin = (.5, .012, .5)
    elif sylvester_crown:
        leaves = SYLVESTER_CROWN if form == 5 else [
            (bearing + 13, rank, size * .94, -roll) for bearing, rank, size, roll in SYLVESTER_CROWN
        ]
        origin = (.5, .027, .5)
        p = replace(p, pairs=13, spacing=.86)
    else:
        count = {CANARY:7, SYLVESTER:4, MEDJOOL:7, ROEBELENII:6, PINDO:4}[species]
        upright = {CANARY:5, SYLVESTER:2, MEDJOOL:6, ROEBELENII:3, PINDO:3}[species]
        leaves = [(i*137.5, 0 if i < upright else 1,
                   (.83 if form == 5 else .73)+(i%3)*.046, (-1)**i*.18) for i in range(count)]
        origin = (.5, .027, .5)
    for index, (angle, age, size, roll) in enumerate(leaves):
        # Offset the heel a short way along each bearing. It still intersects the stem.
        heel = point(origin, radians(angle), 0 if form == 0 else p.radius*.50, .016*(index%3), 0)
        curve = SYLVESTER_CROWN_CURVES[age] if sylvester_crown else None
        leaf_profile = p
        if sylvester_crown and age == 3:
            leaf_profile = replace(p, pinna=.87, spacing=.95)
        elif sylvester_crown and age >= 4:
            leaf_profile = replace(p, pinna=.74)
        elif adult_roebelenii and age == 2:
            curve = ROEBELENII_OLD[form]
            leaf_profile = replace(p, pinna=.49, spacing=.94)
        frond(mesh, species, leaf_profile, heel, angle, age, size, roll, mature_curve=curve)


def emit_roebelenii_crown(assets):
    models = assets / "models/block/palms/tier1" / ROEBELENII
    models.mkdir(parents=True, exist_ok=True)
    textures = {surface: f"{PREFIX}/{ROEBELENII}/{surface}" for surface in SURFACES}
    for form in ROEBELENII_OLD:
        name = f"mature_leaf_{form}"
        mesh = CrownMesh(name)
        crown(mesh, ROEBELENII, PROFILES[ROEBELENII], form, study=False, adult_roebelenii=True)
        write_mesh(models, name, mesh)
        for facing, angle in FACING.items():
            model = foliage_model(ROEBELENII, name, textures)
            if angle:
                model["transform"] = {"origin": "corner", "rotation": {"y": -angle}}
            emit(models / f"{name}_{facing}.json", model)


def emit_shaggy_roebelenii(assets):
    models = assets / "models/block/palms/tier1" / ROEBELENII
    models.mkdir(parents=True, exist_ok=True)
    textures = {surface: f"{PREFIX}/{ROEBELENII}/{surface}" for surface in SURFACES}
    profile = PROFILES[ROEBELENII]
    pendant_profile = replace(profile, pinna=.62, spacing=.74, pairs=17)
    young_arch_profile = replace(profile, pinna=.43)
    for form, alternate in ((2,False), (3,False), (3,True), (4,False), (4,True), (5,False)):
        name = f"shaggy_leaf_{form}" + ("_turn" if alternate else "")
        mesh = CrownMesh(name)
        outer = form in (3,4)
        origin = (.5,.027,1.5 if outer else .5)
        leaves = ROEBELENII_HEART
        if outer:
            leaves = ROEBELENII_SHOULDER_TURN if alternate else ROEBELENII_SHOULDER
        for index, (bearing, rank, size, roll) in enumerate(leaves):
            inner = None if outer else ROEBELENII_INNER_LAYERS.get(index)
            if inner is not None:
                bearing, roll, pinna, inner_curve = inner
            if form in (2,4):
                bearing += 8 if outer else 13
                size *= .94
                roll = -roll
            heel = point(origin,radians(bearing),profile.radius*.50,.013*(index%3),0)
            curve = ROEBELENII_SHAGGY[rank]
            blade = pendant_profile if rank else profile
            if outer and rank == 1:
                curve = (curve[0], ROEBELENII_RISING_SHOULDERS[form,alternate], curve[2])
            elif not outer and index in ROEBELENII_RISING_HEART:
                curve = ROEBELENII_RISING_HEART[index]
                if rank == 0:
                    blade = young_arch_profile
            if inner is not None:
                curve = inner_curve
                blade = replace(blade, pinna=pinna)
            frond(mesh,ROEBELENII,blade,heel,bearing,min(rank,2),size,roll,
                  mature_curve=curve,pendant=(0,.47,.89,.72)[rank])
        write_mesh(models,name,mesh)
        for facing, angle in FACING.items():
            model = foliage_model(ROEBELENII,name,textures)
            if angle:
                model["transform"] = {"origin":"corner","rotation":{"y":-angle}}
            emit(models/f"{name}_{facing}.json",model)


def emit_sylvester_crown(assets):
    models = assets / "models/block/palms/tier1" / SYLVESTER
    models.mkdir(parents=True, exist_ok=True)
    for form in (2, 5):
        name = f"leaf_{form}"
        mesh = CrownMesh(name)
        crown(mesh, SYLVESTER, PROFILES[SYLVESTER], form, study=False)
        write_mesh(models, name, mesh)


def emit_medjool_crown(assets):
    models = assets/"models/block/palms/tier1"/MEDJOOL
    models.mkdir(parents=True, exist_ok=True)
    texture_refs = {name:f"{PREFIX}/{MEDJOOL}/{name}" for name in SURFACES}
    profile = replace(PROFILES[MEDJOOL], spacing=1.24, pinna=.67)
    middle = replace(profile, pairs=14)
    crest = replace(profile, spacing=1.73, pinna=.78)
    inner = replace(middle, spacing=1.78, pinna=.89)
    shoulder = replace(middle, spacing=1.66, pinna=.87)
    swept = replace(middle, spacing=1.16, pinna=.69)
    for form, across in ((2, False), (3, False), (4, False), (5, False), (3, True), (4, True)):
        name = f"mature_leaf_{form}" + ("_across" if across else "")
        mesh = CrownMesh(name)
        outer = form in (3, 4)
        origin = (.5, .018, 1.5 if outer else .5)
        leaves = MEDJOOL_OUTER_ACROSS if across else MEDJOOL_OUTER if outer else MEDJOOL_CENTER
        depth_curves = MEDJOOL_ACROSS_DEPTH if across else MEDJOOL_OUTER_DEPTH if outer else {}
        for index, (angle, rank, size, roll) in enumerate(leaves):
            if rank == 1:
                size *= .954 if outer else 1.02
                roll *= .45 if outer else .60
            if form == 4:
                angle += 7
                size *= .93
                roll = -roll
            elif form == 2:
                size *= .93
            heel = point(origin, radians(angle), profile.radius*.52, .022*(index%3), 0)
            material_shape = (crest, shoulder if outer else inner, swept, profile)[rank]
            frond(mesh, MEDJOOL, material_shape, heel, angle, min(rank, 2), size, roll,
                  mature_curve=depth_curves.get(rank, MEDJOOL_MATURE_CURVES[rank]),
                  pinna_planes=.32 if rank <= 1 else 0)
        write_mesh(models,name,mesh)
        orient_medjool_model(models, name, name, texture_refs)


def orient_medjool_model(models, name, mesh, textures):
    for facing, angle in FACING.items():
        model = foliage_model(MEDJOOL,mesh,textures)
        if angle:
            model["transform"] = {"origin":"corner","rotation":{"y":-angle}}
        emit(models/f"{name}_{facing}.json",model)


def medjool_bark_strip():
    """Unwrap the entire adult stipe so diagonal scars can cross course boundaries."""
    stride = 63
    width = stride + 1
    height = 8*stride + 1
    bark = Image.new("RGB",(width,height))
    rng = Random("medjool mature stipe")
    ash = (129,116,98)
    for y in range(height):
        for x in range(stride):
            fiber = 4*sin(x/stride*20*pi + .32*sin(y*.074))
            wear = 4*cos(y*.013+x/stride*2*pi)
            bark.putpixel((x,y),color(ash,round(fiber+wear+rng.uniform(-5,5))))

    # Shift each rank around the circumference and stagger the scars within it.
    # This runs across the whole strip before extraction of the individual courses.
    centers = []
    for rank in range(-2,47):
        for around in range(5):
            x = (around*stride/5 + rank*4.43 + rng.uniform(-2.1,2.1)) % stride
            y = rank*11.65 + around*2.20 + rng.uniform(-2.8,2.8)
            centers.append((y,x,rng.uniform(6.8,9.5),rng.uniform(3.0,4.8),
                            rng.uniform(-.44,-.17),rng.randint(-12,15)))
    paint = ImageDraw.Draw(bark)
    for y,x,span,h,tilt,tone in sorted(centers,reverse=True):
        face = [(-1,.30),(-.70,-.30),(-.19,-.58),(.55,-.74),(1,-.18),(.67,.51),(.04,.93),(-.70,.69)]
        rim = [(-.93,.28),(-.63,-.38),(-.10,-.73),(.56,-.69),(.83,-.25),(.43,-.35),(-.26,-.24)]
        fiber = [(-.70,.53),(-.19,.36),(.41,.23),(.69,.07)]
        wear = .80 + .20*sin(y*.027+x/stride*2*pi)
        for wrap in (-stride,0,stride):
            def shape(path, offset=0):
                return [(x+wrap+span*u,y+h*v+span*u*tilt+offset) for u,v in path]
            paint.polygon(shape(face,1.6),fill=color(ash,round(tone*.4-29*wear)))
            paint.polygon(shape(face),fill=color(ash,round(tone+6)))
            paint.polygon(shape(rim),fill=color(ash,round(tone+15*wear)))
            paint.line(shape(fiber),fill=color(ash,round(tone-7)),width=1)

    for y in range(height):
        for x in range(stride):
            bark.putpixel((x,y),color(bark.getpixel((x,y)),rng.randint(-4,4)))
        bark.putpixel((stride,y),bark.getpixel((0,y)))
    return bark


def emit_medjool_stipe(assets):
    models = assets/"models/block/palms/tier1"/MEDJOOL
    materials = assets/"textures/block/palms/tier1"/MEDJOOL
    materials.mkdir(parents=True, exist_ok=True)
    texture_refs = {name:f"{PREFIX}/{MEDJOOL}/{name}" for name in SURFACES}
    bark = medjool_bark_strip()
    for course in range(8):
        tex = f"mature_bark_{course}"
        y = (7-course)*63
        bark.crop((0,y,64,y+64)).save(materials/f"{tex}.png")
        refs = {**texture_refs, "bark": f"{PREFIX}/{MEDJOOL}/{tex}"}
        if course == 0:
            orient_medjool_model(models, "mature_base", "base_5", refs)
        elif course < 7:
            orient_medjool_model(models, f"mature_stem_{course}", "stem_0", refs)
        if course >= 6:
            orient_medjool_model(models, f"mature_collar_{course}", "stem_4", refs)


def trunk_ring(radius, y, shift=0):
    return [(.5+radius*cos(i*pi/4), y, .5+shift+radius*sin(i*pi/4)) for i in range(8)]


def trunk(mesh, species, p, form, base):
    radius = p.radius
    if species == MEDJOOL and not base and form == 5:
        mesh.lines.append("usemtl bark")
        twig(mesh,(.5,.13,1.27),(.5,.10,.89),.14,.12)
        twig(mesh,(.5,.10,.89),(.5,.24,.50),.12,.09)
        return
    collar = form == 4 and not base and species != ROEBELENII
    if base:
        rings = ((radius*1.04,0,0),(radius*.60,.23,0)) if form < 3 else (
            (radius*1.26,0,0),(radius*1.13,.26,0),(radius,1,0))
    elif species == ROEBELENII and form in (2,3):
        starts = {2:(0,-.23,-.32), 3:(-.32,-.33,-.22)}[form]
        rings = tuple((radius,y,shift) for y,shift in zip((0,.5,1),starts))
    else:
        start = -.22 if species == ROEBELENII and form == 4 else 0
        rings = ((radius,0,start),(radius*(1.09 if collar else 1),.65,start*.22),(radius,1,0))
    mesh.lines.append("usemtl bark")
    for (r0,y0,k0),(r1,y1,k1) in zip(rings,rings[1:]):
        low, high = trunk_ring(r0,y0,k0), trunk_ring(r1,y1,k1)
        for i in range(8):
            n = (i+1)%8
            # Invert every alternate course vertically to stagger detail without discontinuous edge texels.
            v0,v1 = (1-y0,1-y1) if not base and form == 1 else (y0,y1)
            mesh.face([low[n],low[i],high[i],high[n]], "stalk",
                      coordinates=(((i+1)/8,v0),(i/8,v0),(i/8,v1),((i+1)/8,v1)))
    if base and form < 3:
        cap = trunk_ring(rings[-1][0],.23)
        for i in range(8):
            mesh.face([cap[i],cap[(i+1)%8],(.5,.23,.5)], "stalk")
        if form < 2:
            for j in range(2+form):
                frond(mesh,species,p,(.5,.22,.5),j*138,0,.23+.038*j,(-1)**j*.12)
    if collar and species != ROEBELENII:
        mesh.lines.append("usemtl old_leaf")
        for i in range(11 if species == CANARY else 8):
            theta = radians(i*137.5)
            level = .39 + i*.062 + sin(i*1.88)*.095
            edge = p.scar*(.89+sin(i*2.4)*.14)
            origin = (.5,level,.5)
            pair = [point(origin,theta,radius*.92,-.14,-edge),
                    point(origin,theta,radius*1.30,.02,-edge*.64),
                    point(origin,theta,radius*1.32,.12,edge*.39),
                    point(origin,theta,radius*.94,.01,edge)]
            uv = ((.05,.16),(.20,.72),(.85,.92),(.95,.17))
            mesh.face(pair,"stalk",coordinates=uv)
            mesh.face(pair[::-1],"stalk",coordinates=uv[::-1])


def textures(dest, species, p, neutral):
    bark, leaf, under = ((121,121,121),(150,150,150),(150,150,150)) if neutral else (p.bark,p.leaf,p.under)
    for material, palette in zip(SURFACES,(leaf,under,((140,140,140) if neutral else (112,127,73)),bark,color(bark,15))):
        im = Image.new("RGB",(64,64))
        rng = Random(species + material)
        for y in range(63):
            for x in range(63):
                if neutral:
                    shade = 0
                elif material == "bark":
                    columns = 3 if species == CANARY else 4 if species in (SYLVESTER,PINDO) else 5
                    around = x/63*columns
                    waviness = p.scar*abs(sin(around*pi))*17
                    row = (y/63*(3 if species in (CANARY,SYLVESTER) else 5) + waviness + .23*sin(x/63*6*pi))%1
                    # Taper the boundaries of individual scars so cross-course bands do not dominate.
                    shade = (12 if row < .32 else -18 if row < .43 else 3) * (.55+.45*sin(around*pi)**2)
                    shade += 10*sin(x/63*12*pi)*cos(y/63*8*pi)+rng.randrange(-8,9)
                else:
                    shade = (9 if abs(x-31.5)<1.5 else 0) + 5*sin(x*.54) + rng.randrange(-6,7)
                im.putpixel((x,y),color(palette,int(shade)))
        for x in range(63):
            im.putpixel((x,63),im.getpixel((x,0)))
        for y in range(64):
            im.putpixel((63,y),im.getpixel((0,y)))
        im.save(dest/f"{material}.png")


def icon(path, species, profile):
    im = Image.new("RGBA",(64,64))
    pen = ImageDraw.Draw(im)
    if species == MEDJOOL:
        # A rooted offset, with a broader cut base visible beneath its leaves.
        pen.polygon([(22,53),(29,44),(37,45),(41,52),(34,58),(24,57)],fill=profile.bark)
        for dx in (-9,-5,1,5,8):
            pen.line((32,53,32+dx,61),fill=color(profile.bark,33),width=2)
    else:
        pen.ellipse((27,49,36,59),fill=profile.bark)
    for dx,dy in ((-20,-23),(0,-39),(19,-26)):
        for i in range(8):
            t = (i+1)/8
            x = 32+dx*t
            y = 52+dy*t-sin(pi*t)*5
            next_t = (i+2)/8
            tx = 32+dx*next_t
            ty = 52+dy*next_t-sin(pi*next_t)*5
            pen.line((x,y,tx,ty),fill=color(profile.leaf,25),width=2)
            for sign in (-1,1):
                width = (1-t)*7+2
                pen.polygon(((x,y),(x+sign*width,y-4),(x+sign*width*.65,y)),fill=color(profile.leaf,sign*10))
    im.save(path)


def generate(assets, neutral=False, study=False):
    for species,p in PROFILES.items():
        root = f"{PREFIX}/{species}"
        models = assets/"models/block/palms/tier1"/species
        material = assets/"textures/block/palms/tier1"/species
        for destination in (models, material, assets/"textures/item"):
            destination.mkdir(parents=True,exist_ok=True)
        (models/"mature_crown.mtl").write_text("\n".join(
            f"newmtl {name}\nKd 1 1 1\nd 1\nmap_Kd #{name}" for name in SURFACES
        )+"\n",encoding="ascii")
        textures(material,species,p,neutral)
        texture_refs = {name:f"{root}/{name}" for name in SURFACES}
        for role in ("base","stem","leaf"):
            variants = {}
            for form in range(6):
                name = f"{role}_{form}"
                mesh = CrownMesh(name)
                if role == "leaf":
                    crown(mesh,species,p,form,study)
                else:
                    trunk(mesh,species,p,form,role=="base")
                write_mesh(models,name,mesh)
                for facing,angle in FACING.items():
                    oriented = f"{name}_{facing}"
                    model = foliage_model(species,name,texture_refs)
                    if angle:
                        model["transform"] = {"origin":"corner","rotation":{"y":-angle}}
                    emit(models/f"{oriented}.json",model)
                    variants[f"facing={facing},form={form}"] = {"model":f"{root}/{oriented}"}
            emit(assets/"blockstates"/f"{species}_{role}.json",{"variants":variants})
        planting = species + ("_offshoot" if species == MEDJOOL else "_sapling")
        icon(assets/"textures/item"/f"{planting}.png",species,p)
        emit(assets/"models/item"/f"{planting}.json",{"parent":"minecraft:item/generated",
             "textures":{"layer0":f"britannia_mod:item/{planting}"}})


if __name__=="__main__":
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("--output",type=Path,default=ASSETS)
    parser.add_argument("--neutral",action="store_true")
    parser.add_argument("--leaf-studies",action="store_true")
    parser.add_argument("--medjool-only", "--medjool-crown-only", dest="medjool_only",action="store_true")
    parser.add_argument("--sylvester-crown-only", action="store_true")
    parser.add_argument("--roebelenii-crown-only", action="store_true")
    parser.add_argument("--roebelenii-shaggy-only", action="store_true")
    options=parser.parse_args()
    if options.sylvester_crown_only:
        emit_sylvester_crown(options.output)
    elif options.roebelenii_crown_only:
        emit_roebelenii_crown(options.output)
    elif options.roebelenii_shaggy_only:
        emit_shaggy_roebelenii(options.output)
    else:
        if not options.medjool_only:
            generate(options.output,options.neutral,options.leaf_studies)
            if not (options.neutral or options.leaf_studies):
                emit_roebelenii_crown(options.output)
                emit_shaggy_roebelenii(options.output)
        if not (options.neutral or options.leaf_studies):
            emit_medjool_crown(options.output)
            emit_medjool_stipe(options.output)
