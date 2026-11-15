"""Deterministic C01 Blockbench source, GeckoLib export and original texture atlas.

No gameplay registrations, recipes, borrowed art or external downloads. Coordinates
are Blockbench model units: X right, Y up, -Z muzzle-forward; 16 units/block.
"""
from pathlib import Path
import argparse
import base64
import hashlib
import io
import json
import math
import random
import uuid

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
CONTENT = ROOT / "content/cannon"
ASSETS = ROOT / "src/main/resources/assets/britannia_mod"
PIVOT = np.array([0., 26., -7.])
YAW_PIVOT = np.array([0., 12., -7.])
MUZZLE = np.array([0., 26., -35.8])
TILES = {
    "walnut": (0, 0), "endgrain": (64, 0), "oak": (128, 0), "rimwood": (192, 0),
    "gunmetal": (0, 64), "bands": (64, 64), "hardware": (128, 64), "bore": (192, 64),
    "spoke": (0, 128), "wheelrim": (64, 128), "steel": (128, 128), "soot": (192, 128),
}
FACES = ("north", "east", "south", "west", "up", "down")


def uid(name):
    return str(uuid.uuid5(uuid.NAMESPACE_URL, "britannia_mod:cannon/c01/" + name))


def encoded(value):
    return (json.dumps(value, indent=2, allow_nan=False) + "\n").encode()


def atlas():
    rng = random.Random(1901)
    im = Image.new("RGBA", (256, 256), (36, 38, 39, 255))
    colors = {"walnut": (84, 51, 29), "endgrain": (106, 73, 42), "oak": (108, 73, 39),
              "rimwood": (102, 64, 32), "gunmetal": (43, 49, 51), "bands": (61, 68, 70),
              "hardware": (37, 41, 42), "bore": (14, 17, 18), "spoke": (115, 80, 43),
              "wheelrim": (91, 58, 31), "steel": (82, 88, 88), "soot": (20, 22, 22)}
    for material, (ox, oy) in TILES.items():
        wood = material in {"walnut", "endgrain", "oak", "rimwood", "spoke", "wheelrim"}
        for y in range(64):
            for x in range(64):
                noise = rng.randrange(-5, 6)
                if wood:
                    grain = math.sin(y * 1.9 + math.sin(x / 14) * 1.6) * 6
                    grain += math.sin(y * .43 + math.sin(x / 29)) * 4
                    if material == "endgrain":
                        grain = math.sin(math.hypot(x - 29, y - 32) * 1.3) * 8
                    noise += grain
                else:
                    noise += math.sin(x * .31 + y * .25) * 1.5
                c = colors[material]
                im.putpixel((ox+x, oy+y), tuple(max(0, min(255, int(v+noise))) for v in c)+(255,))
        draw = ImageDraw.Draw(im)
        if wood and material != "endgrain":
            for n in range(9):
                y = oy + rng.randrange(4, 60)
                x = ox + rng.randrange(2, 22)
                draw.line((x, y, min(ox+61, x+rng.randrange(10, 35)), y), fill=tuple(max(0,v-17) for v in colors[material])+(255,))
        elif material in {"bands", "steel"}:
            for n in range(13):
                x, y = ox+rng.randrange(2, 60), oy+rng.randrange(2, 60)
                draw.line((x,y,x+2,y), fill=tuple(v+15 for v in colors[material])+(255,))
    data = io.BytesIO(); im.save(data, format="PNG")
    return im, data.getvalue()


class Model:
    def __init__(self):
        self.groups = []
        self.elements = []

    def group(self, name, parent=None, pivot=(0, 0, 0), role="static"):
        g = dict(name=name, parent=parent, pivot=list(pivot), role=role, cubes=[])
        self.groups.append(g)
        return g

    def cube(self, group, name, lo, hi, material, rotation=(0,0,0), pivot=None):
        lo, hi = list(map(float, lo)), list(map(float, hi))
        assert all(a < b for a,b in zip(lo,hi)), name
        ox, oy = TILES[material]
        size = np.array(hi)-lo
        dimensions = [(size[0],size[1]),(size[2],size[1]),(size[0],size[1]),
                      (size[2],size[1]),(size[0],size[2]),(size[0],size[2])]
        faces = {}
        for face,(w,h) in zip(FACES,dimensions):
            faces[face] = {"uv": [ox+2,oy+2,ox+2+min(59,max(2,w*2)),oy+2+min(59,max(2,h*2))], "texture":0}
        cube = dict(name=name, uuid=uid(name), type="cube", from_=lo, to=hi,
                    origin=list(pivot if pivot is not None else (np.array(lo)+hi)/2),
                    rotation=list(rotation), box_uv=False, autouv=0, rescale=False,
                    faces=faces, material=material, export=True, visibility=True)
        group["cubes"].append(cube); self.elements.append(cube)
        return cube

    def radial(self, group, name, center, radius, thickness, length, axis, material, segments=16):
        """Closed faceted ring of tangent cuboids; separate rim/ferrule/spoke pieces."""
        c = np.array(center,float)
        mid = radius-thickness/2
        width = 2*radius*math.tan(math.pi/segments)
        for i in range(segments):
            angle = i*360/segments
            if axis == "z":
                lo=c+[-width/2,mid-thickness/2,-length/2]; hi=c+[width/2,mid+thickness/2,length/2]
                rot=(0,0,angle)
            elif axis == "x":
                lo=c+[-length/2,mid-thickness/2,-width/2]; hi=c+[length/2,mid+thickness/2,width/2]
                rot=(angle,0,0)
            else:
                lo=c+[-width/2,-length/2,mid-thickness/2]; hi=c+[width/2,length/2,mid+thickness/2]
                rot=(0,angle,0)
            self.cube(group,f"{name}_{i:02}",lo,hi,material,rot,c)


def build():
    m=Model(); root=m.group("cannon_root")
    carriage=m.group("carriage","cannon_root")
    for side,sgn in [("left",-1),("right",1)]:
        trail=m.group(side+"_trail","carriage")
        # The long, splayed trails are the characteristic silhouette of the references.
        x=sgn*10.1
        m.cube(trail,side+"_trail_beam",[x-1.65,7.3,-26],[x+1.65,11.3,43.6],"walnut",
               (4.3,sgn*1.0,0),(x,10,-20))
        for z in [-18,1,23,40]:
            m.cube(trail,f"{side}_trail_strap_{z}",[x-1.78,10.8,z],[x+1.78,11.6,z+1.2],"hardware",
                   (4.3,sgn*1.0,0),(x,10,-20))
    m.cube(carriage,"rear_crosspiece",[-11.7,1.6,40.8],[11.7,5.2,44],"oak")
    m.cube(carriage,"forward_crossmember",[-11.8,8.4,-20],[11.8,11.2,-16],"oak")
    m.cube(carriage,"axle_bed",[-11.8,10.3,-11.5],[11.8,12.1,-2.5],"walnut")
    axle=m.group("axle","carriage",(0,10,-7))
    m.cube(axle,"transverse_axle",[-15.9,8.7,-8.3],[15.9,11.3,-5.7],"hardware")
    for side,sgn in [("left",-1),("right",1)]:
        c=np.array([sgn*13.6,10.,-7.])
        wheel=m.group(side+"_wheel","carriage",c,"wheel")
        m.radial(wheel,side+"_wood_rim",c,9.88,1.65,2.7,"x","wheelrim")
        m.radial(wheel,side+"_iron_tyre",c,9.98,.3,2.9,"x","hardware")
        for i in range(8):
            m.cube(wheel,f"{side}_spoke_{i}",c+[-.85,1.2,-.65],c+[.85,9.15,.65],"spoke",(i*45,0,0),c)
        m.radial(wheel,side+"_hub",c,2.4,2.4,4.1,"x","endgrain",12)
        m.radial(wheel,side+"_hub_cap",c+[sgn*2.06,0,0],1.25,1.25,.5,"x","steel",8)
    m.radial(carriage,"traverse_bearing",[0,12,-7],9.4,1.4,1.15,"y","hardware")
    yaw=m.group("aim_yaw","cannon_root",YAW_PIVOT,"yaw")
    cradle=m.group("upper_cradle","aim_yaw",YAW_PIVOT)
    m.cube(cradle,"rotating_saddle",[-8.7,12.45,-14],[8.7,13.6,0],"oak")
    for side,sgn in [("left",-1),("right",1)]:
        c=sgn*7.1
        m.cube(cradle,side+"_cheek",[c-1.45,13.5,-17],[c+1.45,26.3,5.3],"walnut")
        m.cube(cradle,side+"_cheek_bolster",[c-1.7,23.8,-10],[c+1.7,27,-4],"oak")
        m.cube(cradle,side+"_trunnion_cap",[c-1.8,27,-9],[c+1.8,27.65,-5],"hardware")
        for z in [-15,-1.0,3.6]:
            # Visible iron side plates and their peened bolts.
            face=c+sgn*1.5
            m.cube(cradle,f"{side}_cheek_plate_{z}",[face-.18,15,z],[face+.18,20,z+1.4],"hardware")
            for y in [16,19]:
                m.cube(cradle,f"{side}_bolt_{z}_{y}",[face-.3,y-.35,z+.35],[face+.3,y+.35,z+1.05],"steel")
    m.cube(cradle,"front_cradle_crosspiece",[-7.4,14,-16],[7.4,16,-13.5],"oak")
    pitch=m.group("barrel_pitch_pivot","aim_yaw",PIVOT,"pitch")
    recoil=m.group("barrel_recoil","barrel_pitch_pivot",PIVOT,"recoil")
    barrel=m.group("barrel","barrel_recoil",PIVOT)
    # The deep dark bore is real shell geometry, never a painted black disk at the muzzle.
    for i,(a,b,r) in enumerate([(-35.8,-33.8,3.7),(-33.8,-26,3.25),(-26,-13,3.4),
                              (-13,0,3.65),(0,9.5,4.0),(9.5,16.5,4.45),(16.5,20.8,4.6)]):
        m.radial(barrel,f"barrel_shell_{i}",[0,26,(a+b)/2],r,r-1.8,b-a,"z","gunmetal")
    for i,(z,r,w) in enumerate([(-35,4.03,1.6),(-32.8,3.65,.65),(5.2,4.42,1),
                              (10.8,4.92,1.25),(16.2,5.0,1.15),(20.1,4.85,.8)]):
        m.radial(barrel,f"reinforcing_band_{i}",[0,26,z],r,.38,w,"z","bands")
    # Rounded breech/cascabel made from progressive short polygonal sections.
    for i,(z,r,w) in enumerate([(21.3,4.4,1.0),(22.3,3.75,1.0),(23.2,2.7,.8),
                              (24,1.2,1.2),(25,1.85,.8),(25.8,1.5,.8),(26.3,.8,.4)]):
        m.radial(barrel,f"breech_{i}",[0,26,z],r,r,w,"z","gunmetal",12)
    m.radial(barrel,"bore_recess",[0,26,14.7],1.78,1.78,.25,"z","bore",12)
    # Trunnions rotate about their own common axis and stay seated at every pitch.
    for side,sgn in [("left",-1),("right",1)]:
        m.radial(pitch,side+"_trunnion",[sgn*5.95,26,-7],1.15,1.15,6.2,"x","bands",12)
    vent=m.group("ignition_point","barrel_recoil",[0,30.8,17])
    m.cube(vent,"touchhole_boss",[-.7,30.1,16.3],[.7,31,17.7],"hardware")
    m.group("muzzle_socket","barrel_recoil",MUZZLE,"socket")
    m.group("projectile_spawn","muzzle_socket",MUZZLE,"socket")
    m.group("muzzle_flash","muzzle_socket",MUZZLE,"socket")
    return m


def rotation(euler):
    x,y,z=map(math.radians,euler)
    rx=np.array([[1,0,0],[0,math.cos(x),-math.sin(x)],[0,math.sin(x),math.cos(x)]])
    ry=np.array([[math.cos(y),0,math.sin(y)],[0,1,0],[-math.sin(y),0,math.cos(y)]])
    rz=np.array([[math.cos(z),-math.sin(z),0],[math.sin(z),math.cos(z),0],[0,0,1]])
    return rz@ry@rx


def vertices(cube):
    a,b=np.array(cube["from_"]),np.array(cube["to"])
    v=np.array([[a[0],a[1],a[2]],[b[0],a[1],a[2]],[b[0],b[1],a[2]],[a[0],b[1],a[2]],
                [a[0],a[1],b[2]],[b[0],a[1],b[2]],[b[0],b[1],b[2]],[a[0],b[1],b[2]]])
    p=np.array(cube["origin"])
    return (v-p)@rotation(cube["rotation"]).T+p


def posed(m,cube,yaw=0,pitch=0,pitch_pivot=PIVOT,yaw_pivot=YAW_PIVOT):
    v=vertices(cube); group=next(g for g in m.groups if cube in g["cubes"])
    ancestors=[]; byname={g["name"]:g for g in m.groups}
    while group:
        ancestors.append(group["name"]); group=byname.get(group["parent"])
    if "barrel_pitch_pivot" in ancestors: v=(v-pitch_pivot)@rotation((pitch,0,0)).T+pitch_pivot
    if "aim_yaw" in ancestors: v=(v-yaw_pivot)@rotation((0,yaw,0)).T+yaw_pivot
    return v


def source(m,texture):
    groups={}
    for g in m.groups:
        groups[g["name"]]={"name":g["name"],"uuid":uid(g["name"]),"origin":g["pivot"],
                           "rotation":[0,0,0],"export":True,"visibility":True,"children":[c["uuid"] for c in g["cubes"]]}
    for g in m.groups:
        if g["parent"]: groups[g["parent"]]["children"].append(groups[g["name"]])
    elements=[]
    for c in m.elements:
        e={k:v for k,v in c.items() if k not in {"from_","material"}}
        e["from"]=c["from_"]; elements.append(e)
    return {"meta":{"format_version":"4.10","model_format":"geckolib_model","box_uv":False},
            "name":"cannon","model_identifier":"cannon","geo_name":"cannon","geckolib_modid":"britannia_mod",
            "geckolib_model_type":"Block","resolution":{"width":256,"height":256},
            "visible_box":[6,4,0],"elements":elements,"outliner":[groups["cannon_root"]],
            "textures":[{"name":"cannon.png","id":"0","uuid":uid("texture"),"path":"cannon.png",
                         "namespace":"britannia_mod","folder":"block","mode":"bitmap","saved":True,
                         "render_mode":"default","render_sides":"auto","particle":False,"visible":True,
                         "source":"data:image/png;base64,"+base64.b64encode(texture).decode()}],
            "animations":[]}


def gecko(m):
    bones=[]
    for g in m.groups:
        mirror=lambda p:[-p[0],p[1],p[2]]
        bone={"name":g["name"],"pivot":mirror(g["pivot"])}
        if g["parent"]: bone["parent"]=g["parent"]
        cubes=[]
        for c in g["cubes"]:
            a,b=c["from_"],c["to"]
            uv={face:{"uv":data["uv"][:2],"uv_size":[data["uv"][2]-data["uv"][0],data["uv"][3]-data["uv"][1]]} for face,data in c["faces"].items()}
            # Bedrock flips X; east/west exchange, up/down UV conventions follow the native exporter.
            uv["east"],uv["west"]=uv["west"],uv["east"]
            for face in ["up","down"]:
                entry=uv[face]; entry["uv"]=[entry["uv"][0]+entry["uv_size"][0],entry["uv"][1]+entry["uv_size"][1]]; entry["uv_size"]=[-v for v in entry["uv_size"]]
            cubes.append({"origin":[-b[0],a[1],a[2]],"size":[b[i]-a[i] for i in range(3)],
                          "pivot":mirror(c["origin"]),"rotation":[-c["rotation"][0],-c["rotation"][1],c["rotation"][2]],"uv":uv})
        if cubes: bone["cubes"]=cubes
        bones.append(bone)
    return {"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":"geometry.cannon",
            "texture_width":256,"texture_height":256,"visible_bounds_width":6,"visible_bounds_height":4,
            "visible_bounds_offset":[0,1.5,.25]},"bones":bones}]}


def audit(m,pitch_pivot=PIVOT,yaw_pivot=YAW_PIVOT,muzzle=MUZZLE):
    neutral_cubes=np.array([vertices(c) for c in m.elements])
    neutral=neutral_cubes.reshape((-1,3)); lo,hi=neutral.min(0),neutral.max(0)
    assert hi[0]-lo[0] <= 32.5 and hi[2]-lo[2] <= 80.5 and hi[1] <= 32, (lo,hi)
    assert len(m.elements)<=600
    intervals=sorted(set((round(c["from_"][2],9),round(c["to"][2],9)) for c in m.elements
                         if c["name"].startswith(("barrel_shell_","breech_"))))
    end=intervals[0][1]
    for start,stop in intervals[1:]:
        assert start<=end+1e-8,"Disconnected barrel/breech/cascabel section"
        end=max(end,stop)
    for c in m.elements:
        for face in c["faces"].values(): assert all(0<=u<=256 for u in face["uv"])
    byname={g["name"]:g for g in m.groups}
    yaw_names=set();pitch_names=set()
    for g in m.groups:
        ancestor=g;names=set()
        while ancestor:
            names.add(ancestor["name"]);ancestor=byname.get(ancestor["parent"])
        if "aim_yaw" in names: yaw_names.update(c["name"] for c in g["cubes"])
        if "barrel_pitch_pivot" in names: pitch_names.update(c["name"] for c in g["cubes"])
    yaw_mask=np.array([c["name"] in yaw_names for c in m.elements])
    pitch_mask=np.array([c["name"] in pitch_names for c in m.elements])
    swept=[]
    for yaw in np.linspace(-8,8,17):
        for pitch in np.linspace(0,30,31):
            p=neutral_cubes.copy()
            p[pitch_mask]=(p[pitch_mask]-pitch_pivot)@rotation((pitch,0,0)).T+pitch_pivot
            p[yaw_mask]=(p[yaw_mask]-yaw_pivot)@rotation((0,yaw,0)).T+yaw_pivot
            p=p.reshape((-1,3));swept.extend([p.min(0),p.max(0)])
    swept=np.array(swept)
    return {"schema":1,"units_per_block":16,"coordinate_system":"Blockbench +X right, +Y up, -Z muzzle-forward; source X mirrored by Bedrock export",
            "neutral_bounds":[lo.tolist(),hi.tolist()],"neutral_dimensions":(hi-lo).tolist(),
            "nominal_envelope_units":[32,32,80],"cubes":len(m.elements),"maximum_quads":len(m.elements)*6,"barrel_axial_continuity":"PASS",
            "barrel_pitch_pivot":pitch_pivot.tolist(),"yaw_pivot":yaw_pivot.tolist(),"muzzle_socket":muzzle.tolist(),
            "wheel_pivots":[[-13.6,10,-7],[13.6,10,-7]],
            "validation_poses_only":{"yaw_degrees":[-8,8],"pitch_degrees":[0,30],"sample_step_degrees":1,
                                     "swept_bounds":[swept.min(0).tolist(),swept.max(0).tolist()],
                                     "warning":"Art study, not approved gameplay aiming limits. Geometry overlap and native poses need separate review."},
            "sockets_follow":"aim_yaw -> barrel_pitch_pivot -> barrel_recoil -> muzzle_socket",
            "source_license":"Original generated geometry and textures; project All Rights Reserved. Three user-approved blueprint references, no UO art extraction."}


def verify_native(expected, native):
    """Check the real Blockbench exporter, including mirror/pivots/UVs, to its 5dp precision."""
    a=expected["minecraft:geometry"][0];b=native["minecraft:geometry"][0]
    for key in ["identifier","texture_width","texture_height"]: assert a["description"][key]==b["description"][key],key
    assert len(a["bones"])==len(b["bones"])
    count=0
    for x,y in zip(a["bones"],b["bones"]):
        assert x["name"]==y["name"] and x.get("parent")==y.get("parent"),x["name"]
        assert np.allclose(x["pivot"],y["pivot"],atol=.000011,rtol=0),x["name"]
        assert len(x.get("cubes",[]))==len(y.get("cubes",[])),x["name"]
        for p,q in zip(x.get("cubes",[]),y.get("cubes",[])):
            for key in ["origin","size","rotation"]:
                assert np.allclose(p.get(key,[0,0,0]),q.get(key,[0,0,0]),atol=.000011,rtol=0),(x["name"],key,p,q)
            if any(p["rotation"]): assert np.allclose(p["pivot"],q["pivot"],atol=.000011,rtol=0)
            for face in FACES:
                for key in ["uv","uv_size"]: assert np.allclose(p["uv"][face][key],q["uv"][face][key],atol=.000011,rtol=0),(x["name"],face,key)
            count+=1
    return {"bones":len(a["bones"]),"cubes":count,"tolerance_model_units":.000011,"status":"PASS"}


def main():
    # Historical C01 construction stays reproducible; the active revision owns current exports.
    if (CONTENT/"revisions/c01-r1/manifest.json").exists():
        from build_c01_r1_assets import main as active_main
        return active_main()
    parser=argparse.ArgumentParser();parser.add_argument("--check",action="store_true");args=parser.parse_args()
    m=build();im,texture=atlas();report=audit(m)
    native_path=CONTENT/"export/cannon-native.geo.json"
    runtime=encoded(gecko(m))
    native_check=None
    if native_path.exists():
        native_check=verify_native(gecko(m),json.loads(native_path.read_text()))
        runtime=native_path.read_bytes()
    outputs={CONTENT/"cannon.bbmodel":encoded(source(m,texture)),CONTENT/"cannon.png":texture,
             CONTENT/"export/cannon.geo.json":encoded(gecko(m)),
             ASSETS/"geo/cannon.geo.json":runtime,ASSETS/"textures/block/cannon.png":texture,
             ASSETS/"animations/cannon.animation.json":encoded({"format_version":"1.8.0","animations":{"animation.cannon.idle":{"loop":True,"animation_length":1,"bones":{}}}}),
             CONTENT/"geometry-audit.json":encoded(report)}
    manifest={str(p.relative_to(ROOT)).replace("\\","/"):hashlib.sha256(data).hexdigest() for p,data in outputs.items()}
    outputs[CONTENT/"art-manifest.json"]=encoded({"schema":1,"outputs":manifest,"generator":"tools/cannon/build_cannon_art.py",
        "native_export":native_check,"native_export_sha256":hashlib.sha256(runtime).hexdigest() if native_check else None,"scope":"C01 source/export, no gameplay"})
    for p,data in outputs.items():
        if args.check:
            assert p.read_bytes()==data, "Generated asset differs: "+str(p)
        else:
            p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(data)
    print(json.dumps({"check":args.check,"outputs":len(outputs),"geometry":report},indent=2))


if __name__=="__main__": main()
