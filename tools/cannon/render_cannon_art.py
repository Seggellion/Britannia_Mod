"""Textured orthographic QA renders from actual C01 cube geometry, not concept art."""
from pathlib import Path
import argparse
import math
import numpy as np
from PIL import Image,ImageDraw,ImageFont
from build_cannon_art import atlas,CONTENT
from build_c01_r1_assets import build,posed,REVISION

QUADS=[(0,3,2,1),(1,2,6,5),(5,6,7,4),(4,7,3,0),(3,7,6,2),(4,0,1,5)]
FACE_NAMES=["north","east","south","west","up","down"]


def render(m,texture,name,eye,yaw=0,pitch=0):
    width,height=1440,1040
    forward=np.array(eye,float);forward/=np.linalg.norm(forward)
    right=np.cross([0,1,0],forward)
    if np.linalg.norm(right)<.01:right=np.array([1.,0,0])
    right/=np.linalg.norm(right);up=np.cross(forward,right)
    allv=np.concatenate([posed(m,c,yaw,pitch) for c in m.elements])
    projected=np.array([allv@right,allv@up]).T
    low,high=projected.min(0),projected.max(0)
    scale=min((width-180)/(high[0]-low[0]),(height-220)/(high[1]-low[1]))
    center=(low+high)/2
    pixels=np.zeros((height,width,3),dtype=np.uint8)
    for y in range(height):pixels[y,:,:]=[22+int(y/height*9),29+int(y/height*10),34+int(y/height*11)]
    depth=np.full((height,width),-np.inf)
    tex=np.array(texture.convert("RGB"))
    light=np.array([-.4,1,-.6]);light/=np.linalg.norm(light)
    def triangle(points,uv,shade):
        x0=max(0,int(np.floor(points[:,0].min())));x1=min(width-1,int(np.ceil(points[:,0].max())))
        y0=max(0,int(np.floor(points[:,1].min())));y1=min(height-1,int(np.ceil(points[:,1].max())))
        if x1<x0 or y1<y0:return
        yy,xx=np.mgrid[y0:y1+1,x0:x1+1];xx=xx+.5;yy=yy+.5
        a,b,c=points
        den=(b[1]-c[1])*(a[0]-c[0])+(c[0]-b[0])*(a[1]-c[1])
        if abs(den)<1e-9:return
        w0=((b[1]-c[1])*(xx-c[0])+(c[0]-b[0])*(yy-c[1]))/den
        w1=((c[1]-a[1])*(xx-c[0])+(a[0]-c[0])*(yy-c[1]))/den;w2=1-w0-w1
        z=w0*a[2]+w1*b[2]+w2*c[2]
        target=depth[y0:y1+1,x0:x1+1]
        mask=(w0>=-1e-8)&(w1>=-1e-8)&(w2>=-1e-8)&(z>target)
        u=np.clip((w0*uv[0,0]+w1*uv[1,0]+w2*uv[2,0]).astype(int),0,255)
        v=np.clip((w0*uv[0,1]+w1*uv[1,1]+w2*uv[2,1]).astype(int),0,255)
        colors=np.clip(tex[v,u].astype(float)*shade,0,255).astype(np.uint8)
        pixels[y0:y1+1,x0:x1+1][mask]=colors[mask];target[mask]=z[mask]
    # Draw real textured quads, with a depth buffer rather than painter sorting.
    for cube in m.elements:
        verts=posed(m,cube,yaw,pitch)
        for indices,face in zip(QUADS,FACE_NAMES):
            v=verts[list(indices)];normal=np.cross(v[1]-v[0],v[2]-v[0]);normal/=np.linalg.norm(normal)
            if normal@forward<=0:continue
            u0,v0,u1,v1=cube["faces"][face]["uv"]
            uv=np.array([[u0,v1],[u0,v0],[u1,v0],[u1,v1]],float)
            screen=np.array([(v@right-center[0])*scale+width/2,height/2+35-(v@up-center[1])*scale,v@forward]).T
            shade=.65+.45*max(0,float(normal@light))
            for tri in [(0,1,2),(0,2,3)]:triangle(screen[list(tri)],uv[list(tri)],shade)
    im=Image.fromarray(pixels);draw=ImageDraw.Draw(im)
    try:
        font=ImageFont.truetype("C:/Windows/Fonts/segoeui.ttf",19)
        title=ImageFont.truetype("C:/Windows/Fonts/seguisb.ttf",30)
    except OSError:font=title=ImageFont.load_default()
    draw.text((55,32),"ULTIMACRAFT  /  CANNON",font=title,fill=(225,220,205))
    draw.text((55,76),f"C01-R1  ·  {name.upper()}  ·  actual editable geometry",font=font,fill=(158,179,180))
    draw.line((55,116,width-55,116),fill=(66,83,87),width=1)
    draw.text((55,height-74),f"Original geometry + 256px atlas   |   yaw {yaw:+g}°  /  elevation {pitch:g}°",font=font,fill=(173,185,182))
    draw.text((55,height-44),"Neutral envelope 5 × 2 × 2 blocks   ·   pose studies are not gameplay limits",font=font,fill=(122,147,151))
    return im


def main():
    parser=argparse.ArgumentParser();parser.add_argument("--output",type=Path,default=REVISION/"previews");args=parser.parse_args()
    args.output.mkdir(parents=True,exist_ok=True)
    model=build();texture,_=atlas()
    scenes=[("front",(0,.04,-1),0,0),("side",(-1,.04,0),0,0),("top",(0,1,-.001),0,0),
            ("isometric",(1,.65,-1.3),0,0),("traverse-left",(1,.65,-1.3),-8,0),
            ("traverse-right-elevated",(1,.65,-1.3),8,30)]
    for name,eye,yaw,pitch in scenes:
        render(model,texture,name,eye,yaw,pitch).save(args.output/(name+".png"))
        print(name,flush=True)


if __name__=="__main__":main()
