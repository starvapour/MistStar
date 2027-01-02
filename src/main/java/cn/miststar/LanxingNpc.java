package cn.miststar;

import java.util.EnumSet;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.control.SmoothSwimmingMoveControl;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidType;

public class LanxingNpc extends PathfinderMob implements Merchant {
    private static final EntityDataAccessor<Long> EXPRESSION_END =
            SynchedEntityData.defineId(LanxingNpc.class, EntityDataSerializers.LONG);
    static final EntityDataAccessor<Component> BUBBLE_TEXT = SynchedEntityData.defineId(LanxingNpc.class, EntityDataSerializers.COMPONENT);
    static final EntityDataAccessor<Integer> BUBBLE_LISTENER = SynchedEntityData.defineId(LanxingNpc.class, EntityDataSerializers.INT);
    static final EntityDataAccessor<Long> BUBBLE_END = SynchedEntityData.defineId(LanxingNpc.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<String> SITE = SynchedEntityData.defineId(LanxingNpc.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> CITY_JOB = SynchedEntityData.defineId(LanxingNpc.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Long> AIM_END = SynchedEntityData.defineId(LanxingNpc.class, EntityDataSerializers.LONG);
    static final EntityDataAccessor<Long> REELED_UNTIL = SynchedEntityData.defineId(LanxingNpc.class, EntityDataSerializers.LONG);
    private NpcRole role;
    private UUID companion;
    private net.minecraft.resources.ResourceKey<Level> cityLevel;
    private Settlement settlement;
    private BlockPos homePos, workstation;
    private boolean wildEncounter, traded, retained;
    private long arrival;
    private Player customer;
    final NpcLedger ledger = new NpcLedger(this);
    final NpcSocial social;
    final NpcDefense defense = new NpcDefense(this);
    CityResidents.Routine routine;
    private int xp;

    public LanxingNpc(EntityType<? extends LanxingNpc> type, Level level, NpcRole role) {
        super(type, level);
        this.role = role;
        social = new NpcSocial(this);
        // Mob 在父构造中创建默认导航并调用 registerGoals，此时身份尚未赋值
        if (role.aquatic) swimNavigation();
        if (role.race.equals("xinyu")) navigation = new GroundPathNavigation(this, level) {
            // 磁悬浮有地面支撑，但实体自身不接地，仍沿下方的步行路径前进
            @Override protected boolean canUpdatePath() { return hovering || super.canUpdatePath(); }
            @Override protected Vec3 getTempMobPos() { return hovering ? mob.position() : super.getTempMobPos(); }
        };
        if (role == NpcRole.QIYUE_SENTINEL) setPathfindingMalus(PathType.DANGER_POWDER_SNOW, 0);
        // 优先留出一格侧距，若被推到刺木旁仍可沿原路脱身
        setPathfindingMalus(PathType.DANGER_OTHER, 24);
        setPathfindingMalus(PathType.DANGER_FIRE, 24);
        if (level.isClientSide) return;
        goalSelector.addGoal(0, defense);
        goalSelector.addGoal(1, new TradeGoal());
        goalSelector.addGoal(1, new ReturnHome());
        goalSelector.addGoal(1, new FollowCompanion());
        if (role.aquatic) {
            seaPatrol();
        } else {
            goalSelector.addGoal(0, new FloatGoal(this));
            if (!role.young()) goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, .8));
        }
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    private void seaPatrol() {
        goalSelector.addGoal(4, new RandomSwimmingGoal(this, .9, 60) {
            @Override protected Vec3 getPosition() {
                Vec3 target = super.getPosition();
                if (target == null || random.nextInt(3) == 0) return target;
                // 多数巡游贴近海床，深水中保留悬游
                BlockPos feet = BlockPos.containing(target);
                for (int i = 0; i < 6 && level().isWaterAt(feet.below()); i++) feet = feet.below();
                return Vec3.atBottomCenterOf(feet);
            }
        });
    }

    public NpcRole role() { return role; }

    // 城内旧岗在读档时转为同尺寸的守卫，生成包与后续存档都使用守卫类型
    @Override public EntityType<?> getType() {
        return role != null && role.cityGuard() ? role.type.get() : super.getType();
    }

    void aimGun(int ticks) {
        entityData.set(AIM_END, ticks == 0 ? 0L : level().getGameTime() + ticks);
    }

    int aimTicks() { return (int)Math.max(0, entityData.get(AIM_END) - level().getGameTime()); }

    static final float HOVER_BASE = .58F;
    private boolean hovering;

    float hoverTarget(float partial) {
        float time = tickCount + partial + (getId() & 127);
        return HOVER_BASE + .08F * Mth.sin(time * .09F);
    }

    private boolean hover() {
        if (!isEffectiveAi() || !isAlive() || isNoGravity() || isPassenger() || isSleeping() || isInLiquid()
                || defense.flight.flying() || hasEffect(MobEffects.LEVITATION) || onClimbable()) return false;
        Vec3 velocity = getDeltaMovement();
        if (velocity.y > 0 || velocity.y < -.35 || fallDistance > 1.5F) return false;
        var box = getBoundingBox();
        double above = .76, below = -.8;
        for (var shape : level().getBlockCollisions(this, box.expandTowards(0, above, 0).expandTowards(0, below, 0))) {
            above = shape.collide(Direction.Axis.Y, box, above);
            below = shape.collide(Direction.Axis.Y, box, below);
        }
        if (below <= -.8) return false;
        // 每刻从实际支撑面量起，低顶留出头饰净空，碰到低门楣先缓降通过
        double dy = Math.min(hoverTarget(0) + below, above - .10);
        if (horizontalCollision) dy = Math.min(dy, -.10);
        setDeltaMovement(velocity.x, Mth.clamp(Math.max(below, dy), -.10, .10), velocity.z);
        // 本次移动沿用地面加速和跨阶，原版 move 会按真实碰撞重算接地状态
        setOnGround(true);
        return true;
    }

    private void swimNavigation() {
        setPathfindingMalus(PathType.WATER, 0);
        navigation = new WaterBoundPathNavigation(this, level());
        moveControl = new SmoothSwimmingMoveControl(this, 55, 12, .14F, 0, false);
    }

    boolean aquatic() { return role.aquatic; }

    private static final String FIELD_BANK = "field:banker_";

    boolean bankOutpost() { return entityData.get(CITY_JOB).startsWith(FIELD_BANK); }

    void bindAngler() { entityData.set(CITY_JOB, "angler_" + role.race); }

    public boolean cityResident() { return !entityData.get(CITY_JOB).isEmpty() && !bankOutpost() && !SeaAngler.is(this); }

    public boolean isChef() { return cityJob().startsWith("chef_"); }

    public String cityJob() {
        String name = entityData.get(CITY_JOB);
        if (name.startsWith(FIELD_BANK)) return "banker_" + role.race;
        return name.equals("resident") ? "" : name;
    }

    // 野外柜台沿用同族银行职业，不进入城市作息、住宅和补员队列。
    void bindBankOutpost(BlockPos feet) {
        bindHome(null, feet, feet);
        entityData.set(CITY_JOB, FIELD_BANK + role.race);
        restrictTo(feet, 2);
        removeAllGoals(goal -> goal instanceof RandomStrollGoal);
    }

    public void bindCity(String job, BlockPos feet) {
        bindHome(null, feet, feet);
        cityLevel = level().dimension();
        entityData.set(CITY_JOB, job.isEmpty() ? "resident" : job);
        if (!level().isClientSide && routine == null) {
            routine = new CityResidents.Routine(this);
            goalSelector.addGoal(2, routine);
        }
    }

    boolean cityChild() {
        return switch (role) {
            case XIHAI_CHILD, QIYUE_CHILD, XINYU_CHILD -> true;
            case HENGGUANG_CHILD -> cityResident();
            default -> false;
        };
    }

    public BlockPos homePos() { return homePos; }
    public BlockPos workstation() { return workstation; }
    public Settlement settlement() { return settlement; }
    Landmark landmark() {
        var name = entityData.get(SITE);
        return name.isEmpty() ? null : Landmark.valueOf(name);
    }

    void bindSite(Landmark site,BlockPos home,BlockPos station) {
        bindHome(null,home,station);
        entityData.set(SITE,site.name());
    }

    @Override protected Component getTypeName() {
        if (!cityJob().isEmpty()) return Component.translatable("npc.miststar.city."+cityJob()+".title");
        return landmark()==Landmark.LODGE ? Component.translatable("npc.miststar.hunter.title") : super.getTypeName();
    }
    public boolean isWildEncounter() { return wildEncounter; }
    public boolean hasTraded() { return traded; }
    UUID groupId() { return companion != null && companion.compareTo(getUUID()) < 0 ? companion : getUUID(); }

    public void bindHome(Settlement site, BlockPos home, BlockPos station) {
        entityData.set(SITE,"");
        entityData.set(CITY_JOB,"");
        settlement = site;
        homePos = home.immutable();
        workstation = station.immutable();
        restrictTo(homePos, 16);
        setPersistenceRequired();
    }

    void beginEncounter() {
        wildEncounter = true;
        arrival = level().getGameTime();
        // 由巡旅计时统一处理离场，避免原版随机清退拆散编队
        setPersistenceRequired();
    }

    public void markTraded() {
        traded = true;
        retainGroup();
    }

    private void retainGroup() {
        retained = true;
        setPersistenceRequired();
        LanxingNpc other = companion();
        if (other != null) {
            other.retained = true;
            other.setPersistenceRequired();
        }
    }

    @Override public void tick() {
        super.tick();
        if (isAlive() && level() instanceof ServerLevel world) {
            if (customer != null && (!customer.isAlive() || customer.isRemoved() || customer.level() != world
                    || distanceToSqr(customer) > 64)) setTradingPlayer(null);
            if (routine != null) routine.update(world);
            defense.tick(world);
            if (!SeaAngler.busy(this) && (routine == null || routine.social())) social.tick(world);
            ledger.restock(world.getDayTime());
        }
        if (!wildEncounter || retained || !(level() instanceof ServerLevel server) || tickCount % 20 != 0) return;
        LanxingNpc other = companion();
        if (hasCustomName() || traded || other != null && (other.hasCustomName() || other.retained)) {
            retainGroup();
            return;
        }
        if (server.getGameTime() - arrival < 48000 && server.players().stream().anyMatch(p ->
                p.isAlive() && !p.isSpectator() && (distanceToSqr(p) <= 128 * 128
                        || other != null && other.distanceToSqr(p) <= 128 * 128))) return;
        if (other != null) other.discard();
        SeaAnglerSpawn.depart(this);
        discard();
    }

    private final class ReturnHome extends Goal {
        private int nextCheck;
        ReturnHome() { setFlags(EnumSet.of(Flag.MOVE)); }
        @Override public boolean canUse() {
            if (homePos == null || routine != null || tickCount < nextCheck || customer != null) return false;
            nextCheck = tickCount + 60;
            double distance = homePos.distSqr(blockPosition());
            if (bankOutpost()) return distance > 0;
            return distance > 16 * 16 || distance > 4 && (level().isNight()
                    || LocalWeather.obscured((ServerLevel)level(), blockPosition()));
        }
        @Override public void start() {
            navigation.moveTo(homePos.getX() + .5, homePos.getY(), homePos.getZ() + .5, 1);
        }
        @Override public boolean canContinueToUse() {
            return customer == null && !navigation.isDone() && homePos.distSqr(blockPosition()) > (bankOutpost() ? 0 : 4);
        }
        @Override public void stop() { navigation.stop(); }
    }

    @Override public boolean canDrownInFluidType(FluidType fluid) {
        if (aquatic() && fluid == Fluids.WATER.getFluidType()) return false;
        return super.canDrownInFluidType(fluid);
    }

    @Override public void travel(Vec3 input) {
        hovering = role.race.equals("xinyu") && hover();
        if (aquatic() && isEffectiveAi() && isInWater()) {
            moveRelative(getSpeed(), input);
            move(MoverType.SELF, getDeltaMovement());
            setDeltaMovement(getDeltaMovement().scale(.9));
        } else super.travel(input);
        if (hovering) {
            // 下刻重新按支撑面求竖直位移，不累加重力和上次的浮动速度
            setDeltaMovement(getDeltaMovement().multiply(1, 0, 1));
            fallDistance = 0;
        }
    }

    public boolean hasCompanion() { return companion != null; }
    UUID companionId() { return companion; }

    void restoreCityFamily(UUID id, UUID relative) {
        setUUID(id);
        companion = relative;
    }

    public void pairWith(LanxingNpc other) {
        companion = other.getUUID();
        other.companion = getUUID();
    }

    public LanxingNpc companion() {
        if (companion != null && level() instanceof ServerLevel server
                && server.getEntity(companion) instanceof LanxingNpc other && other.isAlive()
                && getUUID().equals(other.companion)) return other;
        return null;
    }

    private final class FollowCompanion extends Goal {
        private LanxingNpc leader;
        private int repath;

        FollowCompanion() { setFlags(EnumSet.of(Flag.MOVE)); }

        @Override public boolean canUse() {
            if (!hasCompanion() || routine != null && !routine.social()) return false;
            LanxingNpc other = companion();
            if (other == null || other.role.young() || distanceToSqr(other) < 16) return false;
            // 成年搭档由 UUID 确定领队，避免双方同时向对方旧位置折返
            if (!role.young() && getUUID().compareTo(other.getUUID()) < 0) return false;
            leader = other;
            return true;
        }

        @Override public boolean canContinueToUse() {
            return (routine == null || routine.social()) && leader == companion() && distanceToSqr(leader) > 2.25;
        }

        @Override public void tick() {
            if (--repath > 0) return;
            repath = adjustedTickDelay(10);
            navigation.moveTo(leader, 1.15);
        }

        @Override public void stop() {
            navigation.stop();
            leader = null;
            repath = 0;
        }
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (companion != null) tag.putUUID("Companion", companion);
        if (homePos != null) {
            if (bankOutpost()) tag.putBoolean("BankOutpost", true);
            else if (cityResident()) {
                tag.putString("CityJob", entityData.get(CITY_JOB));
                if (role == NpcRole.XIHAI_ATTENDANT) tag.putBoolean("LandDuty", true);
                tag.putString("CityLevel",cityLevel.location().toString());
            }
            else if (settlement != null) tag.putString("Settlement", settlement.name());
            else tag.putString("Landmark",entityData.get(SITE));
            tag.putLong("HomePos", homePos.asLong());
            tag.putLong("Workstation", workstation.asLong());
        }
        if (SeaAngler.is(this)) tag.putBoolean("SeaAngler", true);
        tag.putBoolean("WildEncounter", wildEncounter);
        tag.putLong("Arrival", arrival);
        tag.putBoolean("Traded", traded);
        tag.putBoolean("Retained", retained);
        tag.putInt("Xp", xp);
        ledger.save(tag);
        defense.flight.save(tag);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        companion = tag.hasUUID("Companion") ? tag.getUUID("Companion") : null;
        if (tag.getBoolean("BankOutpost")) bindBankOutpost(BlockPos.of(tag.getLong("HomePos")));
        else if (tag.contains("Settlement")) bindHome(Settlement.valueOf(tag.getString("Settlement")),
                BlockPos.of(tag.getLong("HomePos")), BlockPos.of(tag.getLong("Workstation")));
        else if (tag.contains("CityJob")) {
            String job = tag.getString("CityJob");
            if (role == NpcRole.QIYUE_SENTINEL && job.equals("resident")) {
                role = NpcRole.QIYUE_GUARD;
                setPathfindingMalus(PathType.DANGER_POWDER_SNOW, PathType.DANGER_POWDER_SNOW.getMalus());
            }
            // 旧圣城岗没有陆勤标记，林中纪念亭走独立的聚落分支
            if (role == NpcRole.XIHAI_ATTENDANT && job.equals("resident") && !tag.getBoolean("LandDuty")) {
                role = NpcRole.XIHAI_PATROL;
                swimNavigation();
                removeAllGoals(goal -> goal instanceof WaterAvoidingRandomStrollGoal || goal instanceof FloatGoal);
                seaPatrol();
            }
            bindCity(job, BlockPos.of(tag.getLong("HomePos")));
            var city = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("CityLevel"));
            if (city != null) cityLevel = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, city);
        }
        else if (tag.contains("Landmark")) bindSite(Landmark.valueOf(tag.getString("Landmark")),
                BlockPos.of(tag.getLong("HomePos")),BlockPos.of(tag.getLong("Workstation")));
        if (tag.getBoolean("SeaAngler")) SeaAngler.bind(this);
        wildEncounter = tag.getBoolean("WildEncounter");
        arrival = tag.getLong("Arrival");
        traded = tag.getBoolean("Traded");
        retained = tag.getBoolean("Retained");
        xp = tag.getInt("Xp");
        ledger.load(tag);
        defense.flight.load(tag);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(EXPRESSION_END, 0L);
        builder.define(AIM_END, 0L);
        builder.define(BUBBLE_TEXT, Component.empty());
        builder.define(SITE,"");
        builder.define(CITY_JOB,"");
        builder.define(REELED_UNTIL,0L);
        builder.define(BUBBLE_LISTENER, 0);
        builder.define(BUBBLE_END, 0L);
    }

    public int expressionTicks() {
        return (int)Math.max(0, Math.min(100, entityData.get(EXPRESSION_END) - level().getGameTime()));
    }

    public void triggerExpression() {
        if (!isClientSide()) entityData.set(EXPRESSION_END, level().getGameTime() + 100);
    }

    private final class TradeGoal extends Goal {
        TradeGoal() { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
        @Override public boolean canUse() { return customer != null; }
        @Override public void start() { navigation.stop(); }
        @Override public void tick() { getLookControl().setLookAt(customer, 30, 30); }
    }

    public int tier() { return ledger.tier(); }
    boolean refuses(ServerPlayer player) { return ledger.refuses(player); }
    void befriend(ServerPlayer player) { ledger.befriend(player); }
    void bellBonus(ServerPlayer player) { ledger.bonus(player); }

    private Component line(String key) {
        if (!cityJob().isEmpty() && (key.startsWith("trade_") || Bank.isClerk(this) || SeaAngler.is(this)))
            return Component.translatable("npc.miststar.city."+cityJob()+"."+key);
        if (landmark()==Landmark.LODGE) return Component.translatable("npc.miststar.hunter."+key);
        return Component.translatable("npc.miststar." + role.id + "." + key);
    }

    @Override public boolean hurt(DamageSource source, float amount) {
        boolean damaged = super.hurt(source, amount);
        if (!damaged || !(level() instanceof ServerLevel server)) return damaged;
        if (!role.id.startsWith("xinyu_")) triggerExpression();
        if (!defense.hurt(source)) NpcBubble.say(this, line("hurt"), null);
        if (SeaAngler.is(this)) return true;
        LanxingNpc other = companion();
        if (source.getEntity() instanceof ServerPlayer player) {
            if (homePos != null && !player.isCreative() && !player.isSpectator()
                    && !source.is(net.minecraft.world.damagesource.DamageTypes.THORNS)) CityProperty.assault(player, this);
            ledger.boycott(player);
            for (var npc : server.getEntitiesOfClass(LanxingNpc.class, getBoundingBox().inflate(32),
                    n -> n != this && distanceToSqr(n) <= 1024 && (n == other || role.race.equals(n.role.race))))
                npc.ledger.boycott(player);
        }
        return true;
    }

    @Override public void setLeashedTo(Entity holder, boolean sync) {
        boolean fresh = getLeashData() == null;
        super.setLeashedTo(holder, sync);
        // 原版成功系绳后才扣除手中的拴绳。围栏交接和已有绳结不重复结算。
        if (fresh && isAlive() && holder instanceof ServerPlayer player && getLeashHolder() == player
                && player.isHolding(Items.LEAD)) onCaptured(player, true);
    }

    void onCaptured(ServerPlayer player) { onCaptured(player, false); }

    private void onCaptured(ServerPlayer player, boolean leashed) {
        if (player.isCreative() || player.isSpectator()) return;
        if (leashed) {
            // 本人按职业反击或躲避，不调用受伤呼援，以免惊动看不见现场的同族。
            ledger.boycott(player);
            defense.engage(player, position(), false);
        }
        boolean witnessed = false;
        // 只有同时看见玩家和被带走同族的居民才算目击者。
        for (var witness : level().getEntitiesOfClass(LanxingNpc.class, getBoundingBox().inflate(32))) {
            if (witness == this || !witness.isAlive() || witness.isSleeping() || !role.race.equals(witness.role.race)
                    || distanceToSqr(witness) > 1024 || !witness.hasLineOfSight(player) || !witness.hasLineOfSight(this)) continue;
            witness.ledger.boycott(player);
            boolean protect = role.young() && !witness.role.young();
            witness.defense.engage(player, position(), protect);
            if (!protect) NpcBubble.say(witness, Component.translatable(
                    leashed ? "npc.miststar.common.leash" : "npc.miststar.common.capture"), null);
            witnessed = true;
        }
        if (witnessed) Wildlife.award(player, "stasis_trafficker");
    }

    @Override public void die(DamageSource source) {
        boolean resident = !dead && isAddedToLevel() && cityResident();
        super.die(source);
        // 等待 NeoForge 处理死亡取消。卸载、跨维度转移、巡旅离场和调试清理均不登记。
        if (resident && dead && level() instanceof ServerLevel server) {
            ServerLevel home = server.getServer().getLevel(cityLevel);
            if (home != null) CityRepopulation.died(home, this);
        }
    }

    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || customer != null) return super.mobInteract(player, hand);
        if (player instanceof ServerPlayer server) {
            navigation.stop();
            triggerExpression();
            if (SeaAngler.busy(this)) NpcBubble.tell(this, server, Component.translatable("npc.miststar.common.refuse"));
            else if (cityChild() || role.cityGuard() || player.isShiftKeyDown()) social.service(server);
            else if (refuses(server)) NpcBubble.tell(this, server, Component.translatable("npc.miststar.common.refuse"));
            else {
                setTradingPlayer(server);
                WalletTrade.open(this, server, NpcSpecialty.heading(this), tier());
                if (server.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu) {
                    NpcBubble.say(this, line("trade_open"), server);
                    if (ledger.offers.stream().anyMatch(o -> o.getSpecialPriceDiff() < 0))
                        NpcBubble.tell(this, server, Component.translatable("npc.miststar.common.discount"));
                    onOpenTrade(server);
                    RemoteTrade.hint(server, this);
                } else setTradingPlayer(null);
            }
        }
        return InteractionResult.sidedSuccess(isClientSide());
    }

    public void onOpenTrade(ServerPlayer player) { Survey.discoverNpc(player, this); }

    @Override public void setTradingPlayer(Player player) {
        customer = player;
        if (player instanceof ServerPlayer server) ledger.price(server);
        else ledger.offers.forEach(MerchantOffer::resetSpecialPriceDiff);
    }
    @Override public Player getTradingPlayer() { return customer; }
    @Override public MerchantOffers getOffers() { return ledger.stock(); }
    @Override public void overrideOffers(MerchantOffers value) {
        ledger.overrideOffers(value);
    }
    @Override public void notifyTrade(MerchantOffer offer) {
        if (Bank.isClerk(this)) {
            if (customer instanceof ServerPlayer player) {
                RemoteTrade.exchanged(player, this, offer);
                Survey.discoverNpc(player, this);
                NpcBubble.say(this, line("trade_done"), player);
                triggerExpression();
            }
            return;
        }
        if (NpcTrades.exchange(offer)) return;
        offer.increaseUses();
        markTraded();
        triggerExpression();
        if (customer instanceof ServerPlayer player) {
            RemoteTrade.traded(player, this, offer);
            recordCommerce(player);
            if (landmark()!=null) Wildlife.award(player,"local_market");
            befriend(player);
            if (homePos != null) CityProperty.trade(player, this);
            NpcBubble.say(this, line("trade_done"), player);
            if (offer.shouldRewardExp()) net.minecraft.world.entity.ExperienceOrb.award(
                    player.serverLevel(), position(), 3 + random.nextInt(4));
        }
    }
    private void recordCommerce(ServerPlayer player) {
        // 各族成交分别计入原版进度，开窗和免费服务不累计通商次数
        var commerce = player.server.getAdvancements().get(
                net.minecraft.resources.ResourceLocation.parse("miststar:field/four_races_commerce"));
        if (commerce != null) player.getAdvancements().award(commerce, role.race);
        switch (role.race) {
            case "xihai" -> {
                if (player.isUnderWater()) Wildlife.award(player, "cross_sea_bargain");
            }
            case "qiyue" -> {
                if (player.level().getMaxLocalRawBrightness(BlockPos.containing(player.getEyePosition())) <= 5)
                    Wildlife.award(player, "under_silver_pupils");
            }
            case "xinyu" -> {
                if (NpcTravel.nearThunderwood(player.serverLevel(), player.blockPosition()))
                    Wildlife.award(player, "thunder_frequency");
            }
            case "hengguang" -> Wildlife.award(player, "living_hair_guide");
        }
    }
    @Override public void notifyTradeUpdated(ItemStack stack) {}
    @Override public int getVillagerXp() { return xp; }
    // 原版结果槽扣款后通过 overrideXp 统一结算经验
    @Override public void overrideXp(int value) {
        int previous = tier();
        xp = Bank.isClerk(this) ? Math.clamp(value, 0, Bank.MAX_XP) : value;
        if (tier() > previous && customer instanceof ServerPlayer player) {
            ledger.price(player);
            player.sendMerchantOffers(player.containerMenu.containerId, getOffers(), tier(), xp, true, true);
            if (!Bank.isClerk(this)) RemoteTrade.hint(player, this);
        }
    }
    @Override public boolean canRestock() { return true; }
    @Override public boolean showProgressBar() { return true; }
    @Override public SoundEvent getNotifyTradeSound() { return SoundEvents.VILLAGER_YES; }
    @Override public boolean isClientSide() { return level().isClientSide; }
}
