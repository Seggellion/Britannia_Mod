"""Create original 64 px art and the neutral geometry trial for the B2 fan palms."""

import argparse
from math import cos, dist, pi, radians, sin, sqrt
from pathlib import Path
from random import Random

from PIL import Image, ImageDraw

from generate_palm_tier1_b1_assets import ASSETS, FACING, PREFIX, emit, foliage_model, write_materials, write_mesh
from generate_palm_tier1_habit_assets import CrownMesh


# Stem radius, full blade span, split count, droop, upper, underside, stem.
PROFILES = {
    "needle_palm": (.14, 1.02, 12, .20, (74, 117, 67), (105, 142, 94), (61, 46, 32)),
    "saw_palmetto": (.16, 1.03, 13, .17, (102, 139, 89), (132, 157, 112), (88, 68, 46)),
    "mediterranean_fan_palm": (.19, .98, 12, .06, (93, 128, 91), (121, 147, 103), (116, 93, 61)),
    "lady_palm": (.09, .72, 7, .22, (45, 101, 60), (69, 117, 76), (84, 63, 47)),
    "paurotis_palm": (.12, 1.12, 15, .13, (79, 137, 79), (144, 170, 140), (112, 91, 67)),
}
NEEDLE, SAW, MED, LADY, PAUROTIS = PROFILES
SAW_RUNNER_TIP = (.87, .60, -.055)
PAUROTIS_CROWN = (
    # Bearing, pitch, blade scale, roll and petiole length.
    (-46, 34, 1.03, -12, .42), (23, 61, .87, -15, .34),
    (91, 16, 1.08, 19, .52), (153, 47, .94, -11, .38),
    (216, -24, 1.06, 17, .59), (293, -32, .96, -19, .55),
)
MEDITERRANEAN_LEADER = (
    # Bearing, pitch, blade scale, roll and petiole length.
    (-30, 56, 1.02, -12, .34), (42, 37, 1.10, 15, .42),
    (109, 22, 1.16, -16, .48), (172, -28, 1.06, 19, .51),
    (239, -34, 1.04, -15, .45), (298, 9, 1.12, 23, .47),
)
MEDITERRANEAN_SIDE = (
    (-66, 36, 1.08, -21, .39), (-19, 48, .91, 11, .32),
    (63, 13, 1.07, 22, .42), (128, -23, .98, -16, .37),
    # Bank the inward fan toward the next crown and bring the older blade across its own cane.
    (154, 38, 1.23, 44, .56), (68, -36, 1.02, 28, .28),
)
# Bearing, blade pitch and length, bank, petiole reach and rise, distal sag, color band.
LADY_LEADER = (
    (22, 61, .82, -22, .22, .18, .11, 2), (132, 47, .90, 21, .35, .16, .16, 2),
    (247, 33, 1.02, -23, .36, .17, .23, 1), (302, 19, 1.05, 24, .38, .04, .25, 1),
    (57, 18, 1.02, 19, .51, .03, .27, 1), (177, -15, 1.07, -48, .54, -.20, .53, 0),
    (262, -14, 1.04, 24, .37, -.18, .58, 0), (347, -18, 1.01, -40, .50, -.19, .57, 1),
)
LADY_PERIPHERAL = (
    (4, 48, .92, 22, .39, .26, .15, 2), (100, 4, 1.01, -57, .48, .12, .29, 1),
    (208, 47, 1.03, 23, .37, .23, .23, 2), (278, -6, 1.04, 54, .49, .04, .29, 1),
    (55, -17, 1.01, 32, .48, -.02, .47, 1), (164, -5, .96, 18, .36, -.12, .43, 0),
    (321, -12, .98, -26, .41, -.03, .55, 0),
)
LADY_BASE_FANS = (
    (-21, -11, .75, -14, .31, -.06, .29, 1), (56, 10, .74, 23, .29, .02, .21, 0),
    (151, -13, .68, -26, .26, .02, .32, 1), (231, 22, .79, 17, .27, .13, .21, 1),
    (295, -15, .84, -18, .29, -.03, .26, 0),
)
LADY_SOCKET_FANS = (
    (-38, -8, .80, -32, .38, -.04, .29, 1), (25, -11, .91, 24, .42, .03, .33, 1),
    (79, 34, .77, -15, .31, .15, .22, 1), (161, 28, .81, -25, .25, .12, .20, 0),
    (247, -10, .77, 18, .27, .02, .29, 0),
)
LADY_MIDDLE_FANS = (
    (113, -8, .80, -32, .38, -.04, .29, 1), (170, 9, .95, -49, .53, .24, .25, 1),
    (220, 26, .87, -31, .38, .14, .23, 1), (309, 28, .81, -25, .25, .12, .20, 0),
    (35, -10, .77, 18, .27, .02, .29, 0),
    (188, 12, 1.14, 56, .64, .24, .23, 1),
)
LADY_CANE_RADIUS = .054


def point(origin, bearing, radial, height, width):
    return (origin[0] + radial*sin(bearing) + width*cos(bearing), origin[1] + height,
            origin[2] - radial*cos(bearing) + width*sin(bearing))


def twig(mesh, start, end, radius, tip_radius):
    direction = tuple(b-a for a, b in zip(start, end))
    side = (-direction[2], 0, direction[0])
    if sum(q*q for q in side) < 1e-8:
        side = (1, 0, 0)
    length = sqrt(sum(q*q for q in side))
    side = tuple(q / length for q in side)
    normal = (direction[1]*side[2], direction[2]*side[0]-direction[0]*side[2], -direction[1]*side[0])
    length = sqrt(sum(q*q for q in normal))
    normal = tuple(q / length for q in normal)
    rings = [[tuple(p + r*(a*u+b*v) for p,u,v in zip(center, side, normal))
              for a,b in ((-1,-1),(1,-1),(1,1),(-1,1))] for center,r in ((start,radius),(end,tip_radius))]
    for i in range(4):
        j = (i+1) % 4
        mesh.face([rings[0][i], rings[1][i], rings[1][j], rings[0][j]], "stalk")
    mesh.face(rings[1][::-1], "stalk")


def fan(mesh, species, origin, angle, scale, pitch, roll=0, *, stalk_span=None, opening_degrees=None):
    _, length, segments, droop, *_ = PROFILES[species]
    length *= scale
    stalk = (.45 if species == SAW else .31) if stalk_span is None else stalk_span
    stalk *= scale
    bearing, slope = radians(angle), radians(pitch)
    joint = point(origin, bearing, stalk*cos(slope), stalk*sin(slope)+.17*scale, 0)
    mesh.lines.append("usemtl stalk")
    twig(mesh, origin, joint, .025*scale, .014*scale)
    if species in (SAW, MED, PAUROTIS):
        for n in (.40, .56, .72):
            tooth = tuple(a+(b-a)*n for a,b in zip(origin,joint))
            for sign in (-1,1):
                tip = point(tooth, bearing, -.021*scale, .018*scale, sign*.059*scale)
                twig(mesh, tooth, tip, .008, .0018)

    def blade(theta, radius, ridge):
        radial = radius*cos(theta)
        across = radius*sin(theta)
        height = radial*sin(slope) + abs(across)*(.16 if species == MED else .23)
        height += ridge + across*sin(radians(roll)) - droop*scale*(radius/length)**2
        return point(joint, bearing, radial*cos(slope), height, across)

    opening = radians((62 if species == LADY else 70) if opening_degrees is None else opening_degrees)
    step = 2*opening/segments
    root_uv, point_uv = (.5,.96), (.5,.035)
    for i in range(segments):
        theta = -opening + (i+.5)*step
        reach = length*(.81+.19*cos(theta))*(1+.025*sin(9*theta))
        join = reach * (.30 if species == LADY else .64 if species in (NEEDLE, MED) else .53)
        if species == LADY:
            # The segment widens into a blunt free edge. Keep the two fold faces
            # convex so the OBJ triangulation cannot turn that edge into a point.
            left, right = theta-.46*step, theta+.46*step
            throat = blade(theta, join, .045)
            ridge = blade(theta, reach*.955, .022)
            for edge, side_uv in ((left,.10),(right,.90)):
                shoulder = blade(theta+(edge-theta)*.48, reach*.42, -.025)
                end = blade(edge, reach*.99, -.032)
                points = [throat, shoulder, end, ridge]
                uvs = [(.5,.73),(side_uv,.65),(side_uv,.04),point_uv]
                if edge < theta:
                    points.reverse()
                    uvs.reverse()
                mesh.lamina(points, uvs, matched_normals=True)
                lower = [joint, shoulder, throat]
                lower_uv = [root_uv,(side_uv,.65),(.5,.73)]
                if edge < theta:
                    lower.reverse()
                    lower_uv.reverse()
                mesh.lamina(lower, lower_uv)
        else:
            shoulder = step*(.5 if species == MED else .46)
            mesh.lamina([joint, blade(theta+shoulder,join,-.035), blade(theta,reach,.030),
                         blade(theta-shoulder,join,-.035)], (root_uv,(.91,.43),point_uv,(.09,.43)),
                        matched_normals=True)


NEEDLE_INNER = (
    (-17, 55, .83, -6), (62, 43, 1.03, 17), (137, 53, .88, -17),
    (200, 29, 1.05, 21), (278, 38, 1.10, -12),
    (-75, 12, 1.04, 11), (102, 4, 1.05, -12), (226, 14, 1.02, 8),
)
NEEDLE_LATERAL = ((-43, 4, .93, -18), (23, 18, .96, 14),
                  (86, 30, .84, -14), (153, 31, .69, 22))


def needle_crown(mesh, form, *, only=None):
    if form == 0:
        fans = ((-12, 53, .57, -12), (79, 44, .48, 17))
        hub = (.50, -.64, .50)
    elif form in (1, 3):
        fans = NEEDLE_LATERAL if form == 1 else tuple((b + 25, p + 3, s, -r) for b,p,s,r in NEEDLE_LATERAL)
        hub = (.50, -.71 if form == 1 else -.66, .81)
    else:
        fans = NEEDLE_INNER if form == 2 else NEEDLE_INNER[:5]
        hub = (.50, -.50 if form == 2 else -.58, .50)
    for i, (angle, pitch, scale, roll) in enumerate(fans):
        if only is not None and i != only:
            continue
        # Separate petiole insertions around each sheath leave diagnostic gaps at inspection distance.
        origin = point(hub, radians(angle), .065, .034 * sin(i*2.4), 0)
        center_spear = i == 0 and form in (0, 2, 5)
        fan(mesh, NEEDLE, origin, angle, scale, pitch, roll,
            stalk_span=.25, opening_degrees=49 if center_spear else 72)



def folded_needle_fan(mesh, origin, angle, scale, pitch, roll, *, center=False, sag=.34):
    """Radial blade with a supported pleat and separately descending divided ends."""
    _, length, segments, _, *_ = PROFILES[NEEDLE]
    length *= scale
    bearing, slope, bank = radians(angle), radians(pitch), radians(roll)
    stalk = .25 * scale
    joint = point(origin, bearing, stalk*cos(slope), stalk*sin(slope)+.17*scale, 0)
    mesh.lines.append("usemtl stalk")
    twig(mesh, origin, joint, .025*scale, .014*scale)
    opening = radians(49 if center else 72)
    step = 2*opening/segments
    for i in range(segments):
        theta = -opening + (i+.5)*step
        reach = length*(.81+.19*cos(theta))*(1+.025*sin(9*theta))
        # Bend begins at irregular distances. The inner fan stays supported;
        # only the divided ends turn down, with a finer edge at the tip.
        bend = .60 + .075*sin(i*2.09 + bearing)
        tip_sag = sag*scale*(.86+.14*cos(i*2.41 + bearing))

        def blade(ray, t, ridge):
            axial = reach*t*cos(ray)
            across = reach*t*sin(ray)
            fall = max(0, (t-bend)/(1-bend))
            height = (axial*sin(slope) + abs(across)*.20 + across*sin(bank)
                      - .18*scale*t*t - tip_sag*fall**1.32 + ridge*scale)
            # Some of the tip's length is directed down instead of farther out.
            return point(joint, bearing, axial*cos(slope)*(1-.055*fall), height, across*cos(bank))

        middle = blade(theta, bend, .033)
        neck = blade(theta, .87, .022)
        tip = blade(theta, 1, .010)
        for sign in (-1, 1):
            shoulder = blade(theta+sign*.485*step, bend, -.024)
            outer_edge = blade(theta+sign*.29*step, .87, -.018)
            end = blade(theta+sign*.035*step, .99, -.006)
            side = .5 + sign*.45
            inner = [joint, shoulder, middle]
            inner_uv = [(.5,.96),(side,.96-.88*bend),(.5,.96-.88*bend)]
            outer = [middle, shoulder, outer_edge, neck]
            outer_uv = [(.5,.96-.88*bend),(side,.96-.88*bend),(side,.19),(.5,.19)]
            free_end = [neck, outer_edge, end, tip]
            end_uv = [(.5,.19),(side,.19),(side,.045),(.5,.035)]
            if sign < 0:
                inner.reverse()
                inner_uv.reverse()
                outer.reverse()
                outer_uv.reverse()
                free_end.reverse()
                end_uv.reverse()
            mesh.lamina(inner, inner_uv)
            mesh.lamina(outer, outer_uv, matched_normals=True)
            mesh.lamina(free_end, end_uv, matched_normals=True)


def mature_needle_crown(mesh, form, *, only=None):
    if form == 2:
        originals = NEEDLE_INNER
        hub = (.50, -.50, .50)
        # New inner shoulder headings and steeper petioles keep blade area
        # across the middle. The youngest central fan retains its rise.
        poses = ((-17, 61, .83, -6, .04), (55, 54, 1.03, 9, .28),
                 (142, 56, .94, -24, .12), (196, 45, 1.05, -12, .32),
                 (274, 53, 1.10, -8, .36), (-66, 27, 1.04, -14, .35),
                 (107, 30, 1.05, 18, .37), (230, 31, 1.02, -17, .39))
    elif form in (1, 3):
        originals = NEEDLE_LATERAL
        hub = (.50, -.71 if form == 1 else -.66, .81)
        poses = ((-40, 30, 1.00, -18, .27), (19, 43, 1.03, 18, .28),
                 (92, 39, .88, -19, .32), (151, 40, .74, 15, .28))
        if form == 3:
            originals = tuple((a+25,p+3,sc,-r) for a,p,sc,r in originals)
            poses = tuple((a+25,p+3,sc,-r,sag) for a,p,sc,r,sag in poses)
    else:
        raise ValueError(f"Unsupported mature Needle leaf form {form}")
    for i, (pose, original) in enumerate(zip(poses, originals)):
        if only is not None and i != only:
            continue
        angle,pitch,scale,roll,sag = pose
        socket = point(hub, radians(original[0]), .065, .034*sin(i*2.4), 0)
        folded_needle_fan(mesh, socket, angle,scale,pitch,roll,center=form==2 and i==0,sag=sag)


def emit_needle_mature(assets):
    models = assets / "models/block/palms/tier1" / NEEDLE
    models.mkdir(parents=True, exist_ok=True)
    root = f"{PREFIX}/{NEEDLE}"
    textures = {key:f"{root}/{key}" for key in ("upper", "underside", "stalk")}
    for form in (1,2,3):
        name = f"adult_leaf_{form}"
        mesh = CrownMesh(name)
        mature_needle_crown(mesh, form)
        write_mesh(models, name, mesh)
        for facing, angle in FACING.items():
            model = foliage_model(NEEDLE, name, textures)
            if angle:
                model["transform"] = {"origin":"corner", "rotation":{"y":-angle}}
            emit(models / f"{name}_{facing}.json", model)


def saw_crown(mesh, form):
    if form == 4:
        # Keep the petiole sockets on the branch tip. Two outer fans turn and reach
        # across the runner, with a lower blade just inside the broad outer face.
        hub = (.50, -.55, .29)
        layout = ((-29, -29, 42, .82, 8, .49), (18, 11, 16, 1.03, 37, .83),
                  (71, 36, 12, .91, 22, .58), (135, 135, 5, .78, -12, .49))
        for socket, angle, pitch, scale, roll, span in layout:
            origin = point(hub, radians(socket), .028, 0, 0)
            fan(mesh, SAW, origin, angle, scale, pitch, roll, stalk_span=span)
        return
    if form == 3:
        # The upturned end has two exposed fan faces above the low lateral branch.
        x, y, z = SAW_RUNNER_TIP
        hub = (x, y - 1, z)
        layout = ((10, 70, 1.11, -8), (74, 55, 1.14, 13), (-48, 42, .97, -15),
                  (128, 29, .98, 20), (248, 13, .91, -18), (316, 30, .92, 11))
    elif form in (1, 2, 5):
        hub = (.50, -.76, .51)
        layout = ((-104, 9, .72, -12), (121, 13, .66, 14))
        if form == 5:
            layout += ((-24, 38, .67, 16),)
    else:
        hub = (.50, -.79, .54)
        layout = ((-22, 48, .63, -14), (55, 29, .55, 10))
    for angle, pitch, scale, roll in layout:
        fan(mesh, SAW, point(hub, radians(angle), .028, 0, 0), angle, scale, pitch, roll,
            stalk_span=.49 if form >= 3 else .45)



def mature_saw_crown(mesh, form):
    # Reuse the existing petiole sockets at each growing point. Lift the two
    # root fans across the runner and bank older tip fans into the intervening space.
    if form == 2:
        hub = (.50, -.76, .51)
        layout = ((-104, -48, 32, .91, -18, .55),
                  (121, 55, 36, .93, 22, .58))
    elif form == 3:
        x, y, z = SAW_RUNNER_TIP
        hub = (x, y - 1, z)
        layout = ((10, 10, 70, 1.11, -8, .49),
                  (74, 74, 55, 1.14, 13, .49),
                  (-48, -48, 42, .97, -15, .49),
                  (128, 145, 30, 1.02, 20, .59),
                  (248, 220, 26, .96, -22, .58),
                  (316, 184, 22, 1.00, 11, .53))
    elif form == 4:
        hub = (.50, -.55, .29)
        # Opposite oblique directions distribute the inward leaves on either
        # side of the mirrored branch without changing its end or the runner.
        layout = ((-29, -29, 42, .82, 8, .49),
                  (18, 11, 24, 1.03, 18, .76),
                  (71, -96, 37, 1.00, -9, .62),
                  (135, 138, 30, .90, 22, .65))
    else:
        raise ValueError(f"Unsupported mature Saw Palmetto leaf form {form}")
    for socket, angle, pitch, scale, roll, span in layout:
        origin = point(hub, radians(socket), .028, 0, 0)
        fan(mesh, SAW, origin, angle, scale, pitch, roll, stalk_span=span)


def emit_saw_mature(assets):
    models = assets / "models/block/palms/tier1" / SAW
    models.mkdir(parents=True, exist_ok=True)
    root = f"{PREFIX}/{SAW}"
    textures = {key: f"{root}/{key}" for key in ("upper", "underside", "stalk")}
    for form in (2, 3, 4):
        name = f"adult_leaf_{form}"
        mesh = CrownMesh(name)
        mature_saw_crown(mesh, form)
        write_mesh(models, name, mesh)
        for facing, angle in FACING.items():
            model = foliage_model(SAW, name, textures)
            if angle:
                model["transform"] = {"origin": "corner", "rotation": {"y": -angle}}
            emit(models / f"{name}_{facing}.json", model)


def saw_axis(mesh, nodes, *, across_x=False, closed=False):
    # Each six-sided section shares the edge coordinates of its adjacent runner.
    # Old sheath grooves and sheath tips remain on the exposed top rather than circling it like rings.
    rings = []
    for x,y,z,width,depth in nodes:
        ring = []
        for index in range(6):
            a = pi * (index+.5)/3
            cross, rise = width*cos(a), depth*sin(a)
            ring.append((x if across_x else x+cross, y+rise, z+cross if across_x else z))
        rings.append(ring)
    mesh.lines.append("usemtl stalk")
    for i in range(len(rings)-1):
        for j in range(6):
            k = (j+1)%6
            start,end = rings[i],rings[i+1]
            vertices = [start[j],end[j],end[k],start[k]]
            uv = [(j/6, i/(len(rings)-1)),(j/6,(i+1)/(len(rings)-1)),
                  ((j+1)/6,(i+1)/(len(rings)-1)),((j+1)/6,i/(len(rings)-1))]
            if across_x and nodes[-1][0] < nodes[0][0]:
                vertices.reverse()
                uv.reverse()
            mesh.face(vertices, "stalk", coordinates=uv)
    if closed:
        center = nodes[-1][:3]
        for j in range(6):
            mesh.face([center,rings[-1][(j+1)%6],rings[-1][j]], "stalk")



def saw_stem(mesh, form, base):
    seam = (.50,.17)
    if base:
        nodes = ((.47,.12,.93,.09,.11),(.48,.17,.64,.20,.17),
                 (.50,.17,.29,.17,.13),(.50,.17,-.025,.15,.115))
        if form <= 2:
            nodes = ((.48,.12,.88,.08,.09),(.50,.14,.65,.16,.13),(.50,.20,.49,.16,.14),
                     (.50,.19,.30,.10,.10))
        if form <= 1:
            fan(mesh, SAW, (.5,.23,.52), -24, .36 if form == 0 else .51, 48)
    else:
        entry = (*seam,1.025,.15,.115)
        if form == 3: # Growing end of the main axis.
            # The axis rises as it advances, then levels into the petiole socket.
            nodes = (entry, (.52,.235,.82,.173,.113), (.59,.34,.575,.168,.117),
                     (.70,.46,.32,.145,.105), (.81,.555,.095,.12,.102), (*SAW_RUNNER_TIP,.103,.091))
        elif form == 4: # The subordinate growing end mirrors its branch direction through facing.
            nodes = (entry,(.52,.19,.70,.15,.12),(.47,.30,.46,.14,.13),(.50,.44,.29,.10,.105))
        else:
            nodes = (entry,(.45,.16,.69,.18,.12),(.54,.21,.34,.17,.14),(*seam,-.025,.15,.115))
    saw_axis(mesh, nodes, closed=form <= 2 if base else form in (3,4))
    if not base and form in (1, 2):
        right = form == 1
        sign = 1 if right else -1
        saw_axis(mesh, ((.50,.18,.51,.17,.14),(.50+sign*.27,.18,.51,.16,.12),
                        (.50+sign*.53,.17,.50,.15,.115)), across_x=True)
    sheaths = nodes[1:4:2] if not base and form == 3 else nodes[1:-1]
    for x,y,z,width,depth in sheaths:
        for sign in (-1,1):
            offset = sign*width*.62
            twig(mesh, (x+offset,y+depth*.64,z+.045),
                 (x+offset*1.25,y+depth*1.38,z-.065+sign*.036), .028, .009)


def needle_stem(mesh, form, base):
    mesh.lines.append("usemtl stalk")
    height = .46 if base and form >= 2 else .27 if base else .28
    z = .50 if base else .80
    twig(mesh, (.50,.025,z+.035), (.50,height,z), .255 if base else .18, .14 if base else .095)
    if base and form <= 1:
        fan(mesh, NEEDLE, (.50,.24,z), -25, .36 if form == 0 else .48, 47)
    if not base or form >= 2:
        count = 13 if base else 7
        for i in range(count):
            angle = (i*2*pi)/count
            pos = point((.50,height*.71,z), angle, .09, .026*sin(i*3), 0)
            tip = point(pos, angle, .23+.13*sin(i*3)**2, .16+.18*cos(i*2)**2, 0)
            twig(mesh, pos, tip, .013 if base else .010, .0018)


def trunk(mesh, species, form, base=False):
    if species == NEEDLE:
        needle_stem(mesh, form, base)
        return
    if species == SAW:
        saw_stem(mesh, form, base)
        return
    radius = PROFILES[species][0]
    mesh.lines.append("usemtl stalk")
    if species == PAUROTIS and form == 5:
        if base:
            twig(mesh, (.5,0,.5), (.5,1.04,.5), radius*1.75, radius*1.15)
            # A shorter cane from the same foot fills the space below the older crowns.
            bend = (.24, .87, .73)
            intermediate_tip = (.05, 2.08, .87)
            twig(mesh, (.34,.01,.64), bend, .069, .061)
            twig(mesh, bend, intermediate_tip, .061, .043)
            # Open one blade toward the outside and send its neighbor through the cane gap.
            fan(mesh, species, intermediate_tip, 218, .99, 54, 4, stalk_span=.48)
            fan(mesh, species, intermediate_tip, 88, .88, 31, -30, stalk_span=.66)

            # The younger shoot retains its own growing point close to the soil.
            young_tip = (.79, .49, .76)
            mesh.lines.append("usemtl stalk")
            twig(mesh, (.64,.01,.63), young_tip, .062, .036)
            fan(mesh, species, young_tip, 163, .66, 54, -7)
            fan(mesh, species, young_tip, 232, .48, 33, 16)
        else:
            # Each peripheral cane faces out. Its foot starts toward the clump
            # and joins the existing straight upper stem at the block seam.
            twig(mesh, (.50,-.01,.80), (.50,.48,.57), radius*1.27, radius)
            twig(mesh, (.50,.48,.57), (.50,1.045,.50), radius, radius)
        return
    if base:
        twig(mesh, (.5,0,.5), (.5,1.04,.5),
             radius*1.75, radius*1.15)
        if form <= 1:
            fan(mesh, species, (.5,.31,.5), -25, .29 if form == 0 else .46, 48)
        return
    if form == 5:
        twig(mesh, (.5,0,.5), (.5,1.045,.5), radius*1.32,radius)
        if species == MED:
            twig(mesh, (.5,.21,1.05), (.5,.31,.46), radius*.77,radius*.85)
        return
    lower, upper = (0,0)
    if species == MED and form >= 2:
        lower, upper = {2:(0,.17), 3:(.17,.34), 4:(.34,.34)}[form]
    seam = .045 if species == MED else .015
    twig(mesh, (.5,-seam,.5-lower), (.5,1+seam,.5-upper), radius, radius*(.90 if form == 1 else 1))


def mediterranean_crown(mesh, form):
    # The inclined stems end farther out with each added course.
    side_shoot = form in (3, 4)
    hub = (.5, -.04, {3: .33, 4: .16}.get(form, .5))
    layout = MEDITERRANEAN_SIDE if side_shoot else MEDITERRANEAN_LEADER
    turn = 12 if form == 4 else 18 if form == 5 else 0
    for index, (angle, pitch, scale, roll, stalk) in enumerate(layout):
        # Small insertion offsets keep the petioles grouped at their own stem tip.
        origin = point(hub, radians(angle + turn), .028, .022 * sin(index * 2.4), 0)
        fan(mesh, MED, origin, angle + turn, scale, pitch, roll,
            stalk_span=stalk, opening_degrees=65 if pitch > 45 else 72)


def crown(mesh, species, form):
    if species == NEEDLE:
        needle_crown(mesh, form)
        return
    if species == SAW:
        saw_crown(mesh, form)
        return
    if species == MED and form >= 2:
        mediterranean_crown(mesh, form)
        return
    origin = (.5, -.04, .5)
    if species == PAUROTIS and form in (2, 5):
        offset = 18 if form == 5 else 0
        for bearing, pitch, scale, roll, stalk in PAUROTIS_CROWN:
            fan(mesh, species, origin, bearing+offset, scale, pitch, roll, stalk_span=stalk)
        return
    scale = .67 if form == 0 else .87 if form == 1 else 1
    if form == 0:
        layout = ((12, 38, 1),)
    elif form == 1:
        layout = ((-38, 26, .92), (47, 45, 1))
    elif species == LADY:
        layout = ((-67,-13,1.12), (16,34,1.02), (82,-19,1.06), (151,29,.99), (219,-9,1.08), (286,11,.98))
    else:
        layout = ((-41,22,1), (31,62,.91), (92,12,1), (151,45,.94), (223,11,.93), (287,42,.87))
    rolls = (21, -20, 28, -18, 10, -15) if species == LADY else (12, -18, 20, -12, 5, -15)
    for index,(bearing,pitch,weight) in enumerate(layout):
        fan(mesh,species,origin,bearing+ (18 if form == 5 else 0),scale*weight,pitch,rolls[index % len(rolls)])


def emit_paurotis_clump(assets):
    models = assets / "models/block/palms/tier1" / PAUROTIS
    models.mkdir(parents=True, exist_ok=True)
    for role, form in (("base", 5), ("stem", 5), ("leaf", 2), ("leaf", 5)):
        name = f"{role}_{form}"
        mesh = CrownMesh(name)
        if role == "leaf":
            crown(mesh, PAUROTIS, form)
        else:
            trunk(mesh, PAUROTIS, form, base=role == "base")
        write_mesh(models, name, mesh)


def mature_lady_fan(mesh, hub, pose, offset):
    bearing, pitch, length, bank, stalk, lift, sag, band = pose
    bearing, pitch, bank = radians(bearing + offset), radians(pitch), radians(bank)
    start = point(hub, bearing, .023, 0, 0)
    joint = point(start, bearing, stalk, lift, 0)
    mesh.lines.append("usemtl stalk")
    twig(mesh, start, joint, .022, .010)

    def blade(theta, along, ridge):
        reach = length * (.84 + .16 * cos(theta))
        axial, across = along * reach * cos(theta), along * reach * sin(theta)
        fall = sag * (max(0, along - .29) / .71) ** 2
        y = axial * sin(pitch) + across * sin(bank) + abs(across) * .14 + ridge - fall
        return point(joint, bearing, axial * cos(pitch), y, across * cos(bank))

    def patch(vertices, uvs, reverse):
        # The atlas has one pigment band per age group and a shared radial grain.
        tex = tuple(((band * 21 + 2.5 + 16 * u) / 64, v) for u, v in uvs)
        mesh.lamina(vertices[::-1] if reverse else vertices,
                    tex[::-1] if reverse else tex, matched_normals=True)

    step = radians(119) / 7
    for ray in range(7):
        radial_index = ray - 3
        theta = radial_index * step
        # Keep the same arc and radial lengths. The outer divisions have finer free edges.
        outer = abs(radial_index) / 3
        middle_width = .315 - .115 * outer
        tip_width = .238 - .077 * outer
        fold = blade(theta, .36, .037)
        fold_outer = blade(theta, .76, .038)
        fold_tip = blade(theta, 1, .016)
        ribs = (joint, fold, fold_outer, fold_tip)
        sections = ((.47, .34, -.016), (middle_width, .73, -.024), (tip_width, .985, -.010))
        edges = [tuple(blade(theta + sign * step * width, along, ridge) for sign in (-1, 1))
                 for width, along, ridge in sections]
        if abs(radial_index) <= 1:
            edges = slender_lady_edges(ribs, edges, 8 if radial_index == 0 else 7.5)
        for side, sign in enumerate((-1, 1)):
            rear_u = .5 + sign * .45
            inner, shoulder, tip = (section[side] for section in edges)
            reverse = sign < 0
            patch([joint, inner, fold], ((.5, .96), (rear_u, .69), (.5, .68)), reverse)
            patch([fold, inner, shoulder, fold_outer],
                  ((.5, .68), (rear_u, .69), (rear_u, .31), (.5, .29)), reverse)
            patch([fold_outer, shoulder, tip, fold_tip],
                  ((.5, .29), (rear_u, .31), (rear_u, .05), (.5, .035)), reverse)


def slender_lady_edges(rib, edges, target_aspect):
    length = sum(dist(start, end) for start, end in zip(rib, rib[1:]))
    width = max(dist(*section) for section in edges)
    if length >= 7 * width:
        return edges
    # Pull paired edges in by the same amount. The chord midpoint and folded rib stay fixed.
    inset = .5 * (1 - length / (target_aspect * width))
    return [(
        tuple(a + (b - a) * inset for a, b in zip(left, right)),
        tuple(b + (a - b) * inset for a, b in zip(left, right)),
    ) for left, right in edges]


def lady_mature_colors(leaf_textures, neutral):
    foliage = ((43, 89, 45), (68, 129, 56), (92, 153, 54))
    for face in ("upper", "underside"):
        image = Image.new("RGB", (64, 64))
        rng = Random(sprite_seed(LADY, face))
        for y in range(64):
            for x in range(64):
                band, u = min(x // 21, 2), x % 21
                rib = max(0, 15 - abs(u - 10) * 5)
                grain = 2.5 * sin(u * 1.9 + sin(y * .21)) + rng.randint(-3, 3)
                value = rib + grain + (5 if u <= 10 else -4) + (0 if face == "upper" else -7)
                pixel = (205, 205, 205) if neutral else tuple(
                    max(0, min(255, round(c + value))) for c in foliage[band])
                image.putpixel((x, y), pixel)
        image.save(leaf_textures / f"mature_{face}.png")


def lady_short_shoot(mesh, foot, elbow, top, layout, turn):
    mesh.lines.append("usemtl stalk")
    twig(mesh, foot, elbow, .033, .027)
    twig(mesh, elbow, top, .027, .021)
    for pose in layout:
        mature_lady_fan(mesh, top, pose, turn)


def mature_lady_cane(mesh, role):
    mesh.lines.append("usemtl stalk")
    start, end, bottom_radius, top_radius = {
        "understory_root": (0, 1.04, .091, LADY_CANE_RADIUS),
        "understory_socket": (0, 1.045, .075, LADY_CANE_RADIUS),
        "cane_lower": (-.015, 1.015, LADY_CANE_RADIUS, LADY_CANE_RADIUS),
        "cane_tip": (-.015, 1.015, LADY_CANE_RADIUS, .047),
    }[role]
    twig(mesh, (.5, start, .5), (.5, end, .5), bottom_radius, top_radius)


def emit_lady_mature(assets, neutral=False):
    models = assets / "models/block/palms/tier1" / LADY
    leaf_textures = assets / "textures/block/palms/tier1" / LADY
    models.mkdir(parents=True, exist_ok=True)
    leaf_textures.mkdir(parents=True, exist_ok=True)
    lady_mature_colors(leaf_textures, neutral)
    base = f"{PREFIX}/{LADY}"
    textures = {"upper": f"{base}/mature_upper", "underside": f"{base}/mature_underside", "stalk": f"{base}/stalk"}
    for role, layout in (("leaf_leader", LADY_LEADER), ("leaf_peripheral", LADY_PERIPHERAL),
                         ("understory_root", ()), ("understory_socket", ()), ("cane_lower", ()), ("cane_tip", ())):
        name = f"adult_{role}"
        mesh = CrownMesh(name)
        if layout:
            for pose in layout:
                mature_lady_fan(mesh, (.5, -.035, .5), pose, 0)
        else:
            mature_lady_cane(mesh, role)
        if role == "understory_root":
            lady_short_shoot(mesh, (.37, 0, .54), (.28, .40, .65), (.21, .93, .78), LADY_BASE_FANS, 23)
            lady_short_shoot(mesh, (.58, 0, .64), (.64, .62, .70), (.67, 1.40, .75), LADY_MIDDLE_FANS, 0)
            # Fill the shoulder toward the front of the planting from its own smaller cane.
            outward = ((336, 21, 1.05, 25, .45, .14, .31, 1),
                       (27, -6, 1.01, -35, .41, .03, .37, 1),
                       (56, 33, .82, 17, .30, .16, .25, 2),
                       (5, 6, 1.12, -56, .56, .29, .24, 1))
            lady_short_shoot(mesh, (.53, 0, .36), (.51, .64, .23), (.54, 1.51, -.03), outward, 0)
        elif role == "understory_socket":
            lady_short_shoot(mesh, (.48, 0, .53), (.49, .40, .37), (.52, .81, .27), LADY_SOCKET_FANS, 0)
        write_mesh(models, name, mesh)
        variants = ((role, 0),)
        if role == "leaf_peripheral":
            variants += (("leaf_clock", 45), ("leaf_counter", -45))
        for variant, turn in variants:
            for facing, angle in FACING.items():
                model = foliage_model(LADY, name, textures)
                if angle + turn:
                    model["transform"] = {"origin": "corner", "rotation": {"y": -(angle + turn)}}
                emit(models / f"adult_{variant}_{facing}.json", model)


def materials(species, neutral, destination):
    _, _, _, _, upper, lower, stem = PROFILES[species]
    for surface, base in (("upper",upper),("underside",lower),("stalk",stem)):
        image = Image.new("RGB",(64,64))
        random = Random(sprite_seed(species, surface))
        for y in range(64):
            for x in range(64):
                if neutral:
                    value = 175 if surface == "stalk" else 205
                    pixel = (value,value,value)
                else:
                    if surface == "stalk":
                        fibers = (6*sin(x*.74+y*.05) + 4*cos(x*2.13+y*.15))
                        bands = -13 if (y+int(2*sin(x/8)))%(13 if species==LADY else 20) < 2 else 0
                        if species == SAW:
                            fibers = 5*sin(y*.49+x*.17) + 6*cos(y*1.55+x*.13)
                            bands = -17 if (x+int(2*sin(y/7)))%15 < 2 else 0
                        if species == LADY:
                            fibers += 9*sin(x*.64+y*.31) + 5*cos(x*1.7-y*.65)
                        delta = fibers + bands + random.randint(-8,8)
                    else:
                        ridge = max(0,13-abs(x-31)*2.8)
                        delta = ridge + (5 if x<31 else -6) - y*.10 + random.randint(-4,4)
                    pixel = tuple(max(0,min(255,int(v+delta))) for v in base)
                image.putpixel((x,y),pixel)
        image.save(destination / f"{surface}.png")


def sprite_seed(species, surface):
    return sum((i+1)*ord(c) for i,c in enumerate(species+surface))


def sapling(species, target):
    image = Image.new("RGBA",(64,64))
    draw = ImageDraw.Draw(image)
    upper = PROFILES[species][4]
    for index,(x,y) in enumerate(((9,25),(50,21),(31,10))):
        draw.line((31,58,x,y+13),fill=(*PROFILES[species][6],255),width=4)
        shade = tuple(min(255,v+index*8) for v in upper)
        for i in range(7 if species != LADY else 5):
            a = radians(210 + i*24)
            tip = (x + cos(a)*16,y+13+sin(a)*17)
            draw.polygon(((x,y+13),(tip[0]-3,tip[1]+3),tip,(tip[0]+3,tip[1]+1)),fill=(*shade,255))
    image.save(target)


def generate(assets, neutral, species_list=PROFILES):
    for species in species_list:
        root = f"{PREFIX}/{species}"
        models = assets / "models/block/palms/tier1" / species
        textures = assets / "textures/block/palms/tier1" / species
        item_models, item_tex = (assets / name for name in ("models/item","textures/item"))
        for directory in (models,textures,item_models,item_tex,assets/"blockstates"):
            directory.mkdir(parents=True,exist_ok=True)
        write_materials(models,"mature_crown")
        materials(species,neutral,textures)
        paths = {key:f"{root}/{key}" for key in ("upper","underside","stalk")}
        for role in ("base","stem","leaf"):
            variants = {}
            for form in range(6):
                name = f"{role}_{form}"
                mesh = CrownMesh(name)
                if role == "leaf":
                    crown(mesh,species,form)
                else:
                    trunk(mesh,species,form,base=role=="base")
                write_mesh(models,name,mesh)
                for facing, angle in FACING.items():
                    oriented = f"{name}_{facing}"
                    model = foliage_model(species,name,paths)
                    if angle:
                        model["transform"]={"origin":"corner","rotation":{"y":-angle}}
                    emit(models/f"{oriented}.json",model)
                    variants[f"facing={facing},form={form}"]={"model":f"{root}/{oriented}"}
            emit(assets/"blockstates"/f"{species}_{role}.json",{"variants":variants})
        sapling(species,item_tex/f"{species}_sapling.png")
        emit(item_models/f"{species}_sapling.json",{"parent":"minecraft:item/generated",
             "textures":{"layer0":f"britannia_mod:item/{species}_sapling"}})
        if species == LADY:
            emit_lady_mature(assets, neutral)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output",type=Path,default=ASSETS)
    parser.add_argument("--neutral",action="store_true")
    parser.add_argument("--species", nargs="+", choices=PROFILES, default=list(PROFILES))
    parser.add_argument("--paurotis-clump-only", action="store_true")
    parser.add_argument("--lady-mature-only", action="store_true")
    parser.add_argument("--saw-mature-only", action="store_true")
    parser.add_argument("--needle-mature-only", action="store_true")
    args=parser.parse_args()
    if args.needle_mature_only:
        emit_needle_mature(args.output)
    elif args.saw_mature_only:
        emit_saw_mature(args.output)
    elif args.lady_mature_only:
        emit_lady_mature(args.output, args.neutral)
    elif args.paurotis_clump_only:
        emit_paurotis_clump(args.output)
    else:
        generate(args.output,args.neutral,args.species)
