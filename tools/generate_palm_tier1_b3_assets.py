"""Generate the six B3 solitary fan palettes, connected blades and sectional models."""
from argparse import ArgumentParser
from dataclasses import dataclass, replace
from math import cos, pi, radians, sin
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, color, emit, foliage_model, write_mesh
from generate_palm_tier1_b2_assets import point, sprite_seed, twig
from generate_palm_tier1_habit_assets import CrownMesh


@dataclass(frozen=True)
class Fan:
    radius: float
    stalk: float
    blade: float
    opening: int
    costa: float
    droop: float
    pitch: int
    upper: tuple[int, int, int]
    lower: tuple[int, int, int]
    bark: tuple[int, int, int]


@dataclass(frozen=True)
class FanBladePose:
    turn: int
    blade_pitch: int
    split: float
    bend_start: float
    drop: float


@dataclass(frozen=True)
class DrapedChineseFan:
    bearing: int
    stalk_reach: float
    hub_height: float
    blade_length: float
    blade_pitch: int
    roll: int
    split: float
    ribbon_drop: float


@dataclass(frozen=True)
class ChineseFanFace:
    turn: int
    pitch: int
    roll: int
    shoulder: float
    bend: float
    hub_reach: float = 0
    hub_lift: float = 0
    hub_turn: int = 0
    ribbon_inset: float = 0
    stray_angle: float = 0


# Per-blade poses for the descending rank. The outer sections rotate with
# their block states, so the wide face recurs around the plant, not the camera.
CHINESE_DESCENDING_FACES = {
    2: (
        ChineseFanFace(-19, -45, -46, .70, .24, hub_reach=.23, hub_lift=.28,
                       hub_turn=-20, ribbon_inset=.38, stray_angle=-34),
        ChineseFanFace(-21, -60, 30, .70, .28, hub_reach=-.10, hub_lift=.13,
                       hub_turn=15, ribbon_inset=.39, stray_angle=32),
    ),
    3: (
        None,
        ChineseFanFace(30, -67, 18, .73, .34, hub_reach=.02, hub_lift=-.06,
                       hub_turn=44, ribbon_inset=.33, stray_angle=-10.667),
    ),
    4: (
        None,
        ChineseFanFace(35, -48, -31, .72, .23, hub_reach=.05, hub_lift=.28,
                       hub_turn=-13, ribbon_inset=.39, stray_angle=-43),
    ),
}


# Each outer cell contributes a shoulder below the existing raised fans
# and a longer blade beneath it. Bearings and joints differ between the
# two cell layouts so neighboring leaves occupy different planes.
CHINESE_LOWER_RANKS = {
    # Narrower saved shapes have fewer sloping faces on the shoulders.
    # Fill near the trunk with two smaller descending fans.
    2: (
        DrapedChineseFan(121, .81, -1.47, 1.24, -38, 20, .60, 1.58),
        DrapedChineseFan(301, .74, -1.24, 1.34, -36, -15, .62, 1.68),
    ),
    3: (
        DrapedChineseFan(-36, .95, -.65, 1.62, 6, -21, .61, 1.68),
        DrapedChineseFan(16, 1.07, -1.18, 1.67, -33, 19, .57, 2.64),
    ),
    4: (
        DrapedChineseFan(41, .87, -.84, 1.55, 4, 25, .64, 1.48),
        DrapedChineseFan(-26, 1.05, -1.42, 1.73, -39, -16, .55, 2.23),
    ),
}


THATCH, CHINESE, WINDMILL, SABAL, MEXICAN, CALIFORNIA = (
    "florida_thatch_palm", "chinese_fan_palm", "windmill_palm", "sabal_palm",
    "mexican_fan_palm", "california_fan_palm",
)
FANS = {
    THATCH: Fan(.114, .64, 1.25, 71, .12, .38, 22, (93, 141, 73), (130, 157, 100), (137, 125, 104)),
    CHINESE: Fan(.194, .86, 1.91, 80, .28, .99, 28, (76, 127, 66), (114, 148, 88), (122, 110, 93)),
    WINDMILL: Fan(.181, .61, 1.24, 64, .10, .16, 37, (76, 112, 64), (115, 132, 92), (82, 62, 47)),
    SABAL: Fan(.231, .89, 1.63, 68, .57, .47, 18, (81, 122, 73), (111, 141, 104), (122, 110, 93)),
    MEXICAN: Fan(.138, .61, 1.15, 70, .19, .27, 33, (75, 122, 56), (114, 143, 79), (135, 113, 93)),
    CALIFORNIA: Fan(.325, 1.01, 1.76, 76, .23, .35, 26, (91, 123, 76), (124, 149, 108), (143, 128, 108)),
}
SURFACES = ("upper", "underside", "stalk", "bark", "old_leaf")


def blade(mesh, profile, origin, bearing, pitch, roll, size, old=False, *, pose=None, rays=None):
    """The blade starts at the exact end of a two-run petiole."""
    angle, slope = radians(bearing), radians(pitch)
    first_run = profile.stalk * size
    hub = point(origin, angle, first_run*cos(slope), first_run*sin(slope)+.06*size, 0)
    elbow = point(origin, angle, first_run*.54*cos(slope), first_run*.62*sin(slope)+.06*size, 0)
    mesh.lines.append("usemtl stalk")
    twig(mesh, origin, elbow, .032*size, .023*size)
    twig(mesh, elbow, hub, .023*size, .015*size)
    count = rays if rays is not None else (15 if profile.droop > .7 else 13)
    spread = radians(profile.opening)
    step = 2 * spread / count
    length = profile.blade * size
    tip_bend = profile.droop * (1.18 if old else .6) * size
    roll = radians(roll)
    fold = sin(roll)
    blade_pitch = min(slope*.58, radians(34)) if pose is None else radians(pose.blade_pitch)
    split = (.62 if profile.droop > .7 else .71) if pose is None else pose.split

    def tip(theta, t, edge=0):
        ray = length*(.78+.22*cos(theta))*(1+.027*cos(theta*19))
        forward, side = ray*t*cos(theta), ray*t*sin(theta)
        midrib = profile.costa * sin(t*pi*.84) * cos(theta)**2 * size
        if pose is not None:
            # Keep the shoulder continuous across neighboring radial sectors.
            # Roll the whole folded surface about its costa before adding gravity.
            shoulder = midrib + abs(side)*.13 + edge
            width = side*cos(roll) - shoulder*sin(roll)
            ridge = side*fold + shoulder*cos(roll)
            fall = max(0, (t-pose.bend_start)/(1-pose.bend_start))
            drop = size*pose.drop*fall**1.45*(.94+.13*cos(theta*2.2+.6))
            reach = forward*cos(blade_pitch) - ridge*sin(blade_pitch) - .15*size*fall**2
            rise = forward*sin(blade_pitch) + ridge*cos(blade_pitch) - drop
            return point(hub, angle, reach, rise, width)
        drop = tip_bend * max(0, (t-.40)/.60)**2
        rise = forward*sin(blade_pitch) + midrib - drop + side*fold + abs(side)*.10 + edge
        return point(hub, angle, forward*cos(blade_pitch), rise, side)

    for i in range(count):
        theta = -spread + (i+.5)*step
        # Adjacent shoulders meet before the narrow free segments separate.
        l = tip(theta + step*.5,split,-.022*size)
        r = tip(theta - step*.5,split,-.022*size)
        peak = tip(theta,split,.034*size)
        root_uv = (.50,.97)
        mesh.lamina([hub,l,peak], [root_uv,(.06,.38),(.50,.38)])
        mesh.lamina([hub,peak,r], [root_uv,(.50,.38),(.94,.38)])
        bend = .86 if pose is None else max(split+.10, pose.bend_start+.14+.026*cos(theta*2))
        left = tip(theta + step*.19,bend,-.011*size)
        right = tip(theta - step*.19,bend,-.011*size)
        edge = tip(theta+(i%3-1)*.07*step,1,.012*size)
        mesh.lamina([l,left,edge,peak],[(.06,.38),(.20,.16),(.50,.025),(.50,.38)],matched_normals=True)
        mesh.lamina([peak,edge,right,r],[(.50,.38),(.50,.025),(.80,.16),(.94,.38)],matched_normals=True)


def chinese_draped_blade(mesh, profile, socket, fan, face):
    bearing = radians(fan.bearing)
    pitch, roll = radians(fan.blade_pitch), radians(fan.roll)
    origin = point(socket, bearing, profile.radius*.77, -.05, 0)
    hub = point(origin, bearing, fan.stalk_reach, fan.hub_height, 0)
    reach = fan.stalk_reach if face is None else fan.stalk_reach+face.hub_reach
    height = fan.hub_height if face is None else fan.hub_height+face.hub_lift
    stalk_bearing = bearing if face is None else bearing+radians(face.hub_turn)
    elbow = point(origin, stalk_bearing, reach*.43, height*.28, 0)
    blade_hub = point(origin, stalk_bearing, reach, height, 0)
    mesh.lines.append("usemtl stalk")
    twig(mesh, origin, elbow, .035, .027)
    twig(mesh, elbow, blade_hub, .027, .018)

    opening, rays = radians(80), 15
    step = 2*opening/rays

    def surface(theta, t, edge=0):
        # The proximal folds share edges. Past the split, each strip loses
        # horizontal reach and falls under its own shoulder.
        radius = fan.blade_length*(.88+.12*cos(theta))
        sag = max(0, (t-fan.split)/(1-fan.split))
        span = radius*(t-.49*max(0,t-fan.split))
        along, across = span*cos(theta), span*sin(theta)*.98
        ridge = profile.costa*.70*sin(t*pi*.88)*cos(theta)**2 + .08*abs(across) + edge
        width = across*cos(roll) - ridge*sin(roll)
        cross_height = across*sin(roll) + ridge*cos(roll)
        reach = along*cos(pitch) - cross_height*sin(pitch) - .11*sag*sag
        drop = fan.ribbon_drop*sag**1.27*(.89+.11*cos(theta*2.25+.33*fan.roll/20))
        rise = along*sin(pitch) + cross_height*cos(pitch) - drop
        return point(hub, bearing, reach, rise, width)

    def posed_surface(theta, t, edge=0):
        original = surface(theta, t, edge)
        if face is None:
            return original
        sag = max(0, (t-fan.split)/(1-fan.split))
        blend = max(0, 1-sag/.75)**1.3
        vertex = original
        if blend > 0:
            # Turn the folded blade around the petiole and blend the new
            # shoulder into the existing ribbon geometry.
            radius = fan.blade_length*(.88+.12*cos(theta))*face.shoulder
            along, across = radius*cos(theta), radius*sin(theta)*.98
            ridge = profile.costa*.70*sin(face.shoulder*pi*.88)*cos(theta)**2 + .08*abs(across) + edge
            fold, tilt = radians(face.roll), radians(face.pitch)
            width = across*cos(fold) - ridge*sin(fold)
            folded_y = across*sin(fold) + ridge*cos(fold)
            shoulder = point(blade_hub, bearing+radians(face.turn),
                             along*cos(tilt)-folded_y*sin(tilt),
                             along*sin(tilt)+folded_y*cos(tilt), width)
            old_shoulder = surface(theta, fan.split, edge)
            vertex = tuple(value+blend*(new-old) for value,new,old in zip(original,shoulder,old_shoulder))

        # Gather the ribbons inward below each fold. A few outer rays keep
        # more reach near the tip, softening the edge of the lower crown.
        stray = max(0, min(1, (.30-abs(theta-radians(face.stray_angle)))/.20))
        release = min(1, sag/.75)**3
        inset = face.ribbon_inset*sag**.72*(1-stray*release)
        x,y,z = vertex
        return x+(socket[0]-x)*inset, y, z+(socket[2]-z)*inset

    root_uv = (.50,.97)
    for index in range(rays):
        theta = -opening+(index+.5)*step
        left = posed_surface(theta+step*.5,fan.split,-.014)
        center = posed_surface(theta,fan.split,.026)
        right = posed_surface(theta-step*.5,fan.split,-.014)
        mesh.lamina([blade_hub,left,center], [root_uv,(.06,.38),(.50,.38)])
        mesh.lamina([blade_hub,center,right], [root_uv,(.50,.38),(.94,.38)])

        turn = fan.split+(1-fan.split)*(.35 if face is None else face.bend)
        taper = fan.split+(1-fan.split)*.75
        drift = (.05*cos(index*2.4+fan.bearing))*step
        strip = .28 if face is None else .25+.055*cos(index*1.9+fan.bearing*.1)
        l_turn = posed_surface(theta+step*strip,turn)
        m_turn = posed_surface(theta,turn,.017)
        r_turn = posed_surface(theta-step*strip,turn)
        l_taper = posed_surface(theta+step*.195+drift,taper)
        r_taper = posed_surface(theta-step*.195+drift,taper)
        end = posed_surface(theta+drift,1-(index%3)*.019)
        mesh.lamina([left,l_turn,m_turn,center],
                    [(.06,.38),(.18,.26),(.50,.26),(.50,.38)],matched_normals=True)
        mesh.lamina([center,m_turn,r_turn,right],
                    [(.50,.38),(.50,.26),(.82,.26),(.94,.38)],matched_normals=True)
        mesh.lamina([l_turn,l_taper,r_taper,r_turn],
                    [(.18,.26),(.29,.13),(.71,.13),(.82,.26)],matched_normals=True)
        mesh.lamina([l_taper,end,r_taper], [(.29,.13),(.50,.025),(.71,.13)])


def chinese_mature_crown(mesh, profile, form):
    if form in (3, 4):
        # The persisted outer cells repeat this pair around the shared trunk.
        # Let one open toward the shoulder and one fall under it.
        poses = (
            (-22, 24, -22, 1.03, FanBladePose(-11, 30, .68, .62, .82)),
            (21, 8, 19, .85, FanBladePose(13, -19, .60, .55, .92)),
        ) if form == 3 else (
            (-34, 14, -13, 1.07, FanBladePose(9, 19, .66, .57, 1.00)),
            (17, 26, 26, .94, FanBladePose(-7, 34, .70, .68, .74)),
        )
        socket, inset, lift = (.5,-.02,1.5), .65, 0
    else:
        poses = (
            (-8, 58, -18, .69, FanBladePose(-12, 48, .72, .68, .58)),
            (108, 47, 22, .82, FanBladePose(12, 37, .67, .59, .80)),
            (218, 61, -10, .73, FanBladePose(-9, 52, .70, .64, .64)),
            (166, 48, 15, .80, FanBladePose(15, 41, .67, .61, .77)),
        )
        socket, inset, lift = (.5,.025,.5), .48, .05
    for bearing, pitch, roll, size, pose in poses:
        origin = point(socket, radians(bearing), profile.radius*inset, lift, 0)
        blade(mesh, profile, origin, bearing+pose.turn, pitch, roll, size, pose=pose)


# Bearing, stalk pitch, blade pitch, roll, scale, split, onset, droop.
THATCH_EARLY_FANS = (
    (-26, 67, 57, -12, .35, .42, .63, .13),
    (92, 43, 34, 21, .35, .33, .57, .24),
    (191, 55, 46, -16, .34, .43, .62, .17),
)
THATCH_LOW_ROSETTE = (
    (-22, 71, 59, -10, .54, .61, .62, .27),
    (75, 39, 25, 22, .66, .61, .57, .38),
    (170, 56, 43, -21, .60, .63, .57, .35),
    (260, 32, 11, -10, .65, .57, .56, .43),
)
THATCH_YOUNG_CROWN = (
    (-42, 64, 56, -12, .71, .61, .59, .32),
    (40, 48, 36, 13, .81, .62, .56, .40),
    (117, 31, 22, -19, .85, .58, .54, .52),
    (197, 55, 49, 24, .74, .61, .59, .32),
    (277, 27, 16, -24, .82, .57, .53, .50),
)
THATCH_MATURE_CENTER = (
    (-14, 72, 63, -12, .80, .61, .62, .32),
    (78, 56, 49, 24, .83, .60, .55, .45),
    (165, 68, 59, -18, .82, .63, .63, .34),
    (255, 49, 32, 16, .90, .59, .55, .39),
)
THATCH_MATURE_OUTER = {
    3: (
        (-20, 18, 24, -34, 1.06, .62, .57, .51),
        (28, -15, -32, 27, .92, .57, .48, .81),
    ),
    4: (
        (16, 31, 23, 22, 1.02, .59, .62, .53),
        (-32, -9, -33, -32, 1.00, .60, .51, .92),
        (45, -7, 3, 22, .82, .58, .48, .68),
    ),
}
# Two different shoulder overlaps turn with the saved center facing. These
# sections are used only above an adult base, so forms shared with young palms
# keep the selected meshes.
THATCH_ADULT_SHOULDERS = (
    ("adult_leaf_3_counter", 3, 0, (-17, 5, 31, -51, 1.06, .62, .57, .60)),
    ("adult_leaf_4_clock", 4, 2, (35, -13, 19, 24, .88, .59, .52, .65)),
    ("adult_leaf_4_counter", 4, 0, (11, 13, 25, 37, 1.02, .59, .59, .56)),
    ("adult_leaf_3_rear", 3, 0, (-18, 6, 17, -36, 1.02, .62, .56, .52)),
)


def thatch_fan(mesh, profile, socket, pose, rays=13):
    bearing, petiole, pitch, roll, size, split, bend, drop = pose
    origin = point(socket, radians(bearing), profile.radius*.55, 0, 0)
    blade(mesh, profile, origin, bearing, petiole, roll, size,
          pose=FanBladePose(0,pitch,split,bend,drop), rays=rays)


def thatch_seedling(mesh, profile, form):
    # A young nursery specimen retains paired folds low on the shoot.
    # The central spear opens to a small palmate fan in the next form.
    narrow = replace(profile, opening=32, blade=1.64, stalk=.56, costa=.09)
    for index,pose in enumerate(THATCH_EARLY_FANS[:form+2]):
        if index == 0 and form == 0:
            thatch_fan(mesh, replace(narrow, opening=16), (.5,.105,.5), pose, rays=1)
        elif index == 0:
            thatch_fan(mesh, replace(narrow, opening=54), (.5,.12,.5), pose, rays=5)
        else:
            thatch_fan(mesh, narrow, (.5,.105,.5), pose, rays=2)


def thatch_retained(mesh, profile, socket, bearing, reach, length):
    # A folded remnant starts at the leaf ring. Its divided, twisted ends
    # occupy a narrow area and leave sky between the older live fans.
    azimuth = radians(bearing)
    root = point(socket, azimuth, profile.radius*.8, -.095, 0)
    hub = point(root, azimuth, reach*.74, -length*.25, 0)
    mesh.lines.append("usemtl old_leaf")
    twig(mesh, root, hub, .020, .012)
    for ray in range(5):
        spread = (ray-2)*.094
        bend = point(hub, azimuth, reach*.72, -length*(.31+.04*ray), spread)
        tip = point(hub, azimuth, reach*(.35+.08*(ray%3)), -length*(.73-.045*abs(ray-2)),
                    spread*1.27+.034*sin(ray*2.3))
        fold = .047+.007*(ray%3)
        left = point(bend, azimuth, 0, -.019, -fold)
        right = point(bend, azimuth, 0, .014, fold)
        uv = ((.50,.94),(.13,.45),(.50,.06),(.87,.45))
        for face, mapping in (([hub,left,tip,right],uv),([right,tip,left,hub],uv[::-1])):
            mesh.face(face,"stalk",coordinates=mapping)


def thatch_outer_crown(mesh, profile, form, poses):
    for pose in poses:
        thatch_fan(mesh, profile, (.5,-.08 if pose[1]>0 else -.20,1.5), pose)
    if form == 3:
        thatch_retained(mesh, profile, (.5,0,1.5), 7, .32, 1.10)
    else:
        thatch_retained(mesh, profile, (.5,0,1.5), -11, .45, 1.27)


def thatch_crown(mesh, profile, form):
    if form == 0:
        # The leaf block is already one course above the root. Its rosette
        # reaches down into the compact base and keeps the original claim.
        for pose in THATCH_LOW_ROSETTE:
            thatch_fan(mesh, profile, (.5,-.70,.5), pose, rays=11)
    elif form == 1:
        # This mesh serves both the first raised juvenile and the first trunk
        # form. The tapered sleeve sits inside a woody course when one exists.
        mesh.lines.append("usemtl bark")
        twig(mesh,(.5,-.75,.5),(.5,-.36,.5),.071,.063)
        for pose in THATCH_YOUNG_CROWN:
            thatch_fan(mesh, profile, (.5,-.36,.5), pose, rays=11)
    elif form in THATCH_MATURE_OUTER:
        thatch_outer_crown(mesh, profile, form, THATCH_MATURE_OUTER[form])
    else:
        socket = (.5,.04,.5)
        for pose in THATCH_MATURE_CENTER:
            thatch_fan(mesh, profile, socket, pose)
        if form == 5:
            thatch_fan(mesh, profile, (.5,-.03,.5), (318, 47, 33, -17, .77, .62, .57, .35))


def crown(mesh, profile, form, single=False, overlap=False):
    if single:
        blade(mesh, profile, (.5,.13,.5), 22, profile.pitch, -14, .91, True)
    elif overlap:
        blade(mesh, profile, (.5,.13,.5), 22, profile.pitch, -14, .91, True)
        blade(mesh, profile, (.56,.09,.54), -25, profile.pitch-11, 15, .86, True)
    elif profile is FANS[THATCH]:
        thatch_crown(mesh, profile, form)
    elif profile is FANS[CHINESE] and form >= 3:
        chinese_mature_crown(mesh, profile, form)
    elif form in (3, 4):
        # Outer blocks sit one cell from the trunk. In local coordinates the same
        # growing point is one block behind their centers.
        for bearing,pitch,roll,size in ((-22,-6,-16,.95),(21,-15,12,.78)) if form == 3 else (
                (-34,-9,-19,1.0),(17,-17,17,.88)):
            angle=radians(bearing)
            blade(mesh,profile,point((.5,-.02,1.5),angle,profile.radius*.65,0,0),
                  bearing,profile.pitch+pitch,roll,size,True)
    else:
        layout = ((-30,44,-8,.56),(42,38,16,.50),(166,53,10,.46)) if form == 0 else (
            (-36,35,-13,.78),(42,42,19,.72),(135,55,-13,.64),(213,30,11,.70)) if form == 1 else (
            (-8,64,-14,.66),(108,52,14,.82),(218,56,-15,.72))
        if form == 5:
            layout += ((166,48,8,.84),)
        elif form == 2 and profile.radius >= .19:
            # Fill the inside of the broader crowns with a short rising blade.
            layout += ((164,62,6,.57),)
        for bearing,pitch,roll,size in layout:
            angle=radians(bearing)
            blade(mesh,profile,point((.5,.025,.5),angle,profile.radius*.48,.05,0),
                  bearing,pitch,roll,size)


def chinese_draped_crown(mesh, profile, form):
    crown(mesh, profile, form)
    socket = (.5,.025,.5) if form == 2 else (.5,-.02,1.5)
    for fan, face in zip(CHINESE_LOWER_RANKS[form], CHINESE_DESCENDING_FACES[form]):
        chinese_draped_blade(mesh, profile, socket, fan, face)


def ring(radius, y):
    return [( .5+radius*cos(i*pi/4),y,.5+radius*sin(i*pi/4)) for i in range(8)]


WINDMILL_UPPER = (
    # Bearing, petiole pitch, blade pitch, roll, scale.
    (-43, 60, 62, -18, .99),
    (53, 74, 69, 17, .91),
    (151, 58, 56, -13, 1.03),
    (243, 51, 51, 25, .81),
)
WINDMILL_INNER_SHOULDERS = (
    (21, 19, 11, -39, .90),
    (213, 12, -12, 32, .87),
)
WINDMILL_OUTER = {
    "3": ((-33, 13, 24, -23, 1.12), (19, 6, -42, 23, 1.02)),
    "4": ((26, 7, 17, 30, 1.17), (-29, -19, -19, -18, 1.06)),
    "rear": ((-13, 21, 29, 19, 1.03), (29, 11, -49, -23, 1.01)),
}


def windmill_collar(mesh, radius, form):
    """Overlap the bark core with torn fibers and a few retained petiole bases."""
    rng = Random(3800 + form)
    steps = 12
    heights = (-1.13, -.75, -.34, .02)
    widths = (.85, 1.04, 1.36, 1.31)
    angles = [radians(i * 360 / steps + rng.uniform(-5, 5)) for i in range(steps)]
    rows = []
    for row, (height, width) in enumerate(zip(heights, widths)):
        rows.append([point((.5, height, .5), angle, radius * width * rng.uniform(.93, 1.07),
                           rng.uniform(-.06, .065) if row else 0, 0) for angle in angles])

    mesh.lines.append("usemtl bark")
    for row, (low, high) in enumerate(zip(rows, rows[1:])):
        for i in range(steps):
            j = (i + 1) % steps
            a, b = i / steps, (i + 1) / steps
            below, above = row / (len(rows) - 1), (row + 1) / (len(rows) - 1)
            mesh.face([low[j], low[i], high[i], high[j]], "stalk",
                      coordinates=((b, below), (a, below), (a, above), (b, above)))

    # Small twisted strands interrupt the silhouette without making a skirt.
    for i in range(21):
        angle = radians(i * 137.508 + rng.uniform(-16, 16))
        height = rng.uniform(-.57, .025)
        center = (.5, height, .5)
        root_r = radius * (1.29 if height > -.38 else 1.16)
        tip_r = root_r + rng.uniform(.018, .062)
        drift, fall = rng.uniform(-.044, .052), rng.uniform(.13, .32)
        span = rng.uniform(.016, .039)
        fiber = [point(center, angle, root_r, 0, -span),
                 point(center, angle, root_r, .035, span),
                 point(center, angle, tip_r, -fall * .51, drift + span * .41),
                 point(center, angle, tip_r - .014, -fall, drift)]
        uv = ((.24, .96), (.72, .96), (.76, .42), (.48, .04))
        if i in (2, 9, 13, 16):
            mesh.lines.append("usemtl old_leaf")
        mesh.face(fiber, "stalk", coordinates=uv)
        mesh.face(fiber[::-1], "stalk", coordinates=uv[::-1])
        if i in (2, 9, 13, 16):
            mesh.lines.append("usemtl bark")

    for i, bearing in enumerate((22, 61, 145, 196, 241, 320, 349)):
        angle = radians(bearing + rng.uniform(-8, 8))
        socket = (.5, rng.uniform(-.39, -.075), .5)
        turn, lip = rng.choice((-1, 1)), rng.uniform(.273, .302)
        a = point(socket, angle, radius * 1.05, -.094, -.047)
        b = point(socket, angle, radius * 1.13, -.065, .052)
        c = point(socket, angle, lip, .038, .064 + turn * .026)
        d = point(socket, angle, lip - .021, .11, -.037 + turn * .04)
        ridge = point(socket, angle, lip + .014, .022, turn * .036)
        mesh.lines.append("usemtl bark")
        mesh.face([a, b, c, ridge], "stalk")
        mesh.face([a, ridge, d], "stalk")
        mesh.lines.append("usemtl old_leaf")
        mesh.face([ridge, c, d], "stalk")


# Mature Sabal fans are grouped by their existing crown blocks. The short
# inner stalks lift the crest and the side pairs cross beneath it.
# Bearing, petiole pitch, blade pitch, roll, scale, split, bend start, drop.
SABAL_INNER = (
    (-38, 56, 55, -23, .91, .60, .62, .36),
    (50, 72, 70, 11, .85, .59, .60, .26),
    (153, 47, 47, -26, .90, .60, .56, .47),
    (245, 33, 25, 33, .89, .57, .55, .53),
    (26, -7, -30, -19, .81, .57, .52, .63),
    (195, -9, -26, -19, .88, .55, .54, .63),
    (132, -2, -29, -27, .94, .56, .53, .72),
    (273, 9, -15, 43, .94, .55, .51, .64),
)
SABAL_OUTER = {
    "3": ((-27, 13, 16, -34, 1.02, .56, .56, .65),
          (25, 0, -25, 30, .95, .54, .51, .71)),
    "4": ((19, 14, 19, 31, 1.01, .60, .53, .62),
          (-31, 4, -23, -31, 1.0, .57, .49, .80)),
    "rear": ((-20, 12, -7, 27, .98, .60, .56, .63),
             (31, 2, -35, -12, .82, .56, .50, .64)),
}


def sabal_mature_assets(assets):
    models = assets / "models/block/palms/tier1" / SABAL
    models.mkdir(parents=True, exist_ok=True)
    textures = {surface: f"{PREFIX}/{SABAL}/{surface}" for surface in SURFACES}
    profile = replace(FANS[SABAL], stalk=.79)
    inner = replace(profile, stalk=.55, costa=.38, opening=73)
    for section in ("2", "3", "4", "5", "rear"):
        name = f"adult_leaf_{section}"
        mesh = CrownMesh(name)
        center = section in ("2", "5")
        socket = (.5, .005, .5 if center else 1.5)
        poses = SABAL_INNER if center else SABAL_OUTER[section]
        for index, (bearing, petiole, tilt, roll, size, split, bend, drop) in enumerate(poses):
            if section == "5":
                bearing += 16
                size *= 1.05
            height = .025 + .04 * (index % 3) if center else .03 - .12 * index
            if center and index >= 4:
                height -= .21
            origin = point(socket, radians(bearing), profile.radius * .65, height, 0)
            pose = FanBladePose(0, tilt, split, bend, drop)
            fan = inner if center and index >= 4 else profile
            blade(mesh, fan, origin, bearing, petiole, roll, size, pose=pose, rays=15)
        write_mesh(models, name, mesh)
        for facing, angle in FACING.items():
            model = foliage_model(SABAL, name, textures)
            if angle:
                model["transform"] = {"origin": "corner", "rotation": {"y": -angle}}
            emit(models / f"{name}_{facing}.json", model)


def windmill_adult(mesh, section):
    center = section in ("2", "5")
    socket = (.5, .005, .5 if center else 1.5)
    profile = replace(FANS[WINDMILL], opening=70)
    if center:
        windmill_collar(mesh, profile.radius, int(section))
    poses = WINDMILL_UPPER + WINDMILL_INNER_SHOULDERS if center else WINDMILL_OUTER[section]
    bearing_shift = 18 if section == "5" else 0
    for i, (bearing, petiole, tilt, roll, size) in enumerate(poses):
        bearing += bearing_shift
        inner_shoulder = center and i >= len(WINDMILL_UPPER)
        old = not center and i == 1
        root_y = .01 + (i % 3) * .045 if center else -.08 if old else .045
        origin = point(socket, radians(bearing), profile.radius * .72,
                       root_y, 0)
        pose = FanBladePose(0, tilt, .69 if old else .67, .72 if old else .73, .18 if old else .12)
        blade(mesh, profile, origin, bearing, petiole, roll, size, old, pose=pose,
              rays=11 if inner_shoulder else None)


def windmill_mature_assets(assets):
    models = assets/"models/block/palms/tier1"/WINDMILL
    models.mkdir(parents=True, exist_ok=True)
    textures = {surface:f"{PREFIX}/{WINDMILL}/{surface}" for surface in SURFACES}
    for section in ("2", "3", "4", "5", "rear"):
        name = f"adult_leaf_{section}"
        mesh = CrownMesh(name)
        windmill_adult(mesh, section)
        write_mesh(models, name, mesh)
        for facing, angle in FACING.items():
            model = foliage_model(WINDMILL, name, textures)
            if angle:
                model["transform"] = {"origin":"corner", "rotation":{"y":-angle}}
            emit(models/f"{name}_{facing}.json", model)


def stem(mesh, species, profile, form, base):
    radius = profile.radius
    rings = ((radius*(1.52 if species==MEXICAN else 1.26),0),
             (radius*1.10,.28),(radius,1)) if base else (
             (radius,0),(radius*(1.12 if species==MEXICAN and form==2 else 1),.27),(radius,1))
    if base and species == THATCH and form == 2:
        rings = ((radius*1.13,0),(radius,.12),(radius*.83,.31))
    elif base and form < 2:
        rings = ((radius*.65,0),(radius*.58,.08),(radius*.52,.13)) if species == THATCH else (
            (radius*.87,0),(radius*.75,.13),(radius*.54,.20))
    mesh.lines.append("usemtl bark")
    # Full height UV wraps use the same texel pattern and radius at repeated joins.
    for (r0,y0),(r1,y1) in zip(rings,rings[1:]):
        low,high = ring(r0,y0),ring(r1,y1)
        for i in range(8):
            j=(i+1)%8
            mesh.face([low[j],low[i],high[i],high[j]],"stalk",
                      coordinates=(( (i+1)/8,y0),(i/8,y0),(i/8,y1),((i+1)/8,y1)))
    if base and (form < 2 or (species == THATCH and form == 2)):
        mesh.lines.append("usemtl bark")
        cap_y = rings[-1][1]
        cap = ring(rings[-1][0],cap_y)
        for i in range(0,8,2):
            mesh.face([(.5,cap_y,.5),cap[(i+2)%8],cap[(i+1)%8],cap[i]],"stalk")
        if species == THATCH:
            if form < 2:
                thatch_seedling(mesh, profile, form)
        else:
            for angle,pitch,scale,roll in ((-26,58,.35,-10),(68,48,.3,15),(193,52,.35,-13))[:form+2]:
                blade(mesh,profile,(.5,.17,.5),angle,pitch,roll,scale)
    elif (species==SABAL and form==2 and not base) or (species==SABAL and base and form==3):
        mesh.lines.append("usemtl old_leaf")
        for tier in range(3):
            for i in range(5):
                direction=radians(72*i+33*tier)
                y=.14+.25*tier
                # Forked, recurved stubs radiate from the woody stem.
                for sign in (-1,1):
                    a=point((.5,y,.5),direction,radius*.79,-.10,sign*.078)
                    b=point((.5,y,.5),direction,radius*1.18,.05,sign*.040)
                    c=point((.5,y,.5),direction,radius*1.38,.17,sign*.129)
                    twig(mesh,a,b,.063,.051)
                    twig(mesh,b,c,.051,.020)
    elif species in (MEXICAN,CALIFORNIA) and not base and (form==3 or form==4):
        mesh.lines.append("usemtl old_leaf")
        for i in range(17 if species==CALIFORNIA else 7):
            direction=radians(i*137.508)
            y=.87-(i%3)*.19
            span=(.25 if species==MEXICAN else .49)+(i%4)*.06
            skirt=(.42 if species==MEXICAN else .81)+(i%3)*.14
            for j in range(3):
                bearing=direction+(j-1)*.135
                hub=point((.5,y,.5),direction,radius*.90,0,0)
                middle_l=point((.5,y,.5),bearing,radius+span*.63,-skirt*.36,-.082)
                middle_r=point((.5,y,.5),bearing,radius+span*.63,-skirt*.36,.082)
                tip=point((.5,y,.5),bearing,radius+span*.72,-skirt,0)
                front=[hub,middle_l,tip,middle_r]
                uv=((.50,.96),(.08,.53),(.50,.04),(.92,.53))
                mesh.face(front,"stalk",coordinates=uv)
                mesh.face(front[::-1],"stalk",coordinates=uv[::-1])


def materials(species, profile, destination, neutral):
    palettes=(profile.upper,profile.lower,(112,126,69),profile.bark,(139,114,78))
    for surface, base in zip(SURFACES,palettes):
        image=Image.new("RGB",(64,64))
        rng=Random(sprite_seed(species,surface))
        for y in range(64):
            for x in range(64):
                if neutral:
                    pixel=(181,181,181) if surface in ("bark","old_leaf") else (213,213,213)
                else:
                    period=y*pi/32
                    if surface in ("upper","underside"):
                        delta=(12-max(0,min(12,abs(x-32)*1.22)))+(4 if x<32 else -3)+3*cos(y*.14)
                        if species==CALIFORNIA and x in (3,59):
                            delta+=11
                    elif surface=="bark" and species==WINDMILL:
                        delta=12*sin(x*2*pi/13+sin(period*2))+9*cos(x*.77+sin(period*3)*2)+5*sin(x*2.4-period)
                    elif surface=="bark":
                        wobble=.18*sin(x*pi/16)
                        scar=(1+cos(period*(3 if species==THATCH else 4)+wobble))**11 / 2048
                        delta=5*sin(x*pi/8+sin(period)) - scar*22
                    else:
                        delta=9*sin(x*.90+sin(period))+5*cos(x*1.77)
                    grain=Random(sprite_seed(species,surface)+64*(y%63)+x).randint(-7,7) if surface=="bark" else rng.randint(-5,5)
                    pixel=color(base,delta+grain)
                image.putpixel((x,y),pixel)
        if surface=="bark":
            image.paste(image.crop((0,0,64,1)),(0,63))
        image.save(destination/f"{surface}.png")


def sabal_retained_courses(profile):
    courses = [CrownMesh(f"retained_{course}") for course in range(4)]
    for mesh in courses:
        stem(mesh, SABAL, profile, 0, False)
        mesh.lines.append("usemtl old_leaf")

    # Lay out one ascending series across the four courses. A ribbon belongs
    # to the block containing its insertion and can overlap the next block.
    rng = Random(2741)
    for index in range(52):
        bearing = radians(index*137.508 + rng.uniform(-10, 10))
        height = .055 + index*.068 + rng.uniform(-.022, .022)
        height += max(0, 1-index/12)*.20*(.5+.5*cos(bearing-.9))
        if index == 0:
            height = .015
        course = int(height)
        mesh = courses[course]
        twist = rng.uniform(-.19, .19)
        width = rng.uniform(.063, .103) * min(1, .58 + height*.86)
        for side in (-1, 1):
            rise = rng.uniform(.26, .51) * min(1, .70 + height*.68)
            tip_y = min(3.823, height+rise)
            yaw = rng.uniform(.36, .62)*side + twist
            bulge = rng.uniform(1.11, 1.30)
            radius = profile.radius
            shape = (
                (bearing+side*.07, radius*.84, height, width*.59),
                (bearing+yaw*.43, radius*bulge, height+(tip_y-height)*.52, width),
                (bearing+yaw, radius*(bulge+rng.uniform(.02,.18)), tip_y, width*rng.uniform(.28,.68)),
            )
            rings = [[point((.5, y-course, .5), direction, reach+ridge, 0, across*half_width)
                      for across,ridge in ((-1,0),(0,.012),(1,0))]
                     for direction,reach,y,half_width in shape]
            shift = rng.uniform(-.09, .09)
            us = (.12+shift,.50+shift,.88+shift)
            vs = (.96,.48,.07+rng.uniform(0,.16))
            # The ridge carries the light through a bend. The separate back
            # face keeps the ribbon legible when seen from below.
            for row in range(2):
                for edge in range(2):
                    a,b = rings[row],rings[row+1]
                    vertices = [a[edge],b[edge],b[edge+1],a[edge+1]]
                    uv = [(us[edge],vs[row]),(us[edge],vs[row+1]),
                          (us[edge+1],vs[row+1]),(us[edge+1],vs[row])]
                    mesh.face(vertices,"stalk",coordinates=uv)
                    mesh.face(vertices[::-1],"stalk",coordinates=uv[::-1])
    return courses


def sapling(species, profile, path):
    image=Image.new("RGBA",(64,64))
    draw=ImageDraw.Draw(image)
    for i,(x,y) in enumerate(((17,34),(45,30),(31,17))):
        draw.line((32,59,x,y),fill=color(profile.bark,-9),width=3)
        width=radians(profile.opening)
        for j in range(8):
            theta=-width+(j+.5)*width/4
            length=(15 if species in (CHINESE,SABAL,CALIFORNIA) else 12)+i
            tip=(x+length*sin(theta),y-length*cos(theta))
            droop=3 if species==CHINESE and abs(theta)>.6 else 0
            draw.polygon(((x,y),(x+length*.65*sin(theta+.15),y-length*.65*cos(theta+.15)),
                          (tip[0],tip[1]+droop),(x+length*.65*sin(theta-.15),y-length*.65*cos(theta-.15))),
                         fill=color(profile.upper,8*(j%2)+i*4))
    image.save(path)


def generate(assets, neutral, studies):
    for species, profile in FANS.items():
        root=f"{PREFIX}/{species}"
        models=assets/"models/block/palms/tier1"/species
        textures=assets/"textures/block/palms/tier1"/species
        models.mkdir(parents=True,exist_ok=True)
        textures.mkdir(parents=True,exist_ok=True)
        (assets/"textures/item").mkdir(parents=True,exist_ok=True)
        (models/"mature_crown.mtl").write_text("\n".join(
            f"newmtl {surface}\nKd 1 1 1\nd 1\nmap_Kd #{surface}" for surface in SURFACES
        )+"\n",encoding="ascii")
        materials(species,profile,textures,neutral)
        paths={s:f"{root}/{s}" for s in SURFACES}
        for role in ("base","stem","leaf"):
            variants={}
            for form in range(6):
                name=f"{role}_{form}"
                mesh=CrownMesh(name)
                if role=="leaf":
                    crown(mesh,profile,form,single=studies and form==0,overlap=studies and form==1)
                else:
                    stem(mesh,species,profile,form,role=="base")
                write_mesh(models,name,mesh)
                for facing,angle in FACING.items():
                    oriented=f"{name}_{facing}"
                    model=foliage_model(species,name,paths)
                    if angle:
                        model["transform"]={"origin":"corner","rotation":{"y":-angle}}
                    emit(models/f"{oriented}.json",model)
                    state = f"facing={facing},form={form}"
                    model_path = {"model":f"{root}/{oriented}"}
                    if species == CHINESE and role == "leaf":
                        variants[f"draped=false,{state}"] = model_path
                        variants[f"draped=true,{state}"] = model_path
                    else:
                        variants[state] = model_path
                if species == CHINESE and role == "leaf" and form in CHINESE_LOWER_RANKS:
                    draped_name = f"{name}_draped"
                    draped = CrownMesh(draped_name)
                    chinese_draped_crown(draped, profile, form)
                    write_mesh(models, draped_name, draped)
                    for facing, angle in FACING.items():
                        oriented = f"{draped_name}_{facing}"
                        model = foliage_model(species, draped_name, paths)
                        if angle:
                            model["transform"] = {"origin":"corner","rotation":{"y":-angle}}
                        emit(models/f"{oriented}.json", model)
                        variants[f"draped=true,facing={facing},form={form}"] = {"model":f"{root}/{oriented}"}
            emit(assets/"blockstates"/f"{species}_{role}.json",{"variants":variants})
        if species == THATCH:
            for name, form, fan, pose in THATCH_ADULT_SHOULDERS:
                poses = list(THATCH_MATURE_OUTER[form])
                poses[fan] = pose
                mesh = CrownMesh(name)
                thatch_outer_crown(mesh, profile, form, poses)
                write_mesh(models,name,mesh)
                for facing,angle in FACING.items():
                    model = foliage_model(species,name,paths)
                    if angle:
                        model["transform"] = {"origin":"corner","rotation":{"y":-angle}}
                    emit(models/f"{name}_{facing}.json",model)
        if species == WINDMILL:
            windmill_mature_assets(assets)
        if species == SABAL:
            sabal_mature_assets(assets)
            for course,mesh in enumerate(sabal_retained_courses(profile)):
                name = f"retained_{course}"
                write_mesh(models,name,mesh)
                for facing,angle in FACING.items():
                    model = foliage_model(species,name,paths)
                    if angle:
                        model["transform"]={"origin":"corner","rotation":{"y":-angle}}
                    emit(models/f"{name}_{facing}.json",model)
        sapling(species,profile,assets/"textures/item"/f"{species}_sapling.png")
        emit(assets/"models/item"/f"{species}_sapling.json",{"parent":"minecraft:item/generated",
             "textures":{"layer0":f"britannia_mod:item/{species}_sapling"}})


if __name__=="__main__":
    parser=ArgumentParser(description=__doc__)
    parser.add_argument("--output",type=Path,default=ASSETS)
    parser.add_argument("--neutral",action="store_true")
    parser.add_argument("--leaf-studies",action="store_true")
    parser.add_argument("--windmill-mature-only",action="store_true")
    parser.add_argument("--sabal-mature-only",action="store_true")
    args=parser.parse_args()
    if args.sabal_mature_only:
        sabal_mature_assets(args.output)
    elif args.windmill_mature_only:
        windmill_mature_assets(args.output)
    else:
        generate(args.output,args.neutral,args.leaf_studies)
