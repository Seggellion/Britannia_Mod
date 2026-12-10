"""Generate the Areca clump crowns with the existing B1 feather textures."""
from math import radians, sin, cos

from generate_coconut_crown_assets import Mesh, world_put
from generate_palm_tier1_b1_assets import (
    ASSETS,
    FACING,
    PREFIX,
    emit,
    foliage_model,
    write_materials,
    write_mesh,
)

SPECIES = "areca_palm"
MODELS = ASSETS / "models/block/palms/tier1" / SPECIES
MATERIAL = "clump_feathers"
# Height is relative to the crownshaft top. Reach continues after the crest.
# bearing, length, initial rise, terminal drop, width, roll, leaflet fold
MAIN = (
    (-17, 1.11, 1.30, .48, .48, -15, .38),
    (129, 1.46, 1.14, .67, .61, 21, .44),
    (39, 1.81, 1.42, 1.68, .92, -23, .46),
    (-66, 2.02, 1.20, 1.47, .84, 19, .47),
    (91, 1.83, .68, 2.14, 1.09, -42, .32),
    (-96, 1.79, .63, 2.12, 1.06, 39, .30),
    (177, 1.72, .93, 1.57, .84, -29, .46),
    (-5, 1.81, .70, 1.55, .90, 12, .52),
)
SHOOT = (
    (-34, 1.09, 1.17, .58, .56, -22, .43),
    (66, 1.39, 1.24, 1.01, .76, 19, .41),
    # Raise the inward shoot feather and expose its folded middle beneath the older fronds.
    (153, 2.58, 2.78, 1.16, 1.54, -55, .37),
    (-112, 1.58, 1.18, 1.71, .79, -26, .44),
    # Sweep the next arch into that blade at a lower height.
    (110, 1.98, .91, 1.50, .82, -30, .50),
    (4, 1.55, .92, 1.33, .83, 24, .48),
)


def feather(mesh, put, spec, scale, *, inward=False):
    _, length, rise, drop, width, roll, fold = spec
    roll = radians(roll)
    stations = (0, .12, .38, .65, 1)
    # The inward frond rises first, then sweeps across the gap with its widest leaflets.
    travel = (0, .10, .225, .45, 1) if inward else stations
    span = (1, .88, 1.10, 1.16, .88) if inward else (1,) * len(stations)

    def mid(index):
        t = stations[index]
        return scale * (.045 + travel[index] * length), scale * (.014 + rise * t * (2 - .95*t) - drop * t**3)

    mesh.lines.append("usemtl stalk")
    mesh.tube([(*mid(i), scale * (.038 * (1-t) + .006)) for i, t in enumerate(stations)], put)

    def point(side, index):
        reach, y = mid(index)
        across = side * width * scale * span[index]
        return put(reach, y + across*sin(roll) - abs(across)*fold*(.65 + .35*stations[index]), across*cos(roll))

    # Keep the full feather artwork aligned with the rachis. The two planes
    # catch light differently and carry the leaflet silhouette into the bend.
    for start in range(1, len(stations) - 1):
        end = start + 1
        for left, right in ((-.5, 0), (0, .5)):
            a, b, c, d = point(left,start), point(right,start), point(right,end), point(left,end)
            u0, u1 = left + .5, right + .5
            v0, v1 = 1 - (stations[start] - .12)/.88, 1 - (stations[end] - .12)/.88
            mesh.lines.append("usemtl upper")
            mesh.face((a,b,c,d), "leaf_top", (u0,v0,u1,v1))
            mesh.lines.append("usemtl underside")
            mesh.face((b,a,d,c), "leaf_bottom", (u1,v0,u0,v1))


def crown(role, facing, fronds, scale, satellite):
    mesh = Mesh(role)
    mesh.lines = [f"o {role}", f"mtllib {MATERIAL}.mtl"]
    outward = radians(facing)
    # Matches the final radial offset in ArecaClumpLayout.Lean.
    shift = -.34 if satellite else 0
    for index, spec in enumerate(fronds):
        bearing = world_put(radians(spec[0] + facing))

        def put(radius, height, across):
            x, y, z = bearing(radius, height, across)
            return x + shift*sin(outward), y, z - shift*cos(outward)

        feather(mesh, put, spec, scale, inward=satellite and index == 2)
    return mesh


def production():
    plans = {
        "main_young": (MAIN[:5], .69, False),
        "main_full": (MAIN, 1.0, False),
        "shoot_young": (SHOOT[:4], .63, True),
        "shoot_full": (SHOOT, .86, True),
    }
    textures = {side: f"{PREFIX}/{SPECIES}/{tex}"
                for side, tex in (("upper", "leaf"), ("underside", "back"), ("stalk", "shaft"))}
    write_materials(MODELS, MATERIAL)
    for plan, (fronds, scale, satellite) in plans.items():
        for direction, facing in FACING.items():
            name = f"clump_{plan}_{direction}"
            write_mesh(MODELS, name, crown(name, facing, fronds, scale, satellite))
            emit(MODELS / f"{name}.json", foliage_model(SPECIES, name, textures))


if __name__ == "__main__":
    production()
