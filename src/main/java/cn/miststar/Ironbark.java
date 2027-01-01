package cn.miststar;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

class Ironbark extends TreePart {
    static final String BLANK="ironbark_blank", INGOT="ironbark_ingot", STICK="ironbark_stick";
    static final String RESIN="ironbark_tree_cured_resin_sample";
    static final String ID="ironbark_tree", CHIP=ID+"_bark_chip";
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    private final String part;
    private final Map<Direction,VoxelShape> shapes=new EnumMap<>(Direction.class);

    static final List<String> TOOLS=List.of("ironbark_sword","ironbark_pickaxe","ironbark_axe","ironbark_shovel","ironbark_hoe");

    private record BarkTier(Tiers harvest) implements Tier {
        public int getUses() { return 191; }
        public float getSpeed() { return 5; }
        public float getAttackDamageBonus() { return 1.5f; }
        public int getEnchantmentValue() { return 10; }
        public TagKey<Block> getIncorrectBlocksForDrops() { return harvest.getIncorrectBlocksForDrops(); }
        public net.minecraft.world.item.crafting.Ingredient getRepairIngredient() {
            return net.minecraft.world.item.crafting.Ingredient.of(Wildlife.get(INGOT),Items.IRON_INGOT,Wildlife.get(RESIN));
        }
    }
    private static final Tier BARK_TIER=new BarkTier(Tiers.STONE);
    private static final Tier PICK_TIER=new BarkTier(Tiers.IRON);

    static void register() {
        Wildlife.item("ironbark_sword",()->new SwordItem(BARK_TIER,new Item.Properties().attributes(SwordItem.createAttributes(BARK_TIER,3,-2.4f))));
        Wildlife.item("ironbark_pickaxe",()->new PickaxeItem(PICK_TIER,new Item.Properties().attributes(PickaxeItem.createAttributes(PICK_TIER,1,-2.8f))));
        Wildlife.item("ironbark_axe",()->new AxeItem(BARK_TIER,new Item.Properties().attributes(AxeItem.createAttributes(BARK_TIER,6.5f,-3.15f))));
        Wildlife.item("ironbark_shovel",()->new ShovelItem(BARK_TIER,new Item.Properties().attributes(ShovelItem.createAttributes(BARK_TIER,1.5f,-3))));
        Wildlife.item("ironbark_hoe",()->new HoeItem(BARK_TIER,new Item.Properties().attributes(HoeItem.createAttributes(BARK_TIER,-1.5f,-1.5f))));
        for (String part:List.of("base","trunk","side_fork","side_tip","link_hub","link_rise","link_crown","crown_tip")) {
            String key=ID+"_"+part;
            Shore.parts.put(key,Miststar.BLOCKS.register(key,()->part.equals("trunk")?new Forgewire():part.equals("base")?new Base():new Ironbark(part)));
        }
        Wildlife.item(Forgewire.SEGMENT,()->new Item(new Item.Properties()));
        Wildlife.item(BLANK,()->new Item(new Item.Properties()));
        Wildlife.item(INGOT,()->new Item(new Item.Properties()));
        Wildlife.item(STICK,()->new Item(new Item.Properties()));
        Wildlife.item(CHIP,()->new Item(new Item.Properties()));
        Wildlife.item(RESIN,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }

    private static Properties properties(String part) {
        var props=Properties.ofFullCopy(Blocks.DEEPSLATE).noOcclusion().strength(5,6)
                .pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK);
        return part.equals("trunk") || part.equals("side_fork") ? props.dynamicShape() : props;
    }

    // 攀到末段时为头部留出空间，分叉伸出的侧枝仍保留碰撞
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx) {
        var shape=getShape(s,w,p,ctx);
        if (Forgewire.covered(s)) return Forgewire.CORE;
        if (!(ctx instanceof EntityCollisionContext c) || !(c.getEntity() instanceof Player)
                || !(part.equals("trunk") || part.equals("side_fork")) || !Forgewire.covered(w.getBlockState(p.below()))) return shape;
        return part.equals("trunk") ? Forgewire.CORE : Shapes.or(Forgewire.CORE,
                Shapes.join(shape,box(3,0,3,13,16,13),BooleanOp.ONLY_FIRST));
    }

    Ironbark(String part) {
        super(properties(part));
        this.part=part;
        var points=IronbarkShapes.boxes(part);
        Direction face=Direction.SOUTH;
        for (int r=0;r<4;r++,face=face.getClockWise()) {
            var shape=Shapes.empty();
            for (int i=0;i<points.length;i+=6) {
                double x=points[i],z=points[i+2],u=points[i+3],v=points[i+5];
                shape=Shapes.joinUnoptimized(shape,box(x,points[i+1],z,u,points[i+4],v),BooleanOp.OR);
                points[i]=16-v; points[i+2]=x; points[i+3]=16-z; points[i+5]=u;
            }
            shapes.put(face,shape.optimize());
        }
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACE); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx) {
        return shapes.get(s.getValue(FACE));
    }
    private static BlockState piece(String part,Direction face) {
        return Shore.block(ID+"_"+part).defaultBlockState().setValue(FACE,face);
    }

    // 两干在同一层连冠，侧枝可以错层或向外伸展
    static void structure(BlockPos center,Direction axis,int height,int form,BiConsumer<BlockPos,BlockState> put) {
        for (var face:List.of(axis,axis.getOpposite())) {
            var foot=center.relative(face.getClockWise(),2);
            put.accept(foot,piece("base",face));
            int fork=height-1-(form==1 && face==axis ? 2 : form==2 ? 1 : 0);
            var branch=form==2 ? face.getClockWise() : form==1 ? axis : face;
            for (int y=1;y<height;y++) {
                if (y==fork || form==3 && y==fork-3) {
                    var side=y==fork ? branch : branch.getOpposite();
                    put.accept(foot.above(y),piece("side_fork",side));
                    put.accept(foot.above(y).relative(side),piece("side_tip",side));
                } else put.accept(foot.above(y),piece("trunk",face));
            }
            var hub=foot.above(height);
            put.accept(hub,piece("link_hub",face));
            put.accept(hub.relative(face.getCounterClockWise()),piece("link_rise",face));
            put.accept(hub.above(),piece("crown_tip",face));
        }
        put.accept(center.above(height),piece("link_crown",axis));
    }

    static void structure(BlockPos center,RandomSource random,BiConsumer<BlockPos,BlockState> put) {
        structure(center,Direction.from2DDataValue(random.nextInt(4)),5+random.nextInt(4),random.nextInt(4),put);
    }

    static boolean grow(WorldGenLevel w,BlockPos center,RandomSource random) {
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        structure(center,random,plan::put);
        for (var foot:plan.keySet())
            if (foot.getY()==center.getY() && !w.getBlockState(foot.below()).is(BlockTags.DIRT)) return false;
        for (var p:plan.keySet()) {
            if (w.isOutsideBuildHeight(p) || !w.ensureCanWrite(p)) return false;
            var old=w.getBlockState(p);
            if (!old.isAir() && !old.is(BlockTags.REPLACEABLE_BY_TREES)) return false;
        }
        if (!keepsCanopy(w,plan.keySet())) return false;
        if (random.nextInt(3)==0) Forgewire.wrap(plan);
        plan.forEach((pos,state)->w.setBlock(pos,state,2));
        return true;
    }

    // 仅检查覆盖叶片外五步内的旧叶，六步支撑链中至少有一步通向原木
    static boolean keepsCanopy(BlockGetter w,Set<BlockPos> occupied) {
        var seen=new HashSet<BlockPos>();
        var queue=new ArrayDeque<BlockPos>();
        for (var p:occupied) if (w.getBlockState(p).is(BlockTags.LEAVES)) {
            seen.add(p);
            queue.add(p);
        }
        for (int step=1;step<=5 && !queue.isEmpty();step++) {
            for (int i=queue.size();i>0;i--) {
                var p=queue.remove();
                for (var d:Direction.values()) {
                    var q=p.relative(d);
                    if (!seen.add(q)) continue;
                    var leaf=w.getBlockState(q);
                    if (!leaf.is(BlockTags.LEAVES)) continue;
                    queue.add(q);
                    if (!leaf.getOptionalValue(LeavesBlock.PERSISTENT).orElse(false)
                            && !supported(w,q,occupied) && supported(w,q,Set.of())) return false;
                }
            }
        }
        return true;
    }

    private static boolean supported(BlockGetter w,BlockPos start,Set<BlockPos> excluded) {
        var seen=new HashSet<BlockPos>();
        var queue=new ArrayDeque<BlockPos>();
        seen.add(start);
        queue.add(start);
        for (int step=1;step<=6 && !queue.isEmpty();step++) {
            for (int i=queue.size();i>0;i--) {
                var p=queue.remove();
                for (var d:Direction.values()) {
                    var q=p.relative(d);
                    if (excluded.contains(q) || !seen.add(q)) continue;
                    var state=w.getBlockState(q);
                    if (state.is(BlockTags.LOGS)) return true;
                    if (state.is(BlockTags.LEAVES)) queue.add(q);
                }
            }
        }
        return false;
    }

    static final class Base extends Ironbark {
        static final BooleanProperty DRAWN=BooleanProperty.create("drawn");
        static final IntegerProperty SEAL=IntegerProperty.create("seal",0,2);
        static final DirectionProperty CUT=DirectionProperty.create("cut",Direction.Plane.HORIZONTAL);

        Base() {
            super("base");
            registerDefaultState(defaultBlockState().setValue(SEAL,0).setValue(CUT,Direction.SOUTH).setValue(DRAWN,false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
            super.createBlockStateDefinition(b);
            b.add(SEAL,CUT,DRAWN);
        }

        @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
            if (s.getValue(SEAL)==0) return;
            var harvest=PlantHarvest.get(w);
            long deadline=harvest.barkDeadline(p);
            if (deadline>System.currentTimeMillis() || (deadline==0 && s.getValue(SEAL)==1)) {
                if (s.getValue(SEAL)==1) w.setBlock(p,s.setValue(SEAL,2),UPDATE_CLIENTS);
                // 取脂只需封口，取皮则定期复查，重载区块后也不必重新等待
                w.scheduleTick(p,this,deadline==0?260:20);
                return;
            }
            w.setBlock(p,s.setValue(SEAL,0).setValue(CUT,Direction.SOUTH),UPDATE_CLIENTS);
            harvest.clearBark(p);
        }

        @Override protected void onRemove(BlockState s,Level w,BlockPos p,BlockState next,boolean moving) {
            if (!next.is(this) && s.getValue(SEAL)!=0 && w instanceof ServerLevel server)
                PlantHarvest.get(server).clearBark(p);
            super.onRemove(s,w,p,next,moving);
        }

        static int remaining(ServerLevel w,BlockPos p,BlockState s) {
            if (s.getValue(SEAL)==0) return 0;
            long deadline=PlantHarvest.get(w).barkDeadline(p);
            if (deadline>0) return Math.clamp((deadline-System.currentTimeMillis()+49)/50,0,Integer.MAX_VALUE);
            int left=HarvestTempo.scheduled(w,p,s.getBlock());
            return left>0 && s.getValue(SEAL)==1?left+260:left;
        }

        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
            var tool=player.getMainHandItem();
            boolean blade=tool.getItem() instanceof SwordItem sword
                    && (sword.getTier()==BARK_TIER || !Blocks.DIAMOND_ORE.defaultBlockState().is(sword.getTier().getIncorrectBlocksForDrops()));
            if (!blade && (!tool.is(ItemTags.PICKAXES)
                    || !tool.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState()))) return InteractionResult.PASS;
            if (s.getValue(SEAL)!=0) {
                if (w instanceof ServerLevel && player.mayBuild() && w.mayInteract(player,p))
                    HarvestAnimal.notice(player,blade && s.getValue(DRAWN)?"message.miststar.ironbark_drawn":"message.miststar.harvest.plant.bark");
                return InteractionResult.PASS;
            }
            // 手中的刃和镐分别取脂与取皮。两者共用真实的采口，旧命中和未完成的采口不能再次结算。
            if (player.isSpectator() || !player.mayBuild() || !w.mayInteract(player,p)
                    || !w.hasChunksAt(p.below(),p.above(3)) || w.getBlockState(p)!=s) return InteractionResult.FAIL;
            for (int i=1;i<=3;i++) if (Forgewire.covered(w.getBlockState(p.above(i)))) return InteractionResult.FAIL;
            if (blade) {
                var next=w.getBlockState(p.above());
                if (!w.getBlockState(p.below()).is(BlockTags.DIRT)
                        || (!(next.getBlock() instanceof Forgewire) && !next.is(Shore.block(ID+"_side_fork")))
                        || player.getEyePosition().distanceToSqr(hit.getLocation())>25) return InteractionResult.FAIL;
                if (s.getValue(DRAWN)) {
                    HarvestAnimal.notice(player,"message.miststar.ironbark_drawn");
                    return InteractionResult.FAIL;
                }
            }
            if (w instanceof ServerLevel server) {
                if (server.getBlockTicks().hasScheduledTick(p,this)) return InteractionResult.FAIL;
                var side=hit.getDirection();
                if (side.getAxis().isVertical()) side=player.getDirection().getOpposite();
                var wet=s.setValue(CUT,side).setValue(SEAL,1);
                if (blade) wet=wet.setValue(DRAWN,true);
                if (!server.setBlock(p,wet,UPDATE_CLIENTS)) return InteractionResult.FAIL;
                if (!blade) PlantHarvest.get(server).peel(p,System.currentTimeMillis());
                server.scheduleTick(p,this,40);
                tool.hurtAndBreak(blade?2:1,player,net.minecraft.world.entity.EquipmentSlot.MAINHAND);
                player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(blade?RESIN:CHIP)));
                server.sendParticles(ParticleTypes.WHITE_ASH,p.getX()+.5,p.getY()+.6,p.getZ()+.5,12,.36,.3,.36,.01);
                if (blade) {
                    server.playSound(null,p,net.minecraft.sounds.SoundEvents.STONE_HIT,net.minecraft.sounds.SoundSource.BLOCKS,.65f,1.15f);
                    Wildlife.award(player,"edge_of_a_drop");
                }
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
