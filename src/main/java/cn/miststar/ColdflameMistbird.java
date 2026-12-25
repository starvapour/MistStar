package cn.miststar;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

/** 403–404, 410. A living extension of Changming, not an independent wild species. */
final class ColdflameMistbird extends FlyingMob {
    static final String ID="coldflame_mistbird", DROP=ID+"_feather", TRACE=ID+"_observation";
    static final float WIDTH=.875f,HEIGHT=.5f;
    static final int CALM=0,GREET=1,FLEE=2,COMBAT=3;
    static DeferredHolder<EntityType<?>, EntityType<ColdflameMistbird>> TYPE;
    private static final EntityDataAccessor<Integer> STATE=SynchedEntityData.defineId(ColdflameMistbird.class,EntityDataSerializers.INT);
    private static final DustParticleOptions BLUE=new DustParticleOptions(new Vector3f(.24f,.69f,.96f),.49f);
    private static final DustParticleOptions CORE=new DustParticleOptions(new Vector3f(.72f,.95f,1f),.58f);
    private static final DustParticleOptions DEEP=new DustParticleOptions(new Vector3f(.14f,.45f,1f),.72f);
    private Vec3 home,escape=Vec3.ZERO;
    private UUID observer;
    private int elapsed,panic,preview=-1;
    private boolean imprinted;
    ChangmingSwarm swarm;
    @Override protected boolean shouldDropLoot(){return swarm==null && super.shouldDropLoot();}
    @Override public boolean shouldBeSaved(){return swarm==null && super.shouldBeSaved();}

    static void register(){
        TYPE=Wildlife.animal(ID,ColdflameMistbird::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,5).add(Attributes.MOVEMENT_SPEED,.15));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(TRACE,Trace::new);
    }
    ColdflameMistbird(EntityType<? extends ColdflameMistbird> type,Level w){
        super(type,w);setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){super.defineSynchedData(b);b.define(STATE,CALM);}
    int mode(){return preview<0?entityData.get(STATE):preview;}
    void markCombat(){entityData.set(STATE,COMBAT);}
    void preview(int pose){if (!isAddedToLevel())preview=Math.clamp(pose,0,2);}
    @Override public float getPickRadius(){return .055f;}
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean isPushable(){return false;}
    @Override protected boolean canRide(Entity other){return false;}
    @Override public boolean removeWhenFarAway(double distance){return home==null;}
    static boolean air(LevelReader w,AABB box,Entity self){
        var min=BlockPos.containing(box.minX,box.minY,box.minZ);
        var max=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        return w.hasChunksAt(min,max) && !w.isOutsideBuildHeight(min) && !w.isOutsideBuildHeight(max)
                && w.getWorldBorder().isWithinBounds(min) && w.getWorldBorder().isWithinBounds(max)
                && !w.containsAnyLiquid(box) && w.noCollision(self,box);
    }
    static boolean habitat(EntityType<ColdflameMistbird> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos pos,RandomSource random){
        return (reason==MobSpawnType.COMMAND || reason==MobSpawnType.SPAWN_EGG || reason==MobSpawnType.DISPENSER)
                && w.hasChunkAt(pos) && w.isEmptyBlock(pos)
                && air(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(pos)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w){return super.checkSpawnObstruction(w) && air(w,getBoundingBox(),this);}
    static void roost(net.minecraft.world.level.WorldGenLevel level,BlockPos p) {
        if(!level.isEmptyBlock(p) || !level.isEmptyBlock(p.above())) return;
        var bird=TYPE.get().create(level.getLevel());
        bird.home=Vec3.atBottomCenterOf(p).add(0,.25,0);
        bird.moveTo(bird.home,0,0);
        bird.setPersistenceRequired();
        level.addFreshEntity(bird);
    }
    static void seed(ServerLevel level,BlockPos air){
        if(!level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || level.isOutsideBuildHeight(air)
                || !level.hasChunkAt(air) || !level.isEmptyBlock(air))return;
        Vec3 pos=Vec3.atBottomCenterOf(air).add(0,.25,0);
        var box=TYPE.get().getDimensions().makeBoundingBox(pos);
        if(!air(level,box,null) || !level.getEntities((Entity)null,box,e->e instanceof LivingEntity && e.isAlive() && !e.isSpectator()).isEmpty()
                || level.getEntitiesOfClass(ColdflameMistbird.class,new AABB(air).inflate(12),Entity::isAlive).size()>=3)return;
        var bird=TYPE.get().create(level);
        if(bird==null)return;
        bird.moveTo(pos,level.random.nextFloat()*360,0);
        bird.home=pos;
        bird.setPersistenceRequired();
        if(bird.checkSpawnObstruction(level))level.addFreshEntity(bird);
    }
    @Override public void addAdditionalSaveData(CompoundTag n){
        super.addAdditionalSaveData(n);
        if(home!=null)n.putLong("MistNest",BlockPos.containing(home).asLong());
        n.putBoolean("MistTrace",imprinted);
    }
    @Override public void readAdditionalSaveData(CompoundTag n){
        super.readAdditionalSaveData(n);setNoGravity(true);
        home=n.contains("MistNest")?Vec3.atBottomCenterOf(BlockPos.of(n.getLong("MistNest"))).add(0,.25,0):null;
        imprinted=n.getBoolean("MistTrace");
        reset();
    }
    private void reset(){observer=null;elapsed=panic=0;entityData.set(STATE,CALM);}
    private boolean visible(Player p){
        return p!=null && !p.isSpectator() && p.isAlive() && !p.isRemoved() && p.level()==level()
                && p.getMainHandItem().isEmpty() && distanceToSqr(p)<16 && p.hasLineOfSight(this);
    }
    @Override public InteractionResult mobInteract(Player p,InteractionHand hand){
        if(swarm!=null)return InteractionResult.PASS;
        if(hand!=InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty())return super.mobInteract(p,hand);
        if(!isAlive() || !visible(p))return InteractionResult.PASS;
        if(!level().isClientSide){
            String message=imprinted?"done":panic>0?"flee":observer!=null?"busy":"wait";
            if(!imprinted && panic==0 && observer==null){
                observer=p.getUUID();elapsed=0;entityData.set(STATE,GREET);
            }
            p.displayClientMessage(Component.translatable("message.miststar.coldflame_mistbird."+message),true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public boolean hurt(DamageSource src,float amount){
        if(swarm!=null)return super.hurt(src,amount);
        if(!super.hurt(src,amount))return false;
        if(!level().isClientSide && isAlive()){
            reset();panic=40;entityData.set(STATE,FLEE);
            var from=src.getSourcePosition();
            escape=(from==null?getLookAngle():position().subtract(from)).normalize().add(0,.38,0).normalize();
        }
        return true;
    }
    @Override public void aiStep(){
        super.aiStep();
        if(!level().isClientSide || !isAlive() || isInvisible())return;
        var player=level().getNearestPlayer(this,52);
        if(player==null)return;
        double dist2=distanceToSqr(player);
        boolean intense=mode()==COMBAT || mode()==GREET;
        if(dist2>36*36 && tickCount%3!=0)return;
        var r=random;
        double cx=getX(),cy=getY()+.22,cz=getZ();
        if(tickCount%(intense?1:2)==0){
            double ox=(r.nextDouble()-.5)*.46,oz=(r.nextDouble()-.5)*.46;
            level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,cx+ox,cy+r.nextDouble()*.28,cz+oz,
                    (r.nextDouble()-.5)*.014,.020+r.nextDouble()*.026,(r.nextDouble()-.5)*.014);
        }
        if(intense && tickCount%2==0){
            double a=tickCount*.38+getId();
            level().addParticle(ParticleTypes.SOUL_FIRE_FLAME,cx+Math.cos(a)*.36,cy+.12,cz+Math.sin(a)*.36,
                    Math.cos(a)*.012,.032,Math.sin(a)*.012);
        }
        if(dist2<12*12 && (tickCount+getId()*7)%(intense?64:110)==0)
            level().playLocalSound(cx,cy,cz,SoundEvents.CAMPFIRE_CRACKLE,SoundSource.AMBIENT,
                    intense?.16f:.09f,1.32f+r.nextFloat()*.22f,false);
    }

    @Override public void die(DamageSource source){
        super.die(source);
        if(!level().isClientSide && swarm!=null && swarm.host.battle()!=null){
            ServerPlayer killer=source.getEntity() instanceof ServerPlayer sp?sp:null;
            swarm.host.battle().onBirdBroken(killer);
        }
    }

    @Override protected void customServerAiStep(){
        super.customServerAiStep();
        if(swarm!=null)return;
        if(!(level() instanceof ServerLevel w) || !isAlive())return;
        if(home==null || distanceToSqr(home)>49)home=position();
        if(panic>0){if(--panic==0)reset();return;}
        if(observer==null)return;
        var who=w.getPlayerByUUID(observer);
        if(!(who instanceof ServerPlayer p) || !visible(p)){reset();return;}
        if(++elapsed<36)return;
        imprinted=true;reset();
        Survey.inventory(p);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(TRACE)));
        Survey.inventory(p);
        Wildlife.award(p,"cool_to_touch");
        p.displayClientMessage(Component.translatable("message.miststar.coldflame_mistbird.gift"),true);
    }
    @Override public void travel(Vec3 input){
        if(!isEffectiveAi() || !isAlive()){super.travel(input);return;}
        if(swarm!=null){swarm.move(this);return;}
        if(home==null)home=position();
        double t=(tickCount+(getId()&127))*.064;
        Vec3 center=home;
        double r=1.18;
        Player p=observer==null?null:level().getPlayerByUUID(observer);
        if(p!=null){
            center=p.getEyePosition().add(0,-.53,0);
            r=.94;
            t=elapsed*Math.PI/18;
        }
        var goal=center.add(r*Math.cos(t),.33*Math.sin(t*1.5)+(observer==null?0:.016*elapsed),r*Math.sin(t));
        var desired=panic>0?escape.scale(.135):goal.subtract(position());
        double max=observer==null?.089:.173;
        if(panic==0 && desired.lengthSqr()>max*max)desired=desired.normalize().scale(max);
        var v=getDeltaMovement().lerp(desired,.38);
        if(!air(level(),getBoundingBox().expandTowards(v),this)){
            var side=new Vec3(-v.z,0,v.x);
            if(air(level(),getBoundingBox().expandTowards(side),this))v=side;
            else if(air(level(),getBoundingBox().expandTowards(side.reverse()),this))v=side.reverse();
            else v=Vec3.ZERO;
        }
        setDeltaMovement(v);move(MoverType.SELF,v);
        if(v.horizontalDistanceSqr()>.00001){
            setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
            yBodyRot=yHeadRot=getYRot();
        }
    }
    /** A point-in-time count, not a persistent glowing outline through walls. */
    static final class Trace extends Item{
        Trace(){super(new Properties().stacksTo(1));}
        static int count(ServerPlayer p){
            var w=p.serverLevel();int n=0;
            for(var b:w.getEntitiesOfClass(ColdflameMistbird.class,p.getBoundingBox().inflate(12),Entity::isAlive)){
                if(p.distanceToSqr(b)>144 || !w.hasChunksAt(BlockPos.containing(Math.min(p.getX(),b.getX()),p.getY(),Math.min(p.getZ(),b.getZ())),BlockPos.containing(Math.max(p.getX(),b.getX()),p.getY(),Math.max(p.getZ(),b.getZ()))) || !p.hasLineOfSight(b))continue;
                w.sendParticles(p,BLUE,false,b.getX(),b.getEyeY()+.13,b.getZ(),4,.09,.07,.09,0);
                if(++n>=12)break;
            }
            return n;
        }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand){
            var stack=p.getItemInHand(hand);
            if(p.isSpectator() || p.getCooldowns().isOnCooldown(this))return InteractionResultHolder.pass(stack);
            if(p instanceof ServerPlayer user){
                int n=count(user);
                user.displayClientMessage(Component.translatable("message.miststar.coldflame_mistbird.count",n),true);
                user.getCooldowns().addCooldown(this,35);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
