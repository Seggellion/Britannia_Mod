"""Adapt the preserved supplied projects into a GeckoLib Blockbench working copy.

Only content/grain_mill/grain_mill.bbmodel is written. Native exporter output and
in-game model/animation acceptance are separate gates; this does not certify them.
"""
from pathlib import Path
import copy
import hashlib
import json
import uuid

ROOT = Path(__file__).resolve().parents[1]
CONTENT = ROOT / "content/grain_mill"
SOURCE = CONTENT / "source"
SCALE = .81
# GeoBlockRenderer's block-centre translation supplies another 8 model units in X/Z.
# Final local centre: X=16, Z=24; safety clearance above and below the moving envelope.
OFFSET = (8, 1.2, 25.13275)


def identity(name):
    return str(uuid.uuid5(uuid.NAMESPACE_URL, "britannia_mod:grain_mill/" + name))


def point(value):
    return [round(component * SCALE + shift, 7) for component, shift in zip(value, OFFSET)]


def read(name):
    return json.loads((SOURCE / name).read_text(encoding="utf-8"))


def transform_group(group):
    if isinstance(group, str): return
    group["origin"] = point(group.get("origin", [0, 0, 0]))
    for child in group.get("children", []): transform_group(child)


def prepare():
    manifest = json.loads((CONTENT / "source-manifest.json").read_text(encoding="utf-8"))
    for name, expected in manifest.items():
        actual = hashlib.sha256((SOURCE / name).read_bytes()).hexdigest()
        if actual != expected["sha256"]: raise ValueError("Preserved source changed: " + name)
    model = read("flour_mill.geo - Converted_1.bbmodel")
    model["meta"]["model_format"] = "geckolib_model"
    model["name"] = model["geo_name"] = "grain_mill"
    model["geckolib_modid"] = "britannia_mod"
    model["geckolib_model_type"] = "Block"
    for stage, name in enumerate(["Grain 25.bbmodel", "Grain 50.bbmodel", "Grain 75.bbmodel", "Grain Full.bbmodel"], 1):
        plane = read(name)["elements"][0]
        plane["uuid"] = identity(f"fill_{stage}/surface")
        plane["name"] = f"fill_{stage}_surface"
        model["elements"].append(plane)
        model["outliner"].append({"name": f"fill_{stage}", "uuid": identity(f"fill_{stage}"),
            "origin": [0, 0, 0], "export": True, "visibility": False, "children": [plane["uuid"]]})
    # Sample the supplied timber region; preserve the original 64x64 atlas unchanged.
    faces = {side: {"uv": [0, 0, 2, 8], "texture": 0} for side in ["north", "east", "south", "west", "up", "down"]}
    children = []
    for name, start, end in [("base", [10.25, 34.4, -15.8], [13.5, 36.4, -13.8]),
                              ("handle", [12.1, 35.4, -15.3], [13.1, 42.4, -14.3])]:
        cube = {"name": "oak_mode_lever_" + name, "uuid": identity("lever/" + name),
            "from": start, "to": end, "origin": [12.6, 35.4, -14.8], "autouv": 0,
            "box_uv": False, "export": True, "faces": copy.deepcopy(faces)}
        model["elements"].append(cube)
        if name == "base":
            model["outliner"].append({"name": "mode_mount", "uuid": identity("mode_mount"),
                "origin": [12.6, 35.4, -14.8], "export": True, "children": [cube["uuid"]]})
        else: children.append(cube["uuid"])
    model["outliner"].append({"name": "mode_lever", "uuid": identity("mode_lever"),
        "origin": [12.6, 35.4, -14.8], "export": True, "children": children})
    for cube in model["elements"]:
        for field in ["from", "to", "origin"]:
            if field in cube: cube[field] = point(cube[field])
        if "inflate" in cube: cube["inflate"] *= SCALE
    for group in model["outliner"]: transform_group(group)
    for animation in model.get("animations", []):
        ratio = 5 / animation["length"]
        animation["name"] = "animation.grain_mill.work"
        animation["length"] = 5
        animation["loop"] = "loop"
        for animator in animation.get("animators", {}).values():
            for key in animator.get("keyframes", []):
                key["time"] = round(key["time"] * ratio, 7)
                if key.get("channel") == "position":
                    for data in key.get("data_points", []):
                        for axis in ["x", "y", "z"]: data[axis] = str(round(float(data.get(axis, 0)) * SCALE, 7))
    (CONTENT / "grain_mill.bbmodel").write_text(json.dumps(model, indent=2)+"\n", encoding="utf-8")
    print("Prepared 86 supplied cubes, four supplied fill surfaces, and two oak lever cubes; 5-second source-derived loop.")


if __name__ == "__main__": prepare()
