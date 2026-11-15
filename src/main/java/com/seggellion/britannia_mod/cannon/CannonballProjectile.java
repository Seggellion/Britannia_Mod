package com.seggellion.britannia_mod.cannon;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

/** A non-explosive iron ball. C06 permits bounded recorded-tree conversion after protection vetoes; combat remains disabled. */
public final class CannonballProjectile extends Projectile {
    private static final EntityDataAccessor<Float> GRAVITY=SynchedEntityData.defineId(CannonballProjectile.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DRAG=SynchedEntityData.defineId(CannonballProjectile.class,EntityDataSerializers.FLOAT);
    private CannonBallistics.Parameters parameters=CannonBallistics.DEFAULTS;
    private UUID installation;
    private BlockPos cannonRoot=BlockPos.ZERO;
    private boolean committed;
    private boolean treeEligible;
    private boolean resolving;
    private com.seggellion.britannia_mod.cannon.tree.CannonTreeImpact.Result treeResult;
    private int flightTicks;
    private double travelled;
    private CannonFlightTrace.Result resolution;
    public CannonballProjectile(EntityType<? extends CannonballProjectile> type,Level l){super(type,l);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){b.define(GRAVITY,.05f);b.define(DRAG,.99f);}
    public void initialize(net.minecraft.server.level.ServerPlayer owner,CannonStructures.Installation e,CannonBallistics.Parameters p){
        treeEligible=com.seggellion.britannia_mod.cannon.tree.CannonTreeImpact.actor(owner.serverLevel(),owner);
        parameters=p;installation=e.id;cannonRoot=e.root;setOwner(owner);entityData.set(GRAVITY,(float)p.gravity());entityData.set(DRAG,(float)p.drag());
        var center=CannonModelSpace.muzzle(e.root,e.facing,e.aim().yaw(),e.aim().pitch());center(center);
        var direction=CannonModelSpace.forward(e.facing,e.aim().yaw(),e.aim().pitch());shoot(direction.x,direction.y,direction.z,(float)p.speed(),0);
    }
    public void commit(){committed=true;}
    public boolean committed(){return committed;}
    public boolean treeEligible(){return committed&&treeEligible;}
    public com.seggellion.britannia_mod.cannon.tree.CannonTreeImpact.Result treeResult(){return treeResult;}
    public int flightTicks(){return flightTicks;}
    public double travelled(){return travelled;}
    public CannonFlightTrace.Result resolution(){return resolution;}
    public Vec3 center(){return position().add(0,CannonBallistics.RADIUS,0);}
    private void center(Vec3 p){setPos(p.x,p.y-CannonBallistics.RADIUS,p.z);}
    private boolean ownBore(BlockPos p){
        if(!(level() instanceof ServerLevel l)||installation==null)return false;
        return l.getBlockState(p).is(CannonRegistry.CANNON.get())&&l.getBlockEntity(p) instanceof CannonMemberBlockEntity be
                &&installation.equals(be.installationId)&&cannonRoot.equals(be.root);
    }
    public CannonFlightTrace.Result traceInitial(ServerLevel l){return trace(l,center(),getDeltaMovement());}
    private CannonFlightTrace.Result trace(ServerLevel l,Vec3 from,Vec3 velocity){
        double allowance=Math.max(0,CannonBallistics.BORE_EXIT-travelled),length=velocity.length();
        if(allowance>0&&length>allowance){
            var split=from.add(velocity.scale(allowance/length));var first=CannonFlightTrace.trace(l,this,from,split,this::ownBore);
            return first.clear()?CannonFlightTrace.trace(l,this,split,from.add(velocity),p->false):first;
        }
        return CannonFlightTrace.trace(l,this,from,from.add(velocity),allowance>0?this::ownBore:p->false);
    }
    @Override public void tick(){
        if(level().isClientSide){super.tick();center(center().add(getDeltaMovement()));setDeltaMovement(CannonBallistics.nextVelocity(getDeltaMovement(),entityData.get(GRAVITY),entityData.get(DRAG)));updateRotation();return;}
        if(!committed||flightTicks>=parameters.lifetime()||travelled>=parameters.range()){resolve(new CannonFlightTrace.Result(CannonFlightTrace.Kind.LIMIT,center(),null,null));return;}
        var l=(ServerLevel)level();var from=center();var velocity=getDeltaMovement();double remaining=parameters.range()-travelled;
        if(velocity.length()>remaining)velocity=velocity.normalize().scale(remaining);
        var hit=trace(l,from,velocity);
        if(!hit.clear()){resolve(hit);return;}
        super.tick();flightTicks++;travelled+=velocity.length();center(from.add(velocity));
        setDeltaMovement(CannonBallistics.nextVelocity(velocity,parameters.gravity(),parameters.drag()));updateRotation();
        if(flightTicks%2==0)l.sendParticles(ParticleTypes.SMOKE,from.x,from.y,from.z,1,0,0,0,0);
    }
    private void resolve(CannonFlightTrace.Result hit){
        if(resolving||isRemoved())return;resolving=true;
        resolution=hit;center(hit.position());
        boolean cancelled=false;
        if(hit.entity()!=null)cancelled=net.neoforged.neoforge.event.EventHooks.onProjectileImpact(this,new EntityHitResult(hit.entity(),hit.position()));
        else if(hit.block()!=null){var v=getDeltaMovement();cancelled=net.neoforged.neoforge.event.EventHooks.onProjectileImpact(this,new BlockHitResult(hit.position(),Direction.getNearest(v.x,v.y,v.z).getOpposite(),hit.block(),false));}
        if(!cancelled&&hit.kind()==CannonFlightTrace.Kind.TREE&&hit.block()!=null)
            treeResult=com.seggellion.britannia_mod.cannon.tree.CannonTreeImpact.hit(this,hit.block());
        // A cancelled impact still stops safely; never continue through a protected target.
        // Deliberately do not call block.onProjectileHit / arrow damage or embedding behavior.
        if(!cancelled&&level() instanceof ServerLevel l&&hit.kind()!=CannonFlightTrace.Kind.UNLOADED&&hit.kind()!=CannonFlightTrace.Kind.BOUNDARY&&hit.kind()!=CannonFlightTrace.Kind.LIMIT)
            l.sendParticles(hit.kind()==CannonFlightTrace.Kind.WATER?ParticleTypes.SPLASH:ParticleTypes.SMOKE,hit.position().x,hit.position().y,hit.position().z,6,.12,.12,.12,.01);
        discard();
    }
    @Override public boolean canUsePortal(boolean allow){return false;}
    @Override public boolean mayBreak(Level l){return false;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<256*256;}
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps){setPos(x,y,z);setRot(yaw,pitch);}
    @Override protected void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);t.putInt("CannonFlightSchema",2);t.putBoolean("TreeEligible",treeEligible);t.putBoolean("Committed",committed);if(installation!=null)t.putUUID("Installation",installation);t.putLong("CannonRoot",cannonRoot.asLong());
        t.putInt("FlightTicks",flightTicks);t.putDouble("Travelled",travelled);t.putDouble("Speed",parameters.speed());t.putDouble("Gravity",parameters.gravity());t.putDouble("Drag",parameters.drag());t.putInt("Lifetime",parameters.lifetime());t.putDouble("Range",parameters.range());
    }
    @Override protected void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);try{
            if((t.getInt("CannonFlightSchema")!=1&&t.getInt("CannonFlightSchema")!=2)||!t.getBoolean("Committed")||!t.hasUUID("Installation"))throw new IllegalArgumentException();
            treeEligible=t.getInt("CannonFlightSchema")==2&&t.getBoolean("TreeEligible");
            parameters=new CannonBallistics.Parameters(t.getDouble("Speed"),t.getDouble("Gravity"),t.getDouble("Drag"),t.getInt("Lifetime"),t.getDouble("Range"));
            flightTicks=t.getInt("FlightTicks");travelled=t.getDouble("Travelled");if(flightTicks<0||flightTicks>parameters.lifetime()||!Double.isFinite(travelled)||travelled<0||travelled>parameters.range())throw new IllegalArgumentException();
            installation=t.getUUID("Installation");cannonRoot=BlockPos.of(t.getLong("CannonRoot"));entityData.set(GRAVITY,(float)parameters.gravity());entityData.set(DRAG,(float)parameters.drag());committed=true;
        }catch(RuntimeException invalid){committed=false;}
    }
}
