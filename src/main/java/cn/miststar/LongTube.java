package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.entity.PartEntity;

/** 第29、30、180章。成体沿南北向贴底，分段只转发接触和调查。 */
final class LongTube {
    static final float WIDTH=2.9375f,HEIGHT=2.4375f,LENGTH=29.9375f;
    static final String FLUID="porous_tubeworm_exuded_fluid";
    static final int REST=2400;

    static AABB box(Vec3 center,float scale){
        return EntityDimensions.scalable(WIDTH*scale,HEIGHT*scale).makeBoundingBox(center)
                .inflate(0,0,(LENGTH-WIDTH)*scale/2);
    }
    static boolean open(ServerLevelAccessor w,CurrentAnimal mob,AABB b,Player actor,boolean crowded){
        var a=BlockPos.containing(b.minX,b.minY,b.minZ);
        var z=BlockPos.containing(Math.nextDown(b.maxX),Math.nextDown(b.maxY),Math.nextDown(b.maxZ));
        if(w.isOutsideBuildHeight(a) || w.isOutsideBuildHeight(z) || !w.hasChunksAt(a,z)
                || !w.getWorldBorder().isWithinBounds(a) || !w.getWorldBorder().isWithinBounds(z))return false;
        for(var q:BlockPos.betweenClosed(a,z))
            if(!w.isWaterAt(q) || actor!=null && !actor.level().mayInteract(actor,q))return false;
        if(!w.noCollision(mob,b))return false;
        return !crowded || w.getEntitiesOfClass(CurrentAnimal.class,b.inflate(1,0,15),
                other->other!=mob && other.tube() && other.isAlive() && b.intersects(other.getBoundingBox())).isEmpty();
    }
    static int summon(ServerPlayer player,BlockPos base){
        var w=player.serverLevel();
        if(!w.hasChunkAt(base) || !w.isWaterAt(base))return AdminFeather.fail(player,"aim_water");
        for(int i=0;i<2 && !w.isWaterAt(base.above(2)) && w.isWaterAt(base.below());i++)base=base.below();
        var point=Vec3.atBottomCenterOf(base);
        var mob=Wildlife.POROUS.get().create(w);
        if(mob==null || !open(w,mob,box(point,1),player,true))return AdminFeather.fail(player,CurrentAnimal.TUBE+"_fail",base.toShortString(),3,31,3);
        mob.fullSize(true);
        mob.moveTo(point);
        mob.alignTube();
        if(!w.addFreshEntity(mob))return AdminFeather.fail(player,CurrentAnimal.TUBE+"_fail",base.toShortString(),3,31,3);
        player.displayClientMessage(Component.translatable("specimen.miststar.porous_tubeworm.1"),true);
        return 1;
    }
    static final class Segment extends PartEntity<CurrentAnimal> {
        final int index;
        Segment(CurrentAnimal parent,int i){super(parent);index=i;refreshDimensions();}
        @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder b){}
        @Override protected void addAdditionalSaveData(CompoundTag t){}
        @Override protected void readAdditionalSaveData(CompoundTag t){}
        @Override public EntityDimensions getDimensions(Pose p){
            var parent=getParent();
            if(parent==null || !parent.fullSize())return EntityDimensions.scalable(.01f,.01f);
            return EntityDimensions.scalable(WIDTH*parent.getScale(),HEIGHT*parent.getScale());
        }
        @Override public boolean isPickable(){return getParent().fullSize() && getParent().isAlive();}
        @Override public boolean is(Entity e){return e==this || e==getParent();}
        @Override public boolean hurt(DamageSource src,float damage){return isPickable() && getParent().hurt(src,damage);}
        @Override public InteractionResult interact(Player player,InteractionHand hand){
            return isPickable() && getBoundingBox().distanceToSqr(player.getEyePosition())<=25
                    ?getParent().interact(player,hand):InteractionResult.PASS;
        }
    }
    // 组织液接触流水后用短暂的微小电弧显示流向，不给生物电伤
    static final class Electrolyte extends Item {
        Electrolyte(){super(new Properties());}
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand){
            var item=player.getItemInHand(hand);
            var hit=getPlayerPOVHitResult(w,player,ClipContext.Fluid.ANY);
            var p=hit.getBlockPos();
            if(hit.getType()!=HitResult.Type.BLOCK || player.isSpectator() || !player.mayBuild()
                    || !w.hasChunksAt(p.offset(-2,-2,-2),p.offset(2,2,2)) || !w.mayInteract(player,p)
                    || !w.getFluidState(p).is(FluidTags.WATER))return InteractionResultHolder.pass(item);
            if(w instanceof ServerLevel server)trace(server,player,p,item);
            return InteractionResultHolder.sidedSuccess(item,w.isClientSide);
        }

        static boolean trace(ServerLevel w,Player player,BlockPos p,ItemStack stack){
            var water=w.getFluidState(p);
            if(!water.is(FluidTags.WATER) || !stack.is(Wildlife.get(FLUID)))return false;
            Vec3 v=water.getFlow(w,p);
            if(v.lengthSqr()<.001){
                player.displayClientMessage(Component.translatable("message.miststar.tube.still"),true);
                return false;
            }
            Vec3 start=p.getCenter().add(0,water.getHeight(w,p)-.43,0);
            for(int i=0;i<=9;i++){
                var point=start.add(v.scale((i-3)*.1));
                w.sendParticles(ParticleTypes.ELECTRIC_SPARK,point.x,point.y,point.z,1,.013,.015,.013,.003);
            }
            Direction dir=Direction.getNearest(v.x,v.y,v.z);
            player.displayClientMessage(Component.translatable("message.miststar.tube."+dir.getName()),true);
            stack.consume(1,player);
            Wildlife.award(player,"follow_the_current");
            return true;
        }
    }
}
