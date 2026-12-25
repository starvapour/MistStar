package cn.miststar;

import cn.miststar.weather.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class LureInsect extends PathfinderMob implements Specimen.Animated {
    static final String ID="roundback_lure_insect",DROP=ID+"_observation";
    static final float WIDTH=1.88f,HEIGHT=1.63f;
    private static final ResourceLocation HOME=ResourceLocation.parse("miststar:moonlight_forest");
    private static final EntityDataAccessor<Integer> SHELL=SynchedEntityData.defineId(LureInsect.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> OWNER=SynchedEntityData.defineId(LureInsect.class,EntityDataSerializers.OPTIONAL_UUID);
    private static final String CLOUD="MiststarLureCloud";
    private int ready,rush,haze,cooldown,flight,quiet;
    private UUID trainer;
    private Mob quarry;
    private Vec3 center,escape;
    LureInsect(EntityType<? extends LureInsect> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);
        b.define(SHELL,0);b.define(OWNER,Optional.empty());
    }
    int shell(){return entityData.get(SHELL);}
    void preview(int form){entityData.set(SHELL,form==1?6:0);}
    @Override public void previewTick(int tick){
        int target=(tick/72)%2==1?6:0;
        entityData.set(SHELL,shell()+Integer.signum(target-shell()));
    }
    boolean owned(Player p){return entityData.get(OWNER).filter(p.getUUID()::equals).isPresent();}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.76,105){
            @Override public boolean canUse(){return idle() && super.canUse();}
            @Override public boolean canContinueToUse(){return idle() && super.canContinueToUse();}
        });
    }
    private boolean idle(){return trainer==null && entityData.get(OWNER).isEmpty() && quarry==null && flight<=0;}
    static boolean habitat(EntityType<LureInsect> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        if(!w.hasChunkAt(p) || !w.getWorldBorder().isWithinBounds(p))return false;
        if(reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION){
            if(!w.getBiome(p).is(HOME) || !w.getBlockState(p.below()).is(net.minecraft.tags.BlockTags.DIRT)
                    || !w.getEntitiesOfClass(LureInsect.class,new AABB(p).inflate(26),Entity::isAlive).isEmpty())return false;
        }
        return site(w,p,Vec3.atBottomCenterOf(p));
    }
    static Vec3 adminSite(ServerLevel w,BlockPos p){
        var base=Vec3.atBottomCenterOf(p);
        if(site(w,p,base))return base;
        for(int dx:new int[]{-1,1})for(int dz:new int[]{-1,1}){
            var spot=base.add(dx*.5,0,dz*.5);
            if(site(w,p,spot))return spot;
        }
        return null;
    }
    private static boolean site(ServerLevelAccessor w,BlockPos p,Vec3 at){
        var box=EntityDimensions.scalable(WIDTH,HEIGHT).makeBoundingBox(at);
        for(var cell:BlockPos.betweenClosed(BlockPos.containing(box.minX,p.getY(),box.minZ),BlockPos.containing(box.maxX,p.getY(),box.maxZ))){
            if(!w.hasChunkAt(cell) || !w.getWorldBorder().isWithinBounds(cell))return false;
            if(!w.getFluidState(cell).isEmpty() || !w.getFluidState(cell.above()).isEmpty())return false;
        }
        return w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP) && w.noCollision(box);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return super.checkSpawnRules(w,reason);
        return w instanceof ServerLevelAccessor a && habitat(Wildlife.LURE_INSECT.get(),a,reason,blockPosition(),random);
    }
    static boolean wild(Mob m){
        return m.isAlive() && !(m instanceof LureInsect) && !m.isNoAi() && !m.isBaby() && !m.hasCustomName()
                && !m.isPassenger() && !m.isVehicle() && !m.isLeashed() && !m.isPersistenceRequired()
                && !m.isInvulnerable() && m.getTeam()==null && m.getTags().isEmpty()
                && !(m instanceof TamableAnimal pet && pet.isTame()) && !(m instanceof AbstractHorse horse && horse.isTamed())
                && !(m instanceof PlainsHunter hunter && hunter.tame())
                && m.getType().getCategory()==MobCategory.CREATURE
                && BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).getNamespace().equals("miststar");
    }
    static boolean dispersed(WeatherSample sample){
        return sample.rain() || sample.get(WeatherKind.BLIZZARD)>.58f || sample.get(WeatherKind.SANDSTORM)>.58f;
    }
    static boolean dispersed(ServerLevel w,BlockPos pos){
        return !w.hasChunkAt(pos) || !w.getFluidState(pos).isEmpty()
                || WeatherControl.area(w,pos)==null && w.isRainingAt(pos) || dispersed(LocalWeather.at(w,pos));
    }
    static boolean protectedByLeaf(Player player){return player.isHolding(Wildlife.get(HollowVine.LEAF));}
    static boolean frenzied(Mob m){
        if(!(m.level() instanceof ServerLevel w) || !wild(m) || w.getDifficulty()==Difficulty.PEACEFUL)return false;
        var tag=m.getPersistentData();
        if(!tag.hasUUID(CLOUD) || tag.getLong(CLOUD+"Until")<=w.getGameTime())return false;
        return w.getEntity(tag.getUUID(CLOUD)) instanceof LureInsect source && source.haze>0 && source.isAlive()
                && source.reaches(w,m) && !dispersed(w,BlockPos.containing(source.center));
    }
    boolean reaches(ServerLevel w,LivingEntity body){
        if(center==null || body.distanceToSqr(center)>81 || Math.abs(body.getY()-center.y)>4.5)return false;
        return w.clip(new ClipContext(center,body.getEyePosition(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,body))
                .getType()==HitResult.Type.MISS;
    }
    private void runFrom(Vec3 threat){
        var dir=position().subtract(threat).multiply(1,0,1);
        if(dir.lengthSqr()<.001)dir=Vec3.directionFromRotation(0,getYRot()+180);
        escape=position().add(dir.normalize().scale(6));
        flight=52;quarry=null;ready=rush=0;
        getNavigation().moveTo(escape.x,escape.y,escape.z,1.4);
    }
    void burst(ServerLevel w,Vec3 origin){
        center=origin;haze=120;cooldown=600;
        playSound(SoundEvents.FIRE_EXTINGUISH,1.25f,.89f);
        w.sendParticles(ParticleTypes.CLOUD,center.x,center.y,center.z,38,.67,.34,.67,.087);
        runFrom(origin);
    }
    private void fear(Mob m){
        var dir=m.position().subtract(position()).multiply(1,0,1);
        if(dir.lengthSqr()<.001)dir=Vec3.directionFromRotation(0,m.getYRot());
        var away=m.position().add(dir.normalize().scale(4));
        m.getNavigation().moveTo(away.x,away.y,away.z,1.38);
    }
    // 白雾停在撞击点，恐惧素只随活虫移动，受影响野兽使用短时标记
    void cloud(ServerLevel w){
        if(haze<=0)return;
        if(dispersed(w,BlockPos.containing(center))){haze=0;center=null;return;}
        double spread=Math.min(4.3,.68+(120-haze)*.083);
        w.sendParticles(ParticleTypes.CLOUD,center.x,center.y,center.z,8,spread,.52,spread,.013);
        if(w.getDifficulty()==Difficulty.PEACEFUL)return;
        boolean fearActive=!dispersed(w,blockPosition());
        int affected=0;
        var beasts=new ArrayList<Mob>();
        for(var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(BlockPos.containing(center)).inflate(9,5,9))){
            if(e instanceof Player player){
                if(player.isAlive() && !player.isCreative() && !player.isSpectator() && !protectedByLeaf(player) && reaches(w,player))
                    player.addEffect(new MobEffectInstance(MobEffects.CONFUSION,50));
            }else if(e instanceof Mob m && affected<10 && wild(m) && reaches(w,m)){
                affected++;
                var tag=m.getPersistentData();tag.putUUID(CLOUD,getUUID());tag.putLong(CLOUD+"Until",w.getGameTime()+11);
                if(fearActive && distanceToSqr(m)<7.84 && hasLineOfSight(m))fear(m);
                else beasts.add(m);
            }
        }
        beasts.sort(Comparator.comparingDouble(m->m.distanceToSqr(center)));
        for(int i=0;i<beasts.size();i++){
            var m=beasts.get(i);
            if(m.distanceToSqr(center)>9 || beasts.size()==1){
                m.getNavigation().moveTo(center.x,center.y,center.z,1.21);continue;
            }
            var other=beasts.get(i==0?1:0);
            if(!other.isAlive() || !m.canAttack(other) || m.isAlliedTo(other) || !m.hasLineOfSight(other))continue;
            if(m.getBoundingBox().inflate(.41).intersects(other.getBoundingBox())){
                if(haze%20==0)other.hurt(w.damageSources().mobAttack(m),2);
            }else m.getNavigation().moveTo(other,1.16);
        }
    }
    boolean challenge(FootmawDrake drake){
        return idle() && !isLeashed() && !isPassenger() && !isVehicle() && !isInWater() && !isNoAi()
                && !hasCustomName() && !isPersistenceRequired() && !isInvulnerable()
                && getTeam()==null && getTags().isEmpty() && prepare(drake);
    }
    boolean prepare(Mob m){
        if(m==null || m.level()!=level() || !wild(m) || cooldown>0 || flight>0 || trainer!=null || quarry!=null || !hasLineOfSight(m)
                || distanceToSqr(m)>49 || level().getDifficulty()==Difficulty.PEACEFUL)return false;
        quarry=m;ready=18;rush=24;getNavigation().stop();
        playSound(SoundEvents.BEE_LOOP,.84f,.63f);
        return true;
    }
    private void charge(ServerLevel w){
        if(!wild(quarry) || quarry.level()!=w || distanceToSqr(quarry)>100 || !hasLineOfSight(quarry)
                || w.getDifficulty()==Difficulty.PEACEFUL || isLeashed() || isPassenger() || isInWater()){
            quarry=null;cooldown=50;getNavigation().stop();return;
        }
        getLookControl().setLookAt(quarry,30,30);
        if(ready>0){ready--;entityData.set(SHELL,6-Math.abs(ready%12-6));return;}
        entityData.set(SHELL,6);
        if(getBoundingBox().inflate(.16).intersects(quarry.getBoundingBox())){
            var origin=position().lerp(quarry.position(),.57).add(0,.82,0);
            burst(w,origin);return;
        }
        if(--rush<=0){quarry=null;cooldown=60;getNavigation().stop();return;}
        if(!getNavigation().moveTo(quarry,2.6) || distanceToSqr(quarry)<9)
            getMoveControl().setWantedPosition(quarry.getX(),quarry.getY(),quarry.getZ(),2.6);
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(!level().isClientSide){
            trainer=null;quiet=0;
            if(!(source.getEntity() instanceof Mob m) || !prepare(m))runFrom(source.getSourcePosition()==null?position():source.getSourcePosition());
        }
        return true;
    }
    private void tell(Player p,String key){p.displayClientMessage(Component.translatable("message.miststar.lure_"+key),true);}
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand){
        var held=p.getItemInHand(hand);
        if(held.is(Wildlife.get(Heartbind.SEGMENT)) && entityData.get(OWNER).isEmpty()){
            if(level().isClientSide)return InteractionResult.SUCCESS;
            if(!Heartbind.Cutting.scented(held,p))tell(p,"scent");
            else if(quarry!=null || flight>0 || haze>0 || (trainer!=null && !trainer.equals(p.getUUID())))tell(p,"wait");
            else if(trainer==null){
                trainer=p.getUUID();quiet=200;getNavigation().stop();held.consume(1,p);tell(p,"wait");
            }else if(quiet>165)tell(p,"wait");
            else {
                entityData.set(OWNER,Optional.of(trainer));setPersistenceRequired();
                quiet=0;trainer=null;held.consume(1,p);tell(p,"bond");
                Wildlife.award(p,"familiar_scent");
            }
            return InteractionResult.CONSUME;
        }
        if(held.isEmpty() && owned(p)){
            if(level().isClientSide)return InteractionResult.SUCCESS;
            var nearest=level().getEntitiesOfClass(Mob.class,getBoundingBox().inflate(7),LureInsect::wild).stream()
                    .filter(this::hasLineOfSight).min(Comparator.comparingDouble(m->distanceToSqr(m))).orElse(null);
            if(!prepare(nearest))tell(p,"rest");
            return InteractionResult.CONSUME;
        }
        return super.mobInteract(p,hand);
    }
    @Override public void aiStep(){
        super.aiStep();
        if(!(level() instanceof ServerLevel w) || !isAlive() || isNoAi())return;
        if(cooldown>0)cooldown--;
        if(quiet>0 && --quiet==0)trainer=null;
        if(haze>0){
            if(haze%10==0)cloud(w);
            if(haze>0 && --haze==0)center=null;
        }
        if(quarry!=null){charge(w);return;}
        if(shell()>0 && tickCount%2==0)entityData.set(SHELL,shell()-1);
        if(flight>0){
            if(--flight>0 && flight%12==0 && escape!=null)getNavigation().moveTo(escape.x,escape.y,escape.z,1.45);
            return;
        }
        if(tickCount%12==0 && !isLeashed() && !isPassenger()){
            var owner=entityData.get(OWNER).map(w::getPlayerByUUID).orElse(null);
            if(owner!=null && owner.isAlive() && !owner.isSpectator() && distanceToSqr(owner)>10 && distanceToSqr(owner)<48*48)
                getNavigation().moveTo(owner,1.1);
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);
        entityData.get(OWNER).ifPresent(id->t.putUUID("Keeper",id));
        t.putInt("Recover",cooldown);
        if(trainer!=null){t.putUUID("Trainer",trainer);t.putInt("Quiet",quiet);}
        if(haze>0){
            t.putLong("MistUntil",level().getGameTime()+haze);
            t.putDouble("MistX",center.x);t.putDouble("MistY",center.y);t.putDouble("MistZ",center.z);
        }
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);
        if(t.hasUUID("Keeper"))entityData.set(OWNER,Optional.of(t.getUUID("Keeper")));
        if(t.hasUUID("Trainer")){trainer=t.getUUID("Trainer");quiet=t.getInt("Quiet");}
        cooldown=t.getInt("Recover");
        if(t.contains("MistUntil")){
            haze=(int)Math.max(0,t.getLong("MistUntil")-level().getGameTime());
            if(haze>0)center=new Vec3(t.getDouble("MistX"),t.getDouble("MistY"),t.getDouble("MistZ"));
        }
    }
}
