package cn.miststar;

import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.*;

final class ThawTree extends TreePart {
    static final String ID="thawgrove_tree",LEAF=ID+"_leaf";
    static final IntegerProperty PART=IntegerProperty.create("part",0,ThawLayout.PARTS.length-1);
    private static final VoxelShape[] SHAPES=new VoxelShape[ThawLayout.PARTS.length];

    static final String SOIL=ID+"_root_soil";
    static void coal(WorldGenLevel w,BlockPos base) {
        var soil=base.below();
        var vein=soil.below();
        if (!w.ensureCanWrite(soil) || !w.ensureCanWrite(vein) || !w.getBlockState(base).is(Shore.block(ID))
                || !root(w.getBlockState(base))) return;
        var old=w.getBlockState(soil);
        var lower=w.getBlockState(vein);
        if ((!old.is(Blocks.GRASS_BLOCK) && !old.is(Blocks.DIRT)) || (!lower.is(Blocks.DIRT) && !lower.is(Blocks.STONE)
                && !lower.is(Blocks.COAL_ORE))) return;
        if (!lower.is(Blocks.COAL_ORE)) w.setBlock(vein,Blocks.COAL_ORE.defaultBlockState(),UPDATE_CLIENTS);
        w.setBlock(soil,Shore.block(SOIL).defaultBlockState(),UPDATE_CLIENTS);
    }

    static void register() {
        Shore.parts.put(SOIL,Miststar.BLOCKS.register(SOIL,()->new Block(Properties.ofFullCopy(Blocks.DIRT).lootFrom(()->Blocks.DIRT))));
        for (int n=0;n<SHAPES.length;n++) {
            var data=ThawLayout.PARTS[n];
            VoxelShape shape=Shapes.empty();
            for (int i=3;i<data.length();i+=6) {
                var b=data.substring(i,i+6).chars().map(v->(v-'0')*2).toArray();
                shape=Shapes.joinUnoptimized(shape,box(b[0],b[1],b[2],b[3],b[4],b[5]),BooleanOp.OR);
            }
            SHAPES[n]=shape.optimize();
        }
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,ThawTree::new));
        Wildlife.item(LEAF,()->new Item(new Item.Properties()));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }

    ThawTree() { super(Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion()); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(PART); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return SHAPES[s.getValue(PART)];
    }

    static int variant(RandomSource random) { return Math.min(3,random.nextInt(8)); }

    static boolean root(BlockState s) {
        int part=s.getValue(PART);
        return part==ThawLayout.ROOT || part>=ThawLayout.BASE && (part-ThawLayout.BASE)%4==0;
    }

    static void structure(BlockPos base,int variant,BiConsumer<BlockPos,BlockState> put) {
        for (int i=0;i<ThawLayout.BASE;i++) {
            var row=ThawLayout.PARTS[i];
            // 每种树洞只替换树心的左右两列和上下两层
            int part=i;
            if (variant!=0 && row.charAt(2)=='2' && row.charAt(1)<='1' && (row.charAt(0)=='2' || row.charAt(0)=='3'))
                part=ThawLayout.BASE+4*(variant-1)+2*(row.charAt(0)-'2')+(row.charAt(1)-'0');
            put.accept(base.offset(row.charAt(0)-'2',row.charAt(1)-'0',row.charAt(2)-'2'),
                    Shore.block(ID).defaultBlockState().setValue(PART,part));
        }
    }

    static boolean grow(WorldGenLevel w,BlockPos base,RandomSource random) {
        if (!w.getBlockState(base.below()).is(BlockTags.DIRT) || !w.getBlockState(base.east().below()).is(BlockTags.DIRT)) return false;
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        int variant=variant(random);
        structure(base,variant,plan::put);
        for (var pos:plan.keySet()) {
            if (w.isOutsideBuildHeight(pos) || !w.ensureCanWrite(pos)) return false;
            var old=w.getBlockState(pos);
            if (!old.isAir() && !old.is(BlockTags.REPLACEABLE_BY_TREES) && !old.is(Blocks.SNOW)) return false;
        }
        plan.forEach((pos,state)->w.setBlock(pos,state,2));
        coal(w,base);
        w.scheduleTick(base,Shore.block(ID),20+random.nextInt(20));
        if (variant!=3 && random.nextInt(12)==0) shelter(w,base);
        return true;
    }

    static boolean shelter(ServerLevelAccessor w,BlockPos base) {
        // 两个靠内的位置和一个洞口位置，保持个体间隙
        boolean placed=false;
        for (int i=0;i<3;i++) {
            var rabbit=Wildlife.SNOW_RABBIT.get().create(w.getLevel());
            rabbit.kit(24000+i*200);
            rabbit.moveTo(base.getX()+(i==2?.625:.875),base.getY()+.25,
                    base.getZ()+(i==0?.375:i==1?.625:.75),i*15-15,0);
            if (w.noCollision(rabbit) && w.addFreshEntity(rabbit)) placed=true;
        }
        return placed;
    }

    @Override protected void onPlace(BlockState s,Level w,BlockPos p,BlockState old,boolean moving) {
        if (!w.isClientSide && root(s)) w.scheduleTick(p,this,20);
    }

    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random) {
        if (!root(s)) return;
        warm(w,p);
        w.scheduleTick(p,this,20);
    }

    static void warm(ServerLevel w,BlockPos p) {
        if (cn.miststar.weather.WeatherKind.WARMTH.strength()==0) return;
        for (var mob:w.getEntitiesOfClass(LivingEntity.class,new AABB(p).inflate(3),m->m.getTicksFrozen()>0 || m.hasEffect(Conditions.frost()))) {
            if (mob.getTicksFrozen()>0) mob.setTicksFrozen(Math.max(0,mob.getTicksFrozen()-40));
            mob.removeEffect(Conditions.frost());
        }
        if (!cn.miststar.weather.WeatherKind.WARMTH.breakBlocks.get()) return;
        for (var q:BlockPos.betweenClosed(p.offset(-2,0,-2),p.offset(3,0,1))) {
            var snow=w.getBlockState(q);
            if (snow.is(Blocks.SNOW) && snow.getValue(SnowLayerBlock.LAYERS)==1) {
                w.removeBlock(q,false);
                w.sendParticles(ParticleTypes.DRIPPING_WATER,q.getX()+.5,q.getY()+1,q.getZ()+.5,2,.15,.1,.15,0);
            }
        }
    }
}
