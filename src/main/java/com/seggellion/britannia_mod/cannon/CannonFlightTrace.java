package com.seggellion.britannia_mod.cannon;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Bounded swept ball enclosure. Check every touched chunk before any terrain read. */
public final class CannonFlightTrace {
    public enum Kind { MISS,BLOCK,TREE,VEGETATION,WATER,FLUID,ENTITY,UNLOADED,BOUNDARY,LIMIT }
    public record Result(Kind kind,Vec3 position,BlockPos block,Entity entity) {
        public boolean clear(){return kind==Kind.MISS;}
    }
    public static Optional<Vec3> intersection(AABB shape,Vec3 from,Vec3 to){return shape.contains(from)?Optional.of(from):shape.clip(from,to);}
    public static Result trace(ServerLevel l,Entity projectile,Vec3 from,Vec3 to,Predicate<BlockPos> ignoreOwnBore){
        if(!finite(from)||!finite(to)||from.distanceToSqr(to)>CannonBallistics.MAX_SPEED*CannonBallistics.MAX_SPEED+1e-7)return new Result(Kind.LIMIT,from,null,null);
        double r=CannonBallistics.RADIUS;
        var area=new AABB(from,to).inflate(r);int x0=Mth.floor(area.minX)-1,x1=Mth.floor(area.maxX)+1,y0=Math.max(l.getMinBuildHeight(),Mth.floor(area.minY)-1),y1=Math.min(l.getMaxBuildHeight()-1,Mth.floor(area.maxY)+1),z0=Mth.floor(area.minZ)-1,z1=Mth.floor(area.maxZ)+1;
        if((long)(x1-x0+1)*(y1-y0+1)*(z1-z0+1)>512)return new Result(Kind.LIMIT,from,null,null);
        if(area.minY<l.getMinBuildHeight()||area.maxY>=l.getMaxBuildHeight()||!l.getWorldBorder().isWithinBounds(area))return new Result(Kind.BOUNDARY,from,null,null);
        for(int cx=x0>>4;cx<=x1>>4;cx++)for(int cz=z0>>4;cz<=z1>>4;cz++)if(l.getChunkSource().getChunkNow(cx,cz)==null)return new Result(Kind.UNLOADED,from,null,null);
        Result best=new Result(Kind.MISS,to,null,null);double distance=Double.POSITIVE_INFINITY;
        for(int x=x0;x<=x1;x++)for(int y=y0;y<=y1;y++)for(int z=z0;z<=z1;z++){
            var p=new BlockPos(x,y,z);if(ignoreOwnBore.test(p))continue;var state=l.getBlockState(p);var fluid=state.getFluidState();
            var boxes=new ArrayList<AABB>();Kind kind;
            if(!fluid.isEmpty()){
                kind=fluid.is(FluidTags.WATER)?Kind.WATER:Kind.FLUID;boxes.add(new AABB(0,0,0,1,fluid.getHeight(l,p),1));
            }else{
                if(state.isAir())continue;
                kind=state.is(BlockTags.LOGS)||state.is(BlockTags.LEAVES)?Kind.TREE:state.getBlock() instanceof BushBlock?Kind.VEGETATION:Kind.BLOCK;
                var shape=state.getCollisionShape(l,p,CollisionContext.empty());if(shape.isEmpty())shape=state.getShape(l,p,CollisionContext.empty());boxes.addAll(shape.toAabbs());
            }
            for(var box:boxes){var hit=intersection(box.move(x,y,z).inflate(r),from,to);if(hit.isPresent()){
                double d=from.distanceToSqr(hit.get());if(d<distance){distance=d;best=new Result(kind,hit.get(),p,null);}
            }}
        }
        var actors=l.getEntities(projectile,area.inflate(1),a->!a.isSpectator()&&!a.isRemoved()&&a.canBeHitByProjectile());
        if(actors.size()>128)return new Result(Kind.LIMIT,from,null,null);
        for(var actor:actors){var hit=intersection(actor.getBoundingBox().inflate(r),from,to);if(hit.isPresent()){
            double d=from.distanceToSqr(hit.get());if(d<distance){distance=d;best=new Result(Kind.ENTITY,hit.get(),null,actor);}
        }}return best;
    }
    private static boolean finite(Vec3 v){return Double.isFinite(v.x)&&Double.isFinite(v.y)&&Double.isFinite(v.z)&&Math.abs(v.x)<=30_000_000&&Math.abs(v.z)<=30_000_000;}
    private CannonFlightTrace(){}
}
