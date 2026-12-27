package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.neoforged.neoforge.common.Tags;

final class UnderdeepPiece extends StructurePiece {
    final String id;
    private final BlockPos center;
    private final Rotation turn;
    private final int exit;

    UnderdeepPiece(String id,BlockPos center,Rotation turn,int exit,BoundingBox box) {
        super(Underdeep.PIECE,0,box);
        this.id=id;
        this.center=center;
        this.turn=turn;
        this.exit=exit;
    }

    UnderdeepPiece(CompoundTag tag) {
        super(Underdeep.PIECE,tag);
        id=tag.getString("Site");
        center=BlockPos.of(tag.getLong("Origin"));
        turn=Rotation.values()[tag.getInt("Turn")];
        exit=tag.getInt("Exit");
    }

    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext ctx,CompoundTag tag) {
        tag.putString("Site",id);
        tag.putLong("Origin",center.asLong());
        tag.putInt("Turn",turn.ordinal());
        tag.putInt("Exit",exit);
    }

    UnderdeepPlan plan() { return UnderdeepPlan.of(id); }
    BlockPos absolute(BlockPos local) { return center.offset(local.rotate(turn)); }

    boolean contains(BlockPos pos) {
        var local=pos.subtract(center).rotate(Rotation.values()[(-turn.ordinal())&3]);
        var entrance=plan().entrance;
        return plan().contains(local) || local.getX()<entrance.getX() && local.getX()>=entrance.getX()-exit
                && Math.abs(local.getZ()-entrance.getZ())<=1 && local.getY()>0 && local.getY()<=4;
    }

    private static boolean protectedBlock(BlockState state) {
        return state.hasBlockEntity() || state.is(Blocks.BEDROCK);
    }

    private static void put(WorldGenLevel world,BlockPos pos,BlockState state) {
        var before=world.getBlockState(pos);
        if (before==state || protectedBlock(before)) return;
        // 墙体内的矿脉仍能采掘，只开凿通道和安放楼梯、宝箱等设施所需的空间
        if ((before.is(Tags.Blocks.ORES) || before.is(Blocks.RAW_COPPER_BLOCK) || before.is(Blocks.RAW_IRON_BLOCK))
                && state.isCollisionShapeFullBlock(world,pos)) return;
        world.setBlock(pos,state,2);
    }

    @Override public void postProcess(WorldGenLevel world,StructureManager manager,ChunkGenerator generator,
                                      RandomSource random,BoundingBox clip,ChunkPos chunk,BlockPos origin) {
        if (!Starplate.onStar(world.getLevel())) return;
        var plan=plan();
        var axis=turn.rotate(Direction.EAST);
        var pos=new BlockPos.MutableBlockPos();
        // 先把本区块边界逆旋转到原图，长梁、轨道与水池都只写属于自己的那一段
        var inverse=Rotation.values()[(-turn.ordinal())&3];
        var a=new BlockPos(clip.minX(),0,clip.minZ()).subtract(center).rotate(inverse);
        var b=new BlockPos(clip.maxX(),0,clip.maxZ()).subtract(center).rotate(inverse);
        int x0=Math.min(a.getX(),b.getX()),x1=Math.max(a.getX(),b.getX());
        int z0=Math.min(a.getZ(),b.getZ()),z1=Math.max(a.getZ(),b.getZ());
        for (var span:plan.spans) {
            var base=span.start();
            if (base.getZ()<z0 || base.getZ()>z1 || span.state().is(Blocks.CHEST)) continue;
            int from=Math.max(0,x0-base.getX());
            int to=Math.min(span.length(),x1-base.getX()+1);
            if (from>=to) continue;
            pos.set(absolute(base)).move(axis,from);
            var state=span.state().rotate(turn);
            for (int i=from;i<to;i++) {
                if (clip.isInside(pos)) put(world,pos,state);
                pos.move(axis);
            }
        }
        // 洞道上下都用砌石，防止后续滴水石簇在天然岩面上长出石笋和水池封住通路
        for (int i=1;i<=exit;i++) for (int z=-1;z<=1;z++) {
            var floor=absolute(plan.entrance.offset(-i,0,z));
            if (!clip.isInside(floor)) continue;
            put(world,floor,Blocks.COBBLED_DEEPSLATE.defaultBlockState());
            put(world,floor.above(5),Blocks.POLISHED_ANDESITE.defaultBlockState());
            for (int h=1;h<=4;h++) put(world,floor.above(h),Blocks.CAVE_AIR.defaultBlockState());
        }
        for (int i=0;i<plan.chests.size();i++) {
            var cache=plan.chests.get(i);
            var target=absolute(cache.pos());
            if (!clip.isInside(target) || protectedBlock(world.getBlockState(target))) continue;
            var rng=RandomSource.create(RandomSupport.mixStafford13(world.getSeed()^target.asLong()));
            if (!UnderdeepLoot.place(i,rng)) {
                put(world,target,Blocks.CAVE_AIR.defaultBlockState());
                continue;
            }
            var state=plan.spans.stream().filter(s->s.state().is(Blocks.CHEST) && s.start().equals(cache.pos()))
                    .findFirst().orElseThrow().state().rotate(turn);
            world.setBlock(target,state,2);
            if (world.getBlockEntity(target) instanceof ChestBlockEntity chest) {
                UnderdeepLoot.fill(chest,id,cache.pool(),cache.rank(),rng);
            }
        }
    }
}

