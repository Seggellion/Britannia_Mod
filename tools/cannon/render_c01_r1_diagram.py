"""Measured engineering diagram from source vertices using existing Pillow and standalone SVG."""
from html import escape
from PIL import Image,ImageDraw,ImageFont
from build_c01_r1_assets import REVISION,build,vertices,measurements
from build_cannon_art import build as original

def hull(points):
    points=sorted(set(points))
    def cross(a,b,c):return (b[0]-a[0])*(c[1]-a[1])-(b[1]-a[1])*(c[0]-a[0])
    lower=[];upper=[]
    for p in points:
        while len(lower)>=2 and cross(lower[-2],lower[-1],p)<=0:lower.pop()
        lower.append(p)
    for p in reversed(points):
        while len(upper)>=2 and cross(upper[-2],upper[-1],p)<=0:upper.pop()
        upper.append(p)
    return lower[:-1]+upper[:-1]

def main():
    width,height=1920,1280;im=Image.new('RGB',(width,height),'#fbfcfd');draw=ImageDraw.Draw(im)
    svg=[f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" viewBox="0 0 {width} {height}"><rect width="100%" height="100%" fill="#fbfcfd"/>']
    def line(points,color='#43515b',w=2):
        draw.line(points,fill=color,width=w);xy=' '.join(f'{x:.3f},{y:.3f}' for x,y in points);svg.append(f'<polyline points="{xy}" fill="none" stroke="{color}" stroke-width="{w}"/>')
    def text(x,y,value,size=24,color='#263b4a'):
        try:font=ImageFont.truetype('C:/Windows/Fonts/segoeui.ttf',size)
        except OSError:font=ImageFont.load_default()
        draw.text((x,y),value,font=font,fill=color);svg.append(f'<text x="{x}" y="{y+size}" font-family="Segoe UI,sans-serif" font-size="{size}" fill="{color}">{escape(value)}</text>')
    text(65,25,'CANNON CENTERLINE / WHEEL-TOP ALIGNMENT',36)
    text(65,75,'Source-coordinate side projections — 16 model pixels = 1 Minecraft block',23)
    for row,m,label in [(0,original(),'ACCEPTED C01 BASELINE'),(1,build(),'C01-R1 CORRECTION')]:
        bottom=600+row*585;a=measurements(m)['blocks'];x=lambda z:65+(z+40)*14;y=lambda v:bottom-v*14
        text(65,126+row*585,label,29)
        for c in m.elements:
            if any(s in c['name'] for s in ['_rim_','_tyre_','_hub','_spoke_']):continue
            pts=hull([(float(v[2]),float(v[1])) for v in vertices(c)]);pixels=[(x(z),y(v)) for z,v in pts]
            if len(pixels)<3:continue
            metal=c['material'] not in ['oak','walnut','endgrain','rimwood','wheelrim','spoke'];color='#9aaab4' if metal else '#bc9868'
            draw.polygon(pixels,fill=color,outline='#485761');xy=' '.join(f'{u:.3f},{v:.3f}' for u,v in pixels);svg.append(f'<polygon points="{xy}" fill="{color}" stroke="#485761" stroke-width="1"/>')
        cx,cy=x(-7),y(10);radius=a['wheel_radius']*16*14
        draw.ellipse((cx-radius,cy-radius,cx+radius,cy+radius),fill='#d4b27d',outline='#66543f',width=3)
        svg.append(f'<circle cx="{cx}" cy="{cy}" r="{radius}" fill="#d4b27d" stroke="#66543f" stroke-width="3"/>')
        line([(65,bottom),(1320,bottom)],'#43515b')
        topy=y(a['wheel_top_y']*16);barrely=y(a['barrel_centerline_y']*16)
        line([(75,topy),(1370,topy)],'#008a94',3);line([(75,barrely),(1370,barrely)],'#bd3d39',2)
        line([(cx-8,cy),(cx+8,cy)],'#6b491c',3);line([(cx,cy-8),(cx,cy+8)],'#6b491c',3)
        pivot=(x(-7),barrely);line([(pivot[0]-8,pivot[1]-8),(pivot[0]+8,pivot[1]+8)],'#bd3d39',3);line([(pivot[0]-8,pivot[1]+8),(pivot[0]+8,pivot[1]-8)],'#bd3d39',3)
        line([(cx+8,cy),(cx+70,cy+48)],'#6b491c');text(cx+75,cy+34,'wheel center',20)
        line([(pivot[0]+8,pivot[1]-8),(pivot[0]+95,pivot[1]-65)],'#bd3d39');text(pivot[0]+100,pivot[1]-84,'trunnion pivot / barrel axis',20,'#bd3d39')
        bx=1370;line([(bx-9,topy),(bx+9,topy)],'#008a94',3);line([(bx-9,barrely),(bx+9,barrely)],'#bd3d39',2);line([(bx,topy),(bx,barrely)],'#bd3d39',2)
        ty=240+row*585
        for i,value in enumerate([f"Wheel center: {a['wheel_axle_y']:.5f} blocks",f"Wheel top: {a['wheel_top_y']:.5f} blocks",f"Barrel / pivot: {a['barrel_centerline_y']:.5f} blocks",f"Difference: {a['barrel_minus_wheel_top']:.5f} blocks",f"= {a['barrel_minus_wheel_top']*16:.2f} model pixels"]):text(1420,ty+i*38,value,23)
        if row:text(1420,ty+210,'Lines coincide at this diagram scale.',20)
    text(65,1225,'Muzzle left; rear trails right. Measurements come from actual transformed cuboids, not screenshot pixels.',22)
    svg.append('</svg>');im.save(REVISION/'side-measurements.png');(REVISION/'side-measurements.svg').write_text('\n'.join(svg)+'\n',encoding='utf-8',newline='\n')
    print('Wrote measured engineering diagram PNG / SVG with no added dependency')
if __name__=='__main__':main()
