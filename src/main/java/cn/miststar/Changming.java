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
import net.neoforged.neoforge.event.level.BlockEvent;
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
    private static final EntityDataAccessor<Optional<BlockPos>> LINK=SynchedEntityData.defineId(Changming.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private final Map<UUID,Trail> trails=new HashMap<>();
    private final ChangmingTrade trades=new ChangmingTrade();
    private ChangmingBattle battle;
    private BlockPos home;
    private boolean released;
    private Direction front=Direction.SOUTH;
    private int notice, speaking, recoil;
    float opened,previous,point,previousPoint;

    static void register() {
        TYPE=Miststar.ENTITIES.register(ID,()->EntityType.Builder.<Changming>of(Changming::new,MobCategory.CREATURE)
                .sized(.52f,1.57f).eyeHeight(1.32f).clientTrackingRange(5).updateInterval(3).build("miststar:"+ID));
        EGG=Miststar.ITEMS.register(ID+"_spawn_egg",()->new DeferredSpawnEggItem(TYPE,0xdcebf7,0x2378d2,new Item.Properties()));
        NeoForge.EVENT_BUS.addListener(Changming::planted);
        NeoForge.EVENT_BUS.addListener(ChangmingReturn::tick);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,true,Changming::playerDied);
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
    @Override public boolean shouldBeSaved() {return !BossAdmin.copy(this) && super.shouldBeSaved();}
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
    @Override public boolean formal() {return home!=null || released;}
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
    private void sense(ServerLevel w) {
        BlockPos link=null;
        if (home!=null && home.distToCenterSqr(position())<1.5) {
            var branch=home.relative(front.getOpposite(),7).relative(front.getCounterClockWise());
            if (w.hasChunkAt(branch) && NeuralTree.live(w.getBlockState(branch))) link=branch;
        }
        if (!Objects.equals(link,link())) {
            entityData.set(LINK,Optional.ofNullable(link));
            setNoGravity(link!=null);
        }
        var guest=w.getNearestPlayer(this,8);
        if (guest!=null && !guest.isSpectator() && hasLineOfSight(guest)) {
            notice=50;
            getLookControl().setLookAt(guest,30,18);
        }
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            previous=opened;
            previousPoint=point;
            opened=Mth.approach(opened,action()==SLEEP?0:1,.065f);
            point=Mth.approach(point,action()==GUIDE?1:0,.1f);
            return;
        }
        if (!(level() instanceof ServerLevel w) || !isAlive()) return;
        ChangmingTrade.check(this);
        var fight=battle;
        if (fight!=null && !fight.tick() && battle==fight) endBattle(true);
        if (!isAlive()) return;
        if (tickCount==1 || (tickCount+getId())%20==0) sense(w);
        if (notice>0) notice--;
        if (speaking>0) speaking--;
        if (recoil>0) recoil--;
        if (!trails.isEmpty() && tickCount%5==0) follow(w);
        int action=battle!=null && battle.spell()!=0?battle.spell():recoil>0?HURT:inCombat()?AWAKE:
                !trails.isEmpty()?GUIDE:speaking>0?TALK:notice>0?AWAKE:SLEEP;
        if (action!=action()) entityData.set(ACTION,action);
        // 只在起落期间移动真实碰撞体，休眠时不反复同步坐标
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

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!BossAdmin.allowed(this,source)) return false;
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

    private void endBattle(boolean heal) {
        var fight=battle;
        if (fight==null) return;
        battle=null;
        fight.clear();
        if (heal && isAlive()) restore();
    }

    private void restore() {
        recoil=speaking=notice=0;
        trails.clear();
        entityData.set(ACTION,SLEEP);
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
        super.onRemovedFromLevel();
    }

    @Override public void handleEntityEvent(byte event) {
        if (event!=EntityEvent.POOF) super.handleEntityEvent(event);
    }

    @Override protected void dropCustomDeathLoot(ServerLevel level,DamageSource source,boolean playerKill) {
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
        getLookControl().setLookAt(player,40,25);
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
