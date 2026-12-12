"""Generate the original B6 foliage, stems and planting items at 64 px."""
from argparse import ArgumentParser
from math import cos, pi, radians, sin
from pathlib import Path
from random import Random

from PIL import Image

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, color, emit, foliage_model, write_mesh
from generate_palm_tier1_b2_assets import point, twig
from generate_palm_tier1_b4_assets import STEPS, icon, interpolate, trunk_ring
from generate_palm_tier1_b5_assets import Profile, frond
from generate_palm_tier1_habit_assets import CrownMesh

FOX = "foxtail_palm"
QUEEN = "queen_palm"
FISH = "fishtail_palm"
SAGO = "queen_sago_palm"

PROFILES = {
    FOX: Profile(.203, 2.43, .52, 15, 1, 1, .72, .22, 5, 3,
                 (139, 141, 125), (116, 150, 78), (67, 117, 40), (106, 145, 74)),
    QUEEN: Profile(.166, 3.19, .59, 15, 1, 1, .27, 0, 5, 2,
                   (136, 130, 116), (113, 123, 74), (68, 114, 46), (110, 145, 76)),
    FISH: Profile(.119, 2.03, .84, 6, 1, 1, .48, .64, 5, 2,
                  (112, 122, 97), (108, 133, 71), (61, 114, 51), (102, 145, 67)),
    SAGO: Profile(.289, 2.30, .40, 15, 1, 1, .23, 0, 6, 3,
                  (116, 96, 75), (111, 117, 60), (44, 101, 41), (83, 125, 59)),
}

# Rachis coordinates in units of the species' frond reach and blocks of rise.
# Emerging, shoulder, and older leaf ranks keep separate centerlines.
REACH = ((0, .10, .24, .41, .60, .82, 1),
         (0, .16, .35, .57, .77, .92, 1),
         (0, .20, .41, .62, .79, .92, 1))
RISE = {
    FOX: ((0, .30, .66, .98, 1.17, 1.23, 1.20),
          (0, .27, .56, .76, .84, .73, .50), (0, .18, .37, .42, .25, -.14, -.64)),
    QUEEN: ((0, .34, .62, .91, 1.00, .91, .64),
            (0, .25, .49, .58, .47, .19, -.27), (0, .13, .26, .20, -.16, -.69, -1.30)),
    FISH: ((0, .29, .59, .84, 1.06, 1.08, .95),
           (0, .20, .39, .52, .55, .48, .28), (0, .13, .28, .32, .19, -.12, -.48)),
    SAGO: ((0, .25, .51, .75, .92, 1.02, 1.07),
           (0, .13, .26, .35, .40, .41, .35), (0, .06, .16, .19, .12, -.02, -.27)),
}
OUTER = {
    FOX: ((-29, 1, .95), (21, 2, 1.0)),
    QUEEN: ((-24, 1, 1.0), (24, 2, 1.03)),
    FISH: ((-30, 1, .97), (30, 2, .92)),
    SAGO: ((-31, 1, .96), (9, 2, .96), (34, 2, .89)),
}
MATERIALS = ("upper", "underside", "stalk", "bark", "shaft", "young")
UV_LEFT = ((.5,.95),(.08,.52),(.5,.065),(.5,.48))
UV_RIGHT = ((.5,.95),(.5,.48),(.5,.065),(.92,.52))


def sections(mesh, origin, species, profile, bearing, age, scale, roll):
    """Construct a single complete leaf with its own petiole and rachis."""
    curve = (REACH[age], RISE[species][age])
    if species in {QUEEN, SAGO}:
        feather = (1.24, 1.10, 1.18, -.23) if species == QUEEN else (1.05, .93, .34, -.03)
        frond(mesh,profile,origin,bearing,age,scale,roll,curve=curve,feather=feather)
        return

    angle = radians(bearing)
    length = profile.length * (.74, 1, .98)[age] * scale

    def frame(t, across=0, lift=0):
        return point(origin,angle,interpolate(curve[0],t)*length,
                     interpolate(curve[1],t)*scale + lift + across*roll,across)

    mesh.lines.append("usemtl stalk")
    for start,end in zip(STEPS,STEPS[1:]):
        twig(mesh,frame(start),frame(end),.037*scale*(1-.81*start),.037*scale*(1-.89*end))

    if species == FOX:
        # Successive pinnae on both sides occupy different planes about the rib.
        for i in range(profile.pairs):
            for side in (-1,1):
                t = .19 + (i + .17*(side > 0))*.77/profile.pairs
                envelope = sin(pi*(t-.13)/.87)**.56
                reach = profile.pinna*scale*envelope*(1+.12*sin(i*2.4))
                tilt = radians((-43,37,10,-17,52,-57)[(i+(side > 0)*2)%6])
                across, lift = side*reach*cos(tilt), reach*sin(tilt)
                sweep = .12*envelope
                wing = .043*envelope
                root = frame(t)
                shoulder_a = frame(t+sweep*.47-wing,across*.55,lift*.66)
                shoulder_b = frame(t+sweep*.47+wing,across*.55,lift*.66)
                fold = frame(t+sweep*.48,across*.60,lift*.67+.046*reach)
                tip = frame(t+sweep,across,lift-.10*reach)
                panels = ((root,shoulder_a,tip,fold), (root,fold,tip,shoulder_b))
                for points,uv in zip(panels,(UV_LEFT,UV_RIGHT)):
                    mesh.lamina(points if side < 0 else points[::-1],uv if side < 0 else uv[::-1],
                                matched_normals=True)
        return

    # Caryota carries two orders. Each pinna rachis supports four angular pinnules.
    stride = (.15,.36,.60,.82)
    for i in range(profile.pairs):
        for side in (-1,1):
            t = .20 + (i + .24*(side > 0))*.68/profile.pairs
            envelope = sin(pi*(t-.13)/.87)**.63
            reach = side*profile.pinna*scale*envelope
            lift = (-.21 + .24*sin(i*2.1+side))*abs(reach)

            def branch(fraction, travel=0, edge=0, fold=0):
                return frame(t+.19*fraction+travel, reach*fraction+edge, lift*fraction+fold)

            mesh.lines.append("usemtl stalk")
            twig(mesh,branch(0),branch(.56),.017*scale,.011*scale)
            twig(mesh,branch(.56),branch(1),.011*scale,.005*scale)
            for j,fraction in enumerate(stride):
                width = scale*envelope*(.17-.020*j)
                offset = side*width
                toe = .096*envelope*(1-.12*j)
                origin_pt = branch(fraction)
                heel = branch(fraction+.20, -toe*.26, offset*.55, .04*scale)
                edge_a = branch(fraction+.31, toe*.13, offset*.56, .023*scale)
                notch = branch(fraction+.23, toe*.32, offset*.37, .026*scale)
                edge_b = branch(fraction+.22, toe*.57, offset*.83, -.030*scale)
                edge_c = branch(fraction+.09, toe*.79, offset*.50, -.041*scale)
                ridge = branch(fraction+.13, toe*.31, offset*.37, .068*scale)
                panels = ((origin_pt,heel,edge_a,ridge), (edge_a,notch,edge_b,ridge),
                          (origin_pt,ridge,edge_b,edge_c))
                face_uv = (UV_LEFT, ((.08,.15),(.49,.25),(.92,.10),(.5,.52)), UV_RIGHT)
                for points,uv in zip(panels,face_uv):
                    mesh.lamina(points if side < 0 else points[::-1],uv if side < 0 else uv[::-1],
                                matched_normals=True)


def adult_fishtail_frond(mesh, origin, profile, bearing, age, scale, roll, rise):
    angle = radians(bearing)
    length = profile.length * (.74, 1, .98)[age] * scale

    def frame(t, across=0, lift=0):
        return point(origin, angle, interpolate(REACH[age], t) * length,
                     interpolate(rise, t) * scale + lift + across * roll, across)

    mesh.lines.append("usemtl stalk")
    for start, end in zip(STEPS, STEPS[1:]):
        twig(mesh, frame(start), frame(end), .040 * scale * (1 - .81 * start),
             .040 * scale * (1 - .89 * end))

    # Each distinct side rib carries a rank of wedges instead of a continuous sheet.
    for rank, position in enumerate((.24, .40, .56, .72, .85)):
        for side in (-1, 1):
            t = position + .024 * (side > 0)
            fullness = sin(pi * (t - .12) / .93) ** .62
            reach = profile.pinna * scale * fullness * (1.13 + .09 * sin(rank * 2 + side))
            advance = (.19 - .014 * rank) * (1 + .13 * side)
            lift = reach * (.16 * sin(rank * 1.9 + side) - (.10, .22, .35)[age])

            def pinna(fraction):
                return frame(t + advance * fraction, side * reach * fraction,
                             lift * fraction - .10 * reach * fraction ** 2)

            mesh.lines.append("usemtl stalk")
            twig(mesh, pinna(0), pinna(.53), .031 * scale, .024 * scale)
            twig(mesh, pinna(.53), pinna(1), .024 * scale, .009 * scale)
            for index, fraction in enumerate((.26, .52, .78)):
                if rank == 4 and index == 2:
                    continue
                attach = pinna(fraction)
                taper = (1, .94, .80)[index]
                blade_length = (.40 + .021 * sin(rank + side)) * scale * fullness * taper
                blade_width = (.405 + .026 * sin(rank * 2.7 + index + side)) * scale * fullness * taper
                pitch = (.34, .55, .42)[age] + .13 * ((rank + index) % 3)
                tilt = (.58, -.63, 1.0)[(rank + index + (side > 0)) % 3]

                def blade(along, across, fold=0):
                    progress = along * blade_length
                    wing = across * blade_width
                    return point(attach, angle, .68 * progress + .75 * wing,
                                 -pitch * progress + tilt * wing + fold * blade_width,
                                 side * (.65 * progress - .42 * wing))

                # Distal lobes are broad and uneven. The small relief beside the
                # midrib keeps a face visible when an adjacent blade turns edge-on.
                skew = .055 * sin(rank * 3 + index * 2 + side)
                outline = ((0, 0), (.59, -.34), (.94, -.53), (.84 + skew, -.21),
                           (1.05, -.045), (.86 - skew, .16), (.98 + skew, .47), (.54, .34))
                ridge = (.60, -.035)
                for edge in range(0, len(outline), 2):
                    corners = (ridge, outline[edge], outline[edge + 1], outline[(edge + 2) % len(outline)])
                    points = tuple(blade(u, v, .072 if k == 0 else 0) for k, (u, v) in enumerate(corners))
                    uv = tuple((.5 + v * .72, .94 - u * .78) for u, v in corners)
                    mesh.lamina(points if side < 0 else points[::-1], uv if side < 0 else uv[::-1],
                                matched_normals=True)


def crown(mesh, species, profile, form):
    if form in (3,4,5):
        origin = (.5,.016,1.5)
        poses = OUTER[species]
        if form == 4:
            poses = tuple((bearing+7,age,scale*.78) for bearing,age,scale in poses)
        elif form == 5:
            poses = ((-4,1,.73),)
    else:
        origin = (.5,-.765 if form == 0 else .016,.5)
        count = 3 if form == 0 else 4 if form == 1 else profile.inner
        base_scale = (.40,.60,.79)[form]
        poses = tuple((i*137.5,0 if i < profile.upright and form != 0 else 1,
                       base_scale + (i%3)*.06) for i in range(count))
    for i,(bearing,age,scale) in enumerate(poses):
        heel = point(origin,radians(bearing),profile.radius*.40,.025*(i%3),0)
        sections(mesh,heel,species,profile,bearing,age,scale,(-1)**i*.11)



def first_leaf(mesh, species, origin, angle, scale):
    """Early blades retain a simple folded leaf before the terminal ranks divide."""
    bearing = radians(angle)
    width = scale * (.48 if species == FISH else .18)
    reach = scale * (.88 if species == FISH else 1.05)

    def blade(t, span=0, lift=0):
        return point(origin,bearing,reach*t,scale*(1.22*t-.83*t*t)+lift,span)

    start = blade(.26)
    midrib = blade(.68,0,.055*scale)
    end = blade(1,0,-.08*scale)
    mesh.lines.append("usemtl stalk")
    twig(mesh,origin,start,scale*.055,scale*.023)
    if species == FISH:
        # The first simple wedge has a broad, irregular distal margin.
        peak = blade(.96,width*.78)
        notch = blade(.85,width*.43)
        tip = blade(1.03,width*.10,-.035*scale)
        mesh.lamina((start,blade(.69,width*.40),peak,midrib),UV_RIGHT,matched_normals=True)
        mesh.lamina((midrib,peak,notch,tip),UV_LEFT,matched_normals=True)
        mesh.lamina((start,midrib,tip,blade(.78,-width*.54)),UV_LEFT,matched_normals=True)
    else:
        mesh.lamina((start,blade(.63,width),end,midrib),UV_RIGHT,matched_normals=True)
        mesh.lamina((start,midrib,end,blade(.63,-width)),UV_LEFT,matched_normals=True)


def trunk(mesh, species, profile, form, base):
    radius = profile.radius
    shaft = species == FOX and form == 5 and not base
    shoot = species == FISH and form == 5 and not base
    if shaft:
        rings = ((radius,0),(radius*.96,.17),(radius*.78,1.015))
    elif shoot:
        # North-facing artwork leans away from the planting's center, which is south.
        # The top is centered so it meets the saved vertical course above this one.
        rings = ((radius*1.12,0),(radius*1.04,.14),(radius*.97,.47),(radius,.85),(radius,1))
    elif base and form < 3:
        rings = ((radius*1.19,0),(radius*.94,.26))
    elif base:
        flare = {FOX:1.50, QUEEN:1.18, FISH:1.37, SAGO:1.15}[species]
        rings = ((radius*flare,0),(radius*(1+(flare-1)*.44),.32),(radius,1))
    else:
        rings = ((radius,0),(radius,1))

    texture = "shaft" if shaft else "young" if shoot or form == 2 and not base else "bark"
    if species == SAGO and not base:
        if form in (0, 1):
            texture = "mid_bark"
        elif form == 3:
            texture = "young"
    mesh.lines.append("usemtl " + texture)

    centers = (.32, .29, .17, .035, 0) if shoot else (0,) * len(rings)
    phase = form == 1 and not base and species != SAGO
    for ((r0,y0),(r1,y1)), (shift0,shift1) in zip(zip(rings,rings[1:]),zip(centers,centers[1:])):
        low,high = trunk_ring(r0,y0,shift0),trunk_ring(r1,y1,shift1)
        for i in range(8):
            j = (i+1)%8
            u0,u1 = i/8,(i+1)/8
            # Alternate the body texture orientation on neighboring woody courses.
            v0,v1 = (1-y0,1-y1) if phase else (y0,y1)
            mesh.face((low[j],low[i],high[i],high[j]),"stalk",coordinates=((u1,v0),(u0,v0),(u0,v1),(u1,v1)))
    cap_radius, cap_y = rings[-1]
    cap = trunk_ring(cap_radius,cap_y)
    for i in range(8):
        mesh.face((cap[i],cap[(i+1)%8],(.5,cap_y,.5)),"stalk")
    if species == SAGO and not base and form == 3:
        cycad_rims(mesh,radius)
    if base and form < 2:
        for i in range(2+form):
            if species == SAGO and form == 1:
                sections(mesh,(.5,cap_y,.5),species,profile,i*137.5,0,.21+.028*i,0)
            else:
                first_leaf(mesh,species,(.5,cap_y,.5),i*137.5,.72+.095*i)


def cycad_scars():
    """Shared staggered scars around the stipe, periodic at the vertical joins."""
    rng=Random("queen sago retained petiole bases")
    counts=(13,11,14,12,13,11,12,13)
    for row,count in enumerate(counts):
        for column in range(count):
            u=((column+(row%2)*.49)/count+rng.uniform(-.023,.023))%1
            v=row/len(counts)+rng.uniform(-.043,.043)
            half_width=rng.uniform(.026,.061)
            height=rng.uniform(.083,.146)
            slant=rng.uniform(-.035,.035)
            tone=rng.randint(-20,23)
            yield u,v,half_width,height,slant,tone


def cycad_bark(section):
    """Layer weathered scales below and warmer, raised petiole remnants near the crown."""
    image=Image.new("RGB",(64,64))
    scars=tuple(cycad_scars())
    noise=Random("cycad bark grain")
    for y in range(64):
        height=1-y/63
        v=height%1
        for x in range(64):
            u=(x/63)%1
            weather=5*cos(2*pi*(7*u+.45*sin(v*2*pi))) + 6*sin(2*pi*(3*u+4*v))
            grain=noise.randint(-6,6)
            tint=(0,0,0)
            if section=="bark":
                age=(1-height)**1.5
                tint=(-5*age,-3*age,2*age)
            elif section=="mid_bark":
                swell=sin(pi*height)**2
                tint=(4*swell,1*swell,-3*swell)
            elif section=="young":
                fresh=height**1.25
                tint=(18*fresh,8*fresh,-10*fresh)
            shade=-15+weather+grain
            # Successive bases overlap. Use the uppermost pad covering this texel.
            visible=None
            for center,level,width,length,slant,tone in scars:
                dv=((v-level+.5)%1-.5)/length
                if not -.44 < dv < .50:
                    continue
                across=(u-center-slant*dv+.5)%1-.5
                rank=1-1.14*abs(dv-.06)
                if abs(across) > width*rank:
                    continue
                sample=(dv,tone,across/width)
                if visible is None or dv < visible[0]:
                    visible=sample
            if visible is not None:
                dv,tone,across=visible
                rim=11 if dv > .27 else -24 if dv < -.31 else 0
                ridge=7*(1-abs(across)) - 4.5*across
                weather_mix=1.0 if section!="young" else 1-.22*height
                shade=3+tone*weather_mix+rim+ridge+weather+grain
            rgb=tuple(round(k+t+shade) for k,t in zip((113,103,91),tint))
            image.putpixel((x,y),rgb)
    for y in range(64):
        image.putpixel((63,y),image.getpixel((0,y)))
    return image


def cycad_rims(mesh,radius):
    """Raise a few real petiole lips on the upper woody course."""
    ring=trunk_ring(radius,0)

    def surface(u,y,offset=0):
        corner=(u%1)*8
        i=int(corner)
        f=corner-i
        one,two=ring[i],ring[(i+1)%8]
        x=one[0]+f*(two[0]-one[0])
        z=one[2]+f*(two[2]-one[2])
        return x+offset*cos(u*2*pi),y,z+offset*sin(u*2*pi)

    candidates=[scar for scar in cycad_scars() if .69<=scar[1]<=.91 and scar[2]>.043 and .075<=scar[0]<=.925]
    for i,(u,v,w,h,slant,_) in enumerate(candidates):
        y0,y1=v-h*.37,v+h*.36
        lean=slant*.37
        left,right=u-w*.79,u+w*.79
        lip=.018+.004*(i%3)
        a=(right+lean,y1,0)
        b=(u+lean,y1+.006,.004)
        c=(left+lean,y1,0)
        d=(left-lean*.35,y0+.023,.005)
        e=(u-lean*.45,y0,lip)
        f=(right-lean*.35,y0+.029,.007)
        g=(u-lean*.55,y0-.013,0)
        for face in ((f,e,b,a),(e,d,c,b),(f,g,e),(e,g,d)):
            mesh.face(tuple(surface(*vertex) for vertex in face),"stalk",
                      coordinates=tuple((vertex[0]%1,vertex[1]) for vertex in face))


def materials(folder,species,profile):
    for name,palette in zip(MATERIALS,(profile.leaf,profile.under,(117,139,69),
                                     profile.bark,profile.shaft,
                                     (110,111,73) if species == SAGO else profile.shaft)):
        if species == SAGO and name in {"bark","young"}:
            cycad_bark(name).save(folder/f"{name}.png")
            continue
        image=Image.new("RGB",(64,64))
        rng=Random(species+name)
        for y in range(64):
            for x in range(64):
                u,v = x/63,y/63
                shade = rng.randrange(-5,6)
                if name in {"bark","young"}:
                    frequency = {FOX:6, QUEEN:3, FISH:3}[species]
                    ring = (frequency*v + .21 + .035*sin(u*6*pi) + .018*cos(u*10*pi))%1
                    shade += -28 if ring < .095 else 10 if ring < .24 else 0
                    shade += 4*cos(u*8*pi)*sin(v*6*pi)
                elif name == "shaft":
                    shade += 11*cos(u*6*pi) + 12*(v-.5)
                    if species == FOX and rng.random()<.075: shade -= 26
                else:
                    shade += 8*cos(u*8*pi)+(.5-v)*15+(9 if abs(x-32)<2 else 0)
                image.putpixel((x,y), color(palette,int(shade)))
        if name in {"bark","shaft","young"}:
            for y in range(64): image.putpixel((63,y),image.getpixel((0,y)))
        if name in {"bark","young"}:
            for x in range(64): image.putpixel((x,63),image.getpixel((x,0)))
        image.save(folder/f"{name}.png")
    if species == SAGO:
        middle=cycad_bark("mid_bark")
        older=Image.open(folder/"bark.png")
        young=Image.open(folder/"young.png")
        edge=older.crop((0,0,64,1))
        middle.paste(edge,(0,0))
        middle.paste(edge,(0,63))
        young.paste(edge,(0,63))
        middle.save(folder/"mid_bark.png")
        young.save(folder/"young.png")



# The primary stem carries the crest and the older drape. Shorter growing
# points send rising fronds into the waist and older ones toward the soil.
# The upper ribs turn away from their original bearings above these same heels.
FISHTAIL_CORE_HEELS = (12, 137.5, 247, 204, 310)

FISHTAIL_CROWNS = {
    "core": (
        (31, 0, 1.13, (0, .27, .62, 1.05, 1.41, 1.67, 1.72)),
        # Archived diagnostic frond. Preserve its pose for both camera angles.
        (137.5, 0, .79 + .06, RISE[FISH][0]),
        (247, 0, 1.15, (0, .25, .53, .89, 1.22, 1.39, 1.27)),
        (236, 1, .89, (0, .25, .83, 1.32, 1.74, 1.89, 1.76)),
        (310, 2, .91, (0, .10, .29, .28, -.21, -.83, -1.37)),
    ),
    "wide": (
        (-29, 1, 1.00, (0, .24, .48, .68, .71, .49, .20)),
        (39, 2, .95, (0, .11, .21, .12, -.24, -.99, -1.80)),
    ),
    "compact": (
        (-44, 1, .85, (0, .20, .44, .62, .46, .06, -.23)),
        (25, 2, .91, (0, .13, .29, .22, -.17, -.96, -1.85)),
    ),
    "asymmetric": (
        (-12, 1, .94, (0, .12, .31, .54, .72, .70, .44)),
        (51, 2, 1.00, (0, .10, .31, .38, -.09, -.79, -1.65)),
    ),
    "shoot_core": (
        (28, 0, .87, (0, .19, .49, .83, 1.07, 1.18, 1.12)),
        (161, 0, .96, (0, .23, .59, 1.02, 1.37, 1.58, 1.58)),
        (254, 1, .95, (0, .18, .42, .60, .67, .57, .32)),
        (319, 2, .87, (0, .08, .26, .30, .02, -.67, -1.44)),
        (93, 2, .86, (0, .09, .25, .17, -.30, -.98, -1.66)),
    ),
    "shoot_compact": (
        (-32, 1, .87, (0, .15, .41, .70, .94, .99, .82)),
        (39, 2, .91, (0, .10, .20, .15, -.30, -1.00, -1.77)),
    ),
}


def generate_adult_fishtail(assets):
    models = assets / "models/block/palms/tier1" / FISH
    models.mkdir(parents=True, exist_ok=True)
    textures = {name: f"{PREFIX}/{FISH}/{name}" for name in MATERIALS}
    profile = PROFILES[FISH]
    for section, poses in FISHTAIL_CROWNS.items():
        name = f"adult_crown_{section}"
        mesh = CrownMesh(name)
        origin = (.5, .016, .5 if section in {"core", "shoot_core"} else 1.5)
        for index, (bearing, age, scale, rise) in enumerate(poses):
            heel_bearing = FISHTAIL_CORE_HEELS[index] if section == "core" else bearing
            heel = point(origin, radians(heel_bearing), profile.radius * .40, .025 * (index % 3), 0)
            adult_fishtail_frond(mesh, heel, profile, bearing, age, scale, (-1) ** index * .11, rise)
        write_mesh(models, name, mesh)
        for direction, angle in FACING.items():
            model = foliage_model(FISH, name, textures)
            if angle:
                model["transform"] = {"origin": "corner", "rotation": {"y": -angle}}
            emit(models / f"{name}_{direction}.json", model)


def generate(assets, study=False):
    for species,profile in PROFILES.items():
        prefix=f"{PREFIX}/{species}"
        models=assets/"models/block/palms/tier1"/species
        textures=assets/"textures/block/palms/tier1"/species
        for folder in (models,textures,assets/"textures/item"):
            folder.mkdir(parents=True,exist_ok=True)
        material_names=(*MATERIALS,"mid_bark") if species==SAGO else MATERIALS
        (models/"mature_crown.mtl").write_text("\n".join(
            f"newmtl {name}\nKd 1 1 1\nd 1\nmap_Kd #{name}" for name in material_names
        )+"\n",encoding="ascii")
        materials(textures,species,profile)
        references={name:f"{prefix}/{name}" for name in MATERIALS}
        for role in ("base","stem","leaf"):
            variants={}
            for form in range(6):
                name=f"{role}_{form}"
                mesh=CrownMesh(name)
                if role != "leaf":
                    trunk(mesh,species,profile,form,role=="base")
                elif study and form in (0,1):
                    sections(mesh,(.5,.06,.5),species,profile,1,1,1,0)
                    if form == 1:
                        sections(mesh,(.5,.095,.5),species,profile,27,2,.94,.10)
                else:
                    crown(mesh,species,profile,form)
                write_mesh(models,name,mesh)
                for facing,angle in FACING.items():
                    oriented=f"{name}_{facing}"
                    textures_for_model=references
                    if species==SAGO and role=="stem" and form in (0,1):
                        textures_for_model={**references,"mid_bark":f"{prefix}/mid_bark"}
                    model=foliage_model(species,name,textures_for_model)
                    if angle:
                        model["transform"]={"origin":"corner","rotation":{"y":-angle}}
                    emit(models/f"{oriented}.json",model)
                    variants[f"facing={facing},form={form}"]={"model":f"{prefix}/{oriented}"}
            emit(assets/"blockstates"/f"{species}_{role}.json",{"variants":variants})
        item=f"{species}_sapling"
        icon(assets/"textures/item"/f"{item}.png",species,profile)
        emit(assets/"models/item"/f"{item}.json",{"parent":"minecraft:item/generated",
             "textures":{"layer0":f"britannia_mod:item/{item}"}})
    generate_adult_fishtail(assets)


if __name__ == "__main__":
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("--output",type=Path,default=ASSETS)
    parser.add_argument("--leaf-studies",action="store_true")
    parser.add_argument("--fishtail-adult", action="store_true")
    args=parser.parse_args()
    if args.fishtail_adult:
        generate_adult_fishtail(args.output)
    else:
        generate(args.output,args.leaf_studies)
