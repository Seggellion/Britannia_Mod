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


# The side-facing study reads from the near and far sides of the same fan.
SIDE_FAN = Fan(106, 1.35, .81, 119, 13, 64, 1.93, 72, .27, .30)
OVERLAP_FAN = Fan(151, 1.02, .39, 151, -36, -36, 1.74, 65, .23, .66)

# Four upright, eight lateral, seven lower. The five longest exposed faces
# center the upright group, span the shoulders and hang on either side of the stipe.
UPRIGHT = (
    Fan(159, .76, 1.22, 14, 79, -12, 2.07, 53, .29, .15),
    Fan(308, 1.12, .93, 327, 74, 22, 1.91, 65, .27, .26),
    Fan(54, 1.10, .97, 42, 76, -22, 1.94, 64, .26, .22),
    Fan(350, 1.05, 1.07, 194, 77, 13, 1.87, 66, .23, .20),
)
LATERAL = (
    Fan(247, 1.66, .76, 257, 18, 69, 1.93, 75, .34, .31),
    replace(SIDE_FAN, stalk_reach=1.62, joint_height=1.02),
    Fan(310, 1.51, .86, 262, 24, 66, 2.06, 72, .30, .38),
    Fan(48, 1.53, .78, 108, 17, -63, 2.01, 71, .26, .42),
    Fan(53, 1.20, 1.08, 68, 50, -32, 1.83, 69, .23, .37),
    Fan(321, .97, .68, 253, 21, 61, 1.74, 67, .27, .42),
    Fan(298, 1.29, .34, 273, 9, 47, 1.68, 67, .22, .40),
    Fan(18, 1.25, .43, 105, -4, -55, 1.82, 69, .30, .45),
)
LOWER = (
    Fan(231, 1.61, -.40, 246, -53, 54, 2.04, 65, .28, .67),
    Fan(130, 1.54, -.48, 113, -56, -41, 2.09, 69, .34, .63),
    Fan(310, 1.60, -.30, 247, -51, 46, 2.06, 68, .29, .56),
    Fan(49, 1.68, -.42, 114, -54, -46, 1.99, 67, .25, .59),
    Fan(334, 1.45, -.35, 322, -53, 48, 1.93, 67, .27, .64),
    Fan(31, 1.45, -.31, 55, -52, -43, 1.86, 65, .27, .59),
    Fan(185, .77, -.23, 190, -63, 20, 1.47, 58, .23, .52),
)
CROWN = UPRIGHT + LATERAL + LOWER

# X, Y, Z extents for the two approved mature shapes. Y is relative to the
# crown block. Keep the crown centered on its growing point when fitting.
MATURE_BOUNDS = {
    "wide": ((-3.35731, 4.39632), (-2.88680, 3.83310), (-3.42038, 4.34066)),
    "compact": ((-2.58388, 3.61820), (-2.79625, 3.78350), (-2.77579, 3.81485)),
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

    def emit(fit):
        mesh = mesh_type(name)
        for i, pose in enumerate(poses):
            mesh.lines.append(f"g fan_{i + 1}")
            make_fan(mesh, pose, segments=11 if i in (0, 4, 5, 12, 13) else 9, transform=fit)
        return mesh

    trial = emit(lambda point: point)
    source = [tuple(float(value) for value in line.split()[1:]) for line in trial.lines if line.startswith("v ")]
    source_bounds = tuple((min(axis), max(axis)) for axis in zip(*source))
    desired = MATURE_BOUNDS["compact" if compact else "wide"]
    center = (.5, 0, .5)
    scale = tuple(tuple((target-origin) / (current-origin) for target, current in zip(after, before))
                  for origin, (before, after) in zip(center, zip(source_bounds, desired)))

    def fit(point):
        return tuple(origin + (value - origin) * range_scale[int(value >= origin)]
                     for value, origin, range_scale in zip(point, center, scale))

    return emit(fit)


def add(origin, *directions):
    return tuple(value + sum(axis[i] * length for axis, length in directions) for i, value in enumerate(origin))


def make_fan(mesh, pose, *, segments=11, transform=lambda point: point):
    bearing = radians(pose.stalk_bearing)
    radial = (sin(bearing), 0, -cos(bearing))
    stalk_side = (cos(bearing), 0, sin(bearing))
    up = (0, 1, 0)
    crown = (.5, 0, .5)

    def stalk(reach, height, offset):
        return transform(add(crown, (radial, reach), (up, height), (stalk_side, offset)))

    joint = add(crown, (radial, pose.stalk_reach), (up, pose.joint_height))
    mesh.lines.append("usemtl stalk")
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
        fold = abs(side) * (.15 + pose.fold * .60)
        # The raised costa and the long outer rays are part of the same blade.
        return transform(add(joint, (axis, along), (folded_across, side),
                             (folded_normal, fold + ridge), (up, -pose.tip_drop * fraction ** 2.7)))

    root = transform(joint)
    half = radians(pose.opening)
    step = 2 * half / segments
    knee_uv = (.5, .42)
    tip_uv = (.5, .035)
    join_uv = (.5, .96)
    mesh.lines.append("usemtl stalk")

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
            return blade(edge, pose.length * (.59 + .11 * cos(edge) + .024 * sin(3 * edge)), -.035)

        left, right = shoulder(lo), shoulder(hi)
        knee = blade(angle, pose.length * (.64 + .065 * cos(angle)), pose.fold * .23)
        tip_reach = pose.length * (.84 + .16 * cos(angle)) * (1 + .027 * sin(11 * angle + heading))
        tip = blade(angle, tip_reach, pose.fold * .13)
        mesh.lamina([root, right, tip, knee], (join_uv, (.91, .50), tip_uv, knee_uv), matched_normals=True)
        mesh.lamina([root, knee, tip, left], (join_uv, knee_uv, tip_uv, (.09, .50)), matched_normals=True)
        contour.extend((left, tip))
    contour.append(right)
    return {"stalk_base": stalk(.09, min(0, pose.joint_height * .16), 0), "joint": root,
            "costa": costa(.49, .050, 0), "contour": contour}
