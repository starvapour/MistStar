package cn.miststar;

import java.util.ArrayList;
import java.util.List;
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
    private final Underdeep.Spawn darkeye;
    private final List<Underdeep.Spawn> guards;

    UnderdeepPiece(String id,BlockPos center,Rotation turn,int exit,BoundingBox box) {
        this(id,center,turn,exit,box,false);
    }

    UnderdeepPiece(String id,BlockPos center,Rotation turn,int exit,BoundingBox box,boolean barrens) {
        super(Underdeep.PIECE,0,box);
        this.id=id;
        this.center=center;
        this.turn=turn;
        this.exit=exit;
        darkeye=barrens?barrensGuard(id):null;
        guards=guardList();
    }

    UnderdeepPiece(CompoundTag tag) {
        super(Underdeep.PIECE,tag);
        id=tag.getString("Site");
        center=BlockPos.of(tag.getLong("Origin"));
        turn=Rotation.values()[tag.getInt("Turn")];
        exit=tag.getInt("Exit");
        darkeye=tag.getBoolean("Barrens")?barrensGuard(id):null;
        guards=guardList();
    }

    @Override protected void addAdditionalSaveData(StructurePieceSerializationContext ctx,CompoundTag tag) {
        tag.putString("Site",id);
        tag.putLong("Origin",center.asLong());
        tag.putInt("Turn",turn.ordinal());
        tag.putInt("Exit",exit);
        if (darkeye!=null) tag.putBoolean("Barrens",true);
    }

    // 天荒古地的两个暗岩室各替换一个贴顶位。地面与岩顶共列，由同一区块写入。
    static Underdeep.Spawn barrensGuard(String id) {
        var feet=switch (id) {
            case "fault_stairs" -> new BlockPos(-12,-5,5);
            case "compass_pit" -> new BlockPos(7,-15,-33);
            default -> null;
        };
        if (feet==null || !UnderdeepPlan.of(id).mobs.contains(new Underdeep.Spawn(feet.above(2),Silkfoot.ID))) return null;
        return new Underdeep.Spawn(feet,Darkeye.ID);
    }

    private List<Underdeep.Spawn> guardList() {
        if (darkeye==null) return null;
        var list=new ArrayList<>(plan().mobs);
        list.set(list.indexOf(new Underdeep.Spawn(darkeye.pos().above(2),Silkfoot.ID)),darkeye);
        return List.copyOf(list);
    }

    List<Underdeep.Spawn> guards() { return guards==null?plan().mobs:guards; }
    boolean barrensGuard(Underdeep.Spawn guard) { return darkeye!=null && darkeye.equals(guard); }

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

    static boolean vein(BlockState state) {
        return state.is(Tags.Blocks.ORES) || state.is(Blocks.RAW_COPPER_BLOCK) || state.is(Blocks.RAW_IRON_BLOCK)
                || state.is(Minerals.block("banded_ore"));
    }

    static boolean mechanism(BlockState state) {
        return state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CRACKED_STONE_BRICKS)
                || state.is(Blocks.CHISELED_STONE_BRICKS) || state.is(Blocks.CRACKED_DEEPSLATE_BRICKS);
    }

    // 原岩和内衬保留矿面，木构、铺砖及井桥不被普通矿脉截断，极稀少的散矿与宝石原位保留
    static boolean retain(BlockState rock,BlockState finish) {
        if (!vein(rock) || mechanism(finish)) return false;
        if (finish.is(Blocks.STONE) || finish.is(Blocks.DEEPSLATE) || finish.is(Blocks.TUFF)
                || finish.is(Blocks.ANDESITE) || finish.is(Blocks.TERRACOTTA) || finish.is(Blocks.SANDSTONE)
                || finish.is(Blocks.POLISHED_ANDESITE) || finish.is(Blocks.SMOOTH_STONE)
                || finish.is(Blocks.POLISHED_TUFF) || finish.is(Blocks.POLISHED_DEEPSLATE)) return true;
        return rock.is(Blocks.DIAMOND_ORE) || rock.is(Blocks.DEEPSLATE_DIAMOND_ORE)
                || rock.is(Blocks.EMERALD_ORE) || rock.is(Blocks.DEEPSLATE_EMERALD_ORE)
                || rock.is(Blocks.ANCIENT_DEBRIS) || rock.is(Minerals.block("platinum_ore"))
                || rock.is(Minerals.block("deepslate_platinum_ore")) || rock.is(Minerals.block("iridium_ore"))
                || rock.is(Minerals.block("deepslate_iridium_ore"));
    }

    private static void put(WorldGenLevel world,BlockPos pos,BlockState state) {
        var before=world.getBlockState(pos);
        if (before==state || protectedBlock(before)) return;
        // 普通岩面保留矿脉，通道、气泡柱底座和机关按完整功能占地开凿
        if (state.isCollisionShapeFullBlock(world,pos) && retain(before,state)) return;
        world.setBlock(pos,state,2);
    }

    @Override public void postProcess(WorldGenLevel world,StructureManager manager,ChunkGenerator generator,
                                      RandomSource random,BoundingBox clip,ChunkPos chunk,BlockPos origin) {
        if (!Starplate.onStar(world.getLevel())) return;
        var plan=plan();
        var feet=darkeye==null?null:absolute(darkeye.pos());
        var floorRock=feet==null?null:feet.below();
        var roofRock=feet==null?null:feet.above(3);
        var axis=turn.rotate(Direction.EAST);
        var pos=new BlockPos.MutableBlockPos();
        // 先把本区块边界逆旋转到原图，长梁、轨道与水池都只写属于自己的那一段
        var inverse=Rotation.values()[(-turn.ordinal())&3];
        var a=new BlockPos(clip.minX(),0,clip.minZ()).subtract(center).rotate(inverse);
        var b=new BlockPos(clip.maxX(),0,clip.maxZ()).subtract(center).rotate(inverse);
        int x0=Math.min(a.getX(),b.getX()),x1=Math.max(a.getX(),b.getX());
        int z0=Math.min(a.getZ(),b.getZ()),z1=Math.max(a.getZ(),b.getZ());
        for (int z=Math.max(z0,plan.bounds.minZ());z<=Math.min(z1,plan.bounds.maxZ());z++) for (var span:plan.strip(z)) {
            var base=span.start();
            if (span.state().is(Blocks.CHEST)) continue;
            int from=Math.max(0,x0-base.getX());
            int to=Math.min(span.length(),x1-base.getX()+1);
            if (from>=to) continue;
            pos.set(absolute(base)).move(axis,from);
            var state=span.state().rotate(turn);
            for (int i=from;i<to;i++) {
                if (clip.isInside(pos)) {
                    var target=state;
                    if (feet!=null) {
                        if (pos.equals(floorRock)) target=(id.equals("fault_stairs")?Blocks.TERRACOTTA:Blocks.DEEPSLATE).defaultBlockState();
                        if (pos.equals(roofRock)) target=Blocks.TUFF.defaultBlockState();
                    }
                    put(world,pos,target);
                }
                pos.move(axis);
            }
        }
        // 洞道两侧隔开积水，保留最外一段与天然洞连通
        for (int i=1;i<=exit;i++) for (int z=-2;z<=2;z++) {
            var floor=absolute(plan.entrance.offset(-i,0,z));
            if (!clip.isInside(floor)) continue;
            if (Math.abs(z)==2) {
                if (i<exit) for (int h=1;h<=4;h++) put(world,floor.above(h),Blocks.TUFF_BRICKS.defaultBlockState());
                continue;
            }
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
            var state=plan.strip(cache.pos().getZ()).stream().filter(s->s.state().is(Blocks.CHEST) && s.start().equals(cache.pos()))
                    .findFirst().orElseThrow().state().rotate(turn);
            world.setBlock(target,state,2);
            if (world.getBlockEntity(target) instanceof ChestBlockEntity chest) {
                UnderdeepLoot.fill(chest,id,cache.pool(),cache.rank(),rng);
            }
        }
    }
}

