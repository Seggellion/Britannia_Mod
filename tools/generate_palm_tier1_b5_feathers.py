"""Curved rachises and folded pinnae for mature B5 feather palms."""

from dataclasses import dataclass
from math import atan2, cos, pi, radians, sin

from generate_palm_tier1_b2_assets import point, twig
from generate_palm_tier1_b4_assets import STEPS, interpolate


@dataclass(frozen=True)
class Leaflets:
    pairs: int
    reach: float
    half_width: float
    rise: float
    twist: float
    tip_sag: float
    sweep: float


@dataclass(frozen=True)
class Rachis:
    reach: float
    heights: tuple[float, ...]
    extension: tuple[float, ...] = (0, .16, .35, .57, .77, .91, 1)


@dataclass(frozen=True)
class Pose:
    bearing: float
    rachis: Rachis
    width: float = 1
    roll: float = 0


LEAFLETS = {
    "adonidia_palm": Leaflets(13, .79, .101, .57, .12, .68, .57),
    "royal_palm": Leaflets(16, .95, .113, .31, .50, .64, .37),
    "montgomery_palm": Leaflets(13, .75, .085, .24, .13, .53, .41),
}

# Mature Royal center feathers use finer, more closely spaced pinnae.
# The outer ranks retain their approved leaflet topology and poses.
ROYAL_CENTER_LEAFLETS = Leaflets(30, 1.05, .075, .29, .41, .70, .40)
ROYAL_CENTER_HEELS = (28, 146, 260, 55, 108, 208, 326)

SHOULDER_STUDIES = {
    "adonidia_palm": Rachis(2.10, (0, .49, 1.02, 1.33, 1.37, 1.20, .84)),
    "royal_palm": Rachis(3.53, (0, .40, .84, 1.07, 1.14, .86, .39)),
    "montgomery_palm": Rachis(3.11, (0, .72, 1.42, 1.82, 1.64, 1.04, .39)),
}

# Bearings are local to the saved crown facing. The short center fronds lift
# the silhouette without taking the place of the longer shoulder leaves.
CENTERS = {
    "adonidia_palm": (
        Pose(9, Rachis(1.03, (0,.56,1.13,1.65,2.04,2.20,2.14)), .79, .07),
        Pose(141, Rachis(1.22, (0,.53,1.06,1.57,1.87,2.02,1.89)), .86, -.10),
        Pose(260, Rachis(1.28, (0,.48,.96,1.36,1.68,1.78,1.66)), .86, .14),
        Pose(63, Rachis(1.66, (0,.51,.99,1.40,1.58,1.55,1.30)), .92, -.15),
        Pose(180, Rachis(1.73, (0,.52,1.03,1.33,1.52,1.41,1.09)), .92, .10),
        Pose(316, Rachis(1.48, (0,.42,.84,1.14,1.34,1.30,1.06)), .87, -.14),
    ),
    "royal_palm": (
        # Seven staggered rising and intermediate paths carry a leafy crest
        # across different headings, with the tip of each feather curling out.
        Pose(35, Rachis(3.12, (0,0.99,2.03,3.43,4.9,4.96,4.35), (0,.10,.24,.41,.64,.85,1)), 1.01, -.14),
        Pose(152, Rachis(3.23, (0,0.89,1.91,3.18,4.61,4.67,3.93), (0,.13,.27,.46,.67,.85,1)), 1.05, .18),
        Pose(252, Rachis(3.20, (0,0.85,1.87,3.22,4.71,4.79,4.07), (0,.12,.25,.44,.65,.84,1)), 1.04, -.12),
        Pose(58, Rachis(3.05, (0,0.69,1.53,2.58,3.87,3.98,3.24)), .98, .17),
        Pose(112, Rachis(3.12, (0,0.56,1.2,2.13,3.08,2.97,1.99)), .98, -.15),
        Pose(212, Rachis(2.98, (0,0.67,1.43,2.5,3.69,3.84,3.15)), 1.02, .16),
        Pose(322, Rachis(2.85, (0,0.66,1.49,2.55,3.65,3.81,3.2)), 1.04, -.13),
    ),
    "montgomery_palm": (
        Pose(13, Rachis(1.61, (0,.64,1.24,1.80,2.04,1.97,1.60)), .81, -.10),
        Pose(143, Rachis(1.92, (0,.62,1.22,1.70,1.97,1.93,1.51)), .90, .13),
        Pose(250, Rachis(2.15, (0,.60,1.14,1.60,1.78,1.73,1.17)), .91, -.10),
        Pose(65, Rachis(2.49, (0,.61,1.13,1.47,1.61,1.38,.81)), .94, .12),
        Pose(317, Rachis(2.63, (0,.55,1.09,1.37,1.44,1.16,.47)), .92, -.14),
    ),
}

# Open sky between the emerging crest and its neighbors using the same heels.
ADONIDIA_CENTER_TURNS = {1: (-38, -10), 4: (0, -27)}

# Each sector contains a rising shoulder and an older feather. The across
# variation changes the order of the crests and descents between quadrants.
OUTER_RANKS = {
    "adonidia_palm": (
        (
            Pose(-25, SHOULDER_STUDIES["adonidia_palm"], 1.04, -.09),
            Pose(28, Rachis(2.12, (0,.33,.67,.78,.55,-.17,-.92)), .98, .17),
        ),
        (
            Pose(-37, Rachis(2.03, (0,.47,.89,1.21,1.27,1.02,.53)), 1.01, .13),
            Pose(15, Rachis(2.29, (0,.35,.66,.70,.40,-.32,-1.02)), 1.02, -.15),
        ),
    ),
    "royal_palm": (
        (
            Pose(-25, SHOULDER_STUDIES["royal_palm"], 1.04, -.09),
            Pose(8, Rachis(3.95, (0,.42,.82,.83,.08,-1.32,-2.73)), .99, .18),
            Pose(36, Rachis(3.77, (0,.47,.96,1.03,.37,-1.01,-2.35)), 1.05, -.17),
        ),
        (
            Pose(-33, Rachis(3.77, (0,.48,.96,1.27,1.29,1.02,.48)), 1.03, .15),
            Pose(-4, Rachis(4.09, (0,.35,.75,.81,.02,-1.43,-2.70)), 1.04, -.12),
            Pose(29, Rachis(3.84, (0,.50,.99,1.07,.47,-.91,-2.26)), 1.04, .17),
        ),
    ),
    "montgomery_palm": (
        (
            Pose(-25, SHOULDER_STUDIES["montgomery_palm"], .99, -.09),
            Pose(26, Rachis(3.10, (0,.64,1.16,1.48,1.34,.53,-.70)), .99, .16),
        ),
        (
            Pose(-27, Rachis(3.23, (0,.74,1.41,1.67,1.56,1.04,.31)), 1.04, .13),
            Pose(24, Rachis(3.18, (0,.44,.88,1.18,1.33,.57,-.78)), 1.02, -.15),
        ),
    ),
}


def crown_section(mesh, species, radius, form, across):
    if form == 2:
        base = (.5, .018, .5)
        poses = CENTERS[species]
    else:
        base = (.5, .018, 1.5)
        poses = OUTER_RANKS[species][across]
    for index, pose in enumerate(poses):
        bearing, rachis, width, roll = pose.bearing, pose.rachis, pose.width, pose.roll
        if form == 4:
            bearing += 7
            rachis = Rachis(rachis.reach * .84, tuple(y * .87 for y in rachis.heights), rachis.extension)
            width *= .88
            roll = -roll
        fine_royal = species == "royal_palm" and form == 2
        heel_bearing = ROYAL_CENTER_HEELS[index] if fine_royal else bearing
        heel = point(base, radians(heel_bearing), radius * .43, .018 * (index % 3), 0)
        turn, tilt = ADONIDIA_CENTER_TURNS.get(index, (0, 0)) if species == "adonidia_palm" and form == 2 else (0, 0)
        feather(mesh, species, heel, bearing + turn, rachis, width, roll, radius, tilt=tilt, fine_royal=fine_royal)


def feather(mesh, species, origin, bearing, rachis, width, roll, radius, *, tilt=0, fine_royal=False):
    """Lay both rows on the same stalk, with leaflet folds in its local frame."""
    leaf = ROYAL_CENTER_LEAFLETS if fine_royal else LEAFLETS[species]
    bearing = radians(bearing)
    tilt = radians(tilt)
    axis_x, axis_z = sin(bearing), -cos(bearing)
    lean_cos, lean_sin = cos(tilt), sin(tilt)

    def lean(position):
        if not tilt:
            return position
        x, y, z = position
        height = y - origin[1]
        radial = (x - origin[0]) * axis_x + (z - origin[2]) * axis_z
        shift = radial * (lean_cos - 1) - height * lean_sin
        return (x + shift * axis_x, origin[1] + radial * lean_sin + height * lean_cos, z + shift * axis_z)

    def horizontal(t):
        return rachis.reach * interpolate(rachis.extension, t)

    def vertical(t):
        return interpolate(rachis.heights, t)

    def backbone(t):
        return point(origin, bearing, horizontal(t), vertical(t), 0)

    mesh.lines.append("usemtl stalk")
    joints = sorted(set(STEPS) | {i / 12 for i in range(1, 12)})
    collar = .022 + radius * .066
    for start, end in zip(joints, joints[1:]):
        twig(mesh, lean(backbone(start)), lean(backbone(end)), collar * (1 - .87 * start), collar * (1 - .87 * end))

    long_royal_drape = species == "royal_palm" and rachis.heights[-1] < -1
    for pair in range(leaf.pairs):
        for side in (-1, 1):
            age = (pair + (.27 if side > 0 else 0)) / leaf.pairs
            if fine_royal:
                stagger = .43 if side > 0 else .07
                age = (pair + stagger + .13 * sin(pair * 2.17 + side)) / leaf.pairs
            t = .19 + .78 * age
            envelope = sin(pi * (.075 + .93 * age)) ** .58
            span = leaf.reach * width * envelope * (1 + .075 * sin(pair * 2.35 + side))
            chord = leaf.half_width * width * (.45 + .55 * envelope)
            if long_royal_drape:
                # Keep the last pair inside the tip while carrying the leafy
                # part of the frond well past the change in pitch.
                t += .065 * age**2
                span *= 1 + .44 * age**1.5
                chord *= 1 + .95 * age**2
            slope = atan2(vertical(t+.018) - vertical(t-.018), horizontal(t+.018) - horizontal(t-.018))
            root = backbone(t)
            pitch = leaf.rise + leaf.twist * sin(1.86 * pair + .85 * side)
            leaflet_roll = roll + leaf.twist * .45 * cos(2.18 * pair - side)

            def station(fraction, half_width, raised, sag, ridge):
                across = side * fraction * span
                forward = leaf.sweep * span * fraction ** 1.32
                normal = raised * span + across * leaflet_roll
                return tuple(lean(point(root, bearing,
                                        (forward + edge) * cos(slope) - (normal + keel) * sin(slope),
                                        (forward + edge) * sin(slope) + (normal + keel) * cos(slope) - sag * span,
                                        across))
                             for edge, keel in ((-half_width, 0), (0, ridge), (half_width, 0)))

            # The two halves share a folded rib. Each narrow tip turns down in world
            # space, so even a frond with an upright rachis has pendulous ends.
            rows = (
                station(0, chord * (.28 if fine_royal else .19), 0, 0, 0),
                station(.52 if fine_royal else .58, chord, pitch * .58, .04, span * .082),
                station(1, chord * .045, pitch * .67, leaf.tip_sag, 0),
            )
            v = (.94, .46, .055)
            for index, (near, far) in enumerate(zip(rows, rows[1:])):
                for half in (0, 1):
                    u0, u1 = (.08, .50, .92)[half:half+2]
                    panel = (near[half], far[half], far[half+1], near[half+1])
                    uv = ((u0, v[index]), (u0, v[index+1]), (u1, v[index+1]), (u1, v[index]))
                    if side > 0:
                        panel, uv = panel[::-1], uv[::-1]
                    mesh.lamina(panel, uv, matched_normals=True)
