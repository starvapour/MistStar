package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class SphereAlga extends FlyingMob {
    private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> ROOT=
            net.minecraft.network.syncher.SynchedEntityData.defineId(SphereAlga.class,net.minecraft.network.syncher.EntityDataSerializers.INT);
    final SkyRoots roots=new SkyRoots(this);

    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ROOT,-1);
    }
    int rootId() { return entityData.get(ROOT); }
    void rootId(int id) { entityData.set(ROOT,id); }

    @Override public net.minecraft.world.phys.AABB getBoundingBoxForCulling() {
        var box=super.getBoundingBoxForCulling();
        return rootId()<0?box:box.inflate(SkyRoots.REACH+1,2.5,SkyRoots.REACH+1);
    }

    private double lift;
    private int rebound;
    private boolean marine;
    private int altitude;

    SphereAlga(EntityType<? extends SphereAlga> type,Level world) {
        super(type,world);
        setNoGravity(true);
    }

    static boolean release(ServerLevel w,BlockPos p,boolean keep) {
        if (w.isOutsideBuildHeight(p) || !w.hasChunkAt(p) || !w.isEmptyBlock(p)) return false;
        var alga=Wildlife.SPHERE.get().create(w);
        alga.moveTo(Vec3.atBottomCenterOf(p),0,0);
        if (keep) alga.setPersistenceRequired();
        var box=alga.getBoundingBox();
        var lo=BlockPos.containing(box.minX,box.minY,box.minZ);
        var hi=BlockPos.containing(box.maxX-1e-6,box.maxY-1e-6,box.maxZ-1e-6);
        return !w.isOutsideBuildHeight(hi) && !w.isOutsideBuildHeight(lo) && w.hasChunksAt(lo,hi)
                && w.getWorldBorder().isWithinBounds(box) && w.noCollision(alga,box) && !w.containsAnyLiquid(box)
                && w.getEntities(alga,box,e->e instanceof LivingEntity && !e.isSpectator()).isEmpty() && w.addFreshEntity(alga);
    }

    @SubscribeEvent public static void migration(PlayerTickEvent.Post event) {
        var player=event.getEntity();
        if (!(player.level() instanceof ServerLevel w) || player.isSpectator() || player.tickCount%600!=0
                || !PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || w.random.nextInt(5)!=0 || !w.canSeeSky(player.blockPosition())) return;
        if (!w.getEntitiesOfClass(SphereAlga.class,player.getBoundingBox().inflate(90)).isEmpty()) return;
        var start=player.blockPosition().offset(w.random.nextInt(55)-27,0,w.random.nextInt(55)-27);
        if (!w.hasChunkAt(start)) return;
        var surface=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,start);
        int height=(w.getBiome(surface).is(BiomeTags.IS_OCEAN) || w.getBiome(surface).is(Habitat.IS_OCEAN))?6:26;
        for (int i=0;i<4;i++) {
            var pos=surface.offset(i*2,height+w.random.nextInt(4),w.random.nextInt(6));
            if (w.hasChunkAt(pos)) release(w,pos,false);
        }
    }

    @Override public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel w)) return;
        if (!isAlive() || isNoAi()) { roots.split(); return; }
        if (getLeashData()!=null) {
            roots.split();
            var holder=getLeashHolder();
            setDeltaMovement(holder==null?Vec3.ZERO:holder.position().add(0,2,0).subtract(position()).scale(.08));
            return;
        }
        if (tickCount%20==1 || altitude==0) {
            var biome=w.getBiome(blockPosition());
            marine=biome.is(BiomeTags.IS_OCEAN) || biome.is(Habitat.IS_OCEAN);
            altitude=Math.min(w.getMaxBuildHeight()-4,w.getHeight(Heightmap.Types.MOTION_BLOCKING,getBlockX(),getBlockZ())+26);
        }
        // 掠过水面时分别积累下落速度和反弹速度，避免每刻重复起跳
        if (rebound>0) rebound--;
        if ((isInWater() || w.isWaterAt(blockPosition().below()) && getY()-getBlockY()<.16) && lift<=0 && rebound==0) {
            lift=.27;
            rebound=15;
            w.sendParticles(ParticleTypes.SPLASH,getX(),getY(),getZ(),12,.45,.08,.45,.08);
        } else if (marine || rebound>0 || isInWater()) lift=Math.max(-.19,lift-.014);
        else lift=Math.clamp((altitude-getY())*.009,-.08,.08);
        if (onGround() || horizontalCollision) lift=.16;
        if (getY()>w.getMaxBuildHeight()-3) lift=-.13;
        double wind=w.getGameTime()*.0007+Math.sin((tickCount+getId()*17)*.021)*.23;
        var next=new Vec3(.082*Math.cos(wind),lift,.082*Math.sin(wind));
        for (var other:w.getEntitiesOfClass(SphereAlga.class,getBoundingBox().inflate(.12))) {
            var away=position().subtract(other.position());
            if (away.lengthSqr()<1.15) next=next.add(away.normalize().scale(.09));
        }
        setDeltaMovement(roots.drift(w,next));
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty() || getLeashData()!=null || !isAlive() || player.isSpectator()
                || !level().mayInteract(player,blockPosition())) return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            roots.split();
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get("giant_sphere_alga")));
            Wildlife.award(player,"skip_sphere");
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    static final class Live extends Item {
        Live() { super(new Item.Properties().stacksTo(1)); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var p=ctx.getClickedPos().relative(ctx.getClickedFace());
            var player=ctx.getPlayer();
            if (player==null || !ctx.getLevel().mayInteract(player,p) || !player.mayUseItemAt(p,ctx.getClickedFace(),ctx.getItemInHand()))
                return InteractionResult.FAIL;
            if (!(ctx.getLevel() instanceof ServerLevel w)) return InteractionResult.SUCCESS;
            if (!release(w,p,true)) return InteractionResult.FAIL;
            ctx.getItemInHand().consume(1,player);
            return InteractionResult.CONSUME;
        }
    }
}
