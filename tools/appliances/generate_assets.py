#!/usr/bin/env python3
"""Deterministic native appliance models, collision, icons and original periodic fire.

Production geometry is editable in content/appliances/geometry.json (model units).
Run normally to regenerate; --verify compares a complete temporary generation.
"""
from __future__ import annotations

import argparse
from collections import defaultdict
import hashlib
import io
import json
import math
from pathlib import Path
import tempfile

import numpy as np
from PIL import Image, ImageDraw, ImageEnhance

ROOT = Path(__file__).resolve().parents[2]
ASSETS = "src/main/resources/assets/britannia_mod/"
MODEL = ASSETS + "models/block/appliance/"
TEX = ASSETS + "textures/block/appliance/"
ITEM_TEX = ASSETS + "textures/item/appliance/"
JAVA = "src/main/java/com/seggellion/britannia_mod/appliance/ApplianceGeometry.java"
MATERIALS = {
    "cobblestone": "britannia_mod:block/structure/cobblestone_wall_bottom",
    "sandstone": "britannia_mod:block/structure/sandstone/custom_sandstone_brick_0",
}
NORMALS = {"west": (-1, 0, 0), "east": (1, 0, 0), "down": (0, -1, 0),
           "up": (0, 1, 0), "north": (0, 0, -1), "south": (0, 0, 1)}
FACING = {"north": 0, "east": 90, "south": 180, "west": 270}


def box(a, b, material="stone", **faces):
    return {"from": list(a), "to": list(b), "material": material, "faces": faces}


def source_geometry():
    fireplace = [
        box((-16, 0, 0), (32, 4, 32)),
        box((-16, 4, 0), (-8, 28, 32), east="inner"),
        box((24, 4, 0), (32, 28, 32), west="inner"),
        box((-8, 4, 26), (24, 28, 32), north="inner"),
        box((-16, 26, 0), (32, 29, 32)),
        box((-16, 29, 0), (32, 32, 7), "mantel"),
        box((-14, 29, 7), (30, 32, 32)),
    ]
    # A dimensioned taper built of shallow masonry courses, not a painted triangle.
    for i in range(12):
        t = i / 12
        fireplace.append(box((-14 + 14*t, 32+i*2, 4+12*t),
                             (30-14*t, 34+i*2, 32)))
    fireplace.append(box((0, 56, 16), (16, 64, 32)))

    oven = [
        box((-16, 0, 0), (32, 6, 48)),
        box((0, 6, 0), (16, 16, 16)),
        box((-16, 6, 0), (0, 32, 48), east="inner"),
        box((16, 6, 0), (32, 32, 48), west="inner"),
        box((0, 6, 40), (16, 32, 48), north="inner"),
        box((-16, 32, 0), (-8, 48, 48), east="inner"),
        box((24, 32, 0), (32, 48, 48), west="inner"),
        box((-8, 32, 40), (24, 60, 48), north="inner"),
        box((-16, 30, 0), (32, 32, 48)),
        box((0, 16, 16), (16, 30, 40), north="inner"),
        box((-16, 48, 40), (32, 52, 48), north="inner"),
    ]
    # The upper chamber is two blocks wide. Its front arch begins above the full
    # clear one-block-high volume, then closes in shallow courses below the neck.
    for i in range(12):
        inner = 16 * math.sqrt(max(0, 1 - (i / 11) ** 2))
        taper = 8 * i / 11
        oven.extend([
            box((-16 + taper, 48 + i, 0), (8 - inner, 49 + i, 40), east="inner"),
            box((8 + inner, 48 + i, 0), (32 - taper, 49 + i, 40), west="inner"),
        ])
    oven.append(box((-8, 60, 0), (24, 62, 8)))
    for i in range(6):
        t = i / 6
        left, right = -16 + 16 * t, 32 - 16 * t
        front, back = 8 + 8 * t, 48 - 16 * t
        for dy in range(2):
            y = 52 + i * 2 + dy
            if y >= 59:
                oven.append(box((left, y, front), (right, y + 1, back)))
                continue
            # Carry the arch through the chamber. A flat slab behind the front
            # ring would hide its curve and make the opening look rectangular.
            inner = 16 * math.sqrt(max(0, 1 - ((y - 48) / 11) ** 2))
            inner_left, inner_right = 8 - inner, 8 + inner
            if left < inner_left:
                oven.append(box((left, y, front), (min(right, inner_left), y + 1, back), east="inner"))
            if right > inner_right:
                oven.append(box((max(left, inner_right), y, front), (right, y + 1, back), west="inner"))
            if back > 40:
                oven.append(box((max(left, inner_left), y, max(front, 40)),
                                (min(right, inner_right), y + 1, back), north="inner"))
    # Lower firebox grille stays in its own front fuel cell; never occupies content.
    for x in (1.5, 5.5, 9.5, 13.5):
        oven.append(box((x, 17, .5), (x+1, 29, 1.5), "iron"))
    oven.extend([box((0, 16, .25), (16, 17, 2), "iron"),
                 box((0, 29, .25), (16, 30, 2), "iron")])
    return {"schema": 1, "geometry_contract": 2, "journal_schema_compatibility": 1, "units_per_block": 16,
            "dimensions": {"fireplace": [3, 4, 2], "oven": [3, 4, 3]},
            "shaft_local": [0, 4, 1], "oven_cavity": [0, 2, 1], "oven_access": [0, 2, 0],
            "oven_upper_clear_aabb": {"from": [-8, 32, 0], "to": [24, 48, 32]},
            "oven_arch": {"spring_y": 48, "clear_width": 32, "crown_closed_y": 59, "outer_top_y": 62},
            "fuel_cell": [0, 1, 0], "outlet_local": [.5, 1.0625, .5],
            "body": {"fireplace": fireplace, "oven": oven},
            "chimney": {
                "shaft": [box((0, 0, 0), (16, 16, 16))],
                "flat": [box((0, 0, 0), (16, 16, 16)),
                         box((-2, 14.5, -2), (18, 17.5, 18))],
                "slope": [box((0, 0, 0), (16, 16, 16))] + [
                    box((-2, 14.5-i*2, -2+i*2), (18, 19.5-i*2, i*2)) for i in range(10)],
                "cap": [box((0, 0, 0), (16, 4, 16), up="inner"),
                        box((0, 4, 0), (4, 13, 16), east="inner"), box((12, 4, 0), (16, 13, 16), west="inner"),
                        box((4, 4, 0), (12, 13, 4), south="inner"), box((4, 4, 12), (12, 13, 16), north="inner"),
                        box((-2, 13, -2), (4, 16, 18)), box((12, 13, -2), (18, 16, 18)),
                        box((4, 13, -2), (12, 16, 4)), box((4, 13, 12), (12, 16, 18))],
            }}


def png_bytes(im):
    f = io.BytesIO(); im.save(f, format="PNG", optimize=False); return f.getvalue()


def jbytes(v):
    return (json.dumps(v, indent=2, ensure_ascii=False) + "\n").encode()


def fire_frames():
    """Smooth periodic analytic tongues: integer temporal frequencies close the loop."""
    yy, xx = np.mgrid[0:64, 0:64]
    h = 63-yy
    frames = []
    rng = np.random.default_rng(19026)
    roots = np.array([13, 21, 28, 34, 41, 49, 31])
    phases = rng.uniform(0, 2*np.pi, len(roots))
    for frame in range(64):
        t = frame/64*2*np.pi
        field = np.zeros_like(xx, dtype=float)
        heat = np.zeros_like(field)
        for k, root in enumerate(roots):
            height = 31 + 10*math.sin(t*(1+k%3)+phases[k]) + (17 if k == 6 else 0)
            q = h/height
            center = root + 5*np.sin(q*5-t*(2+k%2)+phases[k])*q + 2.5*np.sin(t+phases[k])
            width = (4.2+(k%3)) * np.maximum(.05, 1-q)**.73
            tongue = np.exp(-((xx-center)/np.maximum(width,.4))**2*1.15) * np.clip((1-q)*2.2,0,1)
            tongue *= (q >= 0) & (q <= 1)
            field += tongue
            heat += tongue * np.clip(1-h/65,.1,1)
        wav = .10*np.sin(xx*.43+h*.32+t*3) + .075*np.sin(xx*.19-h*.49-t*5)
        density = field + wav*(field>.12)
        alpha = np.clip((density-.13)*600,0,255)
        alpha[(xx < 3)|(xx > 60)|(h > 60)|(h < 1)] = 0
        core = np.clip((heat-.5)*.95, 0, 1)
        red = np.full_like(field,255)
        green = 82 + core*164 + np.clip(field,0,1)*18
        blue = 5 + core**3*138
        # Small original sparks, with periodic trajectories and no temporal random reseeding.
        for k in range(5):
            sy = (t/(2*np.pi)*64*(k%2+1)+k*11) % 64
            sx = 31 + 15*math.sin(t*(k%3+1)+k*2.3)
            spark = ((xx-sx)**2 + (h-sy)**2 < .75) & (h>9) & (h<59)
            alpha[spark] = np.maximum(alpha[spark],180)
            green[spark]=190; blue[spark]=48
        rgba = np.stack([red,np.clip(green,0,255),np.clip(blue,0,255),alpha],axis=-1).astype(np.uint8)
        rgba[alpha==0,:3]=0
        frames.append(Image.fromarray(rgba,"RGBA"))
    return frames


def wood_textures():
    rng=np.random.default_rng(19027)
    y,x=np.mgrid[0:32,0:32]
    bark=np.zeros((32,32,4),dtype=np.uint8)
    streak=9*np.sin(x*.8+np.sin(y*.25)) + rng.integers(-7,8,(32,32))
    for c,v in enumerate([87,45,20]): bark[:,:,c]=np.clip(v+streak*(1 if c==0 else .65),0,255)
    bark[:,:,3]=255
    rings=np.sqrt((x-15.5)**2+(y-15.5)**2)
    end=np.zeros_like(bark)
    noise=8*np.sin(rings*2.5)+rng.integers(-4,5,(32,32))
    for c,v in enumerate([139,91,44]):end[:,:,c]=np.clip(v+noise,0,255)
    end[:,:,3]=255
    iron=np.zeros_like(bark);iron[:,:,:3]=np.clip(43+rng.integers(-7,8,(32,32,1)),0,255);iron[:,:,3]=255
    return Image.fromarray(bark),Image.fromarray(end),Image.fromarray(iron)


def clipped_boxes(primitives, cell):
    origin=np.array(cell)*16
    result=[]
    for p in primitives:
        a=np.maximum(p["from"],origin); b=np.minimum(p["to"],origin+16)
        if np.all(b-a>1e-7): result.append([*[round(float(v-origin[i]),6) for i,v in enumerate(a)],
                                            *[round(float(v-origin[i]),6) for i,v in enumerate(b)]])
    return result


def geometry_contract_checks(spec):
    """Check the public clearance and stable journal membership, independently of rendering."""
    assert spec["geometry_contract"] == 2
    assert spec["journal_schema_compatibility"] == 1
    assert spec["dimensions"] == {"fireplace": [3, 4, 2], "oven": [3, 4, 3]}
    assert spec["shaft_local"] == [0, 4, 1]
    assert spec["oven_cavity"] == [0, 2, 1]
    assert spec["oven_access"] == [0, 2, 0]
    clear = spec["oven_upper_clear_aabb"]
    assert clear == {"from": [-8, 32, 0], "to": [24, 48, 32]}
    for primitive in spec["body"]["oven"]:
        overlap = [min(primitive["to"][axis], clear["to"][axis])
                   - max(primitive["from"][axis], clear["from"][axis]) for axis in range(3)]
        assert not all(length > 1e-7 for length in overlap), "Stone intrudes into the upper clear volume"
        for course in range(11):
            half_width = 16 * math.sqrt(1 - (course / 11) ** 2)
            vault_from = [8 - half_width, 48 + course, 0]
            vault_to = [8 + half_width, 49 + course, 40]
            overlap = [min(primitive["to"][axis], vault_to[axis])
                       - max(primitive["from"][axis], vault_from[axis]) for axis in range(3)]
            assert not all(length > 1e-7 for length in overlap), "A ceiling primitive hides the chamber arch"
    for kind, depth in [("fireplace", 2), ("oven", 3)]:
        actual = set()
        for part in range(12 * depth):
            cell = [part % 3 - 1, part // (3 * depth), (part % (3 * depth)) // 3]
            if clipped_boxes(spec["body"][kind], cell):
                actual.add(part)
        expected = set(range(12 * depth)) - ({19, 22} if kind == "oven" else set())
        assert actual == expected, "Geometry must retain journal schema 1 body membership"
    return {
        "geometry_contract": 2,
        "journal_schema_compatibility": 1,
        "oven_upper_clear_aabb_blocks": {"from": [-.5, 2, 0], "to": [1.5, 3, 2]},
        "oven_front_arch_clear_width_blocks": 2,
        "oven_front_arch_open_top_blocks": 59 / 16,
        "unchanged_body_membership_counts": {"fireplace": 24, "oven": 34},
        "immutable_content_cell": [0, 2, 1],
        "immutable_access_cell": [0, 2, 0],
    }


def mesh(primitives, clip=None):
    """Union surfaces, rectangularly merged within physical tile/cell boundaries.

    This removes all hidden/copied coplanar faces rather than relying on z-fighting.
    Each rendered quad has a tiny positive backing thickness and ONE face.
    """
    ps=[]
    for p in primitives:
        a=np.array(p["from"],float); b=np.array(p["to"],float)
        if clip is not None:
            a=np.maximum(a,clip[0]);b=np.minimum(b,clip[1])
        if np.all(b-a>1e-7):ps.append({**p,"from":a,"to":b})
    if not ps:return []
    coords=[]
    for axis in range(3):
        c={round(float(p[e][axis]),6) for p in ps for e in ["from","to"]}
        lo,hi=min(c),max(c)
        c.update(v for v in range(math.floor(lo/16)*16,math.ceil(hi/16)*16+1,16) if lo<v<hi)
        coords.append(sorted(c))
    dims=tuple(len(c)-1 for c in coords)
    occupied={}
    for idx in np.ndindex(*dims):
        center=np.array([(coords[a][idx[a]]+coords[a][idx[a]+1])/2 for a in range(3)])
        for p in ps:
            if np.all(center>=p["from"]) and np.all(center<=p["to"]): occupied[idx]=p
    faces=defaultdict(dict)
    for idx,p in occupied.items():
        for face,n in NORMALS.items():
            axis=next(a for a in range(3) if n[a]);other=[a for a in range(3) if a!=axis]
            neighbor=tuple(idx[a]+n[a] for a in range(3))
            if neighbor in occupied:continue
            plane=coords[axis][idx[axis]+(1 if n[axis]>0 else 0)]
            mat=p.get("faces",{}).get(face,p["material"])
            faces[(face,plane,mat)][(idx[other[0]],idx[other[1]])]=True
    elements=[]
    for (face,plane,mat),remaining in sorted(faces.items()):
        axis=next(a for a,v in enumerate(NORMALS[face]) if v);other=[a for a in range(3) if a!=axis]
        while remaining:
            i,j=min(remaining);i1=i+1
            while (i1,j) in remaining and math.floor((coords[other[0]][i1+1]-1e-8)/16)==math.floor((coords[other[0]][i]+1e-8)/16):i1+=1
            j1=j+1
            while (j1 < dims[other[1]] and math.floor((coords[other[1]][j1+1]-1e-8)/16)==math.floor((coords[other[1]][j]+1e-8)/16)
                   and all((k,j1) in remaining for k in range(i,i1))): j1+=1
            for k in range(i,i1):
                for l in range(j,j1):remaining.pop((k,l))
            a=[0.,0.,0.];b=[0.,0.,0.]
            for ax,start,end in [(other[0],i,i1),(other[1],j,j1)]:a[ax]=coords[ax][start];b[ax]=coords[ax][end]
            if NORMALS[face][axis]>0:a[axis]=plane-.03125;b[axis]=plane
            else:a[axis]=plane;b[axis]=plane+.03125
            if face in ["north","south"]:u,v=0,1
            elif face in ["west","east"]:u,v=2,1
            else:u,v=0,2
            def interval(ax):
                shift=math.floor((a[ax]+1e-7)/16)*16
                return [a[ax]-shift,b[ax]-shift]
            ur=interval(u);vr=interval(v)
            if v==1:vr=[16-vr[1],16-vr[0]]
            uv=[ur[0],vr[0],ur[1],vr[1]]
            origin=np.array(clip[0]) if clip else np.zeros(3)
            elements.append({"from":[round(float(a[k]-origin[k]),6) for k in range(3)],
                             "to":[round(float(b[k]-origin[k]),6) for k in range(3)],
                             "faces":{face:{"uv":[round(float(x),6) for x in uv],"texture":"#"+mat}}})
    return elements


def model(elements, material, cutout=False):
    return {"parent":"minecraft:block/block","ambientocclusion":False,
            "render_type":"minecraft:cutout" if cutout else "minecraft:solid",
            "textures":{"stone":MATERIALS[material],"inner":"britannia_mod:block/appliance/"+material+"_soot",
                        "mantel":"britannia_mod:block/appliance/log_bark","iron":"britannia_mod:block/appliance/iron",
                        "particle":MATERIALS[material]},"elements":elements}


def wood_model(hearth=0):
    elements=[]
    for a,b,rot in [([1,0,4],[15,3.5,8],0),([5,1,1],[9,4.5,15],22.5),([2,3,7],[14,6.5,11],-22.5)]:
        a[1]+=hearth;b[1]+=hearth
        faces={f:{"texture":"#end" if f in ["west","east"] else "#bark","uv":[0,0,16,16]} for f in NORMALS}
        e={"from":a,"to":b,"faces":faces}
        if rot:e["rotation"]={"origin":[8,3+hearth,8],"axis":"y","angle":rot,"rescale":False}
        elements.append(e)
    return {"parent":"minecraft:block/block","ambientocclusion":False,"render_type":"minecraft:solid",
            "textures":{"bark":"britannia_mod:block/appliance/log_bark","end":"britannia_mod:block/appliance/log_end",
                        "particle":"britannia_mod:block/appliance/log_bark"},"elements":elements}


def flame_model(kind="oven",clip=None):
    elements=[]
    lower=5 if kind=="fireplace" else 2
    heights=[18,19,17,18] if kind=="fireplace" else [11,11.5,10,11]
    for i,(z,angle,width) in enumerate([(4,0,12),(8,22.5,11),(11,-22.5,10),(8.75,45,10)]):
        height=heights[i]
        a=[8-width/2,lower,z-.08];b=[8+width/2,lower+height,z+.08]
        uv=[0,0,16,16]
        if clip:
            clipped_min=max(a[1],clip[0]);clipped_max=min(b[1],clip[1])
            if clipped_min>=clipped_max:continue
            uv=[0,(b[1]-clipped_max)/height*16,16,(b[1]-clipped_min)/height*16]
            a[1]=clipped_min-clip[0];b[1]=clipped_max-clip[0]
        e={"from":a,"to":b,"shade":False,
           "faces":{f:{"texture":"#"+("fire" if i%2==0 else "depth"),"uv":uv} for f in ["north","south"]}}
        if angle:e["rotation"]={"origin":[8,2,8],"axis":"y","angle":angle,"rescale":False}
        elements.append(e)
    return {"parent":"minecraft:block/block","ambientocclusion":False,"render_type":"minecraft:cutout",
            "textures":{"fire":"britannia_mod:block/appliance/fire","depth":"britannia_mod:block/appliance/fire_depth",
                        "particle":"britannia_mod:block/appliance/fire"},"elements":elements}


def icon(material,kind):
    im=Image.new("RGBA",(32,32));d=ImageDraw.Draw(im)
    d.polygon([(5,2),(25,2),(28,5),(27,29),(4,29),(4,5)],fill=(210,184,130),outline=(96,61,27))
    d.line((7,4,23,4),fill=(242,220,169),width=1)
    stone=(156,143,123) if material=="cobblestone" else (209,177,114)
    if kind=="fireplace":
        d.rectangle((8,11,23,24),fill=stone,outline=(62,54,42));d.rectangle((11,16,20,24),fill=(49,37,27))
        d.polygon([(8,11),(13,7),(18,7),(23,11)],fill=stone,outline=(62,54,42));d.rectangle((7,13,24,15),fill=(106,61,29))
    else:
        d.rectangle((10,9,22,25),fill=stone,outline=(62,54,42));d.pieslice((12,11,20,22),180,360,fill=(49,37,27));d.rectangle((12,15,20,19),fill=(49,37,27));d.rectangle((12,21,20,24),fill=(62,42,23))
    for y in (12,18,23):d.line((8 if kind=="fireplace" else 10,y,11,y),fill=(86,70,48))
    d.ellipse((22,23,29,30),fill=(139,38,29),outline=(78,24,19));d.line((24,25,27,28),fill=(226,153,71),width=1)
    return im


def tinder_icon():
    im=Image.new("RGBA",(32,32));d=ImageDraw.Draw(im)
    for i in range(9):
        x=6+i*2; y=22-(i%3)*3
        d.line((x,y,x+7,7+i%4),fill=(83,47,22),width=3)
        d.line((x,y-1,x+7,7+i%4),fill=(173,121,58),width=1)
    d.line((7,20,25,16),fill=(190,154,94),width=2)
    return im


def generate_java(collision, chimney):
    lines=["package com.seggellion.britannia_mod.appliance;", "", "import java.util.*;",
           "import java.util.concurrent.ConcurrentHashMap;",
           "import net.minecraft.core.BlockPos;", "import net.minecraft.core.Direction;",
           "import net.minecraft.world.phys.AABB;", "import net.minecraft.world.phys.shapes.*;", "",
           "/** Geometry contract 2; journal schema 1 membership is unchanged. Generated from geometry.json. */",
           "public final class ApplianceGeometry {", "    private ApplianceGeometry() {}",
           "    public static final int GEOMETRY_CONTRACT = 2;",
           "    private static final Map<ApplianceKind, Map<Integer, VoxelShape>> SHAPES = new EnumMap<>(ApplianceKind.class);",
           "    private static final Map<Integer, VoxelShape> ROTATED = new ConcurrentHashMap<>();",
           "    private static final Map<String, VoxelShape> CHIMNEY_ROTATED = new ConcurrentHashMap<>();",
           "    static {"]
    for kind,data in collision.items():
        lines.append("        { Map<Integer, VoxelShape> parts = new LinkedHashMap<>();")
        for part,boxes in data.items():
            expr="Shapes.empty()"
            for b in boxes:
                values=", ".join(f"{float(v)/16:.8f}" for v in b)
                expr=f"Shapes.or({expr}, Shapes.box({values}))"
            lines.append(f"          parts.put({part}, {expr});")
        lines.append(f"          SHAPES.put(ApplianceKind.{kind.upper()}, Collections.unmodifiableMap(parts)); }}")
    lines.extend(["    }", "    public static int index(ApplianceKind kind, BlockPos local) {",
                  "        return local.getY() * (3 * kind.depth()) + local.getZ() * 3 + local.getX() + 1;", "    }",
                  "    public static BlockPos localCell(ApplianceKind kind, int part) {",
                  "        int layer = 3 * kind.depth(); return new BlockPos(part % 3 - 1, part / layer, (part % layer) / 3);", "    }",
                  "    public static List<BlockPos> cells(ApplianceKind kind) {",
                  "        return SHAPES.get(kind).keySet().stream().map(p -> localCell(kind, p)).toList();", "    }",
                  "    public static BlockPos world(BlockPos root, Direction facing, BlockPos local) {",
                  "        return root.relative(facing.getClockWise(), local.getX()).relative(facing.getOpposite(), local.getZ()).above(local.getY());", "    }",
                  "    public static BlockPos cavity(BlockPos root, Direction facing) { return world(root, facing, new BlockPos(0, 2, 1)); }",
                  "    public static BlockPos access(BlockPos root, Direction facing) { return world(root, facing, new BlockPos(0, 2, 0)); }",
                  "    public static VoxelShape shape(ApplianceKind kind, int part, Direction facing) {",
                  "        if (part < 0 || part >= 36) return Shapes.empty();",
                  "        int key = (kind.ordinal() * 36 + part) * 6 + facing.ordinal();",
                  "        return ROTATED.computeIfAbsent(key, unused -> rotate(SHAPES.get(kind).getOrDefault(part, Shapes.empty()), facing));", "    }",
                  "    public static VoxelShape chimneyShape(String section, Direction facing) {",
                  "        return CHIMNEY_ROTATED.computeIfAbsent(section + facing.getName(), unused -> chimneyShapeUncached(section, facing));", "    }",
                  "    private static VoxelShape chimneyShapeUncached(String section, Direction facing) {",
                  "        VoxelShape result = Shapes.empty();", "        switch (section) {"])
    for section,boxes in chimney.items():
        lines.append(f'          case "{section}" -> {{')
        for p in boxes:
            b=p["from"]+p["to"]
            values=", ".join(f"{float(v)/16:.8f}" for v in b)
            lines.append(f"            result = Shapes.or(result, Shapes.box({values}));")
        lines.append("          }")
    lines.extend(["          default -> result = Shapes.block();", "        }", "        return rotate(result, facing);", "    }",
                  "    private static VoxelShape rotate(VoxelShape original, Direction facing) {",
                  "        int turns = switch (facing) { case EAST -> 1; case SOUTH -> 2; case WEST -> 3; default -> 0; };",
                  "        VoxelShape result = original;",
                  "        for (int i = 0; i < turns; i++) { VoxelShape next = Shapes.empty();",
                  "            for (AABB b : result.toAabbs()) next = Shapes.or(next, Shapes.box(1-b.maxZ, b.minY, b.minX, 1-b.minZ, b.maxY, b.maxX));",
                  "            result = next;", "        }", "        return result;", "    }", "}"])
    return ("\n".join(lines)+"\n").encode()


def build_outputs(spec):
    geometry_contract_checks(spec)
    out={};collision={};reused={}
    bark,end,iron=wood_textures()
    for name,im in [("log_bark",bark),("log_end",end),("iron",iron)]:out[TEX+name+".png"]=png_bytes(im)
    for material,ref in MATERIALS.items():
        path=ROOT/ASSETS/"textures"/(ref.split(":",1)[1]+".png")
        source=Image.open(path).convert("RGBA")
        original=Image.open(path)
        reused[material]={"path":path.relative_to(ROOT).as_posix(),"size":list(original.size),"mode":original.mode,
                          "sha256":hashlib.sha256(path.read_bytes()).hexdigest()}
        soot=ImageEnhance.Color(ImageEnhance.Brightness(source).enhance(.30)).enhance(.6)
        out[TEX+material+"_soot.png"]=png_bytes(soot)
    frames=fire_frames()
    for name,offset in [("fire",0),("fire_depth",19)]:
        strip=Image.new("RGBA",(64,4096))
        for i in range(64):strip.paste(frames[(i+offset)%64],(0,i*64))
        out[TEX+name+".png"]=png_bytes(strip)
        out[TEX+name+".png.mcmeta"]=jbytes({"animation":{"width":64,"height":64,"frametime":1,"interpolate":False}})
    out[MODEL+"empty.json"]=jbytes({"parent":"minecraft:block/block","textures":{"particle":MATERIALS["cobblestone"]},"elements":[]})
    out[MODEL+"wood.json"]=jbytes(wood_model());out[MODEL+"wood_fireplace.json"]=jbytes(wood_model(4))
    out[MODEL+"fire.json"]=jbytes(flame_model())
    out[MODEL+"fire_fireplace_lower.json"]=jbytes(flame_model("fireplace",[0,16]))
    out[MODEL+"fire_fireplace_upper.json"]=jbytes(flame_model("fireplace",[16,32]))
    for kind,ps in spec["body"].items():
        depth=spec["dimensions"][kind][2];collision[kind]={}
        multipart_by_material={mat:[] for mat in MATERIALS}
        # Build the complete union first. Splitting geometry BEFORE surface extraction
        # would introduce hidden end faces at every world-cell boundary.
        union_elements=mesh(ps)
        for part in range(36):
            cell=[part%3-1,part//(3*depth),(part%(3*depth))//3]
            boxes=clipped_boxes(ps,cell) if cell[1]<4 else []
            if kind=="oven" and cell in [[0,2,0],[0,2,1]]:
                assert not boxes,"Real cavity/access must have no stone geometry"
            if boxes:collision[kind][part]=boxes
            origin=np.array(cell)*16
            elements=[]
            if boxes:
                for element in union_elements:
                    center=(np.array(element["from"])+np.array(element["to"]))/2
                    if tuple(np.floor(center/16).astype(int))==tuple(cell):
                        elements.append({**element,
                            "from":[round(float(v-origin[i]),6) for i,v in enumerate(element["from"])],
                            "to":[round(float(v-origin[i]),6) for i,v in enumerate(element["to"])]})
            for mat in MATERIALS:
                path=f"{mat}_{kind}/part_{part}"
                if boxes:out[MODEL+path+".json"]=jbytes(model(elements,mat))
                for facing,yaw in FACING.items():
                    apply={"model":"britannia_mod:block/appliance/"+(path if boxes else "empty")}
                    if yaw:apply["y"]=yaw
                    multipart_by_material[mat].append({"when":{"part":str(part),"facing":facing},"apply":apply})
        for mat,multipart in multipart_by_material.items():
            fuel=3*depth+1
            for facing,yaw in FACING.items():
                dynamic=([(1,"loaded|lit","wood_fireplace"),(1,"lit","fire_fireplace_lower"),(fuel,"lit","fire_fireplace_upper")]
                         if kind=="fireplace" else [(fuel,"loaded|lit","wood"),(fuel,"lit","fire")])
                for part,visual,path in dynamic:
                    apply={"model":"britannia_mod:block/appliance/"+path}
                    if yaw:apply["y"]=yaw
                    multipart.append({"when":{"part":str(part),"facing":facing,"visual":visual},"apply":apply})
            variant=mat+"_"+kind
            for suffix in ["","_part"]:out[ASSETS+"blockstates/"+variant+suffix+".json"]=jbytes({"multipart":multipart})
            out[ITEM_TEX+variant+"_deed.png"]=png_bytes(icon(mat,kind))
            out[ASSETS+"models/item/"+variant+"_deed.json"]=jbytes({"parent":"minecraft:item/generated","textures":{"layer0":"britannia_mod:item/appliance/"+variant+"_deed"}})
    for mat in MATERIALS:
        multipart=[]
        for section,ps in spec["chimney"].items():
            out[MODEL+f"{mat}_chimney/{section}.json"]=jbytes(model(mesh(ps),mat))
            for facing,yaw in FACING.items():
                apply={"model":f"britannia_mod:block/appliance/{mat}_chimney/{section}"}
                if yaw:apply["y"]=yaw
                multipart.append({"when":{"section":section,"facing":facing},"apply":apply})
        out[ASSETS+f"blockstates/{mat}_chimney.json"]=jbytes({"multipart":multipart})
    out[ITEM_TEX+"appliance_tinder.png"]=png_bytes(tinder_icon())
    out[ASSETS+"models/item/appliance_tinder.json"]=jbytes({"parent":"minecraft:item/generated","textures":{"layer0":"britannia_mod:item/appliance/appliance_tinder"}})
    out[JAVA]=generate_java(collision,spec["chimney"])
    out["content/appliances/collision.json"]=jbytes({"schema":1,"geometry_contract":2,
          "journal_schema_compatibility":1,"model_units_per_block":16,
          "oven_upper_clear_aabb":spec["oven_upper_clear_aabb"],"parts":collision})
    out["content/appliances/materials.json"]=jbytes({"schema":1,"existing_textures":MATERIALS,
          "reused_source_files":reused,
          "texel_density":"Original project stone tile repeats every block; UVs stay in 0..16 and are clipped at cell/tile boundaries.",
          "fire":{"size":[64,4096],"frames":64,"distinct_frames":len({hashlib.sha256(f.tobytes()).hexdigest() for f in frames}),"frametime_ticks":1,"cycle_ticks":64},
          "outlet_local":spec["outlet_local"],"source":"Original deterministic analytic fire/bark/icons. Stone tile reused unchanged; soot derives from matching material."})
    return out,frames


def check(out,frames,spec):
    contract = geometry_contract_checks(spec)
    assert len(frames)==64 and len({f.tobytes() for f in frames})==64
    for f in frames:
        a=np.array(f);assert (a[:,:,3]==0).any() and (a[:,:,3]>200).any()
        assert not a[0,:,3].any() and not a[:,-1,3].any()
    diffs=[float(np.abs(np.array(frames[i],dtype=float)-np.array(frames[(i+1)%64],dtype=float)).mean()) for i in range(64)]
    assert diffs[-1]<max(diffs)*1.1
    for path,data in out.items():
        if path.endswith(".json") and "/models/" in path:
            m=json.loads(data)
            for e in m.get("elements",[]):
                assert all(a<b for a,b in zip(e["from"],e["to"])),(path,e)
                for face in e["faces"].values():assert all(-1e-5<=v<=16.00001 for v in face.get("uv",[0,0,16,16])),(path,face)
    clear = spec["oven_upper_clear_aabb"]
    collision = json.loads(out["content/appliances/collision.json"])["parts"]["oven"]
    for part, boxes in collision.items():
        part = int(part)
        origin = [16 * (part % 3 - 1), 16 * (part // 9), 16 * ((part % 9) // 3)]
        for bounds in boxes:
            overlap = [min(bounds[axis + 3] + origin[axis], clear["to"][axis])
                       - max(bounds[axis] + origin[axis], clear["from"][axis]) for axis in range(3)]
            assert not all(length > 1e-7 for length in overlap), "Generated collision blocks upper clearance"
    return {"generated_files":len(out),"distinct_fire_frames":64,"fire_rgba_size":[64,4096],
            "geometry_contract_checks":contract,
            "loop_mean_difference":diffs[-1],"maximum_adjacent_mean_difference":max(diffs),"minimum_adjacent_mean_difference":min(diffs),
            "cavity_access_collision":"Both excluded cells verified empty in source and generated collision.",
            "native_rendering":"Not performed by asset generator; requires Minecraft acceptance."}


def main():
    parser=argparse.ArgumentParser();parser.add_argument("--verify",action="store_true");args=parser.parse_args()
    source=ROOT/"content/appliances/geometry.json"
    if not source.exists():
        if args.verify:raise SystemExit("Missing editable geometry.json")
        source.parent.mkdir(parents=True,exist_ok=True);source.write_bytes(jbytes(source_geometry()))
    spec=json.loads(source.read_text(encoding="utf-8"))
    out,frames=build_outputs(spec);result=check(out,frames,spec)
    if args.verify:
        temporary_parent=ROOT/"build/appliance-asset-verification"
        temporary_parent.mkdir(parents=True,exist_ok=True)
        with tempfile.TemporaryDirectory(prefix="generated-",dir=temporary_parent) as directory:
            temp=Path(directory)
            assert temp.resolve().is_relative_to(temporary_parent.resolve())
            different=[]
            for path,data in out.items():
                target=temp/path;target.parent.mkdir(parents=True,exist_ok=True);target.write_bytes(data)
                actual=ROOT/path
                if not actual.exists() or actual.read_bytes()!=target.read_bytes():different.append(path)
            result["different_files"]=different
            print(json.dumps(result,indent=2))
            raise SystemExit(bool(different))
    for path,data in out.items():
        dest=ROOT/path;dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(data)
    preview=ROOT/"content/appliances/previews";preview.mkdir(parents=True,exist_ok=True)
    contact=Image.new("RGBA",(8*128,8*128),(25,23,20,255))
    for i,f in enumerate(frames):
        im=f.resize((128,128),Image.Resampling.NEAREST);contact.alpha_composite(im,((i%8)*128,(i//8)*128))
    contact.convert("RGB").save(preview/"fire-64-frame-contact-sheet.png")
    gifframes=[]
    for f in frames*2:
        bg=Image.new("RGBA",(256,256),(24,21,18,255));bg.alpha_composite(f.resize((256,256),Image.Resampling.NEAREST));gifframes.append(bg.convert("RGB"))
    gifframes[0].save(preview/"fire-two-cycle-preview.gif",save_all=True,append_images=gifframes[1:],duration=50,loop=0)
    (ROOT/"content/appliances/asset-validation.json").write_bytes(jbytes(result))
    manifest={p:hashlib.sha256(data).hexdigest() for p,data in sorted(out.items())}
    (ROOT/"content/appliances/generated-manifest.json").write_bytes(jbytes(manifest))
    print(json.dumps(result,indent=2))


if __name__=="__main__":main()
