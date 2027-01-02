package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
final class SkyConeSnail extends FlyingMob implements Specimen.Animated {
    static final String ID="sky_cone_snail",DROP=ID+"_shell";
    static final DeferredHolder<EntityType<?>, EntityType<SkyConeSnail>> TYPE=Wildlife.animal(ID,SkyConeSnail::new,1.35f,1.65f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,26).add(Attributes.ARMOR,8)
                    .add(Attributes.ATTACK_DAMAGE,7).add(Attributes.KNOCKBACK_RESISTANCE,.55));
    private static final ResourceLocation VAULT=ResourceLocation.parse("miststar:cloud_vault");
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(SkyConeSnail.class,EntityDataSerializers.BYTE);
    private static final byte WATCH=0,INHALE=1,DIVE=2,LANDED=3,RISE=4;
    static final int WAIT=240;
    private static final EntityDataAccessor<Integer> RECOVERY=SynchedEntityData.defineId(SkyConeSnail.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STARE=SynchedEntityData.defineId(SkyConeSnail.class,EntityDataSerializers.INT);
    private int preview=-1,attention;
    private java.util.UUID watcher;
    boolean grounded() {return preview==2 || preview==3 || entityData.get(MODE)==LANDED;}
    int study() {return preview;}
    void preview(int n) {if(!isAddedToLevel())preview=n;}
    @Override public void previewTick(int tick) {
        preview=-1;
        previous=extension;
        extension=Specimen.approach(extension,(tick/80)%2==0?1:0,.06f);
    }
    int recovery() {return preview==2?86:preview==3?213:WAIT-entityData.get(RECOVERY);}
    int stare() {return entityData.get(STARE);}
    void lodge(int ticks) {
        prey=null;
        entityData.set(MODE,LANDED);
        remaining=Math.clamp(ticks,1,WAIT);
        entityData.set(RECOVERY,remaining);
        attention=0;
        watcher=null;
        entityData.set(STARE,-1);
    }
    private void recover(ServerLevel w) {
        if(remaining<=0 || !w.getBlockState(blockPosition().below()).isFaceSturdy(w,blockPosition().below(),net.minecraft.core.Direction.UP)
                || isInWater()) {rise(); return;}
        entityData.set(RECOVERY,--remaining);
        if(remaining==131)playSound(SoundEvents.BREEZE_INHALE,.42f,1.45f);
        if(watcher!=null && (--attention<=0 || !(w.getEntity(watcher) instanceof Player p) || !canTouch(p))) {
            watcher=null;
            entityData.set(STARE,-1);
        }
        if(remaining==0)rise();
    }
    private boolean canTouch(Player player) {
        return isAlive() && player.isAlive() && !player.isSpectator() && player.level()==level()
                && distanceToSqr(player)<12.25 && player.hasLineOfSight(this);
    }
    @Override protected net.minecraft.world.InteractionResult mobInteract(Player player,net.minecraft.world.InteractionHand hand) {
        if(!grounded() || recovery()<14 || !player.getItemInHand(hand).isEmpty()
                || hand!=net.minecraft.world.InteractionHand.MAIN_HAND || !canTouch(player))return super.mobInteract(player,hand);
        if(!level().isClientSide) {
            watcher=player.getUUID();
            attention=52;
            entityData.set(STARE,player.getId());
            Wildlife.award(player,"eyes_under_glass");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.miststar.crystal_gaze"),true);
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
    }

    private BlockPos perch;
    private Player prey;
    private Vec3 course=Vec3.ZERO;
    private int remaining,cooldown=80;
    private float extension,previous;

    private SkyConeSnail(EntityType<? extends SkyConeSnail> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    static void register() { Wildlife.item(DROP,()->new Item(new Item.Properties())); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RECOVERY,0);
        builder.define(STARE,-1);
        builder.define(MODE,WATCH);
    }

    boolean warning() { return entityData.get(MODE)==INHALE; }
    boolean diving() { return entityData.get(MODE)==DIVE; }
    boolean climbing() { return entityData.get(MODE)==RISE; }
    float extension(float partial) { return previous+(extension-previous)*partial; }

    @Override public void aiStep() {
        super.aiStep();
        if (level().isClientSide) {
            previous=extension;
            extension=warning() || diving() || entityData.get(MODE)==LANDED
                    ?Math.min(1,extension+.04f):Math.max(0,extension-.05f);
        }
    }

    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }

    // 在玩家附近的已加载柱面核对地面与高空群系，按整柱限量避免多人重复生成
    @SubscribeEvent public static void patrol(PlayerTickEvent.Post event) {
        var player=event.getEntity();
        if (!(player.level() instanceof ServerLevel w) || player.isSpectator() || player.tickCount%500!=0
                || !PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || w.random.nextInt(3)!=0) return;
        var p=player.blockPosition().offset(w.random.nextInt(49)-24,0,w.random.nextInt(49)-24);
        trySpawn(w,p);
    }

    static SkyConeSnail trySpawn(ServerLevel w,BlockPos p) {
        if (!w.hasChunksAt(p.offset(-2,0,-2),p.offset(2,0,2))) return null;
        int ground=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        if (!w.getBiome(p.atY(ground)).is(PlanetEcology.NUCLEAR_WASTELAND)) return null;
        int y=Math.max(216,ground+120)+2+w.random.nextInt(12);
        while (y<w.getMaxBuildHeight()-10 && !w.getBiome(p.atY(y)).is(VAULT)) y+=4;
        if (y>=w.getMaxBuildHeight()-10) return null;
        var area=new AABB(p.atY(y)).inflate(112,w.getHeight(),112);
        if (!w.getEntitiesOfClass(SkyConeSnail.class,area).isEmpty()) return null;
        var snail=TYPE.get().create(w);
        snail.perch=p.atY(y);
        snail.moveTo(Vec3.atBottomCenterOf(snail.perch),0,0);
        return w.noCollision(snail) && w.addFreshEntity(snail) ? snail : null;
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (perch!=null) tag.putLong("CloudPerch",perch.asLong());
        if(grounded())tag.putInt("StuckFor",remaining);
        tag.putInt("HuntDelay",cooldown);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("CloudPerch")) {
            perch=BlockPos.of(tag.getLong("CloudPerch"));
        }
        if(tag.getInt("StuckFor")>0) lodge(tag.getInt("StuckFor"));
        else if (perch!=null && getY()<perch.getY()-3) rise();
        cooldown=Math.max(cooldown,tag.getInt("HuntDelay"));
    }

    private void rise() {
        prey=null;
        watcher=null;
        entityData.set(STARE,-1);
        entityData.set(MODE,RISE);
        cooldown=900;
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive()) rise();
        return true;
    }

    private static boolean loaded(ServerLevel w,AABB bounds) {
        return w.hasChunksAt(BlockPos.containing(bounds.minX,bounds.minY,bounds.minZ),
                BlockPos.containing(bounds.maxX,bounds.maxY,bounds.maxZ));
    }

    private boolean exposed(ServerLevel w,Player p) {
        if (w.getDifficulty()==Difficulty.PEACEFUL || !p.isAlive() || p.level()!=w || p.isSpectator() || p.isCreative()
                || p.isUnderWater() || position().subtract(p.position()).horizontalDistanceSqr()>42*42
                || !loaded(w,new AABB(position(),p.getEyePosition()))) return false;
        return w.clip(new ClipContext(position(),p.getEyePosition(),ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
    }

    private void watch(ServerLevel w) {
        if (cooldown>0) cooldown--;
        if (cooldown>0 || tickCount%20!=0) return;
        for (var p:w.players()) {
            if (getY()-p.getY()<12 || !exposed(w,p)) continue;
            prey=p;
            entityData.set(MODE,INHALE);
            remaining=48;
            playSound(SoundEvents.BREEZE_INHALE,1.6f,.7f);
            // 尖啸沿下冲方向传到猎物上方，地面玩家也能听见
            w.playSound(null,p.blockPosition().above(6),SoundEvents.PHANTOM_SWOOP,SoundSource.HOSTILE,1.3f,1.55f);
            break;
        }
    }

    private Vec3 steer(ServerLevel w) {
        var home=Vec3.atBottomCenterOf(perch).subtract(position());
        if ((warning() || diving()) && (!exposed(w,prey) || getY()<prey.getY()-1)) rise();
        if (warning()) {
            if (--remaining>0) return new Vec3(0,.086,0);
            entityData.set(MODE,DIVE);
            remaining=220;
            course=prey.getEyePosition().subtract(position()).normalize();
            playSound(SoundEvents.PHANTOM_SWOOP,2,1.45f);
        }
        if (diving()) {
            if (--remaining<=0) rise();
            else {
                // 侧向喷气只小幅调整航向，近地最后一段保留躲避窗口
                var aim=prey.getEyePosition().subtract(position());
                if (aim.lengthSqr()>100) course=course.lerp(aim.normalize(),.09).normalize();
                if (tickCount%2==0) w.sendParticles(ParticleTypes.CLOUD,getX(),getY()+1.6,getZ(),2,.1,.12,.1,.04);
                return course.scale(Math.min(1.65,.42+(220-remaining)*.055));
            }
        }
        if (entityData.get(MODE)==LANDED) {
            recover(w);
            if(grounded())return Vec3.ZERO;
        }
        if (climbing()) {
            if (home.lengthSqr()>4) {
                if (verticalCollision || horizontalCollision) {
                    double turn=tickCount*.12;
                    return new Vec3(.19*Math.cos(turn),.07,.19*Math.sin(turn));
                }
                return home.normalize().scale(.41);
            }
            entityData.set(MODE,WATCH);
        }
        watch(w);
        double phase=(tickCount+getId()*13)*.012;
        var patrol=home.add(6*Math.cos(phase),1.2*Math.sin(phase*2),6*Math.sin(phase));
        return patrol.scale(Math.min(.025,.22/Math.max(1,patrol.length())));
    }

    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (perch==null) {
            int y=Math.min(w.getMaxBuildHeight()-10,Math.max(blockPosition().getY(),216));
            perch=blockPosition().atY(y);
            if (!grounded() && getY()<y-3) entityData.set(MODE,RISE);
        }
        // 地面观察者与云穹的垂直距离可能超过原版消失半径，只按水平距离回收自然个体
        if (tickCount%100==0 && !isPersistenceRequired() && !hasCustomName()
                && w.players().stream().noneMatch(p->!p.isSpectator() && position().subtract(p.position()).horizontalDistanceSqr()<128*128)) {
            discard();
            return;
        }
        var motion=steer(w);
        var bounds=getBoundingBox().expandTowards(motion);
        if (!loaded(w,bounds)) {
            rise();
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        var before=position();
        move(MoverType.SELF,motion);
        setDeltaMovement(Vec3.ZERO);
        var gaze=warning()?prey.position().subtract(position()):motion;
        if (gaze.horizontalDistanceSqr()>.0001) {
            setYRot((float)Math.toDegrees(Math.atan2(-gaze.x,gaze.z)));
            yBodyRot=yHeadRot=getYRot();
        }
        if (gaze.lengthSqr()>0) setXRot((float)-Math.toDegrees(Math.atan2(gaze.y,gaze.horizontalDistance())));
        if (!diving()) return;
        // 仅判定锥尖实际扫过的线段，不穿过方块或造成范围爆炸
        var target=prey.getBoundingBox().inflate(.18);
        if ((target.contains(before) || target.clip(before,position()).isPresent()) && exposed(w,prey)) {
            prey.hurt(damageSources().mobAttack(this),(float)getAttributeValue(Attributes.ATTACK_DAMAGE));
            rise();
        } else if (verticalCollision || horizontalCollision || isInWater()) {
            prey=null;
            if(verticalCollision && onGround() && !isInWater())lodge(WAIT);
            else rise();
            w.sendParticles(ParticleTypes.POOF,getX(),getY(),getZ(),8,.32,.1,.32,.045);
        }
    }
}
