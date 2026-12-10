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


# The mature clump has upright new growth, broad shoulders, and older
# descending leaves occupying the space between neighboring canes.
MAIN_ADULT = (
    (-14, 1.36, 1.68, .44, .87, -15, .34),
    (116, 1.46, 1.57, .52, .90, 26, .37),
    (224, 1.48, 1.44, .62, .91, -22, .40),
    (34, 2.32, 1.36, 1.63, 1.24, -29, .39),
    (-55, 2.47, 1.10, 1.66, 1.25, 34, .38),
    (139, 2.28, 1.18, 1.39, 1.18, 19, .36),
    (-130, 2.25, 1.14, 1.62, 1.19, -28, .36),
    (78, 2.30, .65, 2.27, 1.29, -51, .32),
    (-94, 2.10, .72, 2.07, 1.22, 47, .36),
    (166, 2.08, .62, 1.96, 1.15, 33, .32),
    (-9, 2.15, .73, 1.95, 1.18, -34, .35),
)

# Several full feathers carry the shorter shoot into the canopy. The two
# inward arches turn toward the taller canes at different heights and azimuths.
SHOOT_ADULT = (
    (17, 1.48, 1.43, .71, .89, -23, .37),
    (-49, 1.62, 1.49, .79, .98, 24, .36),
    (151, 2.57, 2.13, 1.04, 1.38, -62, .34),
    (-151, 2.37, 1.95, 1.15, 1.28, 54, .35),
    (111, 2.41, 1.27, 1.52, 1.31, -41, .36),
    (-109, 2.36, 1.20, 1.51, 1.25, 37, .38),
    (58, 1.88, .68, 1.65, 1.16, -39, .37),
    (-27, 1.72, .71, 1.65, 1.14, 35, .40),
    (190, 2.25, 1.24, 1.57, 1.15, -39, .40),
)


def feather(mesh, put, spec, scale, *, inward=False, adult=False):
    _, length, rise, drop, width, roll, fold = spec
    roll = radians(roll)
    stations = (0, .12, .38, .65, 1)
    # The inward frond rises first, then sweeps across the gap with its widest leaflets.
    travel = (0, .10, .225, .45, 1) if inward else stations
    span = (1,) * len(stations)
    if inward:
        span = (1, .88, 1.10, 1.16, .88)
    elif adult:
        span = (1, .72, 1, 1.11, .86)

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


def crown(role, facing, fronds, scale, satellite, *, adult=False):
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

        feather(mesh, put, spec, scale, inward=satellite and not adult and index == 2, adult=adult)
    return mesh


def production():
    plans = {
        "main_young": (MAIN[:5], .69, False, False),
        "main_full": (MAIN, 1.0, False, False),
        "shoot_young": (SHOOT[:4], .63, True, False),
        "shoot_full": (SHOOT, .86, True, False),
        "main_adult": (MAIN_ADULT, 1.0, False, True),
        "shoot_adult": (SHOOT_ADULT, .92, True, True),
        "shoot_adult_short": (SHOOT_ADULT, .72, True, True),
    }
    textures = {side: f"{PREFIX}/{SPECIES}/{tex}"
                for side, tex in (("upper", "leaf"), ("underside", "back"), ("stalk", "shaft"))}
    write_materials(MODELS, MATERIAL)
    for plan, (fronds, scale, satellite, adult) in plans.items():
        for direction, facing in FACING.items():
            name = f"clump_{plan}_{direction}"
            write_mesh(MODELS, name, crown(name, facing, fronds, scale, satellite, adult=adult))
            emit(MODELS / f"{name}.json", foliage_model(SPECIES, name, textures))


if __name__ == "__main__":
    production()
