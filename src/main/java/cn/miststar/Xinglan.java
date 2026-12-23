package cn.miststar;

import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.*;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
public final class Xinglan extends PathfinderMob implements NamedTrade.Seller {
    static final String ID="xinglan";
    static DeferredHolder<EntityType<?>, EntityType<Xinglan>> TYPE;
    private static final EntityDataAccessor<Integer> SKIN=SynchedEntityData.defineId(Xinglan.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(Xinglan.class,EntityDataSerializers.INT);
    private static final Vec3 CENTER=new Vec3(.5,67,.5);
    static final int SKINS=2;
    private boolean natural;
    private Vec3 releasedAt;
    private int speaking,returning;
    private final XinglanTrade trades=new XinglanTrade();
    private XinglanBattle battle;
    private ServerPlayer fisher;
    private Player visitor;

    static void register() {
        TYPE=Miststar.ENTITIES.register(ID,()->EntityType.Builder.<Xinglan>of(Xinglan::new,MobCategory.CREATURE)
                .sized(.56f,1.45f).eyeHeight(1.102f).clientTrackingRange(6).updateInterval(2).build("miststar:"+ID));
        Miststar.ITEMS.register(ID+"_spawn_egg",()->new DeferredSpawnEggItem(TYPE,0x368ac9,0xe63d50,new Item.Properties()));
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST,true,Xinglan::playerDied);
    }
    @SubscribeEvent public static void attributes(EntityAttributeCreationEvent event) {
        event.put(TYPE.get(),Mob.createMobAttributes().add(Attributes.SCALE,1.10).add(Attributes.MAX_HEALTH,960).add(Attributes.ARMOR,20)
                .add(Attributes.ARMOR_TOUGHNESS,8).add(Attributes.MOVEMENT_SPEED,.31).add(Attributes.KNOCKBACK_RESISTANCE,.88).build());
    }
    Xinglan(EntityType<? extends Xinglan> type,Level level) {
        super(type,level);
        refreshDimensions();
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SKIN,0);
        b.define(ACTION,0);
    }
    int skin() {return entityData.get(SKIN);}
    int action() {return entityData.get(ACTION);}
    void outfit(int look) {entityData.set(SKIN,Math.floorMod(look,SKINS));}
    void preview(int look,int action) {
        outfit(look);
        entityData.set(ACTION,action);
    }
    void appear(BlockPos feet,int look) {
        natural=true;
        preview(look,0);
        moveTo(Vec3.atBottomCenterOf(feet),180,0);
        setYBodyRot(180);
        setYHeadRot(180);
    }
    @Override public boolean formal() { return natural || releasedAt!=null; }
    @Override public XinglanTrade tradeSession() { return trades; }
    Vec3 center() { return releasedAt!=null && level().dimension()!=Cocoon.KEY?releasedAt:CENTER; }
    void captured(ServerLevel w) {
        XinglanTrade.close(this);
        finish(false);
        if (natural) XinglanHome.get(w).defeated(this);
    }
    void released() {
        if (releasedAt!=null) releasedAt=blockPosition().getBottomCenter();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("XinglanSkin",skin());
        if (releasedAt!=null) {
            tag.putLong("StasisAnchor",BlockPos.containing(releasedAt).asLong());
            if (inCombat() && isAlive()) tag.putBoolean("InterruptedBattle",true);
        }
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        outfit(tag.getInt("XinglanSkin"));
        releasedAt=tag.contains("StasisAnchor")?BlockPos.of(tag.getLong("StasisAnchor")).getBottomCenter():null;
        if (tag.getBoolean("InterruptedBattle") && isAlive()) restore();
    }
    @Override public boolean shouldBeSaved() {return !natural && super.shouldBeSaved();}
    @Override public boolean canBeLeashed() {return false;}
    @Override protected boolean canRide(Entity e) {return false;}
    @Override public boolean isPushable() {return false;}
    @Override public boolean isPushedByFluid() {return false;}
    @Override protected void pushEntities() {}
    @Override public boolean inCombat() {return battle!=null;}
    XinglanBattle battle() {return battle;}

    // 空间架中央至半径 28 格是同一高度的完整平台。主动移动不走到外圈台阶。
    private void approach(Vec3 goal,double stop,double speed) {
        var d=goal.subtract(center()).multiply(1,0,1);
        if (d.lengthSqr()>625) d=d.normalize().scale(25);
        var dest=center().add(d);
        if (dest.subtract(position()).horizontalDistanceSqr()>stop*stop)
            getMoveControl().setWantedPosition(dest.x,dest.y,dest.z,speed);
    }
    private void watchVisitor(ServerLevel w) {
        // 原版注视只持续两刻，低频寻找访客后逐刻跟随对方的眼睛
        if (visitor!=null && (!visitor.isAlive() || visitor.isSpectator() || visitor.level()!=w
                || distanceToSqr(visitor)>(speaking>0?144:49))) visitor=null;
        if (visitor==null && speaking==0 && tickCount%8==0)
            visitor=w.getNearestPlayer(getX(),getY(),getZ(),7,p->p.isAlive() && !p.isSpectator());
        if (visitor!=null) getLookControl().setLookAt(visitor,30,20);
    }
    void rescue(ServerLevel w) {
        BlockPos feet;
        if (w.dimension()==Cocoon.KEY) feet=XinglanHome.place(w);
        else {
            feet=BlockPos.containing(center());
            if (!w.hasChunkAt(feet) || !w.getWorldBorder().isWithinBounds(feet)
                    || !w.isEmptyBlock(feet) || !w.isEmptyBlock(feet.above()) || !w.getBlockState(feet.below()).isSolid()) return;
        }
        setDeltaMovement(Vec3.ZERO);
        fallDistance=0;
        if (feet==null) return;
        moveTo(Vec3.atBottomCenterOf(feet),getYRot(),0);
        returning=12;
        entityData.set(ACTION,6);
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel w) || !formal() || !isAlive()) return;
        XinglanTrade.check(this);
        if (battle!=null && !battle.tick()) finish(true);
        double r2=position().subtract(center()).horizontalDistanceSqr();
        boolean outside=w.dimension()==Cocoon.KEY?getY()<66 || getY()>78:Math.abs(getY()-center().y)>24;
        if (r2>28*28 || outside) {
            rescue(w);
            return;
        }
        if (returning>0) {
            returning--;
            entityData.set(ACTION,6);
            return;
        }
        if (battle!=null) {
            var target=battle.focus();
            getLookControl().setLookAt(target,35,30);
            if (battle.spell()==0) approach(target.position(),4,1.35);
            entityData.set(ACTION,battle.spell());
            return;
        }
        if (getTradingPlayer()!=null) {
            getLookControl().setLookAt(getTradingPlayer(),30,20);
            entityData.set(ACTION,1);
            return;
        }
        if (speaking>0) {
            watchVisitor(w);
            speaking--;
            entityData.set(ACTION,1);
            return;
        }
        if (w.dimension()==Cocoon.KEY && tickCount%10==0) {
            fisher=null;
            double best=Double.MAX_VALUE;
            for (var p:w.players()) {
                if (!p.isAlive() || p.isSpectator() || p.fishing==null && !p.isHolding(Wildlife.get(CocoonFish.ID))) continue;
                double dist=distanceToSqr(p);
                if (dist<best) {best=dist;fisher=p;}
            }
        }
        if (fisher!=null && fisher.isAlive() && !fisher.isSpectator() && fisher.level()==w) {
            visitor=null;
            getLookControl().setLookAt(fisher,30,20);
            approach(fisher.position(),3,1);
        } else {
            approach(center(),3.25,.8);
            watchVisitor(w);
        }
        entityData.set(ACTION,0);
    }

    static void gift(ServerPlayer p,RandomSource random) {
        if (p.level().dimension()!=Cocoon.KEY || !p.isAlive() || p.isSpectator()) return;
        // 一次钓获只掷一次，即使有多位星岚在场
        Xinglan host=null;
        for (var x:p.serverLevel().getEntitiesOfClass(Xinglan.class,p.getBoundingBox().inflate(12))) {
            if (x.formal() && x.isAlive() && !x.inCombat() && !BossDebug.active(x) && x.distanceToSqr(p)<=144
                    && (host==null || x.distanceToSqr(p)<host.distanceToSqr(p))) host=x;
        }
        if (host==null || random.nextInt(100)!=0) return;
        var stack=new ItemStack(Figurines.xinglan());
        if (!p.addItem(stack)) {
            var item=p.drop(stack,false);
            if (item!=null) item.setTarget(p.getUUID());
        }
        host.visitor=p;
        host.speaking=36;
        say(p,"gift");
    }
    private static void say(ServerPlayer p,String key) {
        p.sendSystemMessage(Component.translatable("npc.miststar.xinglan."+key));
    }
    @Override protected InteractionResult mobInteract(Player guest,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || guest.isSpectator() || !isAlive()) return InteractionResult.PASS;
        if (!(guest instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        if (!formal() || BossDebug.active(this) || inCombat() || !p.canInteractWithEntity(this,0) || !p.hasLineOfSight(this)) return InteractionResult.FAIL;
        Survey.meetXinglan(p);
        visitor=p;
        speaking=32;
        getLookControl().setLookAt(p,45,30);
        if (p.isHolding(Wildlife.get(CocoonFish.ID))) say(p,"fish");
        else if (!p.isShiftKeyDown() && p.getMainHandItem().isEmpty()) {
            if (XinglanTrade.open(this,p)) say(p,"trade");
        } else say(p,"hello");
        return InteractionResult.CONSUME;
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (source.is(Cocoon.DISSOCIATION) || !BossDebug.allowed(this,source)) return false;
        float before=getHealth();
        if (!super.hurt(source,amount)) return false;
        if (formal() && isAlive() && before>getHealth() && source.getEntity() instanceof ServerPlayer p
                && XinglanBattle.present(this,p) && !source.is(DamageTypes.THORNS)) {
            if (battle==null) {
                XinglanTrade.close(this);
                battle=new XinglanBattle(this);
                speaking=returning=0;
                fisher=null;
                visitor=null;
            }
            if (battle.join(p)) {
                if (!BossDebug.active(this)) Survey.meetXinglan(p);
                say(p,"battle_start");
            }
        }
        return true;
    }
    // 阵亡结算在图腾和可取消的死亡事件之后，脱战逻辑也适用于无掉落的死亡。
    private static void playerDied(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        // 实体与玩家可能分处战场两端。只解除死者本人实际参加的各场战斗
        for (var x:p.serverLevel().getEntitiesOfClass(Xinglan.class,p.getBoundingBox().inflate(84,53,84),Xinglan::inCombat))
            if (x.battle.depart(p,event.getSource())) x.finish(true);
    }
    private void finish(boolean heal) {
        if (battle==null) return;
        var old=battle;
        battle=null;
        old.clear();
        if (heal && isAlive()) restore();
    }
    void resetTrial() {
        XinglanTrade.close(this);
        finish(false);
        restore();
    }
    private void restore() {
        setTarget(null);
        setLastHurtByMob(null);
        lastHurtByPlayer=null;
        lastHurtByPlayerTime=0;
        lastHurt=0;
        hurtTime=hurtDuration=invulnerableTime=speaking=returning=0;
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
        entityData.set(ACTION,0);
    }
    @Override public void onRemovedFromLevel() {
        XinglanTrade.close(this);
        finish(true);
        fisher=null;
        visitor=null;
        super.onRemovedFromLevel();
    }
    @Override public void handleEntityEvent(byte event) {
        if (event!=EntityEvent.POOF) super.handleEntityEvent(event);
    }

    @Override protected void dropCustomDeathLoot(ServerLevel level,DamageSource source,boolean playerKill) {
        super.dropCustomDeathLoot(level,source,playerKill);
        if (formal() && !BossDebug.active(this)) {
            spawnAtLocation(new ItemStack(Figurines.xinglan()));
            BossRewards.XINGLAN.loot(source,playerKill,getRandom(),this::spawnAtLocation);
        }
    }

    @Override public void die(DamageSource source) {
        boolean first=!dead && formal() && isAddedToLevel();
        super.die(source);
        if (!first || !dead || !(level() instanceof ServerLevel w)) return;
        XinglanTrade.close(this);
        var participants=battle==null?Set.<UUID>of():battle.participants;
        finish(false);
        BossRewards.XINGLAN.award(w,participants,source);
        XinglanBattle.advanceSky(this);
        if (natural) XinglanHome.get(w).defeated(this);
        if (source.getEntity() instanceof ServerPlayer p && !p.isCreative() && !p.isSpectator()) {
            Survey.meetXinglan(p);
            StarMail.xinglanBattle(p,true);
            say(p,"after");
        }
    }
}
