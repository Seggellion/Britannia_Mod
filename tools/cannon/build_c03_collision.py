"""Conservative neutral collision on a 1/16-block grid, derived from the accepted source cubes."""
from pathlib import Path
import argparse,hashlib,json,math
import numpy as np
from build_cannon_art import ROOT,vertices
from build_c01_r1_assets import build,REVISION

def main():
    parser=argparse.ArgumentParser();parser.add_argument('--check',action='store_true');args=parser.parse_args()
    occupied=np.zeros((32,32,80),dtype=bool)
    for cube in build().elements:
        points=vertices(cube)+np.array([16,0,36])
        lo=np.floor(points.min(0)+1e-8).astype(int);hi=np.ceil(points.max(0)-1e-8).astype(int)
        assert np.all(lo>=0) and np.all(hi<=[32,32,80])
        occupied[lo[0]:hi[0],lo[1]:hi[1],lo[2]:hi[2]]=True
    # Greedy disjoint cuboids. Quantization encloses source-box AABBs, never shrinks them.
    rest=occupied.copy();boxes=[]
    while rest.any():
        x,y,z=np.argwhere(rest)[0];x1=x+1;y1=y+1;z1=z+1
        while x1<32 and rest[x1,y,z]:x1+=1
        while z1<80 and rest[x:x1,y,z1].all():z1+=1
        while y1<32 and rest[x:x1,y1,z:z1].all():y1+=1
        boxes.append([int(x),int(y),int(z),int(x1),int(y1),int(z1)])
        rest[x:x1,y:y1,z:z1]=False
    lines=['package com.seggellion.britannia_mod.cannon;','',
           'import net.minecraft.core.*;','import net.minecraft.world.phys.*;','import net.minecraft.world.phys.shapes.*;',
           '/** Generated neutral source-cube enclosure; empty clearance cells have no physical shape. */',
           'public final class CannonCollision {','    private static final int[][] BOXES={']
    lines.extend('        {'+','.join(map(str,b))+'},' for b in boxes)
    lines+=['    };','    private static final VoxelShape[][] SHAPES=new VoxelShape[4][CannonGeometry.CELLS];',
            '    static { for(var facing:Direction.Plane.HORIZONTAL)for(int part=0;part<CannonGeometry.CELLS;part++) {',
            '        var cell=CannonGeometry.cell(BlockPos.ZERO,facing,part);var cellBox=new AABB(cell);VoxelShape shape=Shapes.empty();',
            '        for(var b:BOXES) {',
            '            var world=CannonGeometry.worldBounds(BlockPos.ZERO,facing,new AABB(b[0]/16d,b[1]/16d,b[2]/16d,b[3]/16d,b[4]/16d,b[5]/16d));',
            '            if(world.intersects(cellBox))shape=Shapes.or(shape,Shapes.create(world.intersect(cellBox).move(-cell.getX(),-cell.getY(),-cell.getZ())));',
            '        }SHAPES[facing.get2DDataValue()][part]=shape.optimize();',
            '    }}','    private CannonCollision() {}',
            '    public static VoxelShape shape(Direction facing,int part) {',
            '        CannonGeometry.local(part);if(facing==null||!facing.getAxis().isHorizontal())throw new IllegalArgumentException("Horizontal cannon facing");',
            '        return SHAPES[facing.get2DDataValue()][part];','    }','}']
    source=('\n'.join(lines)+'\n').encode()
    audit={'status':'PASS','pose':'C01-R1 neutral enclosure; C04 role-aware source supplies moving collision',
           'grid_units_per_block':16,'occupied_voxels':int(occupied.sum()),'disjoint_boxes':len(boxes),
           'reservation_local_blocks':[[0,0,-1],[2,3,5]],'reserved_cells':36,'support_cells':10,
           'method':'Outward quantized AABBs of each rotated source cuboid; conservative physical approximation, not a giant solid bounding box',
           'maximum_quantization_growth_units':1,'source_sha256':hashlib.sha256((ROOT/'content/cannon/cannon.bbmodel').read_bytes()).hexdigest()}
    for p,data in [(ROOT/'src/main/java/com/seggellion/britannia_mod/cannon/CannonCollision.java',source),
                   (REVISION/'collision-neutral.json',(json.dumps(audit,indent=2)+'\n').encode())]:
        if args.check:assert p.read_bytes()==data,p
        else:p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(data)
    print(json.dumps(audit))
if __name__=='__main__':main()
