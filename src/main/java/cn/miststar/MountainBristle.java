package cn.miststar;

import cn.miststar.weather.WeatherKind;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class MountainBristle extends Block implements BonemealableBlock {
    static final String ID="mountain_bristle", SEED=ID+"_seed", YOUNG=ID+"_seedling";
    static final ResourceLocation HOME=ResourceLocation.parse("miststar:xundi_rift");
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty LEAN=BooleanProperty.create("lean");
    static final DeferredHolder<EntityType<?>, EntityType<Ball>> FALLING=flight(ID+"_falling",.875f);
    static final DeferredHolder<EntityType<?>, EntityType<Ball>> THROWN=flight(ID+"_thrown",.5625f);
    private static DeferredHolder<EntityType<?>, EntityType<Ball>> flight(String id,float size) {
        return Miststar.ENTITIES.register(id,()->EntityType.Builder.<Ball>of(Ball::new,MobCategory.MISC)
                .sized(size,size).clientTrackingRange(5).updateInterval(1).noSave().noSummon().build("miststar:"+id));
    }

    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,()->new MountainBristle(false)));
        Shore.parts.put(YOUNG,Miststar.BLOCKS.register(YOUNG,()->new MountainBristle(true)));
        Wildlife.item(SEED,Seed::new);
        Wildlife.item(YOUNG,Seedling::new);
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }

    private final boolean seedling;
    MountainBristle(boolean seedling) {
        super(Properties.of().sound(SoundType.GRASS).strength(.3f).randomTicks().noOcclusion().noCollission());
        this.seedling=seedling;
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.SOUTH).setValue(LEAN,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACE,LEAN); }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACE,r.rotate(s.getValue(FACE))); }
    @Override protected BlockState mirror(BlockState s,Mirror m) { return s.setValue(FACE,m.mirror(s.getValue(FACE))); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        if (!seedling) return s.getValue(FACE).getAxis()==Direction.Axis.Z?box(1,2,0,15,14,16):box(0,2,1,16,14,15);
        return switch(s.getValue(FACE)) {
            case SOUTH -> box(3.5,3.5,0,12.5,12.5,8);
            case NORTH -> box(3.5,3.5,8,12.5,12.5,16);
            case EAST -> box(0,3.5,3.5,8,12.5,12.5);
            default -> box(8,3.5,3.5,16,12.5,12.5);
        };
    }

    static BlockState plant(boolean young,Direction d) {
        return Shore.block(young?YOUNG:ID).defaultBlockState().setValue(FACE,d);
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        var d=s.getValue(FACE);
        var q=p.relative(d.getOpposite());
        var rock=w.getBlockState(q);
        return (rock.is(BlockTags.BASE_STONE_OVERWORLD) || rock.is(BlockTags.TERRACOTTA)
                || rock.is(Blocks.RED_SANDSTONE) || rock.is(Blocks.SANDSTONE)) && rock.isFaceSturdy(w,q,d);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
        if (d==s.getValue(FACE).getOpposite() && !s.canSurvive(w,p)) w.scheduleTick(p,this,1);
        return s;
    }
    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (!s.canSurvive(w,p)) dropBall(w,p,s);
        else if (s.getValue(LEAN)) w.setBlock(p,s.setValue(LEAN,false),UPDATE_CLIENTS);
    }
    @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) {
        return s.is(Shore.block(YOUNG)) && s.canSurvive(w,p);
    }
    @Override public boolean isBonemealSuccess(Level w,RandomSource r,BlockPos p,BlockState s) { return r.nextFloat()<.45f; }
    @Override public void performBonemeal(ServerLevel w,RandomSource r,BlockPos p,BlockState s) {
        if (isValidBonemealTarget(w,p,s)) w.setBlockAndUpdate(p,plant(false,s.getValue(FACE)));
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (!s.canSurvive(w,p)) { dropBall(w,p,s); return; }
        if (s.is(Shore.block(YOUNG))) {
            if (r.nextInt(10)==0 && w.getMaxLocalRawBrightness(p)>=8) performBonemeal(w,r,p,s);
            return;
        }
        if (r.nextInt(24)==0 && w.isEmptyBlock(p.below())) { dropBall(w,p,s); return; }
        var weather=LocalWeather.at(w,p);
        if (weather.get(WeatherKind.SANDSTORM)>0 || weather.get(WeatherKind.VORTEX)>0 || r.nextInt(4)==0) {
            w.setBlock(p,s.setValue(LEAN,true),UPDATE_CLIENTS);
            w.scheduleTick(p,this,7);
        }
    }

    static boolean patch(WorldGenLevel w,BlockPos top) {
        for (var d:Direction.Plane.HORIZONTAL) {
            var rim=top.relative(d);
            for (int i=2;i<=13;i++) {
                var p=rim.below(i);
                if (w.isOutsideBuildHeight(p.below(2)) || !w.ensureCanWrite(p)) break;
                if (!w.isEmptyBlock(p)) break;
                if (!w.isEmptyBlock(p.below()) || !w.isEmptyBlock(p.below(2))) continue;
                var sprout=plant(w.getRandom().nextBoolean(),d);
                if (sprout.canSurvive(w,p) && w.getBiome(p).is(HOME)) return w.setBlock(p,sprout,UPDATE_CLIENTS);
            }
        }
        return false;
    }

    static boolean place(Player player,BlockPos rock,Direction d,boolean young) {
        if (!d.getAxis().isHorizontal()) return false;
        var w=player.level();
        var p=rock.relative(d);
        if (!player.mayBuild() || player.isSpectator() || !w.hasChunkAt(p) || w.isOutsideBuildHeight(p)
                || !w.getWorldBorder().isWithinBounds(p) || !w.mayInteract(player,p) || !w.isEmptyBlock(p)) return false;
        var s=plant(young,d);
        return s.canSurvive(w,p) && (w.isClientSide || w.setBlockAndUpdate(p,s));
    }

    static final class Seed extends Item {
        Seed() { super(new Item.Properties()); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var player=ctx.getPlayer();
            if (player==null || !place(player,ctx.getClickedPos(),ctx.getClickedFace(),true)) return InteractionResult.FAIL;
            if (!ctx.getLevel().isClientSide) ctx.getItemInHand().consume(1,player);
            return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
        }
    }

    static final class Seedling extends Item {
        Seedling() { super(new Item.Properties().stacksTo(16)); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            if (w instanceof ServerLevel server) {
                var ball=new Ball(THROWN.get(),w);
                ball.setOwner(player);
                ball.setPos(player.getEyePosition().add(0,-.24,0));
                ball.shootFromRotation(player,player.getXRot(),player.getYRot(),0,1.05f,.4f);
                if (!w.noCollision(ball) || !server.addFreshEntity(ball)) return InteractionResultHolder.fail(stack);
                stack.consume(1,player);
                server.playSound(null,player.blockPosition(),SoundEvents.EGG_THROW,SoundSource.PLAYERS,.6f,.95f);
            }
            player.getCooldowns().addCooldown(this,15);
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }

    static void dropBall(ServerLevel w,BlockPos p,BlockState s) {
        if (w.getBlockState(p)!=s) return;
        var d=s.getValue(FACE);
        var ball=new Ball((s.is(Shore.block(YOUNG))?THROWN:FALLING).get(),w);
        ball.setPos(p.getX()+.5,p.getY()+.5-ball.getBbHeight()/2,p.getZ()+.5);
        ball.setDeltaMovement(d.getStepX()*.12,-.06,d.getStepZ()*.12);
        if (w.addFreshEntity(ball) && !w.removeBlock(p,false)) ball.discard();
    }

    static final class Ball extends Projectile {
        Ball(EntityType<? extends Ball> type,Level w) { super(type,w); }
        @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
        boolean adult() { return getType()==FALLING.get(); }
        @Override public void tick() {
            super.tick();
            if (!(level() instanceof ServerLevel w)) return;
            if (tickCount>180 || getY()<w.getMinBuildHeight() || !w.hasChunkAt(blockPosition())) { discard(); return; }
            var v=getDeltaMovement().scale(.98).add(0,-.055,0);
            setDeltaMovement(v);
            move(MoverType.SELF,v);
            if (adult() && (tickCount==4 || tickCount==10)) seed(w);
            if (onGround() || horizontalCollision || verticalCollision || !w.getEntitiesOfClass(LivingEntity.class,
                    getBoundingBox(),e->e.isAlive() && !e.isSpectator() && e!=getOwner()).isEmpty()) burst(w);
        }
        private void seed(ServerLevel w) {
            var item=new ItemEntity(w,getX(),getY(.5),getZ(),new ItemStack(Wildlife.get(SEED)));
            item.setDeltaMovement((random.nextDouble()-.5)*.32,.08,(random.nextDouble()-.5)*.32);
            item.setDefaultPickUpDelay();
            w.addFreshEntity(item);
        }
        void burst(ServerLevel w) {
            if (isRemoved()) return;
            if (adult() && tickCount<4) seed(w);
            var center=getBoundingBox().getCenter();
            w.playSound(null,blockPosition(),SoundEvents.WOOD_BREAK,SoundSource.BLOCKS,.9f,1.3f);
            var bits=new BlockParticleOption(ParticleTypes.BLOCK,plant(!adult(),Direction.SOUTH));
            for (int i=0;i<24;i++) {
                double a=i*Math.PI/12;
                w.sendParticles(bits,center.x,center.y,center.z,0,Math.cos(a),.25+random.nextDouble()*.7,Math.sin(a),.22);
            }
            for (var target:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(2.5),e->e.isAlive() && !e.isSpectator())) {
                if (getOwner() instanceof Player shooter && target instanceof Player other && !shooter.canHarmPlayer(other)) continue;
                var aim=target.getBoundingBox().getCenter();
                double distance=aim.distanceTo(center);
                if (distance>2.5 || w.clip(new ClipContext(center,aim,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS) continue;
                float damage=distance<1?6:2;
                if (target.hurt(damageSources().thrown(this,getOwner()),damage) && getOwner() instanceof ServerPlayer player && target!=player)
                    Wildlife.award(player,"bristle_rain");
            }
            discard();
        }
    }
}
