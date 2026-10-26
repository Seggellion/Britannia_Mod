"""Convert preserved image_gen sources into isolated material comparison candidates.

This does not modify runtime textures or the production asset generator. A periodic
plus smooth decomposition removes the source's large edge discontinuity before
native resolution sampling. It is seam preparation of generated art, not a
replacement for reference-guided generation or native visual acceptance.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import tempfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw


ROOT = Path(__file__).resolve().parents[2]
MATERIALS = ROOT / "content/appliances/corrective/materials"
IDS = ("fieldstone", "sandstone", "baking_stone", "baking_sandstone")


def digest(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def periodic_albedo(image: Image.Image) -> Image.Image:
    """Remove the smooth boundary component while retaining local generated grain."""
    pixels = np.asarray(image.convert("RGB"), dtype=np.float64)
    height, width, _ = pixels.shape
    boundary = np.zeros_like(pixels)
    boundary[0] = pixels[-1] - pixels[0]
    boundary[-1] = pixels[0] - pixels[-1]
    boundary[:, 0] += pixels[:, -1] - pixels[:, 0]
    boundary[:, -1] += pixels[:, 0] - pixels[:, -1]
    denominator = (
        2 * np.cos(2 * np.pi * np.arange(height) / height)[:, None]
        + 2 * np.cos(2 * np.pi * np.arange(width) / width)[None, :]
        - 4
    )
    denominator[0, 0] = 1
    smooth_spectrum = np.fft.fft2(boundary, axes=(0, 1)) / denominator[:, :, None]
    smooth_spectrum[0, 0] = 0
    smooth = np.fft.ifft2(smooth_spectrum, axes=(0, 1)).real
    result = np.clip(np.rint(pixels - smooth), 0, 255).astype(np.uint8)
    return Image.fromarray(result).convert("RGBA")


def tile(image: Image.Image, count: int) -> Image.Image:
    result = Image.new("RGBA", (image.width * count, image.height * count))
    for y in range(count):
        for x in range(count):
            result.paste(image, (x * image.width, y * image.height))
    return result


def edge_metrics(image: Image.Image) -> dict:
    pixels = np.asarray(image.convert("RGB"), dtype=np.float64)
    return {
        "edge_wrap_mean_rgb_difference_x": float(np.abs(pixels[:, -1] - pixels[:, 0]).mean()),
        "edge_wrap_mean_rgb_difference_y": float(np.abs(pixels[-1] - pixels[0]).mean()),
        "mean_adjacent_rgb_difference_x": float(np.abs(pixels[:, 1:] - pixels[:, :-1]).mean()),
        "mean_adjacent_rgb_difference_y": float(np.abs(pixels[1:] - pixels[:-1]).mean()),
    }


def write_json(path: Path, value: object) -> None:
    path.write_text(json.dumps(value, indent=2) + "\n", encoding="utf-8")


def build(destination: Path) -> None:
    candidates = destination / "candidates"
    previews = destination / "previews"
    candidates.mkdir(parents=True, exist_ok=True)
    previews.mkdir(parents=True, exist_ok=True)
    authoring = json.loads((MATERIALS / "authoring.json").read_text(encoding="utf-8"))
    inputs = []
    for item in authoring["input_roles"]:
        path = ROOT / item.get("archived_path", item["path"])
        with Image.open(path) as source:
            inputs.append({**item, "sha256": digest(path), "size": list(source.size), "mode": source.mode})
    records = []
    for name in IDS:
        source_path = MATERIALS / "source" / f"{name}.png"
        source = Image.open(source_path).convert("RGBA")
        if source.width != source.height:
            raise ValueError(f"Expected square generated source: {source_path}")
        prepared = periodic_albedo(source)
        repeat = 2 if name == "sandstone" else 1
        row_images = []
        for size in (64, 128):
            raw = source.resize((size, size), Image.Resampling.LANCZOS)
            # Repeat sandstone twice in each axis to correct the generated block scale.
            unit = prepared.resize((size // repeat, size // repeat), Image.Resampling.LANCZOS)
            # Lanczos does not wrap its boundary samples; normalize that final seam too.
            unit = periodic_albedo(unit)
            image = tile(unit, repeat)
            output = candidates / f"{name}_{size}.png"
            image.save(output, optimize=False)
            raw.save(candidates / f"{name}_{size}_raw.png", optimize=False)
            records.append({
                "id": name,
                "size": size,
                "source_sha256": digest(source_path),
                "source_size": list(source.size),
                "prompt_sha256": digest(MATERIALS / "prompts" / f"{name}.txt"),
                "source_repeats_per_world_block_axis": repeat,
                "candidate": str(output.relative_to(destination)).replace("\\", "/"),
                "sha256": digest(output),
                "alpha_extrema": list(image.getchannel("A").getextrema()),
                "raw_edge_metrics": edge_metrics(raw),
                "prepared_edge_metrics": edge_metrics(image),
            })
            row_images.append((size, image))
        sheet = Image.new("RGB", (1056, 584), (32, 32, 32))
        draw = ImageDraw.Draw(sheet)
        draw.text((12, 8), f"{name}: raw generated source | prepared64 | prepared128 | prepared128 repeat2x2", fill="white")
        sheet.paste(source.resize((256, 256), Image.Resampling.LANCZOS), (8, 40))
        for index, (size, image) in enumerate(row_images):
            sheet.paste(image.resize((256, 256), Image.Resampling.NEAREST), (272 + index * 264, 40))
            draw.text((272 + index * 264, 306), f"{size}px per world block, {repeat} source repeats", fill="white")
        sheet.paste(tile(row_images[-1][1], 2), (800, 40))
        # A centered two by two repeat makes both wrap seams visible without labels on art.
        repeated = tile(row_images[-1][1], 2).resize((512, 512), Image.Resampling.NEAREST)
        repeated.save(previews / f"{name}_repeat.png", optimize=False)
        draw.text((12, 344), "Comparison only: not a mapped Minecraft render or visual acceptance.", fill="white")
        draw.text((12, 368), "Generated originals retained unchanged. Prepared = periodic seam correction + Lanczos sampling.", fill="white")
        draw.text((12, 392), "Sandstone uses 2 source repeats per block axis; others use 1. Native 64/128 selection remains pending.", fill="white")
        sheet.save(previews / f"{name}_comparison.png", optimize=False)
    write_json(destination / "conversion.json", {
        "schema": 1,
        "command": "python tools/appliances/prepare_corrective_materials.py",
        "inputs": inputs,
        "source_transformation": "Periodic plus smooth boundary decomposition at source resolution; clamp and round RGB; Lanczos resize; normalize sampling boundary again by the same decomposition; RGBA alpha 255. Sandstone repeats 2x2 within each block.",
        "qualification": "Source authoring and static comparison only. No runtime integration, tiling/physical-scale native pass or final resolution choice implied.",
        "assets": records,
    })
    outputs = []
    for path in sorted(destination.rglob("*")):
        if path.is_file() and path.name != "conversion-manifest.json":
            outputs.append({"path": path.relative_to(destination).as_posix(), "sha256": digest(path)})
    write_json(destination / "conversion-manifest.json", {"schema": 1, "outputs": outputs})


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--verify", action="store_true", help="Regenerate into a temporary folder and compare every derived byte.")
    args = parser.parse_args()
    if not args.verify:
        build(MATERIALS / "derived")
        print("Prepared 4 generated materials at 64/128px; runtime/native selection pending.")
        return
    temporary_parent = ROOT / "build"
    temporary_parent.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="appliance-material-verify-", dir=temporary_parent) as directory:
        temporary = Path(directory)
        build(temporary)
        expected = MATERIALS / "derived"
        differences = [path.relative_to(temporary).as_posix() for path in temporary.rglob("*")
                       if path.is_file() and (not (expected / path.relative_to(temporary)).is_file()
                       or digest(path) != digest(expected / path.relative_to(temporary)))]
        actual = {path.relative_to(expected).as_posix() for path in expected.rglob("*") if path.is_file()}
        produced = {path.relative_to(temporary).as_posix() for path in temporary.rglob("*") if path.is_file()}
        differences.extend(sorted(actual - produced))
        print(json.dumps({"different_files": sorted(set(differences)), "compared_files": len(produced)}))
        if differences:
            raise SystemExit(1)


if __name__ == "__main__":
    main()
