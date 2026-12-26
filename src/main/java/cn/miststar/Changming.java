package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

@EventBusSubscriber(modid="miststar")
public final class Changming extends PathfinderMob implements NamedTrade.Seller {
    static final String ID="changming";
    static DeferredHolder<EntityType<?>, EntityType<Changming>> TYPE;
    static DeferredHolder<Item, Item> EGG;
    static final int SLEEP=0, AWAKE=1, TALK=2, GUIDE=3, HURT=4;
    static final double LIFT=.58;
    private static final DustParticleOptions BLUE=new DustParticleOptions(new Vector3f(.22f,.78f,1),.85f);
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(Changming.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BATTLE_PHASE=SynchedEntityData.defineId(Changming.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> CLONE=SynchedEntityData.defineId(Changming.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<BlockPos>> LINK=SynchedEntityData.defineId(Changming.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private final Map<UUID,Trail> trails=new HashMap<>();
    private final ChangmingTrade trades=new ChangmingTrade();
    private final VisitorGaze gaze=new VisitorGaze(this,18,true);
    private ChangmingBattle battle;
    private ChangmingClone clone;
    private BlockPos home;
    private Vec3 arenaAnchor;
    private boolean released;
    private Direction front=Direction.SOUTH;
    private int notice, speaking, recoil, strafeDir=1, strafeSwitch, blinkCooldown, movePhase;
    float opened,previous,point,previousPoint;

    static void register() {
        TYPE=Miststar.ENTITIES.register(ID,()->EntityType.Builder.<Changming>of(Changming::new,MobCategory.CREATURE)
                .sized(.52f,1.57f).eyeHeight(1.32f).clientTrackingRange(5).updateInterval(3).build("miststar:"+ID));
        EGG=Miststar.ITEMS.register(ID+"_spawn_egg",()->new DeferredSpawnEggItem(TYPE,0xdcebf7,0x2378d2,new Item.Properties()));
        NeoForge.EVENT_BUS.addListener(Changming::planted);
        NeoForge.EVENT_BUS.addListener(ChangmingReturn::tick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,true,Changming::playerDied);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e)->{
            if ((e.getServer().getTickCount()&3)==0) ChangmingBattle.auditActive();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e)->{
            if (e.getEntity() instanceof ServerPlayer p) ChangmingBattle.onPlayerLeft(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e)->{
            if (e.getEntity() instanceof ServerPlayer p) ChangmingBattle.onPlayerLeft(p);
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e)->ChangmingBattle.clearAll());
    }

    @SubscribeEvent public static void attributes(EntityAttributeCreationEvent event) {
        event.put(TYPE.get(),Mob.createMobAttributes().add(Attributes.MAX_HEALTH,360).add(Attributes.ARMOR,16).add(Attributes.ARMOR_TOUGHNESS,4)
                .add(Attributes.MOVEMENT_SPEED,0).add(Attributes.KNOCKBACK_RESISTANCE,1).build());
    }

    Changming(EntityType<? extends Changming> type,Level level) {
        super(type,level);
        setPersistenceRequired();
    }

    void trialAt(BlockPos feet,Direction facing) {
        home=feet.immutable();
        front=facing;
        moveTo(Vec3.atBottomCenterOf(home),front.toYRot(),0);
        setYBodyRot(front.toYRot());
        setYHeadRot(front.toYRot());
    }
    @Override public boolean shouldBeSaved() {return clone==null && !BossAdmin.copy(this) && super.shouldBeSaved();}
    @Override protected boolean shouldDropLoot() {return clone==null && super.shouldDropLoot();}
    void resetTrial() {
        endBattle(false);
        ChangmingTrade.close(this);
        restore();
    }
    static boolean spawn(WorldGenLevel world,BlockPos feet) {
        return spawn(world,feet,Rotation.NONE);
    }

    static boolean spawn(WorldGenLevel world,BlockPos feet,Rotation rotation) {
        if (!world.getBlockState(feet.below()).isFaceSturdy(world,feet.below(),Direction.UP)) return false;
        for (int i=0;i<3;i++) if (!world.isEmptyBlock(feet.above(i))) return false;
        var avatar=TYPE.get().create(world.getLevel());
        if (avatar==null) return false;
        avatar.home=feet.immutable();
        avatar.front=rotation.rotate(Direction.SOUTH);
        float yaw=avatar.front.toYRot();
        avatar.moveTo(feet.getX()+.5,feet.getY(),feet.getZ()+.5,yaw,0);
        avatar.setYBodyRot(yaw);
        avatar.setYHeadRot(yaw);
        return world.addFreshEntity(avatar);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACTION,SLEEP);
        b.define(BATTLE_PHASE,0);
        b.define(CLONE,false);
        b.define(LINK,Optional.empty());
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (home!=null) {
            tag.putLong("NeuralHall",home.asLong());
            tag.putInt("HallDirection",front.get2DDataValue());
        }
        if (released) tag.putBoolean("StasisReleased",true);
        if (inCombat() && isAlive()) tag.putBoolean("InterruptedBattle",true);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        home=tag.contains("NeuralHall")?BlockPos.of(tag.getLong("NeuralHall")):null;
        released=tag.getBoolean("StasisReleased");
        front=Direction.from2DDataValue(tag.getInt("HallDirection"));
        if (tag.getBoolean("InterruptedBattle") && isAlive()) restore();
        setNoGravity(false);
    }

    int action() {return entityData.get(ACTION);}
    int battlePhase() {return entityData.get(BATTLE_PHASE);}
    boolean isClone() {return entityData.get(CLONE);}
    void markClone(ChangmingClone ctrl,int phase) {
        clone=ctrl;
        entityData.set(CLONE,true);
        entityData.set(ACTION,AWAKE);
        entityData.set(BATTLE_PHASE,Math.max(1,phase));
        opened=previous=1f;
    }
    void triggerCloneRecoil() {
        recoil=10;
        entityData.set(ACTION,HURT);
    }
    void preview(int action) {
        entityData.set(ACTION,action);
        opened=previous=action==SLEEP?0:1;
        point=previousPoint=action==GUIDE?1:0;
    }
    void captured(ServerLevel level) {
        endBattle(false);
        ChangmingTrade.close(this);
        if (home!=null) ChangmingReturn.get(level).schedule(home,front,getUUID(),System.currentTimeMillis());
    }
    // 战斗资格随真身保留，神经树挂点及主廊引路只属于原厅
    void released() {
        if (home!=null) {
            home=null;
            released=true;
        }
    }
    BlockPos hall() {return home;}
    @Override public boolean formal() {return clone==null && (home!=null || released);}
    @Override public boolean inCombat() {return battle!=null;}
    boolean fighting(ServerPlayer player) {return isAlive() && battle!=null && battle.fighting(player);}
    ChangmingBattle battle() {return battle;}
    @Override public ChangmingTrade tradeSession() {return trades;}
    BlockPos link() {return entityData.get(LINK).orElse(null);}
    @Override public boolean canBeLeashed() {return false;}
    @Override public boolean isPushable() {return false;}
    @Override public boolean isPushedByFluid() {return false;}
    @Override protected void pushEntities() {}
    @Override protected boolean canRide(Entity entity) {return false;}
    @Override public AABB getBoundingBoxForCulling() {
        var box=getBoundingBox().inflate(5,.9,5);
        return link()==null?box:box.minmax(new AABB(link()));
    }

    // 剪取沿用原有成就，移植只在整株实际放置且未被保护事件撤回后记下
    private static void planted(BlockEvent.EntityMultiPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getPlacedBlock().is(NeuralTree.SHELL.get())) return;
        var w=player.serverLevel();
        var pos=event.getPos().immutable();
        var server=w.getServer();
        server.tell(new TickTask(server.getTickCount()+1,()->{
            if (w.hasChunkAt(pos) && NeuralTree.live(w.getBlockState(pos)))
                StarMail.changmingMemory(player).putBoolean("Transplanted",true);
        }));
    }

    // 固定挂点只在邻区已加载时读取，不检索整株神经树
    private void checkLink(ServerLevel w) {
        BlockPos link=null;
        if (home!=null && home.distToCenterSqr(position())<1.5) {
            var branch=home.relative(front.getOpposite(),7).relative(front.getCounterClockWise());
            if (w.hasChunkAt(branch) && NeuralTree.live(w.getBlockState(branch))) link=branch;
        }
        if (!Objects.equals(link,link())) {
            entityData.set(LINK,Optional.ofNullable(link));
            setNoGravity(link!=null);
        }
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            previous=opened;
            previousPoint=point;
            opened=Mth.approach(opened,action()==SLEEP?0:1,.065f);
            point=Mth.approach(point,action()==GUIDE?1:0,.1f);
            if (isAlive() && !isInvisible()) {
                int bp=battlePhase();
                int step=bp>0?2:4;
                if (tickCount%step==0) {
                    double ang=random.nextDouble()*Math.PI*2;
                    double r=.42+random.nextDouble()*.38;
                    double fy=.35+random.nextDouble()*.95;
                    level().addParticle(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                            getX()+Math.cos(ang)*r,getY()+fy,getZ()+Math.sin(ang)*r,
                            (random.nextDouble()-.5)*.012,.018+random.nextDouble()*.022,(random.nextDouble()-.5)*.012);
                }
            }
            return;
        }
        if (!(level() instanceof ServerLevel w) || !isAlive()) return;
        if (clone!=null) {
            if (recoil>0 && --recoil==0) entityData.set(ACTION,AWAKE);
            clone.tick(this);
            return;
        }
        ChangmingTrade.check(this);
        var fight=battle;
        if (fight!=null && !fight.tick() && battle==fight) endBattle(true);
        if (!isAlive()) return;
        boolean scan=tickCount==1 || (tickCount+getId())%20==0;
        if (scan) checkLink(w);
        if (battle==null) {
            if (getTradingPlayer()!=null) gaze.focus(getTradingPlayer());
            if (gaze.tick(8,scan && speaking==0) && scan) notice=50;
        }
        if (notice>0) notice--;
        if (speaking>0) speaking--;
        if (recoil>0) recoil--;
        if (!trails.isEmpty() && tickCount%5==0) follow(w);
        int action=battle!=null && battle.spell()!=0?battle.spell():recoil>0?HURT:inCombat()?AWAKE:
                !trails.isEmpty()?GUIDE:speaking>0?TALK:notice>0?AWAKE:SLEEP;
        if (action!=action()) entityData.set(ACTION,action);
        int bp=battle!=null?battle.phase():0;
        if (bp!=battlePhase()) entityData.set(BATTLE_PHASE,bp);
        if (battle!=null) {
            maneuver(w,battle);
            return;
        }
        // 只在和平与休眠期回正朝向和神经树挂点高度
        if (home!=null) {
            setYRot(front.toYRot());
            setYBodyRot(front.toYRot());
        }
        if (link()==null) return;
        setDeltaMovement(Vec3.ZERO);
        double target=home.getY()+(action==SLEEP?LIFT:0);
        double step=Mth.clamp(target-getY(),-.03125,.03125);
        if (Math.abs(step)>.0001) move(MoverType.SELF,new Vec3(0,step,0));
    }

    // 战斗中保持有节奏的“停顿输出窗口 ↔ 轻盈缓步换位”，施法期间原地悬停方便近战输出，绝不无限风筝玩家
    private void maneuver(ServerLevel w,ChangmingBattle fight) {
        var focus=fight.focus();
        if (focus==null) return;
        setNoGravity(true);
        if (arenaAnchor==null) arenaAnchor=home!=null?Vec3.atBottomCenterOf(home):position();
        var toPlayer=focus.position().subtract(position());
        float aimYaw=(float)(Math.toDegrees(Math.atan2(-toPlayer.x,toPlayer.z)));
        setYRot(Mth.rotLerp(.22f,getYRot(),aimYaw));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        getLookControl().setLookAt(focus,35,25);

        if (blinkCooldown>0) blinkCooldown--;
        double targetY=arenaAnchor.y+.48+.18*Math.sin(tickCount*.07);
        double dy=Mth.clamp((targetY-getY())*.16,-.06,.06);

        // 施法期间保持原地优雅悬停，留出清晰近战输出与躲避窗口
        if (fight.spell()!=0) {
            Vec3 hover=new Vec3(0,dy,0);
            setDeltaMovement(hover);
            move(MoverType.SELF,hover);
            return;
        }

        // 每 100 刻循环：前 66 刻（3.3 秒）原地驻足/微漂让玩家安心贴脸输出，后 34 刻（1.7 秒）优雅换位
        movePhase=(movePhase+1)%100;
        if (movePhase==66) {
            strafeDir=random.nextBoolean()?1:-1;
            if (blinkCooldown==0 && fight.phase()>=2 && random.nextInt(3)==0) {
                if (tryColdflameBlink(w,focus,fight)) {
                    blinkCooldown=Math.max(180,250-fight.phase()*22);
                    movePhase=0;
                    return;
                }
            }
        }
        if (movePhase<66) {
            Vec3 idle=new Vec3(0,dy,0);
            setDeltaMovement(idle);
            move(MoverType.SELF,idle);
            return;
        }

        // 仅在 1.7 秒换位期轻缓侧移（0.10~0.13 格/刻，远慢于玩家疾跑，不后退风筝近战）
        double dist=toPlayer.horizontalDistance();
        Vec3 horiz=dist<1e-4?new Vec3(1,0,0):toPlayer.multiply(1,0,1).normalize();
        Vec3 tangent=new Vec3(-horiz.z*strafeDir,0,horiz.x*strafeDir);
        double radial=dist<1.8?-.35:dist>10.5?.55:0;
        Vec3 desired=tangent.scale(.85).add(horiz.scale(radial));
        Vec3 fromAnchor=position().subtract(arenaAnchor).multiply(1,0,1);
        if (fromAnchor.lengthSqr()>6.5*6.5) desired=desired.add(fromAnchor.normalize().scale(-1.2));
        double moveSpeed=.095+fight.phase()*.014;
        Vec3 horizStep=desired.lengthSqr()>1e-4?desired.normalize().scale(moveSpeed):Vec3.ZERO;
        Vec3 step=new Vec3(horizStep.x,dy,horizStep.z);
        if (!w.noCollision(this,getBoundingBox().move(step))) {
            Vec3 alt=new Vec3(-horizStep.x,dy,-horizStep.z);
            step=w.noCollision(this,getBoundingBox().move(alt))?alt:new Vec3(0,dy,0);
            strafeDir=-strafeDir;
        }
        setDeltaMovement(step);
        move(MoverType.SELF,step);
    }

    private boolean tryColdflameBlink(ServerLevel w,ServerPlayer focus,ChangmingBattle fight) {
        Vec3 origin=position();
        for (int i=0;i<14;i++) {
            double ang=random.nextDouble()*Math.PI*2;
            double r=3.2+random.nextDouble()*4.3;
            double tx=arenaAnchor.x+Math.cos(ang)*r;
            double tz=arenaAnchor.z+Math.sin(ang)*r;
            double ty=arenaAnchor.y+.55;
            Vec3 cand=new Vec3(tx,ty,tz);
            double dPlayer=cand.subtract(focus.position()).horizontalDistance();
            if (dPlayer<5.2 || dPlayer>11.5 || cand.distanceToSqr(origin)<16) continue;
            var pos=BlockPos.containing(tx,arenaAnchor.y,tz);
            if (!w.hasChunkAt(pos) || !w.getWorldBorder().isWithinBounds(pos)) continue;
            var box=getDimensions(getPose()).makeBoundingBox(cand);
            if (!w.noCollision(this,box)) continue;
            BossBattleFx.sendArena(this,BossBattleFx.BLINK,origin,cand,1.6f,16,1);
            w.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,origin.x,origin.y+.9,origin.z,18,.35,.5,.35,.06);
            moveTo(cand.x,cand.y,cand.z,getYRot(),0);
            setDeltaMovement(Vec3.ZERO);
            w.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,cand.x,cand.y+.9,cand.z,18,.35,.5,.35,.06);
            w.playSound(null,cand.x,cand.y,cand.z,net.minecraft.sounds.SoundEvents.SOUL_ESCAPE.value(),
                    net.minecraft.sounds.SoundSource.HOSTILE,.32f,1.25f);
            fight.chatter("blink");
            return true;
        }
        return false;
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (clone!=null) return clone.onHurt(this,source);
        if (!BossAdmin.allowed(this,source)) return false;
        if (battle!=null) amount*=battle.damageMultiplier();
        float before=getHealth();
        if (!super.hurt(source,amount)) return false;
        if (before<=getHealth() || !isAlive()) return true;
        recoil=26;
        speaking=0;
        notice=100;
        if (source.getEntity() instanceof ServerPlayer player && player.isAlive() && player.level()==level() && !player.isCreative()
                && !player.isSpectator() && !source.is(DamageTypes.THORNS)) {
            if (!BossAdmin.active(this)) StarMail.changmingMemory(player).putBoolean("Bruised",true);
            trails.remove(player.getUUID());
            if (formal()) {
                if (battle==null) {
                    ChangmingTrade.close(this);
                    gaze.clear();
                    trails.clear();
                    battle=new ChangmingBattle(this);
                }
                if (battle.join(player)) say(player,"battle_start");
            }
        }
        return true;
    }

    // 玩家走到掉落结算时已通过不死图腾检查和可撤销的死亡事件。保留物品时也会触发。
    private static void playerDied(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (var host:player.serverLevel().getEntitiesOfClass(Changming.class,player.getBoundingBox().inflate(37,10,37),
                a->a.inCombat())) {
            if (host.battle.depart(player)) host.endBattle(true);
        }
    }

    void endBattle(boolean heal) {
        var fight=battle;
        if (fight==null) return;
        battle=null;
        fight.clear();
        if (heal && isAlive()) restore();
    }

    private void restore() {
        recoil=speaking=notice=blinkCooldown=movePhase=0;
        gaze.clear();
        arenaAnchor=null;
        trails.clear();
        entityData.set(ACTION,SLEEP);
        entityData.set(BATTLE_PHASE,0);
        setNoGravity(link()!=null);
        if (home!=null && level() instanceof ServerLevel w && w.hasChunkAt(home)) {
            float yaw=front.toYRot();
            moveTo(home.getX()+.5,home.getY()+(link()!=null?LIFT:0),home.getZ()+.5,yaw,0);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }
        setTarget(null);
        setLastHurtByMob(null);
        lastHurtByPlayer=null;
        lastHurtByPlayerTime=0;
        lastHurt=0;
        hurtTime=hurtDuration=invulnerableTime=0;
        setArrowCount(0);
        setStingerCount(0);
        clearFire();
        setTicksFrozen(0);
        setAirSupply(getMaxAirSupply());
        removeAllEffects();
        setAbsorptionAmount(0);
        setDeltaMovement(Vec3.ZERO);
        fallDistance=0;
        setHealth(getMaxHealth());
    }

    @Override public void onRemovedFromLevel() {
        endBattle(true);
        ChangmingTrade.close(this);
        gaze.clear();
        super.onRemovedFromLevel();
    }

    @Override public void handleEntityEvent(byte event) {
        if (event!=EntityEvent.POOF) super.handleEntityEvent(event);
    }

    @Override protected void dropCustomDeathLoot(ServerLevel level,DamageSource source,boolean playerKill) {
        if (clone!=null) return;
        super.dropCustomDeathLoot(level,source,playerKill);
        spawnAtLocation(new ItemStack(Figurines.changming()));
        if (formal() && !BossAdmin.active(this)) BossRewards.CHANGMING.loot(source,playerKill,getRandom(),this::spawnAtLocation);
    }

    @Override public void die(DamageSource source) {
        boolean first=!dead && isAddedToLevel();
        super.die(source);
        if (!first || !dead || !(level() instanceof ServerLevel w)) return;
        var participants=battle==null?Set.<UUID>of():battle.participants;
        endBattle(false);
        ChangmingTrade.close(this);
        if (!formal()) return;
        BossRewards.CHANGMING.award(w,participants,source);
        if (home!=null) ChangmingReturn.get(w).schedule(home,front,getUUID(),System.currentTimeMillis());
        if (source.getEntity() instanceof ServerPlayer player && !player.isCreative() && !player.isSpectator()) {
            StarMail.changmingNote(player,false);
            say(player,"after");
        }
    }

    private static void say(ServerPlayer player,String key) {
        player.sendSystemMessage(Component.translatable("npc.miststar.changming."+key));
    }

    // 每个来访者各有一条冷焰路径，依次接近三个路标才算真正走过主廊
    private static final class Trail {
        final int until;
        int mark=3;
        Trail(int until) {this.until=until;}
    }

    private void follow(ServerLevel w) {
        var it=trails.entrySet().iterator();
        while (it.hasNext()) {
            var entry=it.next();
            var route=entry.getValue();
            if (!(w.getPlayerByUUID(entry.getKey()) instanceof ServerPlayer player)
                    || !player.isAlive() || player.isSpectator() || link()==null) {
                it.remove();
                continue;
            }
            if (tickCount>route.until || distanceToSqr(player)>20*20) {
                StarMail.changmingMemory(player).putBoolean("Lost",true);
                it.remove();
                continue;
            }
            var mark=home.relative(front,route.mark);
            if (mark.distToCenterSqr(player.position())<4) {
                if (route.mark==11) {
                    Wildlife.award(player,"changming_corridor");
                    say(player,"arrive");
                    it.remove();
                    continue;
                }
                route.mark+=4;
                mark=home.relative(front,route.mark);
            }
            if (w.hasChunkAt(mark) && w.isEmptyBlock(mark))
                w.sendParticles(player,BLUE,false,mark.getX()+.5,mark.getY()+.45,mark.getZ()+.5,5,.16,.25,.16,0);
        }
    }

    @Override protected InteractionResult mobInteract(Player guest,InteractionHand hand) {
        if (clone!=null) return InteractionResult.FAIL;
        boolean figure=guest.isHolding(Figurines.changming());
        if (hand!=InteractionHand.MAIN_HAND && !figure || guest.isSpectator() || !isAlive()) return InteractionResult.PASS;
        if (inCombat() || BossAdmin.active(this)) return InteractionResult.FAIL;
        if (!(guest instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        if (!player.canInteractWithEntity(this,0) || !player.hasLineOfSight(this)) return InteractionResult.FAIL;
        var memory=StarMail.changmingMemory(player);
        long now=level().getGameTime();
        if (memory.contains("LastTalk") && now-memory.getLong("LastTalk")<12) return InteractionResult.CONSUME;
        memory.putLong("LastTalk",now);
        var held=player.getMainHandItem();
        boolean ask=player.isShiftKeyDown() || held.is(Miststar.COMPASS.get()) || held.is(Items.COMPASS);
        String line;
        if (figure) {
            boolean first=StarMail.changmingNote(player,true);
            Wildlife.award(player,"changming_figure");
            line=first?"figure":"again";
        } else if (ask && home!=null && link()!=null) {
            boolean again=trails.put(player.getUUID(),new Trail(tickCount+300))!=null || memory.getBoolean("Lost");
            memory.remove("Lost");
            line=again?"lost":"guide";
        } else if (ask) line="away";
        else line=greeting(player,memory,held);
        say(player,line);
        speaking=55;
        notice=100;
        if (getTradingPlayer()==null) gaze.focus(player);
        if (!ask && !figure && held.isEmpty()) ChangmingTrade.open(this,player);
        return InteractionResult.CONSUME;
    }

    private String greeting(ServerPlayer player,CompoundTag notes,ItemStack held) {
        boolean first=!notes.getBoolean("Met");
        notes.putBoolean("Met",true);
        boolean other=home!=null && notes.contains("LastHall") && notes.getLong("LastHall")!=home.asLong();
        if (home!=null) notes.putLong("LastHall",home.asLong());
        if (other) {
            Wildlife.award(player,"changming_shared");
            return "shared";
        }
        if (notes.getBoolean("Bruised")) {
            notes.remove("Bruised");
            return "bruise";
        }
        var mail=StarMail.readState(player).changming();
        if (mail.readName() && !notes.getBoolean("Letter")) {
            notes.putBoolean("Letter",true);
            Wildlife.award(player,"changming_reply");
            return "letter";
        }
        if (!mail.bothTime().isEmpty() && !mail.hasUnread() && !notes.getBoolean("Both")) {
            notes.putBoolean("Both",true);
            return "both";
        }
        if (notes.getBoolean("Transplanted") && !notes.getBoolean("Bloom")) {
            notes.putBoolean("Bloom",true);
            return "bloom";
        }
        var cut=player.server.getAdvancements().get(Cocoon.id("field/beneath_the_vault"));
        if (!notes.getBoolean("Cut") && cut!=null && player.getAdvancements().getOrStartProgress(cut).isDone()) {
            notes.putBoolean("Cut",true);
            return "cut";
        }
        if (held.is(Wildlife.get(NeuralTree.SAMPLE))) return "sample";
        if (held.is(Wildlife.get(ColdflameMistbird.DROP))) return "feather";
        if (notes.getBoolean("Lost")) return "lost_hint";
        if (first) return mail.firstTime().isEmpty()?"hello":"echo";
        int line=notes.getInt("SmallTalk");
        notes.putInt("SmallTalk",(line+1)%3);
        return "chat."+line;
    }
}
