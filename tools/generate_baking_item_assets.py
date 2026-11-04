"""Reproducible original 32px baking inventory sprites; no source artwork is overwritten."""
from pathlib import Path
import json
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/britannia_mod"
TEXTURES = ASSETS / "textures/item/baking"
MODELS = ASSETS / "models/item"
GRAINS = {
    "barley": (177, 132, 62), "oats": (212, 190, 132), "rye": (136, 126, 70),
    "corn": (235, 178, 48), "wheat": (205, 161, 72), "britannia_wheat": (191, 142, 73),
}
FLOURS = {"wheat": "flour", "oats": "oat_flour", "rye": "rye_flour",
          "barley": "barley_flour", "corn": "corn_flour", "britannia_wheat": "britannia_wheat_flour"}


def sprite():
    image = Image.new("RGBA", (32, 32)); return image, ImageDraw.Draw(image)


def save(name, image):
    TEXTURES.mkdir(parents=True, exist_ok=True)
    image.save(TEXTURES / f"{name}.png")
    (MODELS / f"{name}.json").write_text(json.dumps({"parent": "minecraft:item/generated",
        "textures": {"layer0": f"britannia_mod:item/baking/{name}"}}, indent=2)+"\n", encoding="utf-8")


def bag(name, label, cracked=False):
    image, d = sprite()
    d.polygon([(11,3),(21,3),(23,6),(20,10),(25,14),(28,25),(26,29),(6,29),(4,25),(7,14),(12,10),(9,6)], fill="#5b3d24")
    d.polygon([(11,5),(21,5),(19,10),(24,15),(26,25),(24,27),(8,27),(6,24),(9,15),(14,10)], fill="#bca579")
    d.polygon([(11,13),(14,10),(18,11),(22,15),(24,25),(9,25)], fill="#d2bd91")
    d.line([(12,10),(20,10)], fill="#72502e", width=2)
    d.line([(10,15),(8,23),(9,26)], fill="#ede0bc")
    for y in range(16,26,3): d.point((24,y), fill="#79613e")
    d.rectangle((12,16,21,23), fill="#f2e4c6")
    if cracked:
        for x,y in [(14,18),(18,18),(16,21),(20,21)]: d.line((x,y,x+1,y),fill=label,width=2)
    else:
        d.line((17,17,17,22),fill=label)
        for y in [18,20]: d.line((14,y-1,17,y),fill=label,width=2); d.line((17,y,20,y-1),fill=label,width=2)
    if "britannia" in name: d.point((20,22), fill="#99473e")
    save(name,image)


def bowl(name, filling, kernels=False):
    image,d = sprite()
    d.polygon([(3,16),(7,26),(12,29),(22,29),(27,25),(30,16)], fill="#4c2c1c")
    d.polygon([(5,17),(9,25),(14,27),(23,26),(27,20),(28,17)], fill="#93623b")
    d.line((9,21,11,25,16,26),fill="#bb8751",width=2)
    d.ellipse((3,10,30,21),fill="#5e3822")
    d.ellipse((5,11,28,19),fill="#bf8b55")
    d.ellipse((7,12,26,18),fill=filling)
    if kernels:
        for x,y in [(10,14),(15,13),(20,15),(14,16),(23,14)]: d.line((x,y,x+2,y),fill="#dfbd6d")
    else:
        d.line((10,14,14,13,20,14),fill="#fff1d7",width=2)
    save(name,image)


def generate():
    for grain,color in GRAINS.items():
        bag(FLOURS[grain],color)
        bag(f"cracked_{grain}_bag",color,True)
    bag("grist_bag",(126,95,57),True)
    bowl("flour_bowl","#e1cda7")
    bowl("soaking_barley_bowl","#655d43",True)
    image,d=sprite()
    d.ellipse((3,11,29,28),fill="#9e825c")
    d.ellipse((4,8,28,25),fill="#dcc9a0")
    d.ellipse((7,8,24,19),fill="#f0dfb8")
    for x in [11,17,23]: d.line((x,12,x-3,16),fill="#b09b76",width=2)
    save("dough",image)
    image,d=sprite()
    for x,y in [(10,13),(18,8),(23,18),(15,23),(7,22),(19,16)]:
        d.ellipse((x-3,y-2,x+3,y+4),fill="#674323")
        d.ellipse((x-2,y-2,x+2,y+2),fill="#c5984d")
        d.line((x,y-1,x,y+2),fill="#ebca79")
        d.line((x-1,y+3,x-3,y+5),fill="#ac9d61")
    save("malted_barley",image)


if __name__ == "__main__": generate()
