package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.common.*;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.ModContainer;
import org.joml.Vector3f;

final class FlowingCrystal extends PathfinderMob {
    static final String ID="flowing_crystal", SHARD=ID+"_reclaimed_shell";
    static final int DURATION=90, AFTERGLOW=40;
    private static final DustParticleOptions PURPLE=new DustParticleOptions(new Vector3f(.65f,.19f,1),1.8f);
    static final ModConfigSpec.BooleanValue BLOCKS, DAMAGE;
    static final ModConfigSpec.IntValue BOSS_RESPAWN_SECONDS;
    static final ModConfigSpec CONFIG;
    static {
        var b=new ModConfigSpec.Builder();
        b.push("flowingCrystal");
        BLOCKS=b.comment("Allow flowing crystal impacts to break terrain.").define("breakBlocks",false);
        DAMAGE=b.comment("Allow impact damage and knockback for players and mobs.").define("damageEntities",false);
        b.pop();
        FigurineDrops.configure(b);
        b.push("bosses");
        BOSS_RESPAWN_SECONDS=b.comment("Changming and Xinglan respawn delay in real seconds after defeat or capture.",
                "Zero waits for everyone to leave the area and a visitor to return. Set 900 for the original timer.")
                .defineInRange("respawnCooldownSeconds",0,0,Integer.MAX_VALUE);
        b.pop();
        CONFIG=b.build();
    }
    private static final net.neoforged.neoforge.registries.DeferredHolder<Block, Block> GLOW=
            Miststar.BLOCKS.register("crystal_glow",Glow::new);

    // 只在普通空气中短暂留光，区块重载后由已保存的计划刻清除
    private static final class Glow extends Block {
        Glow() { super(Properties.of().noCollission().noOcclusion().replaceable().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY).noLootTable().lightLevel(s->10)); }
        @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.INVISIBLE; }
        // 扫描和准星选取使用轮廓，临时光源不能挡住同格的流晶
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
            return Shapes.empty();
        }
        @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,net.minecraft.util.RandomSource random) {
            if (w.getEntitiesOfClass(FlowingCrystal.class,new AABB(p).inflate(1),
                    e->e.isAlive() && e.lamp().equals(p)).isEmpty()) w.setBlock(p,Blocks.AIR.defaultBlockState(),UPDATE_CLIENTS);
            else w.scheduleTick(p,this,5);
        }
    }
    private BlockPos lamp() { return BlockPos.containing(getX(),getY()+Math.min(1.5,getBbHeight()*.5),getZ()); }
    private BlockPos previousLight;
    private void clearLight(ServerLevel w) {
        if (previousLight!=null && w.hasChunkAt(previousLight) && w.getBlockState(previousLight).is(GLOW.get()))
            w.getBlockState(previousLight).tick(w,previousLight,w.random);
        previousLight=null;
    }
    private void illuminate(ServerLevel w) {
        var p=lamp();
        if (!p.equals(previousLight)) clearLight(w);
        previousLight=p;
        if (!w.isOutsideBuildHeight(p) && w.getBlockState(p).is(Blocks.AIR)) {
            w.setBlock(p,GLOW.get().defaultBlockState(),Block.UPDATE_CLIENTS);
            w.scheduleTick(p,GLOW.get(),5);
        }
    }
    static void register(ModContainer context) {
        context.registerConfig(ModConfig.Type.SERVER,CONFIG,"miststar-server.toml");
        NeoForge.EVENT_BUS.addListener(FlowingCrystal::rain);
    }
    static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,200).add(Attributes.ARMOR,20)
                .add(Attributes.ARMOR_TOUGHNESS,12).add(Attributes.KNOCKBACK_RESISTANCE,1)
                .add(Attributes.MOVEMENT_SPEED,0);
    }
    @Override public net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> getDefaultLootTable() {
        return getAttributeBaseValue(Attributes.SCALE)<8?super.getDefaultLootTable():net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.LOOT_TABLE,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("miststar","entities/giant_flowing_crystal"));
    }

    private BlockPos site;
    private int phase,ascent;
    private int chargedBy;
    private long chargedAt=-1;
    private Direction approach=Direction.WEST;

    FlowingCrystal(EntityType<? extends FlowingCrystal> type,Level level) {
        super(type,level);
        setPersistenceRequired();
        setNoGravity(true);
        setNoAi(true);
    }
    @Override public boolean isPushable() { return false; }
    // 击穿晶壳时只结算一次剥落物，保留抢夺和生物掉落规则
    @Override public void die(DamageSource source) {
        if (!(level() instanceof ServerLevel w) || ascent>0) return;
        ascent=1;
        site=null;
        setHealth(1);
        noPhysics=true;
        if (w.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) {
            dropFromLootTable(source,lastHurtByPlayerTime>0);
            // 晶壳破裂后升空，绕过了原版死亡事件。
            var model=FigurineDrops.roll(this,lastHurtByPlayerTime>0,source);
            if (!model.isEmpty()) spawnAtLocation(model);
        }
        playSound(SoundEvents.AMETHYST_BLOCK_BREAK,2,.65f);
        w.sendParticles(ParticleTypes.END_ROD,getX(),getY()+.6,getZ(),35,.6,.25,.6,.12);
    }
    @Override public ProjectileDeflection deflection(Projectile projectile) {
        if (!level().isClientSide) playSound(SoundEvents.AMETHYST_BLOCK_HIT,1.3f,1.6f);
        return ProjectileDeflection.REVERSE;
    }
    void prepareStrike(Player player) {
        // 玩家实际扣血前已重置攻击冷却，须在挥击事件中记下本次蓄力
        chargedBy=player.getId();
        chargedAt=player.getAttackStrengthScale(.5f)>=1?level().getGameTime():-1;
    }
    @Override public boolean hurt(DamageSource source,float damage) {
        if (ascent>0 || source.is(DamageTypeTags.IS_PROJECTILE) || source.getDirectEntity() instanceof Projectile) return false;
        float bonus=0;
        if (source.getDirectEntity() instanceof Player player && CombatCounterplay.melee(source)) {
            if (chargedBy==player.getId() && chargedAt==level().getGameTime())
                bonus=2.5f*StarEnchantments.level(source,"cosmos_bane");
            chargedAt=-1;
            damage+=bonus;
        }
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && (damage<7 ||
            source.getDirectEntity() instanceof Player p && p.getAttributeValue(Attributes.ATTACK_DAMAGE)+bonus<7)) {
            if (level() instanceof ServerLevel w && source.getEntity()!=null) {
                w.sendParticles(ParticleTypes.ENCHANTED_HIT,getX(),getY()+.55,getZ(),6,.3,.3,.3,.06);
                if (source.getDirectEntity() instanceof LivingEntity attacker) {
                    playSound(SoundEvents.ANVIL_LAND,1.4f,1.75f);
                    playSound(SoundEvents.AMETHYST_BLOCK_HIT,1.6f,1.2f);
                    attacker.knockback(.75,getX()-attacker.getX(),getZ()-attacker.getZ());
                    attacker.hurtMarked=true;
                }
            }
            return false;
        }
        return super.hurt(source,damage);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Ascent",ascent);
        if (site!=null) {
            tag.putLong("Impact",site.asLong());
            tag.putInt("Flight",phase);
            tag.putInt("Bearing",approach.get2DDataValue());
        }
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ascent=tag.getInt("Ascent");
        noPhysics=ascent>0;
        if (tag.contains("Impact")) {
            site=BlockPos.of(tag.getLong("Impact"));
            approach=Direction.from2DDataValue(tag.getInt("Bearing"));
            phase=tag.getInt("Flight");
        }
    }

    // One roll per active minute in each native level, irrespective of player count.
    private static void rain(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel w) || !PlanetEcology.nativeWorld(w)
                || w.getGameTime()%1200!=0 || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || w.players().isEmpty() || w.random.nextInt(120)!=0) return;
        var players=w.players().stream().filter(p->p.isAlive() && !p.isSpectator() && w.canSeeSky(p.blockPosition())).toList();
        if (players.isEmpty()) return;
        var p=players.get(w.random.nextInt(players.size()));
        if (!w.getEntitiesOfClass(FlowingCrystal.class,p.getBoundingBox().inflate(128)).isEmpty()) return;
        float size=w.random.nextInt(100)==0?8:1;
        for (int i=0;i<12;i++) {
            double a=w.random.nextDouble()*Math.PI*2;
            int distance=28+w.random.nextInt(26);
            var q=p.blockPosition().offset((int)(distance*Math.cos(a)),0,(int)(distance*Math.sin(a)));
            if (!w.hasChunkAt(q)) continue;
            var land=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,q);
            if (fall(w,land,null,size)) return;
        }
    }

    private static Vec3 path(BlockPos site,Direction approach,double t) {
        return Vec3.atBottomCenterOf(site).relative(approach,24*(1-t)).add(0,.04+64*(1-t*t),0);
    }
    static boolean fall(ServerLevel w,BlockPos site,ServerPlayer creator) {
        return fall(w,site,creator,1);
    }
    static boolean fall(ServerLevel w,BlockPos site,ServerPlayer creator,float size) {
        return launch(w,site,creator,size)!=null;
    }
    static FlowingCrystal launch(ServerLevel w,BlockPos site,ServerPlayer creator,float size) {
        if (!w.hasChunkAt(site) || site.getY()+65+size*1.04>=w.getMaxBuildHeight() || !w.canSeeSky(site)
                || !w.getBlockState(site.below()).isFaceSturdy(w,site.below(),Direction.UP)
                || !w.getFluidState(site).isEmpty() || creator!=null && !w.mayInteract(creator,site)) return null;
        var start=Direction.Plane.HORIZONTAL.getRandomDirection(w.random);
        for (int i=0;i<4;i++,start=start.getClockWise()) {
            boolean clear=true;
            for (int j=0;j<=DURATION;j++) {
                var v=path(site,start,j/(double)DURATION);
                var box=Wildlife.CRYSTAL.get().getDimensions().scale(size).makeBoundingBox(v);
                if (!w.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                        || !w.getWorldBorder().isWithinBounds(box) || !w.noCollision(box)) { clear=false; break; }
            }
            if (!clear) continue;
            var crystal=Wildlife.CRYSTAL.get().create(w);
            crystal.getAttribute(Attributes.SCALE).setBaseValue(size);
            if (size==8) {
                crystal.getAttribute(Attributes.MAX_HEALTH).setBaseValue(800);
                crystal.setHealth(crystal.getMaxHealth());
            }
            crystal.refreshDimensions();
            crystal.site=site.immutable();
            crystal.approach=start;
            crystal.setPos(path(site,start,0));
            if (!w.addFreshEntity(crystal)) return null;
            w.playSound(null,site,SoundEvents.AMETHYST_BLOCK_RESONATE,SoundSource.AMBIENT,4,.55f);
            return crystal;
        }
        return null;
    }

    private static void mote(ServerLevel w,Vec3 v,boolean flash) {
        for (var p:w.players()) if (p.distanceToSqr(v)<144*144)
            w.sendParticles(p,flash?ParticleTypes.END_ROD:PURPLE,true,v.x,v.y+.48,v.z,2,.12,.12,.12,.015);
    }
    @Override public void tick() {
        setDeltaMovement(Vec3.ZERO);
        super.tick();
        if (!(level() instanceof ServerLevel w) || !isAlive()) return;
        if (ascent>0) {
            if (ascent>90 || getY()>=w.getMaxBuildHeight()+32) {
                discard();
                clearLight(w);
                return;
            }
            setPos(position().add(0,.04+.00043*ascent*ascent,0));
            if (++ascent%2==0) mote(w,position(),true);
            illuminate(w);
            return;
        }
        if (site==null || phase>=DURATION) illuminate(w);
        if (site==null) {
            if (tickCount%20==0) mote(w,position(),false);
            return;
        }
        if (phase<DURATION) {
            var next=path(site,approach,(phase+1)/(double)DURATION);
            if (!w.hasChunkAt(BlockPos.containing(next))) return;
            setPos(next);
            ++phase;
            illuminate(w);
            mote(w,next,true);
            if (phase%2==0) mote(w,next,false);
            if (phase==DURATION) impact(w,BLOCKS.get(),DAMAGE.get());
        } else {
            int elapsed=++phase-DURATION;
            if (elapsed>AFTERGLOW) { site=null; return; }
            if (elapsed%5==0) {
                int length=64*(AFTERGLOW-elapsed)/AFTERGLOW;
                for (int j=0;j<length;j+=4) mote(w,path(site,approach,1-j/(double)DURATION),j%12==0);
            }
            if (elapsed<=16) {
                double r=elapsed*.76;
                for (int i=0;i<48;i++) {
                    double a=i*Math.PI/24;
                    mote(w,position().add(r*Math.cos(a),.08*elapsed,r*Math.sin(a)),i%3==0);
                }
            }
        }
    }
    void impact(ServerLevel w,boolean blocks,boolean damage) {
        if (blocks || damage) {
            var calc=new ExplosionDamageCalculator() {
                @Override public boolean shouldDamageEntity(Explosion e,Entity target) { return damage && target instanceof LivingEntity; }
                @Override public float getKnockbackMultiplier(Entity target) { return damage && target instanceof LivingEntity?1:0; }
            };
            w.explode(this,null,calc,getX(),getY()+.4,getZ(),5,false,
                    blocks?Level.ExplosionInteraction.BLOCK:Level.ExplosionInteraction.NONE);
        } else {
            w.playSound(null,blockPosition(),SoundEvents.GENERIC_EXPLODE.value(),SoundSource.AMBIENT,5,.72f);
        }
        for (var p:w.players()) if (p.distanceToSqr(this)<144*144) {
            w.sendParticles(p,ParticleTypes.FLASH,true,getX(),getY()+1,getZ(),1,0,0,0,0);
            w.sendParticles(p,ParticleTypes.EXPLOSION,true,getX(),getY()+1,getZ(),34,3,1.3,3,.1);
            w.sendParticles(p,ParticleTypes.END_ROD,true,getX(),getY()+1,getZ(),96,1.6,.8,1.6,.34);
        }
    }
}
