"""Construct a complete costapalmate fan for the mature Bismarckia crown."""

from dataclasses import dataclass, replace
from math import cos, radians, sin


@dataclass(frozen=True)
class Fan:
    stalk_bearing: float
    stalk_reach: float
    joint_height: float
    blade_bearing: float
    pitch: float
    roll: float
    length: float
    opening: float
    fold: float
    tip_drop: float


# Bearings start at north. The living crown keeps nineteen attachments, with
# closer, steeper blades inside the long petioles of the shoulder fans.
UPRIGHT = (
    Fan(169, .64, 1.09, 159, 74, -13, 2.12, 57, .29, .19),
    Fan(318, .84, 1.05, 344, 79, 13, 1.93, 60, .25, .17),
    Fan(58, .89, 1.20, 41, 68, -28, 1.90, 61, .26, .30),
    Fan(239, .61, .88, 225, 65, 17, 1.88, 62, .29, .33),
)
LATERAL = (
    Fan(250, 1.35, .73, 255, 24, 44, 2.01, 72, .30, .36),
    Fan(103, 1.28, .94, 117, 33, 50, 1.90, 70, .26, .39),
    Fan(306, 1.45, .73, 279, 20, 45, 2.06, 70, .31, .53),
    Fan(46, 1.51, .73, 86, 16, -52, 2.00, 68, .29, .42),
    Fan(86, .73, .76, 91, 45, 19, 1.74, 62, .27, .46),
    Fan(334, .82, .66, 321, 28, 21, 1.77, 62, .21, .46),
    Fan(202, .65, .48, 198, 33, 22, 1.67, 57, .25, .53),
    Fan(15, 1.21, .46, 67, -3, -47, 1.83, 64, .27, .49),
)
LOWER = (
    Fan(224, 1.42, -.22, 232, -46, 39, 2.04, 65, .26, .69),
    Fan(134, 1.49, -.38, 118, -52, -36, 2.09, 66, .30, .73),
    Fan(302, 1.35, -.36, 257, -43, 49, 2.06, 62, .25, .84),
    Fan(41, 1.47, -.23, 76, -51, -34, 1.99, 66, .27, .69),
    Fan(344, 1.16, -.24, 328, -64, 19, 1.94, 61, .23, .55),
    Fan(23, 1.01, -.50, 40, -51, -28, 1.86, 62, .28, .67),
    Fan(175, .68, .25, 169, -42, 13, 1.67, 64, .24, .55),
)
CROWN = UPRIGHT + LATERAL + LOWER
# Old blades close around the costa. Stagger the petioles so the hanging
# leaves form separate groups with gaps to the wood between them.
RETAINED = (
    Fan(210, .77, -.62, 216, -77, 28, 2.37, 34, .58, .81),
    Fan(142, .89, -.39, 136, -72, -14, 2.19, 38, .46, .67),
    Fan(287, .94, -.51, 293, -79, 25, 2.04, 33, .52, .45),
    Fan(54, .81, -.72, 62, -83, -31, 1.89, 32, .60, .59),
)

# X, Y, Z extents for the two approved mature shapes. Y is relative to the
# crown block. Keep the crown centered on its growing point when fitting.
MATURE_BOUNDS = {
    "wide": ((-3.35731, 4.39632), (-2.88680, 3.83310), (-3.42038, 4.34066)),
    "compact": ((-2.58388, 3.61820), (-2.79625, 3.78350), (-2.77579, 3.81485)),
}


# Keep the fit of the accepted shaft-and-crown model. Re-fitting after
# rotating a live fan would also move the four retained leaves.
SOURCE_BOUNDS = {
    "wide": ((-2.72501, 3.63028), (-2.87880, 2.95960), (-2.25749, 3.02255)),
    "compact": ((-2.42492, 3.37607), (-2.77262, 2.82571), (-2.00869, 2.92875)),
}


def mature_crown(mesh_type, name, spread):
    compact = spread < 1
    poses = CROWN
    if compact:
        poses = tuple(replace(pose, stalk_bearing=pose.stalk_bearing + (7 if i % 2 else -8),
                              blade_bearing=pose.blade_bearing + (4 if i % 2 else -9),
                              stalk_reach=pose.stalk_reach * .85, length=pose.length * .93,
                              roll=pose.roll + (6 if i % 3 else -8), opening=pose.opening - 4)
                      for i, pose in enumerate(poses))

    shape = "compact" if compact else "wide"
    source_bounds = SOURCE_BOUNDS[shape]
    desired = MATURE_BOUNDS[shape]
    center = (.5, 0, .5)
    scale = tuple(tuple((target-origin) / (current-origin) for target, current in zip(after, before))
                  for origin, (before, after) in zip(center, zip(source_bounds, desired)))

    def fit(point):
        return tuple(origin + (value - origin) * range_scale[int(value >= origin)]
                     for value, origin, range_scale in zip(point, center, scale))

    mesh = mesh_type(name)
    for i, pose in enumerate(poses):
        mesh.lines.append(f"g fan_{i + 1}")
        featured = i in (0, 4, 5, 12, 13)
        make_fan(mesh, pose, segments=11 if featured else 9, transform=fit,
                 hinged=featured, fine_tips=i in (0, 4, 5))
    for i, pose in enumerate(RETAINED):
        mesh.lines.append(f"g retained_{i + 1}")
        if compact:
            pose = replace(pose, stalk_bearing=pose.stalk_bearing - 6,
                           blade_bearing=pose.blade_bearing - 6, stalk_reach=pose.stalk_reach * .9)
        make_fan(mesh, pose, segments=7, transform=fit, dry=True)
    return mesh


def add(origin, *directions):
    return tuple(value + sum(axis[i] * length for axis, length in directions) for i, value in enumerate(origin))


def make_fan(mesh, pose, *, segments=11, transform=lambda point: point, dry=False, hinged=False, fine_tips=False):
    bearing = radians(pose.stalk_bearing)
    radial = (sin(bearing), 0, -cos(bearing))
    stalk_side = (cos(bearing), 0, sin(bearing))
    up = (0, 1, 0)
    crown = (.5, 0, .5)

    def stalk(reach, height, offset):
        return transform(add(crown, (radial, reach), (up, height), (stalk_side, offset)))

    joint = add(crown, (radial, pose.stalk_reach), (up, pose.joint_height))
    mesh.lines.append("usemtl dry_back" if dry else "usemtl stalk")
    mesh.tube(((.09, min(0, pose.joint_height * .16), .072),
               (pose.stalk_reach * .54, pose.joint_height * .62 + .09, .041),
               (pose.stalk_reach, pose.joint_height, .026)), stalk)

    heading, pitch, roll = map(radians, (pose.blade_bearing, pose.pitch, pose.roll))
    axis = (sin(heading) * cos(pitch), sin(pitch), -cos(heading) * cos(pitch))
    across = (cos(heading), 0, sin(heading))
    normal = (-sin(heading) * sin(pitch), cos(pitch), cos(heading) * sin(pitch))
    folded_across = add((0, 0, 0), (across, cos(roll)), (normal, sin(roll)))
    folded_normal = add((0, 0, 0), (normal, cos(roll)), (across, -sin(roll)))

    def blade(angle, reach, ridge):
        along, side = reach * cos(angle), reach * sin(angle)
        fraction = reach / pose.length
        fold = abs(side) * (.12 + pose.fold * .61)
        # The raised costa and the long outer rays are part of the same blade.
        return transform(add(joint, (axis, along), (folded_across, side),
                             (folded_normal, fold + ridge), (up, -pose.tip_drop * fraction ** 2.7)))

    root = transform(joint)
    half = radians(pose.opening)
    step = 2 * half / segments
    knee_uv = (.5, .42)
    tip_uv = (.5, .035)
    join_uv = (.5, .96)
    mesh.lines.append("usemtl dry_back" if dry else "usemtl stalk")

    def costa(fraction, height, side):
        return transform(add(joint, (axis, pose.length * fraction), (folded_across, side),
                             (folded_normal, height), (up, -pose.tip_drop * fraction ** 2.7)))

    mesh.tube(((0, 0, .031), (.29, .026, .018), (.49, .050, .008)), costa)
    contour = []
    for i in range(segments):
        lo = -half + step * i
        hi = lo + step
        angle = (lo + hi) * .5

        def shoulder(edge):
            # The adjoining sectors share their valley so the palmate body is continuous.
            fraction = .59 + .11 * cos(edge) + .024 * sin(3 * edge)
            if fine_tips:
                fraction -= .053 + .044 * sin(7 * edge + heading) + .018 * cos(12 * edge - heading)
            return blade(edge, pose.length * fraction, -.035)

        left, right = shoulder(lo), shoulder(hi)
        knee_fraction = .64 + .065 * cos(angle)
        if fine_tips:
            knee_fraction -= .038 + .025 * sin(7 * angle + heading)
        knee = blade(angle, pose.length * knee_fraction, pose.fold * .23)
        tip_reach = pose.length * (.84 + .16 * cos(angle)) * (1 + .027 * sin(11 * angle + heading))
        if fine_tips:
            tip_reach *= 1 + .028 * sin(5 * angle - heading)
        # Keep both sides of a segment joined through the basal two thirds.
        # The free end bends at its own angle, with greater droop on older edges.
        bend = (.06 + .055 * sin(4 * angle + heading)) * (1 + abs(angle))
        if fine_tips:
            bend += .07 * (1 + sin(6 * angle + heading)) * abs(angle)
        tip = blade(angle, tip_reach, pose.fold * .13 - bend)
        right_uv, left_uv = (.91, .50), (.09, .50)
        if hinged:
            # Separate the attached and free portions so the two sides of
            # the costa keep their own normals through the bend.
            mesh.lamina([root, right, knee], (join_uv, right_uv, knee_uv))
            mesh.lamina([root, knee, left], (join_uv, knee_uv, left_uv))
            mesh.lamina([right, tip, knee], (right_uv, tip_uv, knee_uv))
            mesh.lamina([knee, tip, left], (knee_uv, tip_uv, left_uv))
        else:
            mesh.lamina([root, right, tip, knee], (join_uv, right_uv, tip_uv, knee_uv),
                        matched_normals=True, dry=dry)
            mesh.lamina([root, knee, tip, left], (join_uv, knee_uv, tip_uv, left_uv),
                        matched_normals=True, dry=dry)
        contour.extend((left, tip))
    contour.append(right)
    return {"stalk_base": stalk(.09, min(0, pose.joint_height * .16), 0), "joint": root,
            "costa": costa(.49, .050, 0), "contour": contour}
