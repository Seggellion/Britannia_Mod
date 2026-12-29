"""Author missing Patch 19 inventory sprites and merchant emblems at native scale.

Run only for the curated ID list below. Existing artworks are never inputs to
the drawing functions. The labelled bottles reference the original label sheets.
"""
from pathlib import Path
from math import hypot, cos, sin, atan2, exp
import json
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
ASSET = ROOT / "src/main/resources/assets/britannia_mod"
ITEM = ASSET / "textures/item"
BLOCK = ASSET / "textures/block"

# Single-pixel highlights and a warm lower edge, as in the 16px pantry sprites.
BREAD = {"#": "#674323", "b": "#80512b", "c": "#ad7438", "g": "#d09850",
         "h": "#edc27e", "s": "#f6d99f", "o": "#bd8b53", "r": "#906034"}
ROAST = {"#": "#50271d", "b": "#763824", "c": "#a35327", "g": "#c07232",
         "h": "#df9952", "s": "#f3cd82", "w": "#f6e1b0", "d": "#b99b74",
         "r": "#8f3926", "m": "#b74e31", "p": "#e38d61"}
RAW = {"#": "#74392e", "b": "#914039", "c": "#bd6253", "g": "#d98470",
       "h": "#f1ad89", "s": "#fbd4aa", "w": "#ffebc8", "d": "#c59776",
       "r": "#a34541", "m": "#cc736c", "p": "#ec9985"}


def sprite(name, palette, rows):
    canvas = Image.new("RGBA", (16, 16))
    assert len(rows) <= 16 and max(map(len, rows)) <= 16
    left = (16 - max(map(len, rows))) // 2
    top = (16 - len(rows) + 1) // 2
    for y, row in enumerate(rows):
        for x, value in enumerate(row):
            if value != ".":
                canvas.putpixel((left + x, top + y), tuple(bytes.fromhex(palette[value][1:])) + (255,))
    canvas.save(ITEM / f"{name}.png")


def bread():
    sprite("barley_bread", BREAD, [
        "...#######..",
        "..#hhgghhg#.",
        ".#hgcgghgog#",
        "#gcggoggogc#",
        "#ccocgcgccc#",
        ".#bbbcbbbb#.",
        "..########..",
    ])
    sprite("oat_bread", BREAD, [
        "...######...",
        "..#hshhhg#..",
        ".#hgshghsh#.",
        "#hhgghgghhg#",
        "#gcghcgghgc#",
        "#ccggggccob#",
        ".#bbbbbbbb#.",
        "..########..",
    ])
    sprite("rye_bread", BREAD, [
        "....######..",
        "..##ggccoc#.",
        ".#ghcbbgccb#",
        "#gcbbccbcbb#",
        "#cbbcbbrbbb#",
        ".#bbrbbbb##.",
        "..#######...",
    ])
    sprite("sorghum_bread", BREAD, [
        "...####...",
        "..#gghg#..",
        ".#hgrcgc#.",
        "#gogcgocb#",
        "#gcgogcgc#",
        ".#ccgrcc#.",
        "..#bbbb#..",
        "...####...",
    ])
    sprite("quinoa_bread", BREAD, [
        "...######...",
        ".##hogghg#..",
        "#ghcghogcg#.",
        "#gcghcggchc#",
        "#ogggcogggc#",
        ".#cgcoccbb#.",
        "..########..",
    ])
    sprite("rice_bread", BREAD, [
        "...########.",
        "..#hssshhhh#",
        ".#hshhshhgg#",
        "#hhghhghggc#",
        "#hgghggggcc#",
        "#gggggggccb#",
        ".#ccccccbb#.",
        "..########..",
    ])


def poultry():
    # Whole dressed bird with paired drumsticks and folded wings.
    sprite("raw_turkey", RAW, [
        "..##......##..",
        ".#ww#....#ww#.",
        "..#d#....#d#..",
        "..#hg####gh#..",
        ".#hggshhhggh#.",
        "#ghghhhgggghg#",
        "#ggghhgggpghg#",
        "#cggghgggcggc#",
        ".#ccgggggccg#.",
        ".#bccgggcccb#.",
        "..#bbccccbb#..",
        "...########...",
    ])
    sprite("raw_turkey_leg", RAW, [
        ".....#####.",
        "....#hshgg#",
        "...#hhghgg#",
        "...#hgghgc#",
        "...#gggggc#",
        "..#gggpccb#",
        "..#cgcccb#.",
        "..#ccbb##..",
        ".#wd##.....",
        "#ww#.......",
        "#dw#.......",
        ".##........",
    ])
    sprite("raw_turkey_breast", RAW, [
        "....#####...",
        "..##ssshh#..",
        ".#sshhgggh#.",
        "#hsghgpgggh#",
        "#hgggpppggg#",
        "#ggggpgppgc#",
        "#cppgggggc#.",
        ".#ccgggcb#..",
        "..#bccb##...",
        "...####.....",
    ])
    sprite("cooked_bird", ROAST, [
        ".##........##.",
        "#ww#......#ww#",
        ".#d#......#d#.",
        "..#cc####cc#..",
        ".#ghgghhhhcg#.",
        "#cghhsggggcgc#",
        "#gchggghggcgc#",
        "#cggcgghgccbc#",
        ".#cbbccgccbb#.",
        "..#bcccccbb#..",
        "...#bbbbbb#...",
        "....######....",
    ])
    sprite("chicken_leg", ROAST, [
        "....####..",
        "...#hhgc#.",
        "..#hsggcb#",
        "..#ggchgc#",
        "..#gggccb#",
        "..#ccbbb#.",
        ".#d#b###..",
        "#ww##.....",
        "#dw#......",
        ".##.......",
    ])


def prepared_meat():
    sprite("ham", ROAST, [
        "....#####...",
        "..##hhggc#..",
        ".#ghhgggcc#.",
        "#hgghgwssg#.",
        "#gggwhpppg#.",
        "#cghhppmmp#.",
        ".#cbgpmprp#.",
        "..#bbgpmmp#.",
        "...#bbgggc#.",
        "....######..",
    ])
    sprite("cut_of_ribs", ROAST, [
        "...########..",
        "..#hgghghhc#.",
        ".#ghcggcggcb#",
        "#ggccgcccccb#",
        "#gcgbcbcbcb#.",
        ".#bcbbbcb##..",
        "..#w#d#d#d#..",
        "..#w#d#d#....",
        "..#d#d#......",
        "...#.........",
    ])
    sprite("leg_of_lamb", ROAST, [
        ".......####.",
        ".....##hhgc#",
        "....#hgghgc#",
        "...#hhgggcc#",
        "...#cgcggcb#",
        "..#ccgcccb#.",
        ".#dcbbcb##..",
        ".#wd####....",
        "#ww#........",
        "#dd#........",
        ".##.........",
    ])
    sprite("roast_pig", ROAST, [
        "....######....",
        "..##hhghgc#.#.",
        ".#hgghghggc#g#",
        "#chcggggccgch#",
        ".#gggcggcchcc#",
        "..#cgccbcgb#..",
        ".#bbccbbbbbb#.",
        ".#b#bb##bb#b#.",
        "..##..##..##..",
    ])
    sprite("slice_of_bacon", ROAST, [
        "..........###.",
        ".......###wwd#",
        "....###wddpmm#",
        "..##wwpmmpww#.",
        ".#wppmmwwwd#..",
        "#mmpwwdd###...",
        "#wwdp###......",
        ".####.........",
    ])
    sprite("sausage", ROAST, [
        ".........###.",
        "......###hgc#",
        "...###gghhcb#",
        "..#hhgggccb#.",
        ".#ghggccb##..",
        "#gghccb##....",
        "#cbcb##......",
        ".####........",
    ])


def powder():
    colors = {"#": "#164751", "d": "#14777b", "t": "#23a39e", "g": "#43c1af",
              "h": "#84dfcd", "s": "#d2f4e4"}
    sprite("turquoise_powder", colors, [
        "....h....",
        "...#gh...",
        "..#thg#..",
        ".#ghtgt#.",
        "#tgttdgt#",
        ".#dddtd#.",
        "..#####..",
    ])

def marker(kind):
    # Brass medallions share a rim and an upper-left light. Each emblem
    # is drawn independently at the scale of the existing merchant markers.
    size = 64
    canvas = Image.new("RGBA", (size, size))
    for y in range(size):
        for x in range(size):
            dx, dy = x - 31.5, y - 31.5
            r = hypot(dx, dy)
            if r > 31.8:
                continue
            highlight = 0.5 + 0.5 * cos(atan2(dy, dx) + 1.85)
            if r > 30.6:
                tone = 0.24 + 0.36 * highlight
            elif r > 28.5:
                tone = 0.36 + 0.56 * highlight
            elif r > 27.5:
                tone = 0.42 + 0.2 * highlight
            else:
                tone = 0.52 + 0.36 * exp(-((dx + 8) ** 2 + (dy + 12) ** 2) / 480)
                tone += 0.18 * exp(-((dx - 17) ** 2 + (dy - 15) ** 2) / 175)
                tone -= 0.14 * (r / 28) ** 2
            tone += 0.018 * sin(0.91 * x + 0.36 * y) * cos(1.4 * x - 0.9 * y)
            value = lambda v: max(0, min(255, round(v)))
            canvas.putpixel((x, y), (value(tone * 277 + 9), value(tone * 257 + 8),
                                     value(tone * 214 + 9), 255))
    d = ImageDraw.Draw(canvas)
    edge, shadow, fill, light, gleam = "#2d241b", "#181612", "#302c23", "#80735a", "#c2b18c"

    def log(x, y):
        d.polygon([(x,y),(x+29,y-5),(x+34,y-3),(x+35,y+4),(x+31,y+8),(x+3,y+13)], edge)
        d.polygon([(x+2,y+2),(x+29,y-3),(x+32,y-1),(x+33,y+4),(x+30,y+6),(x+4,y+11)], fill)
        d.line([(x+5,y+2),(x+29,y-2),(x+32,y-1)], light)
        d.line([(x+8,y+5),(x+29,y+1)], shadow, width=2)
        d.line([(x+11,y+7),(x+25,y+5)], light)
        d.ellipse([x-2,y,x+9,y+13],edge)
        d.ellipse([x,y+2,x+7,y+11],light)
        d.ellipse([x+2,y+3,x+6,y+9],shadow)
        d.ellipse([x+3,y+5,x+5,y+7],gleam)
    def stone(x, y):
        d.polygon([(x,y+4),(x+7,y),(x+20,y+1),(x+23,y+6),(x+23,y+13),(x+17,y+17),(x,y+15)],edge)
        d.polygon([(x+1,y+5),(x+7,y+1),(x+19,y+2),(x+22,y+5),(x+16,y+7)],light)
        d.polygon([(x+1,y+6),(x+16,y+8),(x+16,y+15),(x+1,y+13)],fill)
        d.polygon([(x+18,y+8),(x+22,y+6),(x+22,y+12),(x+18,y+15)],shadow)
        d.line([(x+3,y+6),(x+13,y+7)],gleam)
        d.line([(x+5,y+9),(x+8,y+10),(x+8,y+12)],shadow)
    def ingot(x, y):
        d.polygon([(x,y+9),(x+6,y+1),(x+20,y),(x+26,y+6),(x+27,y+12),(x+6,y+14),(x,y+12)],edge)
        d.polygon([(x+2,y+9),(x+7,y+2),(x+19,y+1),(x+24,y+6),(x+5,y+8)],light)
        d.polygon([(x+6,y+9),(x+25,y+7),(x+26,y+11),(x+6,y+13)],shadow)
        d.line([(x+7,y+2),(x+18,y+1)],gleam,width=2)
        d.line([(x+4,y+9),(x+21,y+7)],fill)
        d.line([(x+11,y+10),(x+19,y+9)],light)
    if kind == "wood":
        log(14, 23)
        log(22, 35)
        log(10, 32)
    elif kind == "stone":
        stone(21,17)
        stone(11,30)
        stone(31,29)
    elif kind == "metal":
        ingot(18,17)
        ingot(27,30)
        ingot(8,33)
    canvas.save(BLOCK / f"{kind}_spawn_block.png")


def model(path, content):
    path.write_text(json.dumps(content, indent=2) + "\n", encoding="utf-8")


def main():
    bread()
    poultry()
    prepared_meat()
    powder()
    for kind in ("wood", "stone", "metal"):
        marker(kind)
    for name in ("raw_turkey", "raw_turkey_breast", "raw_turkey_leg", "turquoise_powder"):
        model(ASSET / "models/item" / f"{name}.json", {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"britannia_mod:item/{name}"}
        })
    for kind in ("wood", "stone", "metal", "horse"):
        name = f"{kind}_spawn_block"
        art = "stable_spawn_block" if kind == "horse" else name
        assert (BLOCK / f"{art}.png").is_file()
        model(ASSET / "models/block" / f"{name}.json", {
            "parent": "minecraft:block/cube_all",
            "render_type": "minecraft:cutout",
            "textures": {"all": f"britannia_mod:block/{art}"}
        })
        model(ASSET / "models/item" / f"{name}.json", {"parent": f"britannia_mod:block/{name}"})
        model(ASSET / "blockstates" / f"{name}.json", {
            "variants": {"": {"model": f"britannia_mod:block/{name}"}}
        })


if __name__ == "__main__":
    main()
