"""Generate original B5 crownshaft-palm meshes, planting icons and 64 px materials."""

from argparse import ArgumentParser
from dataclasses import dataclass
from math import cos, pi, radians, sin
from pathlib import Path
from random import Random

from PIL import Image

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, color, emit, foliage_model, write_mesh
from generate_palm_tier1_b2_assets import point, twig
from generate_palm_tier1_b4_assets import STEPS, icon, interpolate, trunk_ring
from generate_palm_tier1_habit_assets import CrownMesh
from generate_palm_tier1_b5_feathers import CENTERS, crown_section


@dataclass(frozen=True)
class Profile:
    radius: float
    length: float
    pinna: float
    pairs: int
    arch: float
    droop: float
    planar: float
    truncate: float
    inner: int
    upright: int
    bark: tuple[int, int, int]
    shaft: tuple[int, int, int]
    leaf: tuple[int, int, int]
    under: tuple[int, int, int]


MONTGOMERY = "montgomery_palm"
KING = "king_alexander_palm"
ROYAL = "royal_palm"
ADONIDIA = "adonidia_palm"
SOLITAIRE = "solitaire_palm"
PROFILES = {
    MONTGOMERY: Profile(.19, 3.17, .65, 12, .73, .73, .34, .13, 5, 2,
                        (126, 120, 100), (145, 153, 120), (73, 115, 52), (104, 132, 77)),
    KING: Profile(.23, 2.48, .62, 13, 1.28, .59, .30, .05, 6, 4,
                  (134, 127, 109), (88, 134, 67), (69, 112, 53), (160, 177, 146)),
    ROYAL: Profile(.33, 3.17, .79, 12, 1.03, 1.48, .80, .04, 7, 4,
                    (151, 147, 130), (99, 140, 65), (66, 106, 46), (105, 134, 72)),
    ADONIDIA: Profile(.20, 1.97, .62, 9, .86, .98, .65, .40, 6, 3,
                       (131, 128, 113), (130, 157, 94), (74, 120, 55), (113, 149, 83)),
    SOLITAIRE: Profile(.126, 1.93, .37, 8, .86, .75, .23, .66, 4, 2,
                        (117, 122, 107), (91, 132, 85), (64, 110, 58), (99, 139, 89)),
}

MATERIALS = ("upper", "underside", "stalk", "bark", "shaft")
CURVES = (
    ((0, .14, .32, .56, .76, .91, 1), (0, .56, 1.05, 1.42, 1.60, 1.64, 1.59)),
    ((0, .17, .37, .58, .77, .91, 1), (0, .29, .50, .61, .58, .43, .19)),
    ((0, .21, .43, .65, .82, .95, 1), (0, .18, .25, .19, -.04, -.42, -.87)),
)
OUTER = {
    MONTGOMERY: ((-25, 1, 1, -.12), (23, 2, .97, .21)),
    KING: ((-20, 1, .97, .27), (26, 2, .90, -.22)),
    ROYAL: ((-31, 1, 1, .28), (3, 2, .97, -.27), (36, 2, .91, .17)),
    ADONIDIA: ((-22, 1, 1, .18), (25, 2, .94, -.15)),
    SOLITAIRE: ((-15, 1, 1, -.18), (23, 2, .88, .17)),
}


# Retain the approved Solitaire poses and original crown construction.
SOLITAIRE_CURVES = (
    (
        (CURVES[1][0], (0, .29, .64, .95, 1.04, .88, .52)),
        (CURVES[2][0], (0, .18, .37, .38, .20, -.13, -.57)),
    ),
    (
        (CURVES[1][0], (0, .29, .50, .64, .59, .35, -.05)),
        (CURVES[2][0], (0, .18, .53, .76, .62, .24, -.29)),
    ),
)
SOLITAIRE_OUTER = ((-32, 1, 1, .27), (14, 2, .91, -.28))
SOLITAIRE_INNER = ((17, 0, .78, -.25), (143, 0, .68, .23),
                   (226, 1, .86, -.24), (307, 1, .85, .26))
SOLITAIRE_LIFT = {2: (0, 0, .03, .23, .28, .25, .12), 3: (0, 0, .11, .15, .11, 0, -.21)}
SOLITAIRE_FEATHER = (1.32, 1.16, .76, .20)

# Two intermediate leaves rise into the base of King Alexander's central spray.
# The longer shoulders remain lower, with a continuous leaflet surface through the bend.
KING_MIDDLE_CURVES = (
    ((0, .13, .32, .56, .77, .93, 1), (0, .31, .70, .94, .97, .78, .41)),
    ((0, .17, .35, .57, .76, .92, 1), (0, .24, .57, .74, .74, .60, .29)),
)
KING_SHOULDER_CURVE = (CURVES[1][0], (0, .27, .53, .73, .69, .44, .16))
KING_UPPER_FEATHER = (1.42, 1.04, .75, .09)
KING_MIDDLE_FEATHER = (1.87, 1.13, .72, .12)
KING_SHOULDER_FEATHER = (1.61, 1.07, .80, .07)
# The shorter outer sections turn down sooner and finish closer to the shaft.
KING_LOWER_CURVES = {
    3: ((0, .18, .43, .66, .83, .95, .98), (0, .19, .29, .10, -.55, -1.45, -2.23)),
    4: ((0, .21, .49, .72, .87, .91, .90), (0, .19, .21, -.18, -.84, -1.53, -2.05)),
}
KING_LOWER_FEATHERS = {
    3: (1.73, 1.13, .80, -.19),
    4: (1.76, 1.17, .83, -.23),
}
KING_STEM_RADIUS = .123


def frond(mesh, profile, origin, bearing, age, scale, roll, *, curve=None, feather=None):
    horizontal, vertical = CURVES[age] if curve is None else curve
    span = profile.length * (.66, 1, .93)[age] * scale
    angle = radians(bearing)

    def frame(t, across=0, offset=0):
        lift = interpolate(vertical, t)
        lift *= profile.arch if lift >= 0 else profile.droop
        return point(origin, angle, interpolate(horizontal, t) * span,
                     lift * scale + across * roll + offset, across)

    mesh.lines.append("usemtl stalk")
    thickness = (.023 + profile.radius * .064) * scale
    for i, (start, end) in enumerate(zip(STEPS, STEPS[1:])):
        twig(mesh, frame(start), frame(end), thickness * (1-i/7), thickness * (1-(i+1)/7))

    for i in range(profile.pairs):
        for side in (-1, 1):
            t = .22 + .705 * (i + (.22 if side == 1 else 0)) / profile.pairs
            if feather:
                t += .065 * (i / (profile.pairs - 1))**1.4
            envelope = sin(pi * (t - .15) / .85)**.67
            reach = profile.pinna * scale * envelope * (1 + .09*sin(i*2.2 + side))
            tilt = profile.planar * sin(i*2.35 + side) - .18
            # Royal's leaflets leave the rachis in alternating planes. Solitaire's
            # leaflets retain a broad, irregular end even when the rib is subpixel.
            lift = tilt * reach
            sweep = (.109 + .033*profile.truncate)*envelope
            width = .44 / profile.pairs * envelope
            if feather:
                width_scale, reach_scale, tilt_scale, tilt_offset = feather
                width *= 1 + (width_scale - 1) * envelope
                reach *= 1 + (reach_scale - 1) * envelope
                lift = (tilt * tilt_scale + tilt_offset) * reach
            root = frame(t)
            side_a = frame(t+sweep*.44-width, side*reach*.53, lift*.60)
            side_b = frame(t+sweep*.44+width, side*reach*.53, lift*.60)
            rib = frame(t+sweep*.44, side*reach*.53, lift*.60 + .074*reach)
            end = frame(t+sweep, side*reach*(1-.17*profile.truncate), lift)
            if profile.truncate > .25:
                teeth = profile.truncate * width * .65
                tip_a = frame(t+sweep-teeth, side*reach, lift)
                tip_b = frame(t+sweep+teeth, side*reach*.94, lift)
                panels = ((root, side_a, tip_a, rib), (tip_a, end, tip_b, rib), (root, rib, tip_b, side_b))
                uv = (((.5,.94),(.08,.55),(.23,.07),(.5,.50)),
                      ((.23,.07),(.5,.15),(.78,.08),(.5,.50)),
                      ((.5,.94),(.5,.50),(.78,.08),(.92,.55)))
            else:
                panels = ((root, side_a, end, rib), (root, rib, end, side_b))
                uv = (((.5,.94),(.08,.55),(.5,.06),(.5,.50)), ((.5,.94),(.5,.50),(.5,.06),(.92,.55)))
            for blade, texels in zip(panels, uv):
                mesh.lamina(blade if side < 0 else blade[::-1], texels if side < 0 else texels[::-1],
                            matched_normals=True)


def crown(mesh, species, profile, form, study):
    if study and form in (0, 1):
        origin = (.5, .20, .5)
        leaves = [(2, 1, .91, -.12)]
        if form == 1:
            leaves.append((34, 2, .83, .20))
    elif form in (3, 4, 5):
        origin = (.5, .018, 1.5)
        leaves = OUTER[species]
        if form != 3:
            leaves = [(a + 8, age, scale*.83, -roll) for a, age, scale, roll in leaves]
    elif form <= 1:
        origin = (.5, -.77 if form == 0 else .018, .5)
        count = 4 if form == 0 else profile.inner
        leaves = [(i*137.5, i%2, (.32 if form == 0 else .51) + (i%3)*.05, (-1)**i*.16)
                  for i in range(count)]
    else:
        origin = (.5, .018, .5)
        leaves = [(i*137.5, 0 if i < profile.upright else 1, .76+(i%3)*.06, (-1)**i*.20)
                  for i in range(profile.inner)]
    for i, (angle, age, scale, roll) in enumerate(leaves):
        heel = point(origin, radians(angle), profile.radius*.42, .021*(i%3), 0)
        curve, feather = None, None
        if species == KING and not study:
            if form == 2:
                if i < profile.upright:
                    feather = KING_UPPER_FEATHER
                else:
                    curve = KING_MIDDLE_CURVES[i - profile.upright]
                    feather = KING_MIDDLE_FEATHER
                    roll *= 1.3
            elif form in KING_LOWER_CURVES:
                if age == 1:
                    curve, feather = KING_SHOULDER_CURVE, KING_SHOULDER_FEATHER
                else:
                    curve = KING_LOWER_CURVES[form]
                    feather = KING_LOWER_FEATHERS[form]
                    roll *= 1.65
        frond(mesh, profile, heel, angle, age, scale, roll, curve=curve, feather=feather)


def generate_mature_arches(assets, species):
    profile = PROFILES[species]
    models = assets / "models/block/palms/tier1" / species
    models.mkdir(parents=True, exist_ok=True)
    references = {name: f"{PREFIX}/{species}/{name}" for name in MATERIALS}

    def write_section(name, mesh):
        write_mesh(models, name, mesh)
        for facing, angle in FACING.items():
            model = foliage_model(species, name, references)
            if angle:
                model["transform"] = {"origin": "corner", "rotation": {"y": -angle}}
            emit(models / f"{name}_{facing}.json", model)

    if species in CENTERS:
        for form, across in ((2, False), (3, False), (3, True), (4, False), (4, True)):
            name = f"mature_leaf_{form}" + ("_across" if across else "")
            mesh = CrownMesh(name)
            crown_section(mesh, species, profile.radius, form, across)
            write_section(name, mesh)
        return

    name = "mature_leaf_2"
    mesh = CrownMesh(name)
    for i, (angle, age, scale, roll) in enumerate(SOLITAIRE_INNER):
        heel = point((.5, .018, .5), radians(angle), profile.radius * .42, .021 * (i % 3), 0)
        horizontal, vertical = CURVES[age]
        lift = SOLITAIRE_LIFT.get(i)
        if lift:
            vertical = tuple(height + extra for height, extra in zip(vertical, lift, strict=True))
        frond(mesh, profile, heel, angle, age, scale, roll, curve=(horizontal, vertical),
              feather=SOLITAIRE_FEATHER)
    write_section(name, mesh)

    for form in (3, 4):
        for across, curves in enumerate(SOLITAIRE_CURVES):
            name = f"mature_leaf_{form}" + ("_across" if across else "")
            mesh = CrownMesh(name)
            for index, ((angle, age, scale, roll), curve) in enumerate(zip(SOLITAIRE_OUTER, curves, strict=True)):
                if across:
                    angle += 11 if index == 0 else -14
                    roll *= -1
                if form == 4:
                    angle, scale, roll = angle + 8, scale * .83, -roll
                heel = point((.5, .018, 1.5), radians(angle), profile.radius * .42, .021 * (index % 3), 0)
                frond(mesh, profile, heel, angle, age, scale, roll, curve=curve, feather=SOLITAIRE_FEATHER)
            write_section(name, mesh)


def trunk(mesh, species, profile, form, base):
    r = profile.radius
    shaft = not base and form == 5
    king_woody_form = species == KING and (form >= 3 if base else form in (0, 1, 5))
    if king_woody_form:
        r = KING_STEM_RADIUS
    if shaft:
        radius = r * (.96 if species == ROYAL else .92)
        if species == ROYAL:
            rings = ((r,0),(r*1.03,.13),(r*.88,.65),(r*.78,1.018))
        elif species == KING:
            # The lower collar fits the bark course and the top supports the existing petioles.
            rings = ((r,0),(r,.12),(r*.94,.72),(r*.88,1.018))
        else:
            rings = ((r,0),(radius,.12),(radius*.88,.72),(radius*.77,1.018))
    elif base and king_woody_form:
        rings = ((r*1.50,0),(r*1.22,.23),(r,1))
    elif base:
        rings = ((r*1.15,0), (r*.65,.235)) if form < 3 else (
            (r*(1.40 if species == ROYAL else 1.20),0),(r*1.10,.23),(r,1))
    elif species == ROYAL and form in (2, 3, 4):
        # A bounded swelling spans three courses on one saved form.
        silhouette = (1, 1.13, 1.18, 1)
        rings = ((r*silhouette[form-2],0),(r*silhouette[form-1],1))
    else:
        rings = ((r,0),(r,1))
    mesh.lines.append("usemtl shaft" if shaft else "usemtl bark")
    for (r0,y0),(r1,y1) in zip(rings,rings[1:]):
        low, high = trunk_ring(r0,y0), trunk_ring(r1,y1)
        for i in range(8):
            j=(i+1)%8
            v0,v1 = (1-y0,1-y1) if not base and form == 1 else (min(1,y0),min(1,y1))
            mesh.face([low[j],low[i],high[i],high[j]], "stalk",
                      coordinates=(((i+1)/8,v0),(i/8,v0),(i/8,v1),((i+1)/8,v1)))
    r_top, y_top = rings[-1]
    cap = trunk_ring(r_top,y_top)
    for i in range(8):
        mesh.face([cap[i],cap[(i+1)%8],(.5,y_top,.5)],"stalk")
    if base and form < 2:
        for i in range(2+form):
            frond(mesh,profile,(.5,y_top,.5),i*136,0,.18+i*.056,(-1)**i*.10)


def solitaire_bark():
    """Wrap fine scars around a smooth, light stem at the existing UV density."""
    image = Image.new("RGB", (64, 64))
    rng = Random("solitaire mature stem")
    scars = ((.080, 28), (.237, 41), (.415, 22), (.584, 34), (.750, 24), (.920, 37))
    for y in range(64):
        for x in range(64):
            u, v = x / 63, y / 63
            shade = 3 * cos(6*pi*u) + 1.5 * sin(14*pi*u + 4*pi*v) + rng.randint(-3, 3)
            for i, (height, contrast) in enumerate(scars):
                curve = .006 * sin(4*pi*u + 1.2*i) + .002 * cos(10*pi*u - i)
                offset = v - height - curve
                wear = .84 + .16 * cos(6*pi*u + 1.4*i)
                shade -= contrast * wear * max(0, 1 - abs(offset) / .023)
                shade += 12 * max(0, 1 - abs(offset - .019) / .016)
            image.putpixel((x, y), color((225, 226, 221), round(shade)))
    # Opposite ends meet cleanly even where the existing stem model flips V.
    for y in range(64):
        image.putpixel((63, y), image.getpixel((0, y)))
    for x in range(64):
        image.putpixel((x, 63), image.getpixel((x, 0)))
    return image


def materials(dest, species, p, neutral):
    for name,palette in zip(MATERIALS, (p.leaf,p.under,(113,137,70),p.bark,p.shaft)):
        if species == SOLITAIRE and name == "bark" and not neutral:
            solitaire_bark().save(dest / "bark.png")
            continue
        im = Image.new("RGB",(64,64))
        rng = Random(species+name)
        for y in range(64):
            for x in range(64):
                u,v = x/63,y/63
                if neutral:
                    fill = (136,136,136)
                    shade = -8 if name == "shaft" else 0
                else:
                    fill = palette
                    if name == "bark":
                        spacing = {MONTGOMERY:4, KING:5, ROYAL:4, ADONIDIA:6}[species]
                        ring = (v*spacing + .13 + .035*sin(u*4*pi)) % 1
                        shade = (-23 if ring<.083 else 10 if ring<.18 else 0)
                        shade *= .68 + .32*cos(2*pi*(v+u*.3))**2
                        shade += 4*sin(u*14*pi)*cos(v*6*pi) + rng.randrange(-5,6)
                    elif name == "shaft":
                        seam = abs(sin(u*3*pi))
                        shade = (seam-.5)*11 + (v-.45)*17 + rng.randrange(-4,5)
                        if species == MONTGOMERY and rng.random() < .09:
                            shade -= 26
                    else:
                        shade = 7*sin(8*pi*u) + (15 if abs(x-32)<2 else 0) + rng.randrange(-5,6)
                im.putpixel((x,y), color(fill,int(shade)))
        if name in {"shaft","bark"}:
            for y in range(64):
                im.putpixel((63,y),im.getpixel((0,y)))
        if name == "bark":
            for x in range(64):
                im.putpixel((x,63),im.getpixel((x,0)))
        im.save(dest/f"{name}.png")


def generate(assets, neutral=False, study=False):
    for species,profile in PROFILES.items():
        prefix=f"{PREFIX}/{species}"
        models=assets/"models/block/palms/tier1"/species
        textures=assets/"textures/block/palms/tier1"/species
        for folder in (models, textures, assets/"textures/item"):
            folder.mkdir(parents=True, exist_ok=True)
        (models/"mature_crown.mtl").write_text("\n".join(
            f"newmtl {name}\nKd 1 1 1\nd 1\nmap_Kd #{name}" for name in MATERIALS
        )+"\n", encoding="ascii")
        materials(textures,species,profile,neutral)
        references={name:f"{prefix}/{name}" for name in MATERIALS}
        for role in ("base","stem","leaf"):
            variants={}
            for form in range(6):
                name=f"{role}_{form}"
                mesh=CrownMesh(name)
                if role == "leaf":
                    crown(mesh,species,profile,form,study)
                else:
                    trunk(mesh,species,profile,form,role=="base")
                write_mesh(models,name,mesh)
                for facing,angle in FACING.items():
                    oriented=f"{name}_{facing}"
                    model=foliage_model(species,name,references)
                    if angle:
                        model["transform"]={"origin":"corner","rotation":{"y":-angle}}
                    emit(models/f"{oriented}.json",model)
                    variants[f"facing={facing},form={form}"]={"model":f"{prefix}/{oriented}"}
            emit(assets/"blockstates"/f"{species}_{role}.json",{"variants":variants})
        item=f"{species}_sapling"
        icon(assets/"textures/item"/f"{item}.png",species,profile)
        emit(assets/"models/item"/f"{item}.json",{"parent":"minecraft:item/generated",
             "textures":{"layer0":f"britannia_mod:item/{item}"}})


if __name__ == "__main__":
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("--output",type=Path,default=ASSETS)
    parser.add_argument("--neutral",action="store_true")
    parser.add_argument("--leaf-studies",action="store_true")
    scope = parser.add_mutually_exclusive_group()
    scope.add_argument("--mature-arches-only", action="store_true")
    scope.add_argument("--royal-lower-only", action="store_true")
    args=parser.parse_args()
    if not (args.mature_arches_only or args.royal_lower_only):
        generate(args.output,args.neutral,args.leaf_studies)
    if not (args.neutral or args.leaf_studies):
        species_to_generate = (ROYAL,) if args.royal_lower_only else (*CENTERS, SOLITAIRE)
        for species in species_to_generate:
            generate_mature_arches(args.output, species)

