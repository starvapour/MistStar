package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.AbstractSchoolingFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class RiverFish extends AbstractSchoolingFish implements HarvestAnimal.Target {
    @Override public int harvestRemaining(Vec3 hit) { return striped()?roeWait:0; }

    RiverFish(EntityType<? extends RiverFish> type,Level world) { super(type,world); }
    boolean golden() { return getType()==Wildlife.GOLD.get(); }
    boolean striped() { return getType()==Wildlife.MUD.get(); }
    @Override public int getMaxSchoolSize() { return golden()?3:8; }
    @Override protected SoundEvent getFlopSound() { return SoundEvents.SALMON_FLOP; }
    @Override public ItemStack getBucketItemStack() {
        return golden()?new ItemStack(Wildlife.get("canopy_fish_bucket")):ItemStack.EMPTY;
    }
    @Override public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        if (golden()) FishNursery.save(this,bucket);
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        if (golden()) FishNursery.load(this,tag);
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!golden() && player.getItemInHand(hand).is(Items.WATER_BUCKET)) return InteractionResult.PASS;
        return super.mobInteract(player,hand);
    }
    boolean clinging() {
        if (!golden() || !onGround() || isInWater()) return false;
        var floor=getBlockStateOn();
        return floor.is(BlockTags.LOGS) || floor.is(BlockTags.PLANKS) || floor.getBlock() instanceof Shore.Canopy;
    }
    @Override public void aiStep() {
        // 腹盘附木时压住原版离水弹跳
        boolean grip=clinging();
        if (grip) setOnGround(false);
        super.aiStep();
        if (!(level() instanceof ServerLevel world) || !isAlive() || isNoAi()) return;
        var p=blockPosition();
        if (grip) {
            var water=BlockPos.findClosestMatch(p,4,1,world::isWaterAt);
            Vec3 toward=water.map(q->Vec3.atCenterOf(q).subtract(position()).multiply(1,0,1).normalize()).orElse(Vec3.ZERO);
            setDeltaMovement(toward.scale(.045).add(0,-.08,0));
            return;
        }
        if (roeWait>0) roeWait--;
        if (airTicks>0) { spray(world); return; }
        if (golden() || !isInWater() || getLastHurtByMob()!=null) return;
        var current=world.getFluidState(p).getFlow(world,p);
        if (current.horizontalDistanceSqr()>.001 && tickCount%10==0)
            getNavigation().moveTo(getX()-current.x*3,getY(),getZ()-current.z*3,1.2);
        if (!striped() || roeWait>0 || tickCount%120!=0 || !world.isEmptyBlock(p.above()) || !world.isEmptyBlock(p.above(2))) return;
        tryLeap(world,p);
    }

    private int roeWait,airTicks;
    private BlockPos targetRock;
    private Direction bank;
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (striped()) tag.putInt("UntilShoreRoe",roeWait);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        roeWait=Math.clamp(tag.getInt("UntilShoreRoe"),0,HarvestAnimal.SHORE_ROE.max);
        airTicks=0;
    }

    boolean tryLeap(ServerLevel world,BlockPos p) {
        if (!striped() || airTicks!=0 || roeWait>0 || !isInWater() || !world.isWaterAt(p)) return false;
        for (var dir:Direction.Plane.HORIZONTAL) {
            var rock=p.relative(dir,2).above();
            if (!MudstripeRoe.room(world,rock,dir.getOpposite())) continue;
            getNavigation().stop();
            targetRock=rock;
            bank=dir;
            airTicks=4;
            faceBank();
            setDeltaMovement(0,.41,0);
            world.broadcastEntityEvent(this,(byte)61);
            return true;
        }
        return false;
    }
    private void faceBank() {
        setYRot(bank.toYRot());
        yBodyRot=yHeadRot=getYRot();
    }
    private Vec3 mouth() {
        float progress=4/14f,twist=(float)Math.sin(progress*Math.PI);
        float speed=Math.min(1,.28f+(float)getDeltaMovement().length()*5);
        var body=MudstripeFishGeometry.pose(MudstripeFishGeometry.SECTIONS.get(0),tickCount,speed,progress,twist);
        var head=MudstripeFishGeometry.pose(MudstripeFishGeometry.SECTIONS.get(1),tickCount,speed,progress,twist);
        var m=MudstripeFishGeometry.combine(MudstripeFishGeometry.matrix(body),MudstripeFishGeometry.matrix(head));
        var lip=new Vec3(m[3]-8.94*m[2]+.48*m[1],-m[7]+8.94*m[6]-.48*m[5],m[11]-8.94*m[10]+.48*m[9]);
        return position().add(0,getBbHeight()*.5,0).add(lip.scale(MudstripeFishGeometry.SCALE*getScale()/16)
                .yRot((float)Math.toRadians(180-getYRot())));
    }
    void spray(ServerLevel world) {
        if (airTicks<=0) return;
        if (getLastHurtByMob()!=null) { airTicks=0; return; }
        faceBank();
        if (--airTicks>0) return;
        var from=mouth();
        var end=MudstripeRoe.at(targetRock,bank.getOpposite()).add(0,.45,0);
        if (from.y<targetRock.getY() || from.distanceToSqr(end)>4 || !world.isEmptyBlock(BlockPos.containing(from))
                || world.clip(new net.minecraft.world.level.ClipContext(from,end,net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE,this)).getType()!=net.minecraft.world.phys.HitResult.Type.MISS
                || !MudstripeRoe.attach(world,targetRock,bank.getOpposite())) return;
        roeWait=HarvestAnimal.SHORE_ROE.duration(random);
        var egg=new ItemParticleOption(ParticleTypes.ITEM,new ItemStack(Wildlife.get(MudstripeRoe.ITEM)));
        for (int i=0;i<6;i++) {
            double f=i/6.0;
            var spot=from.lerp(end,f).add(0,.44*f*(1-f),0);
            world.sendParticles(egg,spot.x,spot.y,spot.z,1,0,0,0,0);
        }
    }
    int leap=-100;
    @Override public void handleEntityEvent(byte event) {
        if (event==61) leap=tickCount;
        else super.handleEntityEvent(event);
    }
}
