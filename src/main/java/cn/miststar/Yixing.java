package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Yixing extends PathfinderMob implements Specimen.Animated {
    static final String ID="yixing_civilian_species",DROP="yixing_greeting_chip";
    static final float WIDTH=1.6875f,HEIGHT=1.9375f;
    static DeferredHolder<EntityType<?>, EntityType<Yixing>> TYPE;
    private static final EntityDataAccessor<Integer> MOOD=SynchedEntityData.defineId(Yixing.class,EntityDataSerializers.INT);
    private int gift,cooldown,retreat,greeting;
    private UUID guest;
    private Vec3 course=Vec3.ZERO;
    private int pose,weight,preview=-1;

    static void register() {
        TYPE=Wildlife.animal(ID,Yixing::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,20).add(Attributes.MOVEMENT_SPEED,.135));
        Wildlife.item(DROP,Tile::new);
    }
    Yixing(EntityType<? extends Yixing> type,Level world) {
        super(type,world);
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MOOD,0);
    }
    @Override public boolean canBeLeashed() { return false; }
    static boolean habitat(EntityType<Yixing> type,ServerLevelAccessor w,MobSpawnType why,BlockPos pos,RandomSource rng) {
        var box=type.getSpawnAABB(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,box,null)
                && w.getBlockState(pos.below()).isFaceSturdy(w,pos.below(),Direction.UP)
                && w.getEntitiesOfClass(LivingEntity.class,box,Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,why,blockPosition(),random);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("YixingCooldown",cooldown);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        cooldown=Math.clamp(tag.getInt("YixingCooldown"),0,1200);
        // An unfinished invitation cannot outlive either participant.
        gift=retreat=greeting=0;
        guest=null;
        entityData.set(MOOD,0);
    }
    int mood() { return entityData.get(MOOD); }
    boolean invited(Player p) { return p.getUUID().equals(guest); }
    void preview(int form) {
        if (isAddedToLevel()) return;
        preview=pose=form;
        weight=form==0?0:8;
    }
    @Override public void previewTick(int tick) {
        preview=0;
        int goal=(tick/88)%5;
        if (goal!=pose && weight>0) weight--;
        else {
            pose=goal;
            if (pose!=0) weight=Math.min(8,weight+1);
        }
    }
    int poseIndex() { return pose; }
    int weight() { return weight; }
    int frame(float partial) {
        if (preview<0 && (pose==3 || pose==4)) return Math.floorMod(Math.round(walkAnimation.position(partial)*8),32);
        return Math.floorMod((int)((tickCount+partial)*(preview>=0?.39:pose==1?.7:.39)),32);
    }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide || preview>=0) return;
        int goal=mood();
        if (goal!=pose && weight>0) weight--;
        else {
            pose=goal;
            if (pose!=0) weight=Math.min(8,weight+1);
        }
    }
    private static Component message(String key) {return Component.translatable("message.miststar.yixing_civilian_species."+key);}
    private boolean near(Player p,double range) {
        return isAlive() && !isRemoved() && p.level()==level() && p.isAlive() && !p.isRemoved()
                && !p.isSpectator() && distanceToSqr(p)<=range*range && p.hasLineOfSight(this);
    }
    private void turn(Vec3 offset) {
        setYRot((float)Math.toDegrees(Math.atan2(-offset.x,offset.z)));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }
    private void pause(int mode) {
        setDeltaMovement(0,getDeltaMovement().y,0);
        entityData.set(MOOD,mode);
    }
    private void part() {guest=null;greeting=0;}
    private boolean offer(ServerPlayer p) {
        var sample=new ItemStack(Wildlife.get(DROP));
        var inventory=p.getInventory();
        if (inventory.getFreeSlot()<0 && inventory.getSlotWithRemainingSpace(sample)<0) return false;
        Survey.inventory(p);
        if (!inventory.add(sample)) return false;
        Survey.inventory(p);
        part();
        gift=40;
        cooldown=1200;
        pause(2);
        Wildlife.award(p,"return_the_greeting");
        return true;
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty() || !near(player,4))
            return super.mobInteract(player,hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        String result;
        if (!onGround() || isPassenger() || retreat>0 || gift>0 || guest!=null && !invited(p)) result="busy";
        else if (cooldown>0) result="later";
        else if (p.isShiftKeyDown()) {
            if (!invited(p)) result="first";
            else if (greeting>90) result="wait";
            else result=offer(p)?"gift":"full";
        } else {
            if (guest==null) {
                guest=p.getUUID();
                greeting=100;
                turn(p.position().subtract(position()));
                pause(1);
                project(p.serverLevel(),this,false,p);
            }
            result="greet";
        }
        p.displayClientMessage(message(result),true);
        return InteractionResult.CONSUME;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive()) {
            part();
            gift=0;
            retreat=40;
            Vec3 from=source.getSourcePosition();
            if(from!=null) course=position().subtract(from).multiply(1,0,1).normalize();
            entityData.set(MOOD,4);
        }
        return true;
    }
    // 行走只沿已有支撑面，不跨水、不下坠、不替来客改变地形
    boolean clearStep(Vec3 v) {
        var box=getBoundingBox().expandTowards(v);
        if (!ShimmerMoteColony.air(level(),box,this)) return false;
        for(var cell:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY-.05,box.minZ),
                BlockPos.containing(Math.nextDown(box.maxX),box.minY-.05,Math.nextDown(box.maxZ)))) {
            if (level().dimension()==Cocoon.KEY && !Cocoon.island(cell.getX(),cell.getZ())) return false;
            if (!level().getBlockState(cell).isFaceSturdy(level(),cell,Direction.UP)) return false;
        }
        return true;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var w=(ServerLevel)level();
        if (cooldown>0) cooldown--;
        if (!onGround() || isPassenger()) {part();gift=0;entityData.set(MOOD,0);return;}
        if (gift>0) {
            gift--;
            pause(2);
            return;
        }
        if (guest!=null) {
            if (--greeting>0 && w.getEntity(guest) instanceof ServerPlayer p && near(p,4)) {
                turn(p.position().subtract(position()));
                pause(1);
                return;
            }
            part();
        }
        double speed=.029;
        int state=3;
        if (course.horizontalDistanceSqr()<.001) course=Vec3.directionFromRotation(0,getYRot());
        if (retreat>0) {
            retreat--;
            speed=.093;
            state=4;
        } else {
            if ((tickCount+getId())%160>66) {pause(0);return;}
            if ((tickCount+getId())%41==0) course=course.yRot(random.nextFloat()*2.2f-1.1f);
        }
        if (!clearStep(course.scale(speed*3))) {
            course=course.yRot(2.29f);
            pause(state==4?4:0);
            return;
        }
        turn(course);
        entityData.set(MOOD,state);
        setDeltaMovement(course.scale(speed).add(0,getDeltaMovement().y,0));
    }
    private static final DustParticleOptions HELLO=new DustParticleOptions(new Vector3f(.50f,1,.84f),.69f);
    private static final DustParticleOptions THANKS=new DustParticleOptions(new Vector3f(1,.71f,.35f),.69f);
    private static final String[] OPEN={"...#...","#..#..#",".#...#.","..#.#..","...#..."};
    private static final String[] HEART={".##.##.","#..#..#",".#...#.","..#.#..","...#..."};
    // Only visible to nearby observers. The same short symbol is also used for the first welcome.
    static boolean visible(ServerPlayer viewer,LivingEntity who,Vec3 center) {
        if (!viewer.isAlive() || viewer.isSpectator() || viewer.level()!=who.level() || viewer.distanceToSqr(who)>100
                || viewer!=who && !viewer.hasLineOfSight(who)) return false;
        return who.level().clip(new ClipContext(viewer.getEyePosition(),center,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,viewer)).getType()==HitResult.Type.MISS;
    }
    static int project(ServerLevel world,LivingEntity who,boolean thanks,ServerPlayer only) {
        var direction=Vec3.directionFromRotation(0,who.getYRot());
        var right=new Vec3(direction.z,0,-direction.x);
        var center=who.getEyePosition().add(direction.scale(.98)).add(0,-.10,0);
        var box=new AABB(center,center).inflate(.38,.26,.38);
        if (!CanopyFanbackGiant.loaded(world,box) || !world.noCollision(who,box) || world.containsAnyLiquid(box)
                || world.clip(new ClipContext(who.getEyePosition(),center,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,who)).getType()!=HitResult.Type.MISS) return 0;
        var symbol=thanks?HEART:OPEN;
        int seen=0;
        for (var viewer:world.players()) {
            if (only!=null && only!=viewer || !visible(viewer,who,center)) continue;
            for (int y=0;y<symbol.length;y++) for (int x=0;x<7;x++) if (symbol[y].charAt(x)=='#') {
                var at=center.add(right.scale((x-3)*.113)).add(0,(2-y)*.113,0);
                world.sendParticles(viewer,thanks?THANKS:HELLO,false,at.x,at.y,at.z,1,0,0,0,0);
            }
            if (++seen>=12) break;
        }
        return seen;
    }
    static final class Tile extends Item {
        Tile() { super(new Properties().stacksTo(1)); }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag) {
            lines.add(message("hint"));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player user,InteractionHand hand) {
            var stack=user.getItemInHand(hand);
            if (user instanceof ServerPlayer p && !p.isSpectator() && p.isAlive() && !p.getCooldowns().isOnCooldown(this)) {
                boolean thanks=p.isShiftKeyDown();
                int sent=project(p.serverLevel(),p,thanks,null);
                p.displayClientMessage(message(sent==0?"blocked":thanks?"thanks":"welcome"),true);
                p.getCooldowns().addCooldown(this,sent==0?6:40);
            }
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
    }
}
