"""Complete half-degree pose-grid SAT audit plus continuous conservative terrain/reservation bounds."""
import json,time
import numpy as np
from build_c01_r1_assets import ROOT,REVISION,build,roles,PIVOT,YAW_PIVOT,vertices,rotation,measurements
from audit_cannon_clearance import interval,penetration

def main():
    start=time.perf_counter();model=build();r=roles(model);v=np.array([vertices(c) for c in model.elements])
    pitch=np.array(['barrel_pitch_pivot' in r[c['name']] for c in model.elements]);yaw=np.array(['aim_yaw' in r[c['name']] for c in model.elements])
    barrel=np.array(['barrel_recoil' in r[c['name']] for c in model.elements]);obstacle=~pitch
    bnames=[c['name'] for c in model.elements if 'barrel_recoil' in r[c['name']]];onames=[c['name'] for c in model.elements if 'barrel_pitch_pivot' not in r[c['name']]]
    overlaps=[];candidates=0;minimum_y=float('inf');sampled=0
    for y in np.arange(-8,8.01,.5):
        for p in np.arange(0,30.01,.5):
            points=v.copy();points[pitch]=(points[pitch]-PIVOT)@rotation((p,0,0)).T+PIVOT;points[yaw]=(points[yaw]-YAW_PIVOT)@rotation((0,y,0)).T+YAW_PIVOT
            a,b=points[barrel],points[obstacle];minimum_y=min(minimum_y,float(a[:,:,1].min()));sampled+=1
            amin,amax=a.min(1),a.max(1);bmin,bmax=b.min(1),b.max(1)
            pairs=np.argwhere(np.all(np.minimum(amax[:,None],bmax[None])-np.maximum(amin[:,None],bmin[None])>.025,axis=2))
            for i,j in pairs:
                candidates+=1
                if penetration(a[i],b[j]):overlaps.append({'yaw':float(y),'elevation':float(p),'barrel':bnames[i],'obstacle':onames[j]})
    continuous=interval(model,r,PIVOT,YAW_PIVOT);local=(np.array(continuous)/16)+[1,0,2.25]
    assert np.all(local[0]>=[0,0,-1]) and np.all(local[1]<=[2,3,5]),local
    bv=v[barrel].reshape(-1,3);dy=bv[:,1]-PIVOT[1];dz=bv[:,2]-PIVOT[2]
    ground=float((PIVOT[1]+np.minimum(dy*np.cos(np.pi/6),dy)-np.maximum(0,dz*.5)).min())
    assert ground>0,'Continuous barrel/terrain intersection'
    report={'status':'PASS' if not overlaps else 'FAIL','revision':'c01-r1','sampled_poses':sampled,'yaw':[-8,8],'elevation':[0,30],'step_degrees':.5,'sat_candidates':candidates,'unexpected_barrel_support_intersections':overlaps,'overlap_tolerance_model_units':.025,'continuous_conservative_bounds_model_units':continuous,'continuous_reservation_bounds_blocks':local.tolist(),'barrel_ground_minimum_sampled_units':minimum_y,'barrel_ground_continuous_lower_bound_units':ground,'intentional_contacts':'The unchanged trunnion axes engage the lowered bearing blocks/caps. Trunnions are excluded from barrel-shell/support SAT, as in C01.','elapsed_seconds':time.perf_counter()-start,'measurements':measurements(model)}
    path=REVISION/'clearance-audit.json';path.write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8',newline='\n')
    print(json.dumps({k:v for k,v in report.items() if k!='measurements'},indent=2));assert not overlaps,'Inspect actual moving barrel/support penetration'
if __name__=='__main__':main()
