package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.HashSet;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.stats.Stats;
import net.minecraft.world.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
public final class RangedGear extends Item {
    static final String PIPE="thorn_blowpipe",SLING="bounce_sling",BLADE="spinner_boomerang";
    static final String DART="thorn_dart",VENOM="venom_dart",FROST="frost_dart";
    private static final String IN_FLIGHT="MiststarReturningBlade";
    static final DeferredHolder<EntityType<?>, EntityType<Shot>> TYPE=Miststar.ENTITIES.register("field_shot",()->
            EntityType.Builder.<Shot>of(Shot::new,MobCategory.MISC).sized(.2f,.2f).noSave().noSummon()
                    .clientTrackingRange(6).updateInterval(1).build("miststar:field_shot"));

    static void register() {
        for (String id:new String[]{DART,VENOM,FROST}) Wildlife.item(id,()->new Item(new Properties()));
        Wildlife.item(PIPE,()->new RangedGear(PIPE,192));
        Wildlife.item(SLING,()->new RangedGear(SLING,256));
        Wildlife.item(BLADE,()->new RangedGear(BLADE,384));
    }

    private final String id;
    private RangedGear(String id,int durability) {
        super(new Properties().durability(durability));
        this.id=id;
    }
    private float attackDamage(boolean airborne) {
        return switch(id) {
            case PIPE -> airborne?6.25f:5;
            case SLING -> 6.5f;
            case BLADE -> 7.5f;
            default -> throw new IllegalStateException(id);
        };
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.miststar.ranged_damage",ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(attackDamage(false)))
                .withStyle(ChatFormatting.DARK_GREEN));
        if (attackDamage(true)!=attackDamage(false))
            lines.add(Component.translatable("tooltip.miststar.ranged_air_damage",ItemAttributeModifiers.ATTRIBUTE_MODIFIER_FORMAT.format(attackDamage(true)))
                    .withStyle(ChatFormatting.DARK_GREEN));
    }
    @Override public int getEnchantmentValue() { return 14; }
    @Override public boolean isValidRepairItem(ItemStack tool,ItemStack material) {
        return switch(id) {
            case PIPE -> material.is(Items.STICK);
            case SLING -> material.is(Items.LEATHER);
            default -> material.is(Items.COPPER_INGOT) || material.is(Items.BONE)
                    || material.is(Wildlife.get("fourarm_current_spinner_observation"))
                    || material.is(Wildlife.get("bonecracker_bird_pecked_bone"));
        };
    }
    @Override public int getUseDuration(ItemStack stack,LivingEntity entity) { return 72000; }
    @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.NONE; }

    private boolean accepts(ItemStack stack) {
        if (id.equals(SLING)) return stack.is(Items.COBBLESTONE) || stack.is(Items.GRAVEL) || stack.is(Items.COBBLED_DEEPSLATE);
        return stack.is(Wildlife.get(DART)) || stack.is(Wildlife.get(VENOM)) || stack.is(Wildlife.get(FROST));
    }
    private ItemStack ammo(Player p) {
        if (accepts(p.getMainHandItem())) return p.getMainHandItem();
        if (accepts(p.getOffhandItem())) return p.getOffhandItem();
        for (var stack:p.getInventory().items) if (accepts(stack)) return stack;
        if (p.hasInfiniteMaterials()) return new ItemStack(id.equals(PIPE)?Wildlife.get(DART):Items.COBBLESTONE);
        return ItemStack.EMPTY;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand) {
        var stack=p.getItemInHand(hand);
        if (id.equals(BLADE)) {
            if (!level.isClientSide && (p.getPersistentData().contains(IN_FLIGHT) || !fire(p,hand,stack,stack)))
                return InteractionResultHolder.fail(stack);
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),level.isClientSide);
        }
        if (ammo(p).isEmpty()) return InteractionResultHolder.fail(stack);
        p.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }
    @Override public void releaseUsing(ItemStack stack,Level level,LivingEntity user,int remaining) {
        if (level.isClientSide || !(user instanceof Player p) || id.equals(BLADE)
                || getUseDuration(stack,p)-remaining<drawTicks(stack)) return;
        var ammunition=ammo(p);
        if (!ammunition.isEmpty()) fire(p,p.getUsedItemHand(),stack,ammunition);
    }

    // 发射节奏、飞行速度和命中结算都读取同一件武器，换手不改变在途弹丸
    static int rhythm(ItemStack weapon,int base) {
        return Math.round(base*(1-.15f*StarEnchantments.level(weapon,"swift_volley")));
    }
    int drawTicks(ItemStack weapon) { return rhythm(weapon,id.equals(PIPE)?8:13); }
    double speed(ItemStack weapon,boolean returning) {
        double base=switch(id) {
            case PIPE -> 2.6;
            case SLING -> 2.1;
            default -> returning?1.95:1.55;
        };
        return base*(1+(returning?.15:.1)*StarEnchantments.level(weapon,"swift_volley"));
    }

    @SubscribeEvent public static void drawBow(LivingEntityUseItemEvent.Tick event) {
        var bow=event.getItem();
        if (!bow.is(Items.BOW)) return;
        int elapsed=bow.getUseDuration(event.getEntity())-event.getDuration();
        if (elapsed>=20) return;
        int ticks=rhythm(bow,20);
        // 在原版倒计时之前补齐本刻蓄力，使两端弓弦动画与满弓伤害同步
        int frame=(elapsed*ticks+19)/20;
        int next=(frame+1)*20/ticks;
        if (next>elapsed+1) event.setDuration(event.getDuration()-(next-elapsed-1));
    }

    @SubscribeEvent public static void launchArrow(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || event.loadedFromDisk() || !(event.getEntity() instanceof AbstractArrow arrow)) return;
        var bow=arrow.getWeaponItem();
        if (bow==null || !bow.is(Items.BOW) && !(bow.getItem() instanceof FieldArchery)) return;
        int level=StarEnchantments.level(bow,"swift_volley");
        if (level>0) arrow.setDeltaMovement(arrow.getDeltaMovement().scale(1+.1*level));
    }
    float damage(ItemStack weapon,LivingEntity victim) {
        boolean airborne=victim.isFallFlying() || victim instanceof FlyingMob || victim instanceof Mob m && DiveCombat.active(m)
                || !victim.onGround() && !victim.isInWaterOrBubble() && !victim.isInLava() && !victim.onClimbable();
        return attackDamage(airborne);
    }

    private boolean fire(Player p,InteractionHand hand,ItemStack stack,ItemStack ammo) {
        var w=(ServerLevel)p.level();
        var shot=new Shot(TYPE.get(),w);
        shot.setOwner(p);
        shot.weapon=stack.copyWithCount(1);
        shot.getEntityData().set(Shot.AMMO,new ItemStack(ammo.getItem()));
        shot.setPos(p.getEyePosition().add(0,-.09,0));
        shot.axis=p.getLookAngle();
        shot.side=Vec3.directionFromRotation(0,p.getYRot()+90);
        shot.setDeltaMovement(shot.axis.scale(speed(stack,false)));
        if (!w.addFreshEntity(shot)) return false;
        if (!id.equals(BLADE)) ammo.consume(1,p);
        stack.hurtAndBreak(1,p,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
        if (id.equals(BLADE) && !p.hasInfiniteMaterials() && !stack.isEmpty()) {
            // 实物只存在玩家存档内，飞行实体仅携带用于结算的快照
            var tag=new CompoundTag();
            tag.put("Stack",stack.save(p.registryAccess()));
            tag.putUUID("Shot",shot.getUUID());
            tag.putLong("ReturnBy",w.getGameTime()+60);
            tag.putBoolean("Offhand",hand==InteractionHand.OFF_HAND);
            p.getPersistentData().put(IN_FLIGHT,tag);
            p.setItemInHand(hand,ItemStack.EMPTY);
            shot.escrow=true;
        }
        p.getCooldowns().addCooldown(this,id.equals(BLADE)?rhythm(shot.weapon,12):2);
        p.awardStat(Stats.ITEM_USED.get(this));
        w.playSound(null,p.blockPosition(),id.equals(BLADE)?SoundEvents.TRIDENT_THROW.value():SoundEvents.ARROW_SHOOT,
                SoundSource.PLAYERS,.62f,id.equals(PIPE)?1.95f:id.equals(SLING)?1.05f:.72f);
        return true;
    }

    private static void recover(Player p) {
        var data=p.getPersistentData();
        if (!data.contains(IN_FLIGHT)) return;
        var tag=data.getCompound(IN_FLIGHT);
        var hand=tag.getBoolean("Offhand")?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
        // 飞行期间背包被填满就保留寄存，腾出空格后再归还
        if (p.isAlive() && !p.getItemInHand(hand).isEmpty() && p.getInventory().getFreeSlot()<0) return;
        var stack=ItemStack.parseOptional(p.registryAccess(),tag.getCompound("Stack"));
        data.remove(IN_FLIGHT);
        if (p.getItemInHand(hand).isEmpty()) p.setItemInHand(hand,stack);
        else p.getInventory().placeItemBackInInventory(stack);
    }
    @SubscribeEvent public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) recover(p);
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) recover(p);
    }
    @SubscribeEvent public static void checkReturn(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.getPersistentData().contains(IN_FLIGHT)) return;
        var tag=p.getPersistentData().getCompound(IN_FLIGHT);
        if (!(p.serverLevel().getEntity(tag.getUUID("Shot")) instanceof Shot shot) || shot.isRemoved()
                || p.level().getGameTime()>=tag.getLong("ReturnBy")) recover(p);
    }

    static final class Shot extends Projectile {
        private static final EntityDataAccessor<ItemStack> AMMO=SynchedEntityData.defineId(Shot.class,EntityDataSerializers.ITEM_STACK);
        private final Set<Integer> struck=new HashSet<>();
        private ItemStack weapon=ItemStack.EMPTY;
        private Vec3 axis,side;
        private boolean returning,escrow;
        private double distance;
        private int turn;
        Shot(EntityType<? extends Shot> type,Level level) { super(type,level); }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(AMMO,ItemStack.EMPTY); }
        ItemStack ammo() { return entityData.get(AMMO); }
        ItemStack weapon() { return weapon; }
        private void finish(Player p) {
            if (escrow) recover(p);
            discard();
        }
        @Override public void tick() {
            super.tick();
            if (level().isClientSide) return;
            if (!(getOwner() instanceof Player p) || !p.isAlive() || p.level()!=level()) { discard(); return; }
            if (escrow) {
                var tag=p.getPersistentData().getCompound(IN_FLIGHT);
                if (!tag.hasUUID("Shot") || !tag.getUUID("Shot").equals(getUUID())) { discard(); return; }
            }
            var w=(ServerLevel)level();
            var gear=(RangedGear)weapon.getItem();
            boolean blade=gear.id.equals(BLADE);
            double speed=gear.speed(weapon,returning);
            Vec3 start=position(),step=getDeltaMovement();
            if (returning) {
                // 回程不再判伤，向手边收拢的同时逐渐减小侧向偏移
                var to=p.getEyePosition().add(0,-.32,0).subtract(start);
                if (to.length()<=speed || tickCount>=55) { finish(p); return; }
                if (++turn<=3 && distance<21) {
                    double a=turn*Math.PI/4;
                    step=axis.scale(Math.cos(a)).subtract(side.scale(Math.sin(a))).scale(speed*.63);
                } else if (turn==1) step=side.scale(-speed*.65).subtract(axis.scale(.18));
                else step=to.normalize().add(side.scale(-Math.min(.45,to.length()*.045))).normalize().scale(speed);
            } else if (blade) {
                double next=Math.min(22,distance+speed);
                double drift=.52*(Math.sin(next*Math.PI/22)-Math.sin(distance*Math.PI/22));
                step=axis.scale(next-distance).add(side.scale(drift));
                distance=next;
            } else {
                double range=gear.id.equals(PIPE)?26:30;
                step=step.normalize().scale(Math.min(range-distance,step.length()));
                distance+=step.length();
            }
            Vec3 end=start.add(step);
            if (!w.hasChunkAt(BlockPos.containing(end))) { finish(p); return; }
            if (!returning) {
                var wall=w.clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
                end=wall.getLocation();
                // 每次以最近的实体为准，已经命中的目标从本段和后续弹道剔除
                while (struck.size()<(blade?2:1)) {
                    var hit=ProjectileUtil.getEntityHitResult(w,this,start,end,new AABB(start,end).inflate(.3),
                            e->e instanceof LivingEntity && e!=p && !struck.contains(e.getId()) && canHitEntity(e)
                                    && (!(e instanceof Player other) || p.canHarmPlayer(other)),blade?.22f:.1f);
                    if (hit==null) break;
                    var target=(LivingEntity)hit.getEntity();
                    struck.add(target.getId());
                    impact(p,gear,target,step);
                    if (!blade) { discard(); return; }
                }
                if (wall.getType()!=HitResult.Type.MISS || distance>=(blade?22:gear.id.equals(PIPE)?26:30)-.0001 || struck.size()==2) {
                    if (!blade) { discard(); return; }
                    returning=true;
                }
            }
            setPos(end);
            setDeltaMovement(blade?step:step.add(0,gear.id.equals(PIPE)?-.012:-.038,0));
            if (ammo().is(Wildlife.get(FROST))) w.sendParticles(ParticleTypes.SNOWFLAKE,end.x,end.y,end.z,2,.03,.03,.03,.01);
        }
        private void impact(Player p,RangedGear gear,LivingEntity target,Vec3 step) {
            if (target instanceof Mob mob) {
                if (DayNightEcology.active(mob.level())) DiveCombat.interrupt(mob,getOwner());
                if (ammo().is(Wildlife.get(FROST))) CombatCounterplay.interruptVolley(mob);
            }
            if (!target.hurt(damageSources().thrown(this,p),gear.damage(weapon,target))) return;
            if (gear.id.equals(SLING)) {
                target.knockback(1.4,-step.x,-step.z);
                if (target instanceof Mob mob) DiveCombat.carryKnockback(mob);
            }
            if (ammo().is(Wildlife.get(VENOM))) target.addEffect(new MobEffectInstance(Conditions.venom(),80),p);
            if (ammo().is(Wildlife.get(FROST))) Conditions.chill(target,p,80);
        }
    }
}
