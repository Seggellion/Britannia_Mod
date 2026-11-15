"""Conservative continuous bounds and oriented-box separation for the actual rig.

The interval bound covers every angle in the C01 art domain. SAT separation is a
sampled structural check, not permission to aim through terrain or a C03 policy.
"""
import json
import math
import numpy as np
from build_cannon_art import build,vertices,posed,PIVOT,YAW_PIVOT,CONTENT


def roles(model):
    byname={g["name"]:g for g in model.groups};result={}
    for g in model.groups:
        names=set();current=g
        while current:
            names.add(current["name"]);current=byname.get(current["parent"])
        for c in g["cubes"]:result[c["name"]]=names
    return result


def interval(model,ancestors,pitch_pivot=PIVOT,yaw_pivot=YAW_PIVOT):
    PIVOT=pitch_pivot;YAW_PIVOT=yaw_pivot
    lows=[];highs=[];cp=math.cos(math.radians(30));sy=math.sin(math.radians(8));cy=math.cos(math.radians(8))
    for c in model.elements:
        v=vertices(c);lo=v.copy();hi=v.copy();names=ancestors[c["name"]]
        if "barrel_pitch_pivot" in names:
            dy=v[:,1]-PIVOT[1];dz=v[:,2]-PIVOT[2]
            lo[:,1]=PIVOT[1]+np.minimum(dy*cp,dy)-np.maximum(0,dz*.5)
            hi[:,1]=PIVOT[1]+np.maximum(dy*cp,dy)-np.minimum(0,dz*.5)
            lo[:,2]=PIVOT[2]+np.minimum(0,dy*.5)+np.minimum(dz*cp,dz)
            hi[:,2]=PIVOT[2]+np.maximum(0,dy*.5)+np.maximum(dz*cp,dz)
        if "aim_yaw" in names:
            xlo,xhi=lo[:,0]-YAW_PIVOT[0],hi[:,0]-YAW_PIVOT[0]
            zlo,zhi=lo[:,2]-YAW_PIVOT[2],hi[:,2]-YAW_PIVOT[2]
            xabs=np.maximum(abs(xlo),abs(xhi));zabs=np.maximum(abs(zlo),abs(zhi))
            lo[:,0]=YAW_PIVOT[0]+np.minimum(xlo*cy,xlo)-zabs*sy
            hi[:,0]=YAW_PIVOT[0]+np.maximum(xhi*cy,xhi)+zabs*sy
            lo[:,2]=YAW_PIVOT[2]+np.minimum(zlo*cy,zlo)-xabs*sy
            hi[:,2]=YAW_PIVOT[2]+np.maximum(zhi*cy,zhi)+xabs*sy
        lows.append(lo.min(0));highs.append(hi.max(0))
    return [np.array(lows).min(0).tolist(),np.array(highs).max(0).tolist()]


def axes(v):
    result=np.array([v[1]-v[0],v[3]-v[0],v[4]-v[0]])
    return result/np.linalg.norm(result,axis=1)[:,None]


def penetration(a,b):
    aa,bb=axes(a),axes(b)
    candidates=list(aa)+list(bb)+[np.cross(x,y) for x in aa for y in bb]
    for axis in candidates:
        length=np.linalg.norm(axis)
        if length<1e-8:continue
        axis=axis/length;pa=a@axis;pb=b@axis
        if min(pa.max(),pb.max())-max(pa.min(),pb.min())<=.025:return False
    return True


def main():
    if (CONTENT/"revisions/c01-r1/manifest.json").exists():
        from audit_c01_r1_geometry import main as active_main
        return active_main()
    model=build();ancestors=roles(model);bound=interval(model,ancestors)
    barrel=[c for c in model.elements if "barrel_recoil" in ancestors[c["name"]]]
    obstacles=[c for c in model.elements if "barrel_pitch_pivot" not in ancestors[c["name"]]]
    overlaps=[];cases=0
    for yaw in [-8,0,8]:
        for pitch in [0,10,20,30]:
            a=np.array([posed(model,c,yaw,pitch) for c in barrel]);b=np.array([posed(model,c,yaw,pitch) for c in obstacles])
            amin,amax=a.min(1),a.max(1);bmin,bmax=b.min(1),b.max(1)
            pairs=np.argwhere(np.all(np.minimum(amax[:,None],bmax[None])-np.maximum(amin[:,None],bmin[None])>.025,axis=2))
            for i,j in pairs:
                cases+=1
                if penetration(a[i],b[j]):overlaps.append({"yaw":yaw,"pitch":pitch,"barrel":barrel[i]["name"],"obstacle":obstacles[j]["name"]})
    report={"status":"PASS" if not overlaps else "FAIL","continuous_conservative_bounds_model_units":bound,
            "domain":{"yaw":[-8,8],"elevation":[0,30]},"method":"sin/cos interval enclosure of every cube vertex, then oriented-box SAT for sampled separation",
            "sampled_poses":12,"sat_candidates":cases,"overlap_tolerance_units":.025,"unexpected_barrel_support_intersections":overlaps,
            "intentional_contacts":"Trunnions and bearing caps excluded from barrel-obstacle collision; designed to be in contact.",
            "limit":"Not a terrain/protection/physical occupancy test; gameplay range and continuous moving collision policy belong to C03/C04."}
    (CONTENT/"clearance-audit.json").write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps(report,indent=2));assert not overlaps,"Inspect unexpected barrel/support penetration"


if __name__=="__main__":main()
