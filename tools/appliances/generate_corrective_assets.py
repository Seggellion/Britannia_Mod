"""Generate geometry-3 cell fragments without modifying legacy appliance assets.

All source dimensions are blocks. Convex structural solids are united before
surface extraction, then visible polygons and collision are clipped to cells.
The faceted vault uses real polygon surfaces, never stacks of thin box terraces.
"""
from __future__ import annotations

import argparse
from collections import defaultdict
import hashlib
import io
import itertools
import json
import math
from pathlib import Path
import tempfile

import numpy as np
from PIL import Image, ImageEnhance


ROOT = Path(__file__).resolve().parents[2]
SOURCE = "content/appliances/corrective/geometry-v3.json"
ASSETS = "src/main/resources/assets/britannia_mod/"
GEOMETRY = ASSETS + "appliance/geometry_v3.json"
TEXTURE = ASSETS + "textures/block/appliance/corrective/"
MODEL = ASSETS + "models/block/appliance/corrective/"
EPS = 1e-8
GRID = 16


def json_bytes(value):
    return (json.dumps(value, indent=2) + "\n").encode("utf-8")


def sha(data):
    return hashlib.sha256(data).hexdigest()


def box(lower, upper, material="stone", **textures):
    return {"type": "box", "from": list(lower), "to": list(upper),
            "texture": material, "face_textures": textures}


def prism(polygon, front, back, material="stone", **textures):
    return {"type": "prism", "polygon_xy": polygon, "z": [front, back],
            "texture": material, "face_textures": textures}


def loft(bottom, top, material="stone", **textures):
    return {"type": "loft", "bottom": bottom, "top": top,
            "texture": material, "face_textures": textures}


def horizontal_ring(y0, y1, outer0, outer1, inner, material="stone"):
    """Four disjoint trapezoidal wall solids, with no filled throat."""
    low, high = inner
    parts = []
    for edge in ("front", "back", "left", "right"):
        levels = []
        for y, (left, front, right, back) in ((y0, outer0), (y1, outer1)):
            if edge == "front":
                rectangle = (left, front, right, low)
            elif edge == "back":
                rectangle = (left, high, right, back)
            elif edge == "left":
                rectangle = (left, low, low, high)
            else:
                rectangle = (high, low, right, high)
            a, b, c, d = rectangle
            levels.append([[a, y, b], [c, y, b], [c, y, d], [a, y, d]])
        inside_face = {"front": "south", "back": "north", "left": "east", "right": "west"}[edge]
        parts.append(loft(*levels, material, **{inside_face: "inner"}))
    return parts


def default_source():
    fireplace = [
        box((-1, 0, -.5), (2, .1875, 2)),
        loft([[-1, .1875, -.5], [2, .1875, -.5], [2, .1875, 2], [-1, .1875, 2]],
             [[-.9375, .25, -.4375], [1.9375, .25, -.4375], [1.9375, .25, 2], [-.9375, .25, 2]]),
        box((-1, .25, 0), (-.5, 1.625, 2), east="inner"),
        box((1.5, .25, 0), (2, 1.625, 2), west="inner"),
        box((-.5, .25, 1.625), (1.5, 1.625, 2), north="inner"),
        box((-1, 1.625, 0), (2, 1.8125, 2), down="inner"),
        box((-1, 1.8125, 0), (2, 2, .25), "mantel"),
        box((-1, 1.8125, .25), (2, 2, 2)),
    ]
    # Four tapered hood walls preserve the bevel and lead into the wider neck.
    lower = [[-.9375, .125, 1.9375, .375], [-.9375, 1.625, 1.9375, 2],
             [-.9375, .375, -.5, 1.625], [1.5, .375, 1.9375, 1.625]]
    upper = [[-.25, .75, 1.25, 1.125], [-.25, 1.875, 1.25, 2.25],
             [-.25, 1.125, .125, 1.875], [.875, 1.125, 1.25, 1.875]]
    for a, b in zip(lower, upper):
        levels = []
        for y, rectangle in ((2, a), (3.5, b)):
            x0, z0, x1, z1 = rectangle
            levels.append([[x0, y, z0], [x1, y, z0], [x1, y, z1], [x0, y, z1]])
        fireplace.append(loft(*levels))
    fireplace.extend([box((-.25, 3.5, .75), (1.25, 4, 1.125), south="inner"),
                      box((-.25, 3.5, 1.875), (1.25, 4, 2.25), north="inner"),
                      box((-.25, 3.5, 1.125), (.125, 4, 1.875), east="inner"),
                      box((.875, 3.5, 1.125), (1.25, 4, 1.875), west="inner")])
    oven = [
        box((-1, 0, 0), (2, .375, 3), up="fire_floor"),
        box((-1, .375, 0), (-.5, 1.875, 3), east="inner"),
        box((1.5, .375, 0), (2, 1.875, 3), west="inner"),
        box((-.5, .375, 2.5), (1.5, 1.875, 3), north="inner"),
        box((-1, 1.875, 0), (2, 2, 3), up="baking_floor", down="inner"),
        box((-1, 2, 0), (-.5, 3, 2.5), east="inner"),
        box((1.5, 2, 0), (2, 3, 2.5), west="inner"),
    ]
    inner = [[.5 + math.cos(i * math.pi / 9), 3 + .65 * math.sin(i * math.pi / 9)] for i in range(10)]
    outer = [[.5 + 1.5 * math.cos(i * math.pi / 9), 3 + .9 * math.sin(i * math.pi / 9)] for i in range(10)]
    for i in range(9):
        oven.append(prism([inner[i], outer[i], outer[i + 1], inner[i + 1]], 0, 2.5,
                          side_3="inner"))
    back = [[-1, 2], [2, 2]] + outer
    oven.append(prism(back, 2.5, 3, north="inner"))
    # Neck begins above the vault's inner crown, preserving the cooking volume.
    oven.extend([box((-.25, 3.6875, .75), (1.25, 4, 1.125), south="inner"),
                 box((-.25, 3.6875, 1.875), (1.25, 4, 2.25), north="inner"),
                 box((-.25, 3.6875, 1.125), (.125, 4, 1.875), east="inner"),
                 box((.875, 3.6875, 1.125), (1.25, 4, 1.875), west="inner")])
    for x in np.arange(-.375, 1.5, .25):
        oven.append(box((float(x), .4375, .0625), (float(x + .0625), 1.8125, .125), "iron"))
    oven.extend([box((-.5, .375, .03125), (1.5, .4375, .15625), "iron"),
                 box((-.5, 1.8125, .03125), (1.5, 1.875, .15625), "iron")])
    shaft = horizontal_ring(0, 1, (-.25, -.25, 1.25, 1.25), (-.25, -.25, 1.25, 1.25), (.125, .875))
    base = horizontal_ring(-1, 2, (-.25, -.25, 1.25, 1.25), (-.25, -.25, 1.25, 1.25), (.125, .875))
    collar = horizontal_ring(-.0625, .25, (-.4375, -.4375, 1.4375, 1.4375),
                             (-.25, -.25, 1.25, 1.25), (.125, .875))
    slope = horizontal_ring(-.0625, .1875, (-.4375, -.4375, 1.4375, 1.4375),
                            (-.3125, -.3125, 1.3125, 1.3125), (.125, .875))
    # The north profile follows the roof's high-north plane; rotate about .5/.5.
    for solid in slope:
        for level in ("bottom", "top"):
            for point in solid[level]:
                point[1] += 1.0625 - point[2]
    return {
        "schema": 1, "geometry_contract": 3, "units": "blocks", "collision_grid": GRID,
        "shaft_anchor": [0, 4, 1], "oven_content": [0, 2, 1], "oven_access": [0, 2, 0],
        "oven_upper_clear": [-.5, 2, 0, 1.5, 3, 2],
        "oven_lower_clear_except_grille": [-.5, .375, 0, 1.5, 1.875, 2.5],
        "fireplace_hearth": [-1, 0, -.5, 2, .25, 0],
        "shaft_outer": [-.25, 0, -.25, 1.25, 1, 1.25],
        "shaft_inner": [.125, 0, .125, .875, 1, .875],
        "smoke_origin": [.5, 1.02, .5],
        "arch": {"voussoirs": 9, "spring": 3, "inner_half_width": 1, "inner_rise": .65,
                 "outer_half_width": 1.5, "outer_rise": .9, "tunnel_depth": 2.5},
        "slope_north_top_plane": "y=1.25-z; high north; provisional native roof join review required",
        "materials": {"runtime_resolution": 128, "derived_directory": "content/appliances/corrective/materials/derived/candidates"},
        "low_roof": {"profile_anchor": [0, 4, 1], "top_continuation_y": 6,
                     "policy": "Unite complete body and translated profile before surface extraction and cell clipping."},
        "body": {"fireplace": fireplace, "oven": oven}, "shaft": shaft, "outlet": shaft,
        "flat": base + collar, "slope_north": base + slope,
    }


def normal_of(vertices):
    for i in range(1, len(vertices) - 1):
        normal = np.cross(vertices[i] - vertices[0], vertices[i + 1] - vertices[0])
        length = np.linalg.norm(normal)
        if length > EPS:
            return normal / length
    return None


def solid_geometry(source):
    material = source["texture"]
    aliases = source.get("face_textures", {})
    if source["type"] == "box":
        x0, y0, z0 = source["from"]
        x1, y1, z1 = source["to"]
        source = {**source, "type": "prism", "polygon_xy": [[x0, y0], [x1, y0], [x1, y1], [x0, y1]], "z": [z0, z1]}
    if source["type"] == "prism":
        polygon = []
        for point in source["polygon_xy"]:
            if not polygon or np.linalg.norm(np.array(point) - polygon[-1]) > EPS:
                polygon.append(point)
        if np.linalg.norm(np.array(polygon[0]) - polygon[-1]) < EPS:
            polygon.pop()
        z0, z1 = source["z"]
        bottom = [[x, y, z0] for x, y in polygon]
        top = [[x, y, z1] for x, y in polygon]
        faces = [(list(reversed(bottom)), "north"), (top, "south")]
        for i in range(len(polygon)):
            j = (i + 1) % len(polygon)
            direction = ("down", "east", "up", "west")[i] if len(polygon) == 4 and source.get("from") else f"side_{i}"
            faces.append(([bottom[i], bottom[j], top[j], top[i]], direction))
    else:
        bottom, top = source["bottom"], source["top"]
        faces = [(bottom, "down"), (top, "up")]
        for i, direction in enumerate(("north", "east", "south", "west")):
            j = (i + 1) % 4
            faces.append(([bottom[i], bottom[j], top[j], top[i]], direction))
    center = np.mean(np.array([point for face, _ in faces for point in face], dtype=float), axis=0)
    result, planes = [], []
    for points, alias in faces:
        vertices = np.array(points, dtype=float)
        normal = normal_of(vertices)
        assert normal is not None
        if np.dot(normal, np.mean(vertices, axis=0) - center) < 0:
            vertices = vertices[::-1]
            normal = -normal
        distance = float(np.dot(normal, vertices[0]))
        assert np.max(np.abs(vertices @ normal - distance)) < 1e-6, "Nonplanar source face"
        result.append({"vertices": vertices, "normal": normal, "texture": aliases.get(alias, material)})
        planes.append((normal, distance))
    all_points = np.array([p for face in result for p in face["vertices"]])
    return {"faces": result, "planes": planes, "lower": all_points.min(axis=0), "upper": all_points.max(axis=0)}


def clip_polygon(vertices, normal, distance, keep_inside=True):
    if len(vertices) < 3:
        return np.empty((0, 3))
    signed = vertices @ normal - distance
    if not keep_inside:
        signed = -signed
    result = []
    for i, point in enumerate(vertices):
        previous = vertices[i - 1]
        d0, d1 = signed[i - 1], signed[i]
        inside0, inside1 = d0 <= EPS, d1 <= EPS
        if inside0 != inside1:
            result.append(previous + (point - previous) * (d0 / (d0 - d1)))
        if inside1:
            result.append(point)
    cleaned = []
    for point in result:
        if not cleaned or np.linalg.norm(point - cleaned[-1]) > EPS:
            cleaned.append(point)
    if len(cleaned) > 1 and np.linalg.norm(cleaned[0] - cleaned[-1]) < EPS:
        cleaned.pop()
    return np.array(cleaned) if len(cleaned) >= 3 else np.empty((0, 3))


def subtract_solid(vertices, normal, solid, keep_coplanar):
    for plane_normal, distance in solid["planes"]:
        signed = vertices @ plane_normal - distance
        if signed.min() >= -EPS and signed.max() > EPS:
            return [vertices]
        if keep_coplanar and np.dot(plane_normal, normal) > .999999 and np.max(np.abs(vertices @ plane_normal - distance)) < EPS:
            # Earlier solids own coincident exposed surfaces. Later solids
            # subtract that shared region, avoiding coplanar overlay quads.
            return [vertices]
    remaining = vertices
    outside = []
    for plane_normal, distance in solid["planes"]:
        signed = remaining @ plane_normal - distance
        if signed.max() <= EPS:
            continue
        if signed.min() >= -EPS:
            outside.append(remaining)
            break
        fragment = clip_polygon(remaining, plane_normal, distance, False)
        if len(fragment) >= 3:
            outside.append(fragment)
        remaining = clip_polygon(remaining, plane_normal, distance)
        if len(remaining) < 3:
            break
    return outside


def exposed_faces(solids, omit_horizontal=()):
    result = []
    seen = set()
    for index, solid in enumerate(solids):
        for face in solid["faces"]:
            vertices, normal = face["vertices"], face["normal"]
            if abs(normal[1]) > .9999 and any(np.max(np.abs(vertices[:, 1] - y)) < EPS for y in omit_horizontal):
                continue
            polygons = [vertices]
            for other_index, other in enumerate(solids):
                if other_index == index:
                    continue
                if np.any(vertices.max(axis=0) < other["lower"] - EPS) or np.any(vertices.min(axis=0) > other["upper"] + EPS):
                    continue
                polygons = [part for polygon in polygons for part in subtract_solid(polygon, normal, other, other_index > index)]
                if not polygons:
                    break
            for polygon in polygons:
                if normal_of(polygon) is None:
                    continue
                key = tuple(sorted(tuple(np.round(point, 7)) for point in polygon))
                if key not in seen:
                    seen.add(key)
                    result.append({**face, "vertices": polygon})
    return result


def collision_cells(solids):
    """Conservative 1/16-block convex raster; exact for all aligned box solids."""
    cells = defaultdict(lambda: np.zeros((GRID, GRID, GRID), dtype=bool))
    for solid in solids:
        low = np.floor(solid["lower"] * GRID + EPS).astype(int)
        high = np.ceil(solid["upper"] * GRID - EPS).astype(int)
        grid = np.array(list(itertools.product(*(range(low[i], high[i]) for i in range(3)))), dtype=int)
        if not len(grid):
            continue
        centers = (grid + .5) / GRID
        selected = np.ones(len(grid), dtype=bool)
        for normal, distance in solid["planes"]:
            # The support radius of a voxel against this plane supplies the
            # conservative bound; no source surface is left without collision.
            radius = np.abs(normal).sum() / (2 * GRID)
            selected &= centers @ normal <= distance + radius - EPS
        for voxel in grid[selected]:
            cell = tuple((voxel // GRID).tolist())
            local = tuple((voxel % GRID).tolist())
            cells[cell][local] = True
    return cells


def merged_boxes(occupied):
    grid = occupied.copy()
    boxes = []
    for x, y, z in itertools.product(range(GRID), repeat=3):
        if not grid[x, y, z]:
            continue
        x1 = x + 1
        while x1 < GRID and grid[x1, y, z]:
            x1 += 1
        z1 = z + 1
        while z1 < GRID and grid[x:x1, y, z1].all():
            z1 += 1
        y1 = y + 1
        while y1 < GRID and grid[x:x1, y1, z:z1].all():
            y1 += 1
        grid[x:x1, y:y1, z:z1] = False
        boxes.append([v / GRID for v in (x, y, z, x1, y1, z1)])
    return boxes


def piece_name(prefix, cell):
    return prefix + "_" + "_".join(str(v).replace("-", "n") for v in cell)


def split_library(source_solids, prefix, pieces, omit_horizontal=()):
    solids = [solid_geometry(source) for source in source_solids]
    visible = exposed_faces(solids, omit_horizontal)
    collision = collision_cells(solids)
    split = defaultdict(list)
    for face in visible:
        vertices = face["vertices"]
        low = np.floor(vertices.min(axis=0) + EPS).astype(int)
        high = np.floor(vertices.max(axis=0) - EPS).astype(int)
        for axis in range(3):
            if low[axis] > high[axis]:
                # Place an exact cell-boundary surface on the solid's own side.
                axis_value = vertices[0, axis] - face["normal"][axis] * 1e-6
                low[axis] = high[axis] = math.floor(axis_value)
        for cell in itertools.product(*(range(low[i], high[i] + 1) for i in range(3))):
            if cell not in collision:
                continue
            polygon = vertices.copy()
            for axis in range(3):
                normal = np.zeros(3)
                normal[axis] = 1
                polygon = clip_polygon(polygon, normal, cell[axis] + 1)
                polygon = clip_polygon(polygon, -normal, -cell[axis])
            if len(polygon) < 3 or normal_of(polygon) is None:
                continue
            local = np.clip(polygon - np.array(cell), 0, 1)
            projection = int(np.argmax(np.abs(face["normal"])))
            coords = []
            for x, y, z in local:
                u, v = ((z, 1 - y) if projection == 0 else (x, z) if projection == 1 else (x, 1 - y))
                coords.append([round(float(n), 7) for n in (x, y, z, u * 16, v * 16)])
            if len(coords) == 4:
                quads = [coords]
            else:
                quads = [[coords[0], coords[i], coords[i + 1], coords[i + 1]] for i in range(1, len(coords) - 1)]
            for quad in quads:
                split[cell].append({"texture": face["texture"], "vertices": quad, "shade": True})
    entries = []
    for cell, occupied in sorted(collision.items()):
        name = piece_name(prefix, cell)
        pieces[name] = {"boxes": merged_boxes(occupied), "faces": split[cell]}
        entries.append({"offset": list(cell), "piece": name})
    return entries


def rotate_solids(solids, turns):
    result = []
    for source in solids:
        solid = solid_geometry(source)
        # Serialize arbitrary rotated solids as lofts: profile source is all lofts.
        levels = []
        for key in ("bottom", "top"):
            points = []
            for x, y, z in source[key]:
                for _ in range(turns):
                    x, z = 1 - z, x
                points.append([x, y, z])
            levels.append(points)
        result.append(loft(*levels, source["texture"], **source.get("face_textures", {})))
    return result


def translate_solids(solids, offset):
    result = []
    for solid in solids:
        copy = json.loads(json.dumps(solid))
        if copy["type"] == "box":
            for key in ("from", "to"):
                copy[key] = [value + offset[i] for i, value in enumerate(copy[key])]
        elif copy["type"] == "prism":
            copy["polygon_xy"] = [[x + offset[0], y + offset[1]] for x, y in copy["polygon_xy"]]
            copy["z"] = [z + offset[2] for z in copy["z"]]
        else:
            for key in ("bottom", "top"):
                copy[key] = [[value + offset[i] for i, value in enumerate(point)] for point in copy[key]]
        result.append(copy)
    return result


def texture_bytes(image):
    stream = io.BytesIO()
    image.save(stream, format="PNG", optimize=False)
    return stream.getvalue()


def build(source):
    pieces = {}
    library = {"schema": 1, "geometry_contract": 3, "units": "blocks", "pieces": pieces, "body": {}}
    for kind, solids in source["body"].items():
        library["body"][kind] = split_library(solids, kind, pieces)
    library["shaft"] = split_library(source["shaft"], "shaft", pieces, (0, 1))
    library["outlet"] = split_library(source["outlet"], "outlet", pieces, (0,))
    library["flat"] = split_library(source["flat"], "flat", pieces, (-1, 2))
    library["slope"] = {}
    for turns, facing in enumerate(("north", "east", "south", "west")):
        solids = rotate_solids(source["slope_north"], turns)
        library["slope"][facing] = split_library(solids, "slope_" + facing, pieces, (-1, 2))
    library["low_roof"] = {}
    for kind, body in source["body"].items():
        library["low_roof"][kind] = {}
        profiles = {"flat": source["flat"], **{facing: rotate_solids(source["slope_north"], turns)
                    for turns, facing in enumerate(("north", "east", "south", "west"))}}
        for facing, profile in profiles.items():
            joined = body + translate_solids(profile, source["low_roof"]["profile_anchor"])
            library["low_roof"][kind][facing] = split_library(joined, "low_" + kind + "_" + facing,
                                                             pieces, (source["low_roof"]["top_continuation_y"],))
    library["metadata"] = {key: source[key] for key in ("shaft_anchor", "oven_content", "oven_access", "oven_upper_clear", "oven_lower_clear_except_grille", "fireplace_hearth", "shaft_outer", "shaft_inner", "smoke_origin", "arch", "slope_north_top_plane")}
    library["metadata"]["source_sha256"] = sha((ROOT / SOURCE).read_bytes())
    output = {GEOMETRY: json_bytes(library)}
    material_hashes = {}
    for material, wall, floor in (("cobblestone", "fieldstone", "baking_stone"), ("sandstone", "sandstone", "baking_sandstone")):
        path = ROOT / source["materials"]["derived_directory"]
        resolution = source["materials"]["runtime_resolution"]
        stone_path = path / f"{wall}_{resolution}.png"
        floor_path = path / f"{floor}_{resolution}.png"
        stone = Image.open(stone_path).convert("RGBA")
        baking = Image.open(floor_path).convert("RGBA")
        inner = ImageEnhance.Color(ImageEnhance.Brightness(stone).enhance(.64)).enhance(.8)
        fire_floor = ImageEnhance.Color(ImageEnhance.Brightness(baking).enhance(.5)).enhance(.75)
        for name, image in (("stone", stone), ("inner", inner), ("baking_floor", baking), ("fire_floor", fire_floor)):
            output[TEXTURE + f"{material}_{name}.png"] = texture_bytes(image)
        aliases = {name: f"britannia_mod:block/appliance/corrective/{material}_{name}" for name in ("stone", "inner", "baking_floor", "fire_floor")}
        aliases.update({"mantel": "britannia_mod:block/appliance/log_bark", "iron": "britannia_mod:block/appliance/iron", "particle": aliases["stone"]})
        # Geometry4 uses these aliases; geometry3 keeps exactly its original pixels/UVs.
        aliases.update({"polish_"+name:value for name,value in list(aliases.items()) if name!="particle"})
        aliases["arch"]=aliases["baking_floor"]
        aliases["polish_arch"]=aliases["baking_floor"]
        polish_source = ROOT / "content/appliances/polish/geometry-v4.json"
        convention = json.loads(polish_source.read_text())["materials"]["coordinate_convention"] if polish_source.exists() else {}
        scale = convention.get(material+"_linear_scale", 2.5 if material=="sandstone" else 1.35)
        output[MODEL + material + "_fragment.json"] = json_bytes({"loader": "britannia_mod:appliance_fragment", "geometry": "britannia_mod:appliance/geometry_v3.json", "masonry_scale": scale, "ambientocclusion": False, "textures": aliases})
        output[ASSETS + f"blockstates/{material}_appliance_fragment.json"] = json_bytes({"variants": {"": {"model": "britannia_mod:block/appliance/corrective/" + material + "_fragment"}}})
        output[ASSETS + f"blockstates/{material}_appliance_baking_floor.json"] = json_bytes({"variants": {"": {"model": "britannia_mod:block/appliance/corrective/" + material + "_fragment"}}})
        for kind in ("fireplace", "oven"):
            variant = material + "_" + kind
            wrapper = "britannia_mod:block/appliance/corrective/" + variant + "_root"
            output[MODEL + variant + "_root.json"] = json_bytes({
                "loader": "britannia_mod:appliance_fragment",
                "geometry": "britannia_mod:appliance/geometry_v3.json",
                "masonry_scale": scale,
                "legacy": f"britannia_mod:block/appliance/{variant}/part_1",
                "ambientocclusion": False, "textures": aliases,
            })
            output[ASSETS + f"blockstates/{variant}.json"] = json_bytes({"multipart": [
                {"when": {"facing": facing}, "apply": {"model": wrapper, **({"y": turns * 90} if turns else {})}}
                for turns, facing in enumerate(("north", "east", "south", "west"))
            ]})
        material_hashes[material] = {"stone_candidate_sha256": sha(stone_path.read_bytes()), "baking_candidate_sha256": sha(floor_path.read_bytes())}
    return output, library, material_hashes


def coplanar_overlap_check(pieces):
    checked = 0
    for name, piece in pieces.items():
        groups = defaultdict(list)
        for face in piece["faces"]:
            vertices = np.array(face["vertices"], dtype=float)[:, :3]
            normal = normal_of(vertices)
            assert normal is not None, (name, "Degenerate surface")
            key = tuple(np.round(normal, 5)) + (round(float(normal @ vertices[0]), 5),)
            groups[key].append((vertices, normal))
        for faces in groups.values():
            for index, (vertices, normal) in enumerate(faces):
                for other, _ in faces[:index]:
                    checked += 1
                    intersection = vertices.copy()
                    for edge, point in enumerate(other):
                        edge_normal = np.cross(other[(edge + 1) % len(other)] - point, normal)
                        if np.linalg.norm(edge_normal) < EPS:
                            continue
                        intersection = clip_polygon(intersection, edge_normal, float(edge_normal @ point))
                        if len(intersection) < 3:
                            break
                    if len(intersection) >= 3:
                        area = abs(sum(float(normal @ np.cross(point, intersection[(i + 1) % len(intersection)]))
                                       for i, point in enumerate(intersection))) * .5
                        assert area < 1e-6, (name, "Coplanar overlay surface", area)
    return checked


def verify_geometry(library):
    face_count = 0
    for name, piece in library["pieces"].items():
        assert piece["boxes"], (name, "Empty physical piece")
        for bounds in piece["boxes"]:
            assert all(0 <= value <= 1 for value in bounds), (name, bounds)
            assert all(bounds[i] < bounds[i + 3] for i in range(3)), (name, bounds)
        for face in piece["faces"]:
            face_count += 1
            assert len(face["vertices"]) == 4
            assert face["texture"] in {"stone", "inner", "baking_floor", "fire_floor", "mantel", "iron", "arch"}
            for vertex in face["vertices"]:
                assert all(0 <= value <= 1 for value in vertex[:3]), (name, vertex)
                assert all(0 <= value <= 16 for value in vertex[3:]), (name, vertex)
    oven_cells = {tuple(entry["offset"]) for entry in library["body"]["oven"]}
    assert (0, 2, 0) not in oven_cells and (0, 2, 1) not in oven_cells
    clear = library["metadata"]["oven_upper_clear"]
    for entry in library["body"]["oven"]:
        offset = entry["offset"]
        for bounds in library["pieces"][entry["piece"]]["boxes"]:
            overlap = [min(bounds[i + 3] + offset[i], clear[i + 3]) - max(bounds[i] + offset[i], clear[i]) for i in range(3)]
            assert not all(length > EPS for length in overlap), (entry, bounds, "Upper cavity blocked")
    for section in ("shaft", "outlet"):
        for entry in library[section]:
            for bounds in library["pieces"][entry["piece"]]["boxes"]:
                world = [bounds[i % 3] + entry["offset"][i % 3] if i < 3 else bounds[i] + entry["offset"][i % 3] for i in range(6)]
                throat = [.125, 0, .125, .875, 1, .875]
                assert not all(min(world[i + 3], throat[i + 3]) - max(world[i], throat[i]) > EPS for i in range(3)), (section, world)
    for kind, profiles in library["low_roof"].items():
        for profile, entries in profiles.items():
            cells = {tuple(entry["offset"]) for entry in entries}
            assert (0, 0, 0) in cells, (kind, profile, "Missing root piece")
            assert all(0 <= cell[1] <= 5 for cell in cells), (kind, profile, "Low profile bounds")
            if kind == "oven":
                assert (0, 2, 0) not in cells and (0, 2, 1) not in cells
                for entry in entries:
                    offset = entry["offset"]
                    for bounds in library["pieces"][entry["piece"]]["boxes"]:
                        overlap = [min(bounds[i + 3] + offset[i], clear[i + 3]) - max(bounds[i] + offset[i], clear[i]) for i in range(3)]
                        assert not all(length > EPS for length in overlap), (kind, profile, "Low profile blocks cooking volume")
    return {"pieces": len(library["pieces"]), "body_cells": {kind: len(entries) for kind, entries in library["body"].items()},
            "visible_quads": face_count,
            "coplanar_pairs_checked_without_positive_area_overlap": coplanar_overlap_check(library["pieces"]),
            "shaft_cells": len(library["shaft"]), "profile_cells": {"flat": len(library["flat"]), **{facing: len(entries) for facing, entries in library["slope"].items()}},
            "oven_upper_clear_width": 2, "oven_lower_clear_width_except_real_grille": 2,
            "low_roof_cells": {kind: {profile: len(entries) for profile, entries in profiles.items()} for kind, profiles in library["low_roof"].items()},
            "native_acceptance": "Not performed. Requires representative mapped slice, roof-join and boundary review."}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify", action="store_true")
    args = parser.parse_args()
    source_path = ROOT / SOURCE
    if not source_path.exists():
        if args.verify:
            raise SystemExit("Missing corrective source geometry")
        source_path.parent.mkdir(parents=True, exist_ok=True)
        source_path.write_bytes(json_bytes(default_source()))
    source = json.loads(source_path.read_text(encoding="utf-8"))
    output, library, materials = build(source)
    report = verify_geometry(library)
    report["source_sha256"] = sha(source_path.read_bytes())
    report["generator_sha256"] = sha(Path(__file__).read_bytes())
    report["material_sources"] = materials
    report["output_sha256"] = {path: sha(data) for path, data in sorted(output.items())}
    output["content/appliances/corrective/generated-manifest.json"] = json_bytes(report["output_sha256"])
    output["content/appliances/corrective/validation.json"] = json_bytes(report)
    if args.verify:
        parent = ROOT / "build/appliance-corrective-verification"
        parent.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(prefix="generated-", dir=parent) as directory:
            temporary = Path(directory)
            different = []
            for path, data in output.items():
                target = temporary / path
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(data)
                current = ROOT / path
                if not current.is_file() or current.read_bytes() != data:
                    different.append(path)
            report["different_files"] = different
            print(json.dumps(report, indent=2))
            raise SystemExit(bool(different))
    for path, data in output.items():
        target = ROOT / path
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_bytes(data)
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()
