package cn.miststar;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class FlightGear extends ElytraItem {
    static final String GLIDER="ghost_mouse_glider", JET="thornfruit_jet_pack", PULSE="canopy_pulse_wings", STAR="canopy_star_wings";
    static final String MEMBRANE="glide_ghost_mouse_membrane";
    static final int CAPACITY=1000;
    private static final double DESCENT=.5/20, FAST_DESCENT=8.0/20;
    private static final String USED="miststar_wing_discharge", GRANT="miststar_star_flight";
    private static final String FRACTION="miststar_wing_fraction";
    final String id;
    final ResourceLocation texture;

    private static final int UP=1, LEFT=2, RIGHT=4, FORWARD=8, BACK=16, SPRINT=32, DOWN=64;
    private record Thrust(int keys) implements CustomPacketPayload {
        static final Type<Thrust> TYPE = MiststarPayloads.type("thrust");
        @Override public Type<Thrust> type() { return TYPE; }
    }
    private record Input(ItemStack chest,int keys,int until) {}

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToServer(Thrust.TYPE,StreamCodec.ofMember(
                (message,buf)->buf.writeByte(message.keys),buf->new Thrust(buf.readUnsignedByte())),
                (message,ctx)->request((ServerPlayer)ctx.player(),message.keys));
    }

    private static final Map<ServerPlayer,Input> THRUST=new WeakHashMap<>();
    private static final Map<ServerPlayer,ItemStack> ACTIVE=new WeakHashMap<>();

    private record Refill(int pressure,int repair) {}
    private static final Map<String,Refill> REFILLS=Map.of(
            "air_sac_jellyfish_fragment",new Refill(400,160),
            "eclipse_bee_hive_fragment",new Refill(350,140),
            "eclipse_bee_sky_hive_plate",new Refill(550,220),
            "floating_thornfruit_seed_spine",new Refill(300,120),
            "living_flying_disc_tissue_fragment",new Refill(350,140),
            "sky_light_filter_gas_disk",new Refill(500,200),
            "wind_tube_knot_tube",new Refill(300,120));

    private static Refill refill(ItemStack fuel) {
        var key=BuiltInRegistries.ITEM.getKey(fuel.getItem());
        return key.getNamespace().equals("miststar")?REFILLS.get(key.getPath()):null;
    }

    private static ItemAttributeModifiers armor(String name,int points) {
        return ItemAttributeModifiers.builder().add(Attributes.ARMOR,new AttributeModifier(
                ResourceLocation.parse("miststar:"+name),points,AttributeModifier.Operation.ADD_VALUE),
                EquipmentSlotGroup.CHEST).build();
    }

    static void register() {
        Wildlife.item(GLIDER,()->new FlightGear(GLIDER,new Properties().durability(432)));
        Wildlife.item(JET,()->new FlightGear(JET,new Properties().durability(680)));
        Wildlife.item(PULSE,()->new FlightGear(PULSE,new Properties().durability(1200).attributes(armor("pulse_wings",4))
                .component(DataComponents.CUSTOM_DATA,EquipmentEnergy.CANOPY_CELL)));
        Wildlife.item(STAR,()->new FlightGear(STAR,new Properties().stacksTo(1).attributes(armor("star_wings",6))));
        var bus=NeoForge.EVENT_BUS;
        bus.addListener((PlayerTickEvent.Post e)->{
            if (e.getEntity() instanceof ServerPlayer p) update(p);
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e)->{
            if (e.getEntity() instanceof ServerPlayer p) {
                THRUST.remove(p);
                ACTIVE.remove(p);
                revoke(p);
            }
        });
        bus.addListener(FlightGear::refuel);
        bus.addListener(EventPriority.LOWEST,FlightGear::damage);
    }

    private static void damage(LivingIncomingDamageEvent event) {
        // 原版护甲损耗只遍历 ArmorItem，脉动翼沿用鞘翅骨架，另按相同规则计算受击损耗
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getAmount()<=0) return;
        var chest=p.getItemBySlot(EquipmentSlot.CHEST);
        var source=event.getSource();
        if (!chest.is(Wildlife.get(PULSE)) || !chest.canBeHurtBy(source)) return;
        if (source.is(DamageTypeTags.BYPASSES_ARMOR) && !source.is(DamageTypes.FLY_INTO_WALL)) return;
        // 在护甲减伤结算时读取格挡和受击冷却后的伤害，完全挡下的攻击不扣耐久
        event.addReductionModifier(DamageContainer.Reduction.ARMOR,(container,reduction)->{
            float amount=container.getNewDamage();
            if (amount>0) chest.hurtAndBreak(Math.max(1,(int)(amount/4)),p,EquipmentSlot.CHEST);
            return reduction;
        });
    }

    private FlightGear(String id,Properties properties) {
        super(properties);
        this.id=id;
        texture=ResourceLocation.parse("miststar:textures/entity/"+id+".png");
    }

    @Override public int getEnchantmentValue() { return 14; }

    @Override public boolean isValidRepairItem(ItemStack stack,ItemStack material) {
        return switch (id) {
            case GLIDER -> material.is(Wildlife.get(MEMBRANE));
            case JET -> refill(material)!=null;
            case PULSE -> material.is(Wildlife.get("canopy_fanback_giant_observation"))
                    || material.is(Wildlife.get("strata_wing_drake_wing_observation"));
            default -> false;
        };
    }

    @Override public boolean canElytraFly(ItemStack stack,LivingEntity wearer) {
        if (id.equals(PULSE)) return wearer instanceof Player p && available(p)
                && super.canElytraFly(stack,p) && EquipmentEnergy.get(stack)>0;
        return (id.equals(GLIDER) || id.equals(JET)) && super.canElytraFly(stack,wearer);
    }

    private static boolean available(Player p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator() && !p.getAbilities().mayfly && !p.getAbilities().flying
                && !p.isPassenger() && !p.isInWaterOrBubble() && !p.isInLava() && !p.onClimbable()
                && !p.hasEffect(MobEffects.LEVITATION);
    }

    @Override public boolean elytraFlightTick(ItemStack stack,LivingEntity wearer,int ticks) {
        // 脉动翼沿用原版滑翔标志与游戏事件，巡航消耗电量，耐久仍由受击结算
        if (id.equals(PULSE)) {
            if (!wearer.level().isClientSide && (ticks+1)%10==0) wearer.gameEvent(GameEvent.ELYTRA_GLIDE);
            return true;
        }
        // 顺风只抵消部分下沉，保留原版俯冲加速和耐久判定
        if (wearer.getDeltaMovement().y<0 && wearer.level().canSeeSky(wearer.blockPosition()))
            wearer.addDeltaMovement(new Vec3(0,.004*lift(wearer,stack),0));
        return super.elytraFlightTick(stack,wearer,ticks);
    }

    static int windLevel(LivingEntity wearer,ItemStack wings) {
        return Math.max(StarEnchantments.level(wings,"wind_glide"),
                StarEnchantments.level(wearer.getItemBySlot(EquipmentSlot.FEET),"wind_glide"));
    }

    static double lift(LivingEntity wearer,ItemStack wings) {
        return 1+.12*windLevel(wearer,wings);
    }

    private static void poise(ServerPlayer p) {
        var effect=p.getEffect(Conditions.gale());
        if (effect==null || effect.getDuration()<40)
            p.addEffect(new MobEffectInstance(Conditions.gale(),80,0,false,false,true));
    }

    static int keys(Player p,boolean jump,boolean focused,boolean sprint) {
        if (!focused) return 0;
        var chest=p.getItemBySlot(EquipmentSlot.CHEST);
        int keys=jump?UP:0;
        if (chest.is(Wildlife.get(JET))) return keys;
        if (!chest.is(Wildlife.get(PULSE)) || !jump && !p.isFallFlying() || !chest.canElytraFly(p)) return 0;
        if (p.isShiftKeyDown() && !jump) keys|=DOWN;
        if (p.xxa>0) keys|=LEFT;
        if (p.xxa<0) keys|=RIGHT;
        if (p.zza>0) keys|=FORWARD;
        if (p.zza<0) keys|=BACK;
        return sprint || p.isSprinting()?keys|SPRINT:keys;
    }

    static void steer(Player p,int keys) {
        if (p.onGround() || p.isPassenger() || p.isInWaterOrBubble() || p.isInLava() || p.isSpectator()) return;
        var chest=p.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.is(Wildlife.get(PULSE))) {
            if (p.isFallFlying() && chest.canElytraFly(p)) drive(p,chest,keys);
            return;
        }
        int wind=windLevel(p,chest);
        double bonus=(p.hasEffect(Conditions.gale())?.2:0)+.12*wind;
        if (bonus==0) return;
        if (p.isFallFlying()) {
            // 只补充原版每刻向视线收拢的水平分量，避免直线飞行时速度不断翻倍
            var motion=p.getDeltaMovement();
            var heading=p.getLookAngle().multiply(1,0,1);
            if (heading.horizontalDistanceSqr()>1e-8) {
                var turn=heading.normalize().scale(motion.horizontalDistance()).subtract(motion.x,0,motion.z);
                p.addDeltaMovement(turn.scale(.1*bonus));
            }
            if (motion.y<0 && wind>0) p.addDeltaMovement(new Vec3(0,Math.min(-motion.y,.003*wind),0));
        } else {
            // 自由飞行和普通滞空使用各自的原版加速度
            boolean flying=p.getAbilities().flying;
            float speed=flying?p.getAbilities().getFlyingSpeed():.02f;
            if (p.isSprinting()) speed*=flying?2:1.3f;
            p.moveRelative((float)(speed*bonus),new Vec3(p.xxa,0,p.zza));
        }
    }

    // 客户端与服务端以同一组按键求下一次原版 travel 的初速度，按键包不传速度或位置
    private static void drive(Player p,ItemStack chest,int keys) {
        int wind=windLevel(p,chest);
        double lift=1+.12*wind;
        int strafe=((keys&LEFT)!=0?1:0)-((keys&RIGHT)!=0?1:0);
        int forward=((keys&FORWARD)!=0?1:0)-((keys&BACK)!=0?1:0);
        double speed=(keys&SPRINT)!=0?.8:.6;
        var goal=new Vec3(strafe,0,forward).normalize().yRot((float)-Math.toRadians(p.getYRot())).scale(speed);
        double turn=.15+(p.hasEffect(Conditions.gale())?.02:0)+.012*wind;
        var flat=p.getDeltaMovement().multiply(1,0,1).lerp(goal,goal.lengthSqr()==0?.4:turn);
        var heading=p.getLookAngle().multiply(1,0,1);
        // 抵消鞘翅每刻向视线收拢的一成分量，保留横移与倒飞的操纵余量
        if (heading.horizontalDistanceSqr()>1e-8)
            flat=flat.add(flat.subtract(heading.normalize().scale(flat.horizontalDistance())).scale(1.0/9));

        // 反算俯仰重力和抬头升力，松开按键时即使仰视也要有稳定的下降速度
        double pitch=Math.toRadians(p.getXRot());
        double cosine=Math.cos(pitch),wing=cosine*cosine;
        // 主动下降不受乘风的缓降修正影响。跳跃优先，可直接从下降转为爬升。
        double descent=(keys&DOWN)!=0?FAST_DESCENT:DESCENT/lift;
        double vertical=((keys&UP)!=0?.42*lift:-descent)/.98;
        if (heading.horizontalDistanceSqr()>0) {
            vertical-=Math.max(0,-Math.sin(pitch))*flat.horizontalDistance()*.04*3.2;
            if (vertical<0) vertical/=1-.1*wing;
        }
        double gravity=p.getGravity();
        if (vertical<0 && p.hasEffect(MobEffects.SLOW_FALLING)) gravity=Math.min(gravity,.01);
        p.setDeltaMovement(flat.x,vertical+gravity*(1-.75*wing),flat.z);
        p.fallDistance=0;
    }

    private static int discharge(ItemStack wings) {
        var tag=wings.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        return tag.getInt(USED)*100+tag.getInt(FRACTION);
    }

    static int energy(ItemStack wings) { return CAPACITY-discharge(wings)/100; }

    private static void setDischarge(ItemStack wings,int used) {
        // 按百分之一囊压累计乘风减耗
        CustomData.update(DataComponents.CUSTOM_DATA,wings,tag->{
            tag.putInt(USED,used/100);
            tag.putInt(FRACTION,used%100);
        });
    }

    static void charge(ItemStack wings,int amount) {
        setDischarge(wings,Math.clamp(discharge(wings)-amount*100,0,CAPACITY*100));
    }

    private static boolean spendPressure(ServerPlayer p,ItemStack wings) {
        int used=discharge(wings)+25*(100-18*windLevel(p,wings));
        if (used>CAPACITY*100) return false;
        setDischarge(wings,used);
        return true;
    }

    static String formatted(int value) { return String.format(java.util.Locale.ROOT,"%,d",value); }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.miststar."+id).withStyle(ChatFormatting.GRAY));
        if (id.equals(JET)) lines.add(Component.translatable("tooltip.miststar.jet_pressure",energy(stack),CAPACITY)
                .withStyle(ChatFormatting.AQUA));
        if (id.equals(PULSE)) lines.add(Component.translatable("tooltip.miststar.fe_stored",
                formatted(EquipmentEnergy.get(stack)),formatted(EquipmentEnergy.max(stack))).withStyle(ChatFormatting.AQUA));
    }

    static void send(int keys) { PacketDistributor.sendToServer(new Thrust(keys)); }

    static void request(ServerPlayer p,int keys) {
        var chest=p.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.is(Wildlife.get(JET))) keys&=UP;
        else if (chest.is(Wildlife.get(PULSE)) && chest.canElytraFly(p)) keys&=UP|LEFT|RIGHT|FORWARD|BACK|SPRINT|DOWN;
        else keys=0;
        if (keys==0) THRUST.remove(p);
        else THRUST.put(p,new Input(chest,keys,p.tickCount+15));
    }

    static boolean powered(ServerPlayer p) {
        return p.isFallFlying() && ACTIVE.get(p)==p.getItemBySlot(EquipmentSlot.CHEST);
    }

    private static void drain(ServerPlayer p,ItemStack chest,boolean sprint) {
        // 只累计实际飞行刻，保留乘风折扣的小数和半途切换疾跑产生的差额
        var data=p.getPersistentData();
        int ticks=data.getInt("miststar_pulse_ticks")+1;
        int cost=data.getInt("miststar_pulse_cost")+(sprint?6:4)*(100-18*windLevel(p,chest));
        if (ticks>=10 || cost>=EquipmentEnergy.get(chest)*100) {
            EquipmentEnergy.extract(chest,cost/100,false);
            ticks=0;
            cost%=100;
        }
        data.putInt("miststar_pulse_ticks",ticks);
        data.putInt("miststar_pulse_cost",cost);
    }

    static void update(ServerPlayer p) {
        var chest=p.getItemBySlot(EquipmentSlot.CHEST);
        var abilities=p.getAbilities();
        boolean usable=p.isAlive() && !p.isCreative() && !p.isSpectator();
        boolean jet=usable && chest.is(Wildlife.get(JET)) && isFlyEnabled(chest);
        boolean star=usable && chest.is(Wildlife.get(STAR));
        // 仅星辉翼可授予自由飞行，旧版脉动翼标记也按原来源回收
        var data=p.getPersistentData();
        if (!star || data.getBoolean("miststar_pulse_grant")) revoke(p);
        boolean pulse=chest.is(Wildlife.get(PULSE)) && chest.canElytraFly(p);
        var input=THRUST.get(p);
        int keys=0;
        if (input!=null) {
            if (input.chest!=chest || p.tickCount>input.until || !jet && !pulse) THRUST.remove(p);
            else keys=input.keys;
        }
        var old=ACTIVE.get(p);
        if (old!=null && (old!=chest || !pulse || p.onGround() || !p.isFallFlying())) endPulse(p);
        if (usable && p.isFallFlying() && (chest.getItem() instanceof FlightGear || windLevel(p,chest)>0)) poise(p);
        if (star) {
            if (!abilities.mayfly) {
                data.putBoolean(GRANT,true);
                abilities.mayfly=true;
                p.onUpdateAbilities();
            }
            if (data.getBoolean(GRANT) && abilities.flying) poise(p);
        } else if (pulse && !p.onGround()) {
            if (!p.isFallFlying() && ((keys&UP)==0 || !p.tryToStartFallFlying())) return;
            if (ACTIVE.put(p,chest)==null) {
                poise(p);
                p.hurtMarked=true;
            }
            drive(p,chest,keys);
            drain(p,chest,(keys&SPRINT)!=0);
            if (EquipmentEnergy.get(chest)==0) {
                THRUST.remove(p);
                endPulse(p);
            }
        } else if (jet && !p.onGround() && (keys&UP)!=0 && p.tickCount%6==0) pulse(p,chest);
    }

    private static void endPulse(ServerPlayer p) {
        ACTIVE.remove(p);
        if (p.onGround()) THRUST.remove(p);
        if (p.isCreative() || p.isSpectator() || p.getAbilities().mayfly || p.getAbilities().flying) return;
        var chest=p.getItemBySlot(EquipmentSlot.CHEST);
        if (p.isFallFlying() && !chest.is(Wildlife.get(PULSE)) && chest.canElytraFly(p)) return;
        if (p.isFallFlying()) p.stopFallFlying();
        if (!chest.is(Wildlife.get(STAR)) && available(p)) soften(p);
    }

    private static void pulse(ServerPlayer p,ItemStack chest) {
        if (p.isPassenger() || p.isInWater() || p.isInLava() || p.getAbilities().flying
                || p.hasEffect(MobEffects.LEVITATION) || !spendPressure(p,chest)) return;
        chest.hurtAndBreak(1,p,EquipmentSlot.CHEST);
        // 维持原版滑翔状态，使专服按鞘翅位移校验连续上升
        if (!p.isFallFlying()) p.startFallFlying();
        poise(p);
        var movement=p.getDeltaMovement();
        p.setDeltaMovement(movement.x,1.32*lift(p,chest),movement.z);
        p.hurtMarked=true;
        p.fallDistance=0;
        p.serverLevel().sendParticles(ParticleTypes.CLOUD,p.getX(),p.getY()+.2,p.getZ(),10,.28,.12,.28,.07);
        p.level().playSound(null,p.blockPosition(),SoundEvents.BREEZE_SHOOT,SoundSource.PLAYERS,.36f,1.65f);
    }

    private static void revoke(ServerPlayer p) {
        if (!p.getPersistentData().getBoolean(GRANT)) return;
        p.getPersistentData().remove(GRANT);
        p.getPersistentData().remove("miststar_pulse_grant");
        if (p.isCreative() || p.isSpectator()) return;
        var abilities=p.getAbilities();
        abilities.mayfly=false;
        abilities.flying=false;
        p.onUpdateAbilities();
        soften(p);
    }

    private static void soften(ServerPlayer p) {
        if (p.isAlive() && !p.onGround()) {
            p.fallDistance=0;
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,160,0,false,true));
        }
    }

    private static void refuel(PlayerInteractEvent.RightClickItem event) {
        var p=event.getEntity();
        if (!p.isShiftKeyDown() || p.isSpectator()) return;
        var fuel=event.getItemStack();
        var other=event.getHand()==InteractionHand.MAIN_HAND?p.getOffhandItem():p.getMainHandItem();
        // 双手都能操作，主手拿翼时优先补给，避免原版右键先把装备换上身
        var wings=p.getItemBySlot(EquipmentSlot.CHEST);
        if (fuel.is(Wildlife.get(JET)) || EquipmentEnergy.storesEnergy(fuel)) {
            wings=fuel;
            fuel=other;
        }
        var refill=refill(fuel);
        int fe=EquipmentEnergy.source(fuel);
        if (refill==null && fe==0) return;
        if (refill!=null) {
            if (!wings.is(Wildlife.get(JET))) wings=other;
            if (!wings.is(Wildlife.get(JET))) return;
        } else {
            if (!EquipmentEnergy.storesEnergy(wings)) wings=other;
            if (!EquipmentEnergy.storesEnergy(wings)) return;
        }

        event.setCancellationResult(InteractionResult.sidedSuccess(p.level().isClientSide));
        event.setCanceled(true);
        if (!(p instanceof ServerPlayer player)) return;
        if (refill!=null) {
            if (discharge(wings)==0 && !wings.isDamaged()) return;
            charge(wings,refill.pressure);
            wings.setDamageValue(Math.max(0,wings.getDamageValue()-refill.repair));
            p.level().playSound(null,p.blockPosition(),SoundEvents.EXPERIENCE_ORB_PICKUP,SoundSource.PLAYERS,.6f,1.4f);
        } else {
            if (EquipmentEnergy.receive(wings,fe,false)==0) return;
            player.serverLevel().sendParticles(ParticleTypes.ELECTRIC_SPARK,p.getX(),p.getY(.65),p.getZ(),16,.35,.25,.35,.06);
            p.level().playSound(null,p.blockPosition(),SoundEvents.RESPAWN_ANCHOR_CHARGE,SoundSource.PLAYERS,.45f,1.85f);
        }
        boolean bottle=fuel.is(Wildlife.get("charged_mist")) && !p.hasInfiniteMaterials();
        fuel.consume(1,p);
        if (bottle) p.getInventory().placeItemBackInInventory(new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE));
    }
}
