package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class RoamingReef extends WaterAnimal {
    enum Form {
        MOUND(.85f/.95f), TABLE(.48f), TWIN(.87f), ARCH(.74f);

        final float aspect;
        Form(float aspect) { this.aspect=aspect; }
    }
    private static final Form[] FORMS=Form.values();
    private static final float[] WIDTH={.95f,2.45f,3.95f,6.15f};
    private static final EntityDataAccessor<Integer> PROFILE=SynchedEntityData.defineId(RoamingReef.class,EntityDataSerializers.INT);
    private static final ResourceLocation ABYSS=ResourceLocation.fromNamespaceAndPath("miststar","abyss");
    static final String ID="roaming_reef", FRAGMENT="roaming_reef_fragment";
    static final int PLANT_COST=4;
    static final int ROAM=0, FRESH=1, DIVIDING=2, ARRIVING=3, SETTLED=4;
    static final int BUILD=1200, TREMOR=60, FINAL_LEG=600;
    private static final EntityDataAccessor<Integer> CYCLE=SynchedEntityData.defineId(RoamingReef.class,EntityDataSerializers.INT);
    private static final ResourceLocation SHELF=ResourceLocation.fromNamespaceAndPath("miststar","rainbow_shelf");
    private int left, nextChange, tremorBegan;
    float vibration(float age){return Math.clamp((age-tremorBegan)/TREMOR,0f,1f);}
    private java.util.UUID observer;
    private boolean wild;
    private RoamingReef destination;

    int stage(){return entityData.get(CYCLE);}
    int tier(){return entityData.get(PROFILE)/FORMS.length;}
    boolean hosts(){return stage()==ROAM || stage()==DIVIDING;}
    @Override public boolean isPushable(){return stage()==ROAM && super.isPushable();}
    @Override public boolean canBeLeashed(){return stage()==ROAM && super.canBeLeashed();}
    @Override protected void pushEntities(){if(stage()==ROAM)super.pushEntities();}
    private void change(int phase,int ticks){
        left=ticks;
        destination=null;
        var point=position();
        entityData.set(CYCLE,phase);
        setPos(point);
        setDeltaMovement(Vec3.ZERO);
        heading=Vec3.ZERO;
    }
    void cyclePreview(int form){
        if(isAddedToLevel())return;
        entityData.set(PROFILE,form==1?0:form==2?10:form==3?9:0);
        change(form==1?FRESH:form==2?DIVIDING:form==3?SETTLED:ROAM,0);
    }
    private static boolean nativeSea(ServerLevel world,BlockPos p){
        if(!PlanetEcology.nativeWorld(world))return false;
        var biome=world.getBiome(p);
        return biome.is(ABYSS) || biome.is(SHELF);
    }
    private static boolean clear(ServerLevel w,RoamingReef reef,AABB box,Player actor,boolean checkReefs){
        var a=BlockPos.containing(box.minX,box.minY,box.minZ);
        var b=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        if(w.isOutsideBuildHeight(a) || w.isOutsideBuildHeight(b) || !w.hasChunksAt(a,b)
                || !w.getWorldBorder().isWithinBounds(a) || !w.getWorldBorder().isWithinBounds(b))return false;
        for(var cell:BlockPos.betweenClosed(a,b)){
            if(!w.isWaterAt(cell) || actor!=null && !w.mayInteract(actor,cell))return false;
        }
        return w.noCollision(reef,box) && (!checkReefs || w.getEntitiesOfClass(RoamingReef.class,box.inflate(4),
                other->other!=reef && other.isAlive() && other.getBoundingBox().intersects(box)).isEmpty());
    }
    private static boolean ground(ServerLevel w,BlockPos floor){
        return w.hasChunkAt(floor) && !w.isOutsideBuildHeight(floor)
                && w.getBlockState(floor).isFaceSturdy(w,floor,Direction.UP);
    }
    private boolean growingBed(ServerLevel w){
        var at=blockPosition();
        if(!ground(w,at.below()) || Math.abs(getY()-at.getY())>.001)return false;
        var shell=dimensions(Form.MOUND,0).scale(getScale()).makeBoundingBox(position());
        return clear(w,this,shell,null,true) && w.isWaterAt(at.above());
    }

    /** Active reef fragments and fossil remains are different materials. The existing calcium recipe stays intact. */
    static final class Fragment extends Item {
        Fragment(){super(new Properties());}
        @Override public InteractionResult useOn(UseOnContext ctx){
            var actor=ctx.getPlayer();
            if(actor==null || ctx.getClickedFace()!=Direction.UP)return InteractionResult.PASS;
            if(!(ctx.getLevel() instanceof ServerLevel w))return InteractionResult.SUCCESS;
            var floor=ctx.getClickedPos();
            var stack=ctx.getItemInHand();
            if(actor.isSpectator() || !actor.mayBuild() || !w.mayInteract(actor,floor)
                    || !actor.mayUseItemAt(floor.above(),Direction.UP,stack))return InteractionResult.FAIL;
            if((actor.hasInfiniteMaterials() || stack.getCount()>=PLANT_COST) && plant(w,actor,floor)){
                stack.consume(PLANT_COST,actor);
                actor.displayClientMessage(Component.translatable("message.miststar.reef_started"),true);
                return InteractionResult.CONSUME;
            }
            actor.displayClientMessage(Component.translatable("message.miststar.reef_floor"),true);
            return InteractionResult.FAIL;
        }
    }

    private static boolean plant(ServerLevel w,Player actor,BlockPos floor){
        var p=floor.above();
        if(!ground(w,floor) || !w.mayInteract(actor,p) || !w.isWaterAt(p) || !w.isWaterAt(p.above())
                || !nativeSea(w,p))return false;
        var reef=Wildlife.REEF.get().create(w);
        if(reef==null)return false;
        reef.change(FRESH,BUILD);
        reef.moveTo(Vec3.atBottomCenterOf(p));
        if(!reef.growingBed(w) || !w.getEntitiesOfClass(RoamingReef.class,reef.getBoundingBox().inflate(10),
                r->r.isAlive() && r.stage()==FRESH && r.distanceToSqr(reef)<100).isEmpty())return false;
        reef.setPersistenceRequired();
        return w.addFreshEntity(reef);
    }

    static int admin(net.minecraft.server.level.ServerPlayer p,BlockPos at,int phase){
        var w=p.serverLevel();
        if(!w.hasChunkAt(at) || !w.isWaterAt(at))return AdminFeather.fail(p,"aim_water");
        var reef=Wildlife.REEF.get().create(w);
        if(reef==null)return 0;
        reef.entityData.set(PROFILE,phase==DIVIDING?10:9);
        int h=(int)Math.ceil(reef.getBbHeight());
        for(int n=1;n<h && !w.isWaterAt(at.above(h-1)) && w.isWaterAt(at.below());n++)at=at.below();
        reef.moveTo(Vec3.atBottomCenterOf(at));
        if(!clear(w,reef,reef.getBoundingBox(),p,true)
                || phase==DIVIDING && !reef.canDivide(w,p))return AdminFeather.fail(p,"reef_phase_fail");
        reef.change(phase,phase==DIVIDING?TREMOR:FINAL_LEG);
        if(phase==DIVIDING)reef.observer=p.getUUID();
        if(!w.addFreshEntity(reef))return AdminFeather.fail(p,"reef_phase_fail");
        p.displayClientMessage(Component.translatable("specimen.miststar.roaming_reef."+(phase==DIVIDING?2:3)),true);
        return 1;
    }

    private boolean free(){
        return !isLeashed() && !isPassenger() && !isVehicle() && !hasCustomName() && !isNoAi()
                && !isInvulnerable() && getHealth()>=getMaxHealth() && getScale()==1;
    }
    private Vec3 part(int sign){
        var d=dimensions(form(),tier()-1);
        return position().add(sign*(d.width()*.5+.12),(getBbHeight()-d.height())*.5,0);
    }
    private boolean canDivide(ServerLevel w,Player actor){
        if(tier()<2 || !free() || w.getEntitiesOfClass(RoamingReef.class,getBoundingBox().inflate(16),
                r->r!=this && r.isAlive()).size()>=3)return false;
        var d=dimensions(form(),tier()-1);
        for(int side:new int[]{-1,1}){
            var b=d.makeBoundingBox(part(side));
            if(!clear(w,this,b,actor,true))return false;
        }
        return true;
    }
    private void divide(ServerLevel w){
        var viewer=observer==null?null:w.getPlayerByUUID(observer);
        if(observer!=null && viewer==null)return;
        if(!canDivide(w,viewer) || wild && (!nativeSea(w,blockPosition()) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)))return;
        var other=Wildlife.REEF.get().create(w);
        if(other==null)return;
        int profile=entityData.get(PROFILE)-FORMS.length;
        var a=part(-1);
        var b=part(1);
        other.entityData.set(PROFILE,profile);
        other.moveTo(b,getYRot()+180,0);
        if(!w.addFreshEntity(other))return;
        var school=w.getEntitiesOfClass(CoastFish.class,getBoundingBox().inflate(10),
                fish->fish.cleaner() && fish.isAlive() && fish.residentOf(this));
        school.sort(java.util.Comparator.comparingDouble(CoastFish::getX));
        for(int i=school.size()/2;i<school.size();i++)school.get(i).relocate(other);
        entityData.set(PROFILE,profile);
        setPos(a);
        heading=new Vec3(-1,.02,0);
        other.heading=new Vec3(1,.02,0);
        wild=false;
        w.sendParticles(ParticleTypes.BUBBLE,b.x-other.getBbWidth()*.5,b.y+other.getBbHeight()*.5,b.z,12,.2,.25,.25,.04);
    }

    private boolean anchored(ServerLevel w){
        var base=getBoundingBox().move(0,-.035,0);
        return w.hasChunksAt(BlockPos.containing(base.minX,base.minY,base.minZ),BlockPos.containing(base.maxX,base.maxY,base.maxZ))
                && !w.noCollision(this,base);
    }
    private void approach(ServerLevel w){
        if(left>0)left--;
        if(left==0 && anchored(w)){
            change(SETTLED,0);
            return;
        }
        if(destination!=null && (!destination.isAlive() || destination.level()!=w
                || destination.stage()<ARRIVING || distanceToSqr(destination)>24*24))destination=null;
        if(destination==null && (left==FINAL_LEG-1 || tickCount%80==0))
            destination=w.getEntitiesOfClass(RoamingReef.class,getBoundingBox().inflate(16),
                    r->r!=this && r.isAlive() && r.stage()>=ARRIVING && r.isInWater() && hasLineOfSight(r))
                    .stream().min(java.util.Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        var v=new Vec3(0,-.036,0);
        if(destination!=null){
            var toward=destination.position().subtract(position()).multiply(1,0,1);
            if(toward.length()>(getBbWidth()+destination.getBbWidth())*.5+.25)
                v=toward.normalize().scale(.042).add(0,left>0?0:-.022,0);
        }
        if(!clear(w,this,getBoundingBox().expandTowards(v),null,false)){
            v=new Vec3(0,-Math.min(.036,getY()-Math.floor(getY())),0);
            if(!clear(w,this,getBoundingBox().expandTowards(v),null,false))v=Vec3.ZERO;
        }
        setDeltaMovement(v);
        move(MoverType.SELF,v);
    }
    private boolean lifecycle(ServerLevel w){
        switch(stage()){
            case FRESH -> {
                setDeltaMovement(Vec3.ZERO);
                if(!ground(w,blockPosition().below()) || getY()-getBlockY()>.001){
                    var falling=new Vec3(0,-.068,0);
                    if(w.hasChunksAt(blockPosition().below(),blockPosition().above()))move(MoverType.SELF,falling);
                }else if(tickCount%10==0 && growingBed(w)){
                    left-=10;
                    if(left<=0){
                        change(ROAM,0);
                        heading=new Vec3(.32,.79,.1);
                        w.sendParticles(ParticleTypes.BUBBLE,getX(),getY(),getZ(),10,.2,.08,.2,.025);
                    }
                }
                return true;
            }
            case SETTLED -> {
                setDeltaMovement(Vec3.ZERO);
                if(tickCount%20==0 && !anchored(w))change(ARRIVING,0);
                return true;
            }
            case ARRIVING -> {approach(w);return true;}
            case DIVIDING -> {
                setDeltaMovement(Vec3.ZERO);
                if(left%8==0)w.sendParticles(ParticleTypes.BUBBLE,getX(),getY(),getZ(),5,getBbWidth()*.3,.12,.14,.02);
                if(--left<=0){
                    change(ROAM,0);
                    nextChange=1200;
                    divide(w);
                    observer=null;
                }
                return true;
            }
            default -> {
                if(wild && --nextChange<=0){
                    nextChange=1200+random.nextInt(1200);
                    if(free() && nativeSea(w,blockPosition())){
                        int n=random.nextInt(16);
                        if(n==0)change(ARRIVING,FINAL_LEG);
                        else if(n<4 && w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                                && canDivide(w,null))change(DIVIDING,TREMOR);
                    }
                }
                return false;
            }
        }
    }

    private Vec3 heading=Vec3.ZERO;

    RoamingReef(EntityType<? extends RoamingReef> type,Level level) { super(type,level); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CYCLE,ROAM);
        builder.define(PROFILE,0);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(key==CYCLE)tremorBegan=tickCount;
        if (key==PROFILE || key==CYCLE) refreshDimensions();
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ReefStage",stage());
        tag.putInt("ReefTicks",left);
        tag.putInt("ReefNext",nextChange);
        if(observer!=null)tag.putUUID("ReefObserver",observer);
        tag.putBoolean("OpenReef",wild);
        tag.putInt("ReefProfile",entityData.get(PROFILE));
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        int stage=tag.getInt("ReefStage");
        if(stage>=ROAM && stage<=SETTLED)change(stage,Math.clamp(tag.getInt("ReefTicks"),0,BUILD));
        nextChange=Math.clamp(tag.getInt("ReefNext"),0,2400);
        observer=tag.hasUUID("ReefObserver")?tag.getUUID("ReefObserver"):null;
        wild=tag.getBoolean("OpenReef");
        int value=tag.getInt("ReefProfile");
        if (value>=0 && value<FORMS.length*WIDTH.length) entityData.set(PROFILE,value);
    }

    Form form() { return FORMS[entityData.get(PROFILE)%FORMS.length]; }

    private static EntityDimensions dimensions(Form form,int size) {
        float width=WIDTH[size];
        float height=width*form.aspect;
        return EntityDimensions.scalable(Math.min(width,(float)Math.ceil(width)-Wildlife.CLEARANCE),
                Math.min(height,(float)Math.ceil(height)-Wildlife.CLEARANCE));
    }

    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        if(stage()==FRESH)return EntityDimensions.scalable(.9375f,.6875f);
        return dimensions(form(),entityData.get(PROFILE)/FORMS.length);
    }

    // 近岸以中小型居多，深海偏向大型，窄水域按实际净空逐档回退
    private void chooseForm(ServerLevelAccessor w,MobSpawnType reason) {
        var shape=FORMS[random.nextInt(FORMS.length)];
        int roll=random.nextInt(100);
        int size=reason!=MobSpawnType.NATURAL?1+random.nextInt(3)
                :w.getBiome(blockPosition()).is(ABYSS)?(roll<10?1:roll<55?2:3)
                :(roll<16?0:roll<61?1:roll<92?2:3);
        for (;size>0;size--) {
            var dims=dimensions(shape,size);
            // 在水面使用羽毛或刷怪蛋时允许礁体从水面向下展开
            int down=0;
            if (reason!=MobSpawnType.NATURAL && w.isWaterAt(blockPosition().below())) {
                while (down<Math.ceil(dims.height()) && !w.isWaterAt(BlockPos.containing(getX(),getY()+dims.height()-.001-down,getZ()))) down++;
            }
            var at=position().add(0,-down,0);
            var box=dims.makeBoundingBox(at);
            var min=BlockPos.containing(box.minX,box.minY,box.minZ);
            var max=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
            if (!w.hasChunksAt(min,max)) continue;
            boolean wet=true;
            for (var cell:BlockPos.betweenClosed(min,max)) {
                if (!w.isWaterAt(cell)) { wet=false; break; }
            }
            if (!wet || !w.noCollision(this,box)) continue;
            setPos(at);
            break;
        }
        entityData.set(PROFILE,size*FORMS.length+shape.ordinal());
    }

    static boolean habitat(EntityType<RoamingReef> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        int depth=w.getSeaLevel()-p.getY();
        return depth>=3 && depth<=18 && w.isWaterAt(p) && w.isWaterAt(p.above()) && w.isWaterAt(p.below());
    }

    // 仅在自然生成时带出鱼群，区块重载和刷怪蛋均不补充
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor world,DifficultyInstance difficulty,
            MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(world,difficulty,reason,group);
        wild=reason==MobSpawnType.NATURAL;
        nextChange=1200+random.nextInt(1200);
        chooseForm(world,reason);
        if (reason==MobSpawnType.NATURAL && world instanceof ServerLevel server) populate(server);
        return result;
    }

    void populate(ServerLevel world) {
        int slots=4-world.getEntitiesOfClass(CoastFish.class,getBoundingBox().inflate(10),CoastFish::cleaner).size();
        for (int side:new int[]{-1,1}) {
            var p=blockPosition().offset(side*Math.round(getBbWidth()*.5f+.5f),(int)(getBbHeight()*.45),0);
            if (slots<=0 || !world.hasChunkAt(p) || !world.isWaterAt(p)) continue;
            var fish=Wildlife.CLEANER.get().create(world);
            if (fish==null) continue;
            fish.moveTo(p.getX()+.5,p.getY()+.4,p.getZ()+.5,0,0);
            if (world.noCollision(fish) && world.addFreshEntity(fish)) slots--;
        }
    }

    void avoidEggs(Vec3 eggs) {
        var away=position().subtract(eggs).multiply(1,0,1).normalize();
        if (away.lengthSqr()>0) heading=away;
    }

    @Override public void travel(Vec3 input) {
        if (!isInWater()) { super.travel(input); return; }
        if (!isEffectiveAi()) return;
        if (level() instanceof ServerLevel server && lifecycle(server))return;
        if (heading==Vec3.ZERO || horizontalCollision || verticalCollision || tickCount%100==0) {
            double angle=random.nextDouble()*Math.PI*2;
            double lift=Math.clamp((level().getSeaLevel()-getY()-getBbHeight()*.5-5.5)*.12,-.4,.4);
            heading=new Vec3(Math.cos(angle),verticalCollision?.55:lift,Math.sin(angle));
        }
        int phase=tickCount%32;
        var drift=heading.scale(phase<7?.066:.019);
        if (!level().isWaterAt(BlockPos.containing(position().add(drift.scale(8)).add(0,getBbHeight()*.85,0)))) {
            heading=new Vec3(-heading.x,-.32,-heading.z);
            drift=heading.scale(.025);
        }
        if (phase==0 && level() instanceof ServerLevel server)
            server.sendParticles(ParticleTypes.BUBBLE,getX(),getY(),getZ(),4,getBbWidth()*.18,.06,getBbWidth()*.18,.02);
        setDeltaMovement(drift);
        move(MoverType.SELF,drift);
    }
}
