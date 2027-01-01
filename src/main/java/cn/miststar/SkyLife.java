package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class SkyLife extends FlyingMob implements cn.miststar.weather.WeatherSource,HarvestAnimal.Target {
    @Override public int harvestRemaining(Vec3 hit) { return young()?recovery:storm()?laying:0; }

    static final float CLOUD_SCALE=3f, STORM_SCALE=2.75f;

    static final int INHALE_TICKS=60*20, RAIN_TICKS=60*20;
    static final int CLOUD_PERIOD=INHALE_TICKS+RAIN_TICKS;

    static boolean raining(double phase) { return phase>=INHALE_TICKS; }

    @Override public cn.miststar.weather.WeatherKind weatherKind() {
        return young()?null:storm()?cn.miststar.weather.WeatherKind.THUNDERHEAD:cn.miststar.weather.WeatherKind.CLOUD_RAIN;
    }
    @Override public float weatherStrength() {
        return storm() || raining(cycle(CLOUD_PERIOD))?1:0;
    }

    private UUID keeper;
    private BlockPos perch;
    private int recovery;
    private int laying;
    private Vec3 flight = Vec3.ZERO;

    SkyLife(EntityType<? extends SkyLife> type, Level level) {
        super(type,level);
        setNoGravity(true);
        if (storm()) laying=HarvestAnimal.FIRST_MIST_EGG.duration(random);
    }

    boolean young() { return getType()==Wildlife.MIST.get(); }
    boolean storm() { return getType()==Wildlife.STORM.get(); }
    // 迟到的客户端也从同一世界时刻计算云块和触肢
    double shapeTime() { return isAddedToLevel()?level().getGameTime():tickCount; }

    @Override public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!young()) SkyHits.track(this);
    }

    @Override public void onRemovedFromLevel() {
        if (!young()) SkyHits.forget(this);
        super.onRemovedFromLevel();
    }

    @Override public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        return young()?super.getBoundingBoxForCulling():getBoundingBox().inflate(14*(storm()?STORM_SCALE:CLOUD_SCALE));
    }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean removeWhenFarAway(double distanceSquared) {
        // 雳震出生在地面上方 34 格，地面观察者已超出原版 32 格的随机消失保护范围
        if (storm() && distanceSquared<=64*64 && laying<=HarvestAnimal.FIRST_MIST_EGG.max) return false;
        return keeper==null;
    }

    @SubscribeEvent
    public static void weather(PlayerTickEvent.Post event) {
        var p=event.getEntity();
        if (!(p.level() instanceof ServerLevel world) || p.isSpectator() || p.tickCount%600!=0
                || !PlanetEcology.nativeWorld(world) || !world.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || world.random.nextInt(world.isThundering()?3:10)!=0) return;
        var pos=p.blockPosition().offset(world.random.nextInt(65)-32,0,world.random.nextInt(65)-32);
        if (!world.hasChunkAt(pos)) return;
        int ground=world.getHeight(Heightmap.Types.MOTION_BLOCKING,pos.getX(),pos.getZ());
        var area=new net.minecraft.world.phys.AABB(pos.atY(ground+38)).inflate(112);
        if (!world.getEntitiesOfClass(SkyLife.class,area,s->!s.young()).isEmpty()) return;
        boolean thunder=world.isThundering() || LocalWeather.at(world,pos.atY(ground+4)).thunder();
        // 确定局地雷暴后再降低吞云兽生成率，保持雳震原有机会
        if (!thunder && world.random.nextInt(3)!=0) return;
        int y=ground+(thunder?34:38);
        if (y+(thunder?18*STORM_SCALE:13*CLOUD_SCALE)>=world.getMaxBuildHeight()) return;
        var giant=(thunder?Wildlife.STORM:Wildlife.CLOUD).get().create(world);
        giant.moveTo(pos.getX(),y,pos.getZ());
        world.addFreshEntity(giant);
        if (thunder) for (int i=0;i<4;i++) {
            var bug=Wildlife.MIST.get().create(world);
            bug.moveTo(giant.position().add(Math.cos(i*1.57)*7*STORM_SCALE,4*STORM_SCALE,Math.sin(i*1.57)*7*STORM_SCALE));
            world.addFreshEntity(bug);
        }
    }

    @Override public void aiStep() {
        super.aiStep();
        if (!isAlive() || isNoAi()) return;
        if (level().isClientSide) {
            if (young() && position().distanceToSqr(xo,yo,zo)>.1)
                level().addParticle(ParticleTypes.ELECTRIC_SPARK,xo,yo+.35,zo,0,0,0);
            return;
        }
        if (young()) {
            if (recovery>0) recovery--;
            dart();
        } else {
            double phase=(tickCount+getId()*31)*.007;
            flight=new Vec3(.042*Math.cos(phase),.009*Math.sin(phase*2),.042*Math.sin(phase));
            if (hurtTime>0) flight=flight.add(0,.12,0);
            if (storm()) thunderhead();
            else feed();
        }
        setDeltaMovement(flight);
    }

    private void dart() {
        // 每次冲刺沿真实碰撞路径移动，受惊时优先上升
        if (hurtTime>5) flight=new Vec3(0,.57,0);
        else if (tickCount%23==1) {
            Vec3 goal=position().add(random.nextDouble()*6-3,random.nextDouble()*2-1,random.nextDouble()*6-3);
            Player owner=keeper==null?null:level().getPlayerByUUID(keeper);
            if (owner!=null && owner.isAlive()) {
                perch=blockPosition();
                goal=owner.getEyePosition().add(Math.cos(tickCount)*2,.5,Math.sin(tickCount)*2);
            } else if (keeper!=null) {
                if (perch==null) perch=blockPosition();
                goal=Vec3.atCenterOf(perch).add(random.nextDouble()*4-2,random.nextDouble()-.5,random.nextDouble()*4-2);
            } else {
                var adults=level().getEntitiesOfClass(SkyLife.class,getBoundingBox().inflate(24),SkyLife::storm);
                if (!adults.isEmpty()) goal=adults.getFirst().position().add(6*STORM_SCALE*Math.cos(tickCount),5*STORM_SCALE+Math.sin(tickCount),6*STORM_SCALE*Math.sin(tickCount));
                else goal=HaloDrift.chase(this,goal);
            }
            Vec3 dir=goal.subtract(position());
            flight=dir.normalize().scale(Math.min(1.25,dir.length()*.25));
            setYRot((float)Math.toDegrees(Math.atan2(-dir.x,dir.z)));
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.18F,1.9F);
        } else flight=flight.scale(.76);
    }

    int cycle(int period) { return (int)(level().getGameTime()%period); }
    static double mouth(int index) { return (index-1)*10*CLOUD_SCALE; }
    private void feed() {
        if (cycle(CLOUD_PERIOD)==1) playSound(SoundEvents.BREEZE_INHALE,2,.55F);
        if (raining(cycle(CLOUD_PERIOD)) || tickCount%3!=0) return;
        for (int i=0;i<3;i++) {
            var center=position().add(mouth(i),4*CLOUD_SCALE,-6*CLOUD_SCALE);
            for (var e : level().getEntitiesOfClass(LivingEntity.class,new net.minecraft.world.phys.AABB(center,center).inflate(7),
                    e->!(e instanceof SkyLife) && !e.isSpectator())) {
                var dir=center.subtract(e.getEyePosition());
                if (dir.lengthSqr()>1 && dir.lengthSqr()<49) {
                    Vec3 pull=dir.normalize().scale(.085);
                    e.push(pull.x,pull.y,pull.z);
                    e.hurtMarked=true;
                }
            }
        }
    }

    private void thunderhead() {
        if (tickCount%20==0) {
            var core=getBoundingBox().inflate(-3*STORM_SCALE,0,-3*STORM_SCALE);
            for (var e : level().getEntitiesOfClass(LivingEntity.class,core,e->!(e instanceof SkyLife)))
                if (e.getEyeY()>getY()+12*STORM_SCALE && e.hurt(MistDamage.STORM_CORE.source(level()),2)) Conditions.shock(e,this,24);
        }
        if (--laying<=0) {
            if (level().getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) spawnAtLocation(Wildlife.get("flicker_mist_egg"));
            laying=HarvestAnimal.MIST_EGG.duration(random);
        }
    }

    @Override public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
        return source.is(net.minecraft.world.damagesource.DamageTypes.LIGHTNING_BOLT) || super.isInvulnerableTo(source);
    }

    @Override public void thunderHit(ServerLevel level, LightningBolt bolt) {
        if (young()) heal(4);
    }

    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (storm() || !stack.is(Items.GLASS_BOTTLE)) return super.mobInteract(player,hand);
        if (young() && recovery>0) {
            HarvestAnimal.waiting(player,recovery,"message.miststar.harvest.animal.mist");
            return super.mobInteract(player,hand);
        }
        if (!level().isClientSide) {
            var sample=new ItemStack(Wildlife.get(young()?"charged_mist":"cloud_dew"));
            player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,sample));
            playSound(SoundEvents.BOTTLE_FILL,1,1);
            if (young()) recovery=HarvestAnimal.CHARGED_MIST.duration(random);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (perch!=null) tag.putLong("Perch",perch.asLong());
        if (keeper!=null) tag.putUUID("Keeper",keeper);
        tag.putInt("Laying",laying);
        if (young()) tag.putInt("Recovery",recovery);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Perch")) perch=BlockPos.of(tag.getLong("Perch"));
        if (tag.hasUUID("Keeper")) keeper=tag.getUUID("Keeper");
        if (tag.contains("Laying")) laying=tag.getInt("Laying");
        recovery=young()?Math.clamp(tag.getInt("Recovery"),0,HarvestAnimal.CHARGED_MIST.max):0;
    }

    static final class WhiteEgg extends Item {
        WhiteEgg() { super(new Properties().stacksTo(16)); }
        @Override public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
            if (!(target instanceof Wildlife.Bellhart deer) || deer.isSheared()) return InteractionResult.PASS;
            if (target.level() instanceof ServerLevel world) {
                var bug=Wildlife.MIST.get().create(world);
                bug.moveTo(deer.position().add(0,2,0));
                bug.keeper=player.getUUID();
                bug.perch=bug.blockPosition();
                bug.setPersistenceRequired();
                if (!world.addFreshEntity(bug)) return InteractionResult.FAIL;
                stack.consume(1,player);
                if (!player.hasInfiniteMaterials()) player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(Shore.BroodShell.ID)));
                bug.playSound(SoundEvents.TURTLE_EGG_CRACK,.65f,1.3f);
                world.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM,new ItemStack(this)),
                        bug.getX(),bug.getY(),bug.getZ(),12,.16,.1,.16,.05);
                world.sendParticles(ParticleTypes.ELECTRIC_SPARK,bug.getX(),bug.getY(),bug.getZ(),20,.3,.3,.3,.08);
                Wildlife.award(player,"first_spark");
            }
            return InteractionResult.sidedSuccess(target.level().isClientSide);
        }
    }
}
