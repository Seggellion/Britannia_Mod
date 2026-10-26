#!/usr/bin/env python3
"""Read-only software model preview. This is NOT native Minecraft qualification."""
from __future__ import annotations

import io
import json
import math
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageEnhance

from generate_assets import ROOT, ASSETS, MODEL, TEX, MATERIALS, build_outputs

CAMERA=np.array([.58,.49,-.65])
RIGHT=np.array([.75,0,.66])
UP=np.array([-.32,.86,.36])
NORMALS={"north":(0,0,-1),"south":(0,0,1),"west":(-1,0,0),"east":(1,0,0),"up":(0,1,0),"down":(0,-1,0)}


def face_vertices(e,face):
    x0,y0,z0=e["from"];x1,y1,z1=e["to"]
    return np.array({
        "north":[[x0,y1,z0],[x1,y1,z0],[x1,y0,z0],[x0,y0,z0]],
        "south":[[x1,y1,z1],[x0,y1,z1],[x0,y0,z1],[x1,y0,z1]],
        "east":[[x1,y1,z0],[x1,y1,z1],[x1,y0,z1],[x1,y0,z0]],
        "west":[[x0,y1,z1],[x0,y1,z0],[x0,y0,z0],[x0,y0,z1]],
        "up":[[x0,y1,z0],[x1,y1,z0],[x1,y1,z1],[x0,y1,z1]],
        "down":[[x0,y0,z1],[x1,y0,z1],[x1,y0,z0],[x0,y0,z0]],
    }[face],float)


def rotate(v,rotation):
    if not rotation:return v
    o=np.array(rotation["origin"]);q=v-o;a=math.radians(rotation["angle"])
    if rotation["axis"]=="y":
        q=q@np.array([[math.cos(a),0,-math.sin(a)],[0,1,0],[math.sin(a),0,math.cos(a)]])
    return q+o


def render(kind,material,visual,out,size=(320,420),front=False):
    spec=json.loads((ROOT/"content/appliances/geometry.json").read_text())
    depth=spec["dimensions"][kind][2]
    models=[]
    cells=json.loads(out["content/appliances/collision.json"])["parts"][kind]
    state=json.loads(out[ASSETS+f"blockstates/{material}_{kind}.json"])
    for entry in state["multipart"]:
        when=entry["when"];part=int(when["part"])
        if when["facing"]!="north" or str(part) not in cells:continue
        if "visual" in when and visual not in when["visual"].split("|"):continue
        name=ASSETS+"models/"+entry["apply"]["model"].split(":",1)[1]+".json"
        local=np.array([part%3-1,part//(3*depth),(part%(3*depth))//3])*16
        models.append((json.loads(out[name]),local))
    # Show one neck-continuous representative shaft and cap, not an automatic route claim.
    for section,offset in [("shaft",[0,64,16]),("cap",[0,80,16])]:
        models.append((json.loads(out[MODEL+f"{material}_chimney/{section}.json"]),np.array(offset)))
    right=np.array([1.,0,0]) if front else RIGHT
    up=np.array([0,1.,0]) if front else UP
    camera=np.array([0,.005,-1.]) if front else CAMERA
    faces=[];allpoints=[]
    for model,offset in models:
        for e in model.get("elements",[]):
            for name,f in e["faces"].items():
                normal=np.array(NORMALS[name]);normal=rotate(normal.reshape(1,3),{**e["rotation"],"origin":[0,0,0]})[0] if "rotation" in e else normal
                if np.dot(normal,camera)<.001:continue
                vs=rotate(face_vertices(e,name),e.get("rotation"))+offset
                texture=f["texture"]
                while texture.startswith("#"):texture=model["textures"][texture[1:]]
                faces.append((float(np.mean(vs@camera)),vs,f.get("uv",[0,0,16,16]),texture,name,not e.get("shade",True)))
                allpoints.extend(vs)
    points=np.array(allpoints)
    projected=np.column_stack([points@right,-points@up]);lo=projected.min(0);hi=projected.max(0)
    scale=min((size[0]-35)/(hi[0]-lo[0]),(size[1]-55)/(hi[1]-lo[1]))
    origin=np.array([(size[0]-(hi[0]-lo[0])*scale)/2,18])-lo*scale
    canvas=Image.new("RGBA",size,(35,34,32,255));textures={}
    for _,vs,uv,ref,normal,unshaded in sorted(faces,key=lambda f:f[0]):
        if ref not in textures:
            path=ASSETS+"textures/"+ref.split(":",1)[1]+".png"
            im=Image.open(io.BytesIO(out[path])) if path in out else Image.open(ROOT/path)
            if im.height>im.width:im=im.crop((0,0,im.width,im.width))
            textures[ref]=im.convert("RGBA")
        texture=textures[ref]
        dest=np.column_stack([vs@right,-vs@up])*scale+origin
        a=np.floor(dest.min(0)).astype(int);b=np.ceil(dest.max(0)).astype(int)
        width,height=b-a
        if width<1 or height<1:continue
        d=dest-a
        basis=np.column_stack([d[1]-d[0],d[3]-d[0]])
        if abs(np.linalg.det(basis))<1e-6:continue
        inv=np.linalg.inv(basis)
        us=texture.width/16;ss=texture.height/16
        uvdelta=np.diag([(uv[2]-uv[0])*us,(uv[3]-uv[1])*ss])
        matrix=uvdelta@inv
        trans=np.array([uv[0]*us,uv[1]*ss])-matrix@d[0]
        sampled=texture.transform((int(width),int(height)),Image.Transform.AFFINE,
            (*matrix[0],trans[0],*matrix[1],trans[1]),resample=Image.Resampling.NEAREST)
        if not unshaded:
            shade={"north":.85,"east":.69,"west":.69,"south":.8,"up":1.0,"down":.5}[normal]
            alpha=sampled.getchannel("A");sampled=ImageEnhance.Brightness(sampled).enhance(shade);sampled.putalpha(alpha)
        mask=Image.new("L",(int(width),int(height)),0);ImageDraw.Draw(mask).polygon([tuple(v) for v in d],fill=255)
        sampled.putalpha(Image.fromarray((np.array(sampled.getchannel("A"),dtype=np.uint16)*np.array(mask)/255).astype(np.uint8)))
        canvas.alpha_composite(sampled,tuple(a))
    return canvas.convert("RGB")


def main():
    spec=json.loads((ROOT/"content/appliances/geometry.json").read_text());out,_=build_outputs(spec)
    dest=ROOT/"content/appliances/previews";dest.mkdir(parents=True,exist_ok=True)
    gallery=Image.new("RGB",(1280,1320),(22,21,19));d=ImageDraw.Draw(gallery)
    for col,(kind,material) in enumerate([(k,m) for k in ["fireplace","oven"] for m in MATERIALS]):
        for row,visual in enumerate(["empty","loaded","lit"]):
            im=render(kind,material,visual,out)
            gallery.paste(im,(col*320,row*440+20))
            d.text((col*320+12,row*440+5),f"{material} {kind} / {visual}",fill="white")
        render(kind,material,"lit",out,(400,550),front=True).save(dest/f"{material}_{kind}-front-design.png")
    d.text((12,1310),"SOFTWARE GEOMETRY/UV PREVIEW ONLY - native Minecraft qualification remains required",fill=(220,180,80))
    gallery.save(dest/"all-variants-geometry-preview.png")
    print(dest/"all-variants-geometry-preview.png")


if __name__=="__main__":main()
