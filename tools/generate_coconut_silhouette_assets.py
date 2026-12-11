"""Generate the Patch 19 thin Coconut stem and three-tier crown studies."""

import argparse
import json
import math
import random

from generate_coconut_crown_assets import MODELS, Mesh, world_put
from generate_palm_transition_assets import ART, WidePinnae, coconut_collar, stem


SLIM_RADII = (.22, .175, .153, .135, .118, .107, .101, .101)


def write_mesh(mesh):
    name = mesh.lines[0].removeprefix("o ")
    (ART / f"{name}.obj").write_text(
        "\n".join(mesh.lines).replace("coconut_crown.mtl", "transition.mtl") + "\n", encoding="ascii")


def stem_base():
    mesh = Mesh("coconut_slim_base")
    profile = ((0, .29), (.17, .269), (.45, .241), (.78, .223), (1, SLIM_RADII[0]))
    rings = [[(.5 + radius * math.cos(i * math.tau / 8), height,
               .5 + radius * math.sin(i * math.tau / 8)) for i in range(8)] for height, radius in profile]
    for lower, upper in zip(rings, rings[1:]):
        for i in range(8):
            j = (i + 1) % 8
            mesh.face([lower[j], lower[i], upper[i], upper[j]], "bark",
                      (.001 + i*.12475, .005 + lower[0][1]*.99,
                       .001 + (i+1)*.12475, .005 + upper[0][1]*.99))
    return mesh


def write_slim_stem():
    for key in range(1, 57):
        segments = ("enter", "exit") if (key - 1) & 2 else ("vertical",)
        for segment in segments:
            write_mesh(stem(key, segment, SLIM_RADII))
    write_mesh(stem_base())
    for index, suffix in enumerate("ab", start=2):
        bark = f"britannia_mod:block/palms/coconut_trunk_{suffix}"
        model = {"loader": "neoforge:obj",
                 "model": "britannia_mod:models/block/palms/transition/coconut_slim_base.obj",
                 "render_type": "minecraft:solid", "automatic_culling": False, "flip_v": True,
                 "shade_quads": True, "textures": {"surface": bark, "particle": bark}}
        (MODELS / f"coconut_palm_base_{index}.json").write_text(
            json.dumps(model, indent=2) + "\n", encoding="ascii")


def carry_leaflets(mesh, put, path, width, stations, drop, rng, crest=None, fullness=1):
    """Give the rachis a leafy middle and taper the pinnae at both ends."""
    mesh.tube(path, put)
    start, end = path[0][0], path[-1][0]
    span = end - start
    for t in stations:
        anchor = start + span * (t + rng.uniform(-.009, .009))
        envelope = math.sin(math.pi * t**.82)**.72
        for side in (-1, 1):
            r = anchor + (.018 * span if side > 0 else 0)
            lo, hi = next((lo, hi) for lo, hi in zip(path, path[1:]) if r <= hi[0])
            slope = (hi[1] - lo[1]) / (hi[0] - lo[0])
            y = lo[1] + slope * (r - lo[0])

            def pinna(run, height, across):
                x, py, z = put(run, height, across)
                py += (run-r) * max(-3.5, min(3.5, slope)) * .55
                if crest is not None and py > crest-.13:
                    py = crest-.13 - .13*math.expm1((crest-.13-py)/.13)
                return x, py, z

            reach = width * (.24 + .76 * envelope) * rng.uniform(.89, 1.09)
            sweep = (.085 + .135*t) * min(1.1, math.sqrt(span))
            mesh.leaflet(pinna, r, y, reach, sweep, drop * (.62 + .58*t), side,
                         (.034 + .042*envelope*fullness) * rng.uniform(.91, 1.09))


def upright_pose(dx, dz, turn, roll, yaw):
    cos_yaw, sin_yaw = math.cos(yaw), math.sin(yaw)
    cross_x, cross_z = math.cos(roll), math.sin(roll)

    def put(run, y, across):
        t = min(1.06, run)
        reach = t * (1.27 - .27*t)
        x = dx*reach + turn*t*(1-t) + across*cross_x
        z = dz*reach + across*cross_z
        fold = -.27 * dx * across * (1 - min(1,t))
        return .5+x*cos_yaw-z*sin_yaw, y+fold, .5+x*sin_yaw+z*cos_yaw

    return put


def arch_pose(angle, reach, turn, roll, blade_turn=0):
    def put(run, y, across):
        t = min(1, run / reach)
        direction = angle + turn*t*t
        x, _, z = world_put(direction)(run,y,0)
        x += math.cos(direction + blade_turn)*across
        z += math.sin(direction + blade_turn)*across
        return x, y + roll*across*(1-.55*t), z

    return put


def rebuilt_crown(habit):
    mesh = WidePinnae(f"crown_{habit}")
    coconut_collar(mesh)
    rng = random.Random(3125 + 139*habit)
    yaw = .19 * habit

    # The two shoulders of the crest have their own bends and forward-facing blades.
    uprights = ((-.86,.31,.16,.09,2.44,.32), (.88,.27,-.12,-.41,2.25,.31),
                (.48,-.76,.21,1.01,2.12,.28), (-.45,-.74,-.09,1.27,1.92,.27))
    for dx,dz,turn,roll,tip,width in uprights:
        tip += (0,.045,-.037)[habit]
        path = [(.025,-.05,.05), (.17,tip*.21,.037), (.39,tip*.53,.026),
                (.70,tip*.86,.015), (1,tip,.005)]
        carry_leaflets(mesh,upright_pose(dx,dz,turn,roll,yaw),path,width,
                       (.18,.25,.33,.41,.49,.58,.67,.75,.84,.92),-.027,rng,crest=tip-.013)

    for index in range(5):
        angle = (index+.46)*math.tau/5 + yaw + rng.uniform(-.15,.15)
        reach = rng.uniform(1.62,2.04)
        peak = rng.uniform(.43,.76)
        tip = rng.uniform(-.57,-.07)
        path = [(.035,-.036,.056), (reach*.25,peak*.66,.036), (reach*.50,peak,.026),
                (reach*.79,peak*.34+tip*.66,.013), (reach,tip,.005)]
        carry_leaflets(mesh,arch_pose(angle,reach,rng.uniform(-.24,.24),rng.uniform(-.32,.32)),path,
                       rng.uniform(.34,.45),(.25,.36,.47,.56,.65,.74,.83,.91),.19,rng)

    for index,tip in enumerate((-1.97,-1.68,-1.91,-1.56,-2.04)):
        angle = (index+.08)*math.tau/5 + yaw + rng.uniform(-.15,.15)
        reach = rng.uniform(1.41,1.67)
        path = [(.035,-.11,.056), (reach*.39,.20,.037), (reach*.61,.10,.029),
                (reach*.78,tip*.25,.020), (reach*.91,tip*.67,.012), (reach,tip,.004)]
        mesh.old = index in (1,4)
        blade_turn = (-.15,.68,.25,-.30,.73)[index]
        put = arch_pose(angle,reach,rng.uniform(-.23,.23),rng.uniform(-.25,.25),blade_turn)
        carry_leaflets(mesh,put,path,rng.uniform(.46,.56),
                       (.29,.42,.51,.59,.65,.71,.76,.81,.855,.895,.933,.963),.12,rng,fullness=1.4)
    return mesh


def rebuilt_long_feather(role):
    # Consecutive meshes occupy different cells but keep their shared rachis rings.
    outer_joint = (1.50,-.34,.025)
    terminal_joint = (2.50,-1.20,.015)
    recipes = {
        "inner": (.5,0,[(.50,.38,.036),(.77,.52,.031),(1.06,.35,.027),(1.28,.03,.025),outer_joint],.40,7),
        "outer": (1.5,1,[outer_joint,(1.79,-.64,.022),(2.13,-1.08,.014),(2.46,-1.59,.005)],.37,8),
        "extended": (1.5,1,[outer_joint,(1.82,-.56,.022),(2.16,-.86,.018),terminal_joint],.45,8),
        "tip": (2.5,1,[terminal_joint,(2.77,-1.42,.012),(3.07,-1.72,.008),(3.39,-2.03,.004)],.31,7),
    }
    offset,height,path,width,count = recipes[role]
    mesh = WidePinnae(role)
    project = world_put(0,offset+.5)
    carry_leaflets(mesh,lambda r,y,across: project(r,y+height,across),path,
                   width,[.12+.79*i/(count-1) for i in range(count)],.16,random.Random(294+int(offset*2)))
    return mesh


def write_rebuilt_crown():
    for habit in range(3):
        write_mesh(rebuilt_crown(habit))
    for role in ("inner","outer","extended","tip"):
        write_mesh(rebuilt_long_feather(role))


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("scope", choices=("stem","crown","both"))
    args = parser.parse_args()
    if args.scope in ("stem","both"):
        write_slim_stem()
    if args.scope in ("crown","both"):
        write_rebuilt_crown()
