package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import java.util.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

final class NpcGadget extends Item {
    private enum Kind {
        GILL("xihai_gill_rebreather",64,"resin_grass_resin",20),
        MIRROR("qiyue_lunar_mirror",64,Heartbind.RESIN,15),
        GLIDER("xinyu_magnet_glider",80,"charged_mist",8),
        TETHER("hengguang_silk_tether",96,"silkbind_spider_silk",3),
        BELL("furball_whistle_bell",0,null,30);

        final String id, material;
        final int durability, seconds;

        Kind(String id,int durability,String material,int seconds) {
            this.id=id;
            this.material=material;
            this.durability=durability;
            this.seconds=seconds;
        }
    }

    private final Kind kind;
    private record Pull(UUID center,long end,boolean silk) {}
    private static final Map<Mob,Pull> PULLS=new WeakHashMap<>();
    private static final Map<ServerPlayer,Integer> FLIGHTS=new WeakHashMap<>();

    static void register() {
        for (var k:Kind.values()) Wildlife.item(k.id,()->new NpcGadget(k));
        var bus=NeoForge.EVENT_BUS;
        bus.addListener(NpcGadget::contact);
        bus.addListener(NpcGadget::pull);
        bus.addListener(NpcGadget::land);
        bus.addListener(NpcGadget::fall);
    }

    private NpcGadget(Kind kind) {
        super(kind.durability==0 ? new Properties().stacksTo(1) : new Properties().durability(kind.durability));
        this.kind=kind;
    }

    @Override public boolean isValidRepairItem(ItemStack stack,ItemStack ingredient) {
        return kind.material!=null && ingredient.is(Wildlife.get(kind.material));
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext ctx,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.miststar."+kind.id));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        int light=level.getMaxLocalRawBrightness(player.blockPosition());
        if (kind==Kind.MIRROR && light>6 && light<10) return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer p) {
            var w=p.serverLevel();
            int seconds=kind.seconds;
            switch (kind) {
                case GILL -> {
                    p.setAirSupply(p.getMaxAirSupply());
                    p.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING,1800));
                    p.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE,900));
                    p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,900));
                    if (p.isInWater()) {
                        p.setDeltaMovement(p.getLookAngle().scale(1.3));
                        p.hurtMarked=true;
                        w.sendParticles(ParticleTypes.BUBBLE,p.getX(),p.getEyeY(),p.getZ(),36,.4,.4,.4,.05);
                    }
                }
                case MIRROR -> mirror(w,p,light);
                case GLIDER -> {
                    var look=p.getLookAngle();
                    p.setDeltaMovement(look.x*1.25,.55+Math.max(0,look.y)*.45,look.z*1.25);
                    p.hurtMarked=true;
                    p.fallDistance=0;
                    p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,120));
                    FLIGHTS.put(p,p.tickCount);
                    pulse(w,p);
                }
                case TETHER -> {
                    if (p.isShiftKeyDown()) {
                        for (var drop:w.getEntities(p,p.getBoundingBox().inflate(12),
                                e->(e instanceof ItemEntity || e instanceof ExperienceOrb) && p.distanceToSqr(e)<=144)) {
                            drop.teleportTo(p.getX(),p.getY(),p.getZ());
                            drop.setDeltaMovement(Vec3.ZERO);
                        }
                        seconds=5;
                    } else {
                        var from=p.getEyePosition();
                        var end=p.pick(14,1,false).getLocation();
                        var hit=ProjectileUtil.getEntityHitResult(p,from,end,p.getBoundingBox().expandTowards(end.subtract(from)).inflate(1),
                                e->e.isPickable() && !e.isSpectator(),from.distanceToSqr(end));
                        if (hit==null || !attach(p,hit.getEntity())) return InteractionResultHolder.pass(stack);
                    }
                }
                case BELL -> {
                    w.playSound(null,p.blockPosition(),SoundEvents.BELL_BLOCK,SoundSource.PLAYERS,1,1.45f);
                    gather(w,p,24);
                    p.addEffect(new MobEffectInstance(MobEffects.LUCK,3600,1));
                    p.addEffect(new MobEffectInstance(MobEffects.REGENERATION,3600));
                    for (var npc:w.getEntitiesOfClass(LanxingNpc.class,p.getBoundingBox().inflate(16),n->p.distanceToSqr(n)<=256))
                        npc.bellBonus(p);
                }
            }
            spend(p,hand,seconds);
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    private void spend(ServerPlayer p,InteractionHand hand,int seconds) {
        p.getCooldowns().addCooldown(this,seconds*20);
        if (kind.durability!=0 && !p.hasInfiniteMaterials())
            p.getItemInHand(hand).hurtAndBreak(1,p,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
    }

    private static void mirror(ServerLevel w,ServerPlayer p,int light) {
        if (DayNightEcology.night(w)) p.addEffect(new MobEffectInstance(Conditions.keen(),600));
        if (light<=6) {
            for (var e:w.getEntitiesOfClass(LivingEntity.class,p.getBoundingBox().inflate(36),
                    e->e.isAlive() && !e.isSpectator() && e.distanceToSqr(p)<=1296))
                e.addEffect(new MobEffectInstance(MobEffects.GLOWING,240));
            p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,600));
        } else {
            p.removeEffect(MobEffects.BLINDNESS);
            p.removeEffect(MobEffects.DARKNESS);
            p.removeEffect(MobEffects.CONFUSION);
            var site=Settlement.nearest(w,p.blockPosition());
            if (site!=null) p.sendSystemMessage(NpcSocial.direction(p.position(),site.getCenter()));
        }
    }

    private static void pulse(ServerLevel w,ServerPlayer p) {
        for (int i=0;i<32;i++) {
            double angle=Math.PI*i/16;
            w.sendParticles(i%2==0?ParticleTypes.ELECTRIC_SPARK:ParticleTypes.WAX_ON,
                    p.getX()+Math.cos(angle)*1.7,p.getY()+.25,p.getZ()+Math.sin(angle)*1.7,1,.05,.1,.05,.02);
        }
        for (var e:w.getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(3.5),
                e->(NpcSocial.predator(e) && !(e instanceof NeutralMob) || e.getTarget()==p) && e.distanceToSqr(p)<=12.25))
            e.knockback(.45,p.getX()-e.getX(),p.getZ()-e.getZ());
    }

    private static void fall(LivingFallEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && FLIGHTS.containsKey(p)) event.setCanceled(true);
    }

    private static void land(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Integer launch=FLIGHTS.get(p);
        // 起跳包到达客户端前仍可能短暂处于着地状态
        if (launch==null || p.tickCount-launch<3) return;
        if (p.onGround() || p.isInWaterOrBubble() || p.isInLava() || p.isPassenger() || p.getAbilities().flying) {
            FLIGHTS.remove(p);
            if (p.onGround()) pulse(p.serverLevel(),p);
        }
    }

    private static void contact(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getItemStack().getItem() instanceof NpcGadget item) || item.kind!=Kind.TETHER) return;
        var player=event.getEntity();
        if (player.isShiftKeyDown() || player.getCooldowns().isOnCooldown(item) || !attach(player,event.getTarget())) return;
        if (player instanceof ServerPlayer p) item.spend(p,event.getHand(),item.kind.seconds);
        event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
        event.setCanceled(true);
    }

    private static boolean attach(Player p,Entity target) {
        if (!(target instanceof Mob mob) || !mob.isAlive() || mob.getTarget()!=null
                || NpcSocial.predator(mob) && !(mob instanceof NeutralMob) || p.distanceToSqr(mob)>196) return false;
        if (p instanceof ServerPlayer) {
            mob.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,60));
            mob.getNavigation().stop();
            PULLS.put(mob,new Pull(p.getUUID(),p.level().getGameTime()+40,true));
        }
        return true;
    }

    static void gather(ServerLevel w,LivingEntity center,int radius) {
        for (var mob:w.getEntitiesOfClass(Mob.class,center.getBoundingBox().inflate(radius),
                m->(m instanceof Furball || m instanceof SnowPuff || m instanceof MarineFurball)
                        && m.distanceToSqr(center)<=radius*radius)) {
            w.sendParticles(ParticleTypes.HEART,mob.getX(),mob.getY(1),mob.getZ(),3,.2,.2,.2,.03);
            w.sendParticles(ParticleTypes.POOF,mob.getX(),mob.getY(.5),mob.getZ(),8,.25,.2,.25,.02);
            PULLS.put(mob,new Pull(center.getUUID(),w.getGameTime()+200,false));
        }
    }

    private static void pull(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel w) || PULLS.isEmpty()) return;
        PULLS.entrySet().removeIf(entry->{
            var mob=entry.getKey();
            if (!mob.isAlive()) return true;
            if (mob.level()!=w) return false;
            var pull=entry.getValue();
            if (w.getGameTime()>=pull.end || !(w.getEntity(pull.center) instanceof LivingEntity center) || !center.isAlive()) return true;
            if (pull.silk) {
                if (center.distanceToSqr(mob)>196) return true;
                var target=center.position().add(Vec3.directionFromRotation(0,center.getYRot()).scale(1.6));
                var delta=target.subtract(mob.position());
                if (delta.length()<.55) {
                    mob.setDeltaMovement(Vec3.ZERO);
                    return true;
                }
                // 以速度牵引，保留沿途碰撞
                mob.setDeltaMovement(delta.normalize().scale(Math.min(.58,delta.length()*.4)).add(0,.08,0));
                var start=mob.getBoundingBox().getCenter();
                var thread=center.getEyePosition().subtract(start);
                var axis=thread.normalize();
                for (double d=0;d<thread.length();d+=.6) {
                    var point=start.add(axis.scale(d));
                    w.sendParticles(ParticleTypes.END_ROD,point.x,point.y,point.z,1,0,0,0,0);
                }
            } else {
                // 陆生毛球沿路寻径，海生毛球沿水体靠拢
                double angle=mob.getId()+w.getGameTime()*.09;
                var goal=center.position().add(Math.cos(angle)*1.7,0,Math.sin(angle)*1.7);
                if (mob instanceof MarineFurball) {
                    var step=goal.subtract(mob.position()).normalize().scale(.23);
                    if (w.isWaterAt(net.minecraft.core.BlockPos.containing(mob.position().add(step))))
                        mob.setDeltaMovement(step);
                } else if (w.getGameTime()%5==0) mob.getNavigation().moveTo(goal.x,goal.y,goal.z,1.35);
            }
            return false;
        });
    }
}
