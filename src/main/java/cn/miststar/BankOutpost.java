package cn.miststar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.phys.AABB;

/** 野外银行只利用原有聚落没有选中的地块。建筑、地基和行员均在本区块内落地。 */
final class BankOutpost {
    static final int STEP=20;
    private static final int[] COLUMNS={8,6,10,4,11,7,9,5,12,3};
    private static final String MARK="miststar:bank_outpost";
    static final String SUPPLIES="bank_outpost";
    private final BlockPos center;
    private final Direction front;
    private final NpcRole role;
    private final Map<BlockPos,BlockState> blocks=new LinkedHashMap<>();

    private BankOutpost(BlockPos center,Direction front,String job) {
        this.center=center;
        this.front=front;
        this.role=CityResidents.role(job);
    }

    static String job(String biome) {
        return switch (biome) {
            case "moonlight_forest","prairie","northern_plains","snow_grove" -> "banker_qiyue";
            case "abyss","rainbow_shelf" -> "banker_xihai";
            case "star_isles","xiankong_mountain" -> "banker_xinyu";
            case "indigo_glade","gulong_rainforest","river" -> "banker_hengguang";
            default -> null;
        };
    }

    private static String region(WorldGenLevel level,BlockPos p) {
        return Grove.biomeAt(level,p).unwrapKey().map(k->k.location())
                .filter(k->k.getNamespace().equals("miststar")).map(k->k.getPath()).orElse("");
    }

    // 每片只取一个偶数区块，四边各留出至少四个区块
    private static int position(int cell,long bits) {
        int margin=4;
        return cell*STEP+margin+2*Math.floorMod(bits,1+STEP/2-margin);
    }

    static ChunkPos candidate(long seed,int cellX,int cellZ) {
        long bits=RandomSupport.mixStafford13(seed ^ ChunkPos.asLong(cellX,cellZ) ^ 0x36EF35A9831CE5A7L);
        return new ChunkPos(position(cellX,(int)bits),position(cellZ,bits>>32));
    }

    static boolean candidate(long seed,ChunkPos chunk) {
        return chunk.equals(candidate(seed,Math.floorDiv(chunk.x,STEP),Math.floorDiv(chunk.z,STEP)));
    }

    static boolean place(WorldGenLevel level,ChunkPos chunk) {
        if (!candidate(level.getSeed(),chunk) || SettlementFeature.reserved(level,chunk,null)
                || CityFringe.overlaps(level,chunk.getMiddleBlockPosition(level.getSeaLevel()),13)) return false;
        var front=Direction.from2DDataValue((int)RandomSupport.mixStafford13(level.getSeed()^chunk.toLong())&3);
        for (int x:COLUMNS) for (int z:COLUMNS) {
            var p=SettlementFeature.surface(level,chunk.getMinBlockX()+x,chunk.getMinBlockZ()+z);
            if (!ground(level.getBlockState(p.below()))) continue;
            var job=job(region(level,p));
            if (job!=null && new BankOutpost(p,front,job).build(level,null)) return true;
        }
        return false;
    }

    static boolean admin(ServerPlayer player,BlockPos feet) {
        var w=player.serverLevel();
        if (!player.isCreative() || !player.isAlive() || !player.isHolding(s->s.getItem() instanceof AdminFeather)
                || !w.hasChunkAt(feet) || PlanetEcology.nativeWorld(w) && CityFringe.overlaps(w,feet,6)) return false;
        String job=job(region(w,feet));
        if (w.isWaterAt(feet)) job="banker_xihai";
        else if (job==null || job.equals("banker_xihai")) job="banker_qiyue";
        return new BankOutpost(feet,player.getDirection().getOpposite(),job).build(w,player);
    }

    private static boolean ground(BlockState s) {
        return !s.hasBlockEntity() && s.getFluidState().isEmpty()
                && (s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.CALCITE));
    }

    private boolean clear(BlockState s) {
        if (role.aquatic) return s.is(Blocks.WATER) && s.getFluidState().isSource();
        return s.isAir() || s.is(Blocks.SNOW) || s.getFluidState().isEmpty() && s.canBeReplaced()
                && !s.hasBlockEntity() && !s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES);
    }

    private boolean prepare(WorldGenLevel level,ServerPlayer player) {
        if (center.getY()-3<level.getMinBuildHeight() || center.getY()+5>=level.getMaxBuildHeight()) return false;
        for (int x=-3;x<=3;x++) for (int z=-3;z<=3;z++) {
            var p=center.offset(x,0,z);
            if (!level.hasChunkAt(p) || !level.getWorldBorder().isWithinBounds(p)) return false;
            if (player!=null && !player.serverLevel().mayInteract(player,p)) return false;
            if (CityGrid.Kind.byId(region(level,p))!=null) return false;
            // 每根柱只允许削去一层天然表土、向下垫一层。遇洞、树干、建筑或半截水面整座换址。
            var support=p.below(2);
            var below=level.getBlockState(support);
            if (clear(below)) {
                blocks.put(support,Blocks.STONE_BRICKS.defaultBlockState());
                support=support.below();
                below=level.getBlockState(support);
            }
            if (!ground(below) || !below.isFaceSturdy(level,support,Direction.UP)) return false;
            var floor=level.getBlockState(p.below());
            if (!ground(floor) && !clear(floor)) return false;
            for (int y=0;y<=5;y++) {
                var q=p.above(y);
                var s=level.getBlockState(q);
                if (!clear(s) && !(y==0 && ground(s) && ground(floor))) return false;
                if (role.aquatic ? !s.is(Blocks.WATER) : !s.isAir())
                    blocks.put(q,(role.aquatic?Blocks.WATER:Blocks.AIR).defaultBlockState());
            }
        }
        return true;
    }

    private BlockPos pos(int x,int y,int z) {
        return center.relative(front,z).relative(front.getCounterClockWise(),x).above(y);
    }

    private void put(int x,int y,int z,Block block) {
        put(x,y,z,block.defaultBlockState());
    }

    private void put(int x,int y,int z,BlockState state) {
        if (role.aquatic && state.hasProperty(BlockStateProperties.WATERLOGGED))
            state=state.setValue(BlockStateProperties.WATERLOGGED,true);
        blocks.put(pos(x,y,z),state);
    }

    private static BlockState facing(Block block,Direction direction) {
        return block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,direction);
    }

    private Direction outward(int side) {
        return side<0 ? front.getClockWise() : front.getCounterClockWise();
    }

    private void layout() {
        var trim=switch (role) {
            case QIYUE_FORAGER -> Blocks.CYAN_TERRACOTTA;
            case XIHAI_WANDERER -> Blocks.DARK_PRISMARINE;
            case HENGGUANG_TRAVELER -> Blocks.ORANGE_TERRACOTTA;
            default -> Blocks.BLUE_TERRACOTTA;
        };
        var glass=switch (role) {
            case QIYUE_FORAGER -> Blocks.LIME_STAINED_GLASS;
            case XIHAI_WANDERER -> Blocks.CYAN_STAINED_GLASS;
            case HENGGUANG_TRAVELER -> Blocks.YELLOW_STAINED_GLASS;
            default -> Blocks.LIGHT_BLUE_STAINED_GLASS;
        };
        for (int x=-3;x<=3;x++) for (int z=-3;z<=3;z++) {
            int r=Math.max(Math.abs(x),Math.abs(z));
            Block tile=r==3 ? Blocks.POLISHED_ANDESITE : Blocks.QUARTZ_BRICKS;
            if (Math.abs(x)==1 && Math.abs(z)>=2) tile=z==3 ? Blocks.YELLOW_TERRACOTTA : trim;
            put(x,-1,z,tile);
        }
        for (int side:new int[]{-1,1}) {
            // 两排白柱夹着临窗长凳，柜台正前方仍留三格宽的落脚面
            for (int z:new int[]{-2,2}) for (int y=0;y<=3;y++)
                put(side*2,y,z,y==3 ? Blocks.SEA_LANTERN : Blocks.QUARTZ_PILLAR);
            for (int z=-1;z<=1;z++) {
                put(side*2,0,z,Blocks.QUARTZ_BRICKS);
                put(side*2,3,z,trim);
                for (int y=1;y<=2;y++) put(side*2,y,z,z==0 ? Blocks.QUARTZ_PILLAR : glass);
                put(side*3,0,z,facing(Blocks.SMOOTH_QUARTZ_STAIRS,outward(-side)));
            }
            put(side*3,0,2,Blocks.CHISELED_QUARTZ_BLOCK);
            for (int y=1;y<=2;y++) put(side*3,y,2,Blocks.QUARTZ_PILLAR);
            put(side*3,3,2,Blocks.CHISELED_QUARTZ_BLOCK);
            put(side*2,3,3,trim);
        }
        office(trim,glass);
        roof(trim,glass);
        counter(trim);
    }

    private void office(Block trim,Block glass) {
        // 汐海行员由背面的整道拱门进出，三格宽的水道直通柜台后方
        for (int x=-1;x<=1;x++) put(x,3,-2,x==0 ? Blocks.SEA_LANTERN : trim);
        if (role.aquatic) return;
        for (int x:new int[]{-1,1}) {
            put(x,0,-2,Blocks.QUARTZ_BRICKS);
            put(x,1,-2,glass);
            put(x,2,-2,Blocks.SMOOTH_QUARTZ);
        }
        var door=facing(Timber.STRIPE.block("door"),front);
        put(0,0,-2,door);
        put(0,1,-2,door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        put(0,2,-2,Blocks.CHISELED_QUARTZ_BLOCK);
        put(-1,0,-1,facing(Blocks.CHISELED_BOOKSHELF,outward(1)));
        put(1,0,-1,facing(Blocks.LECTERN,outward(-1)));
    }

    private void roof(Block trim,Block glass) {
        // 在同一层高内沿用分行的折脊、圆拱、退台和上翘双翼
        for (int z=-2;z<=2;z++) {
            for (int x=-2;x<=2;x++) {
                boolean skylight=Math.abs(x)<2 && Math.abs(z)<2;
                put(x,4,z,skylight ? glass : Math.abs(x)==2 ? trim : Blocks.SMOOTH_QUARTZ);
            }
            put(0,5,z,z==0 ? Blocks.SEA_LANTERN : role==NpcRole.QIYUE_FORAGER ? Blocks.QUARTZ_BRICKS : glass);
            for (int side:new int[]{-1,1}) {
                var slope=facing(Blocks.SMOOTH_QUARTZ_STAIRS,outward(-side));
                put(side*3,4,z,Blocks.SMOOTH_QUARTZ_SLAB);
                switch (role) {
                    case QIYUE_FORAGER -> put(side,5,z,slope);
                    case XIHAI_WANDERER -> {
                        put(side*3,4,z,slope);
                        put(side*2,5,z,slope);
                        put(side,5,z,Blocks.SMOOTH_QUARTZ);
                    }
                    case HENGGUANG_TRAVELER -> {
                        put(side,5,z,Blocks.SMOOTH_QUARTZ_SLAB);
                        if (Math.abs(z)==2) put(side*2,5,z,Blocks.CHISELED_QUARTZ_BLOCK);
                    }
                    case XINYU_RESIDENT -> {
                        put(side*2,5,z,facing(Blocks.SMOOTH_QUARTZ_STAIRS,outward(side)));
                        put(side,5,z,Blocks.SMOOTH_QUARTZ_SLAB);
                    }
                }
            }
        }
    }

    private void counter(Block trim) {
        for (int x=-1;x<=1;x++) {
            put(x,0,2,x==0 ? Blocks.SMOOTH_STONE_SLAB : Blocks.SEA_LANTERN);
            put(x,3,2,trim);
        }
        // 小号毛球两侧降半格，露出中央翘毛
        put(0,5,3,Blocks.SMOOTH_QUARTZ);
        put(0,4,3,Blocks.SMOOTH_QUARTZ);
        put(0,3,3,Blocks.CALCITE);
        for (int side:new int[]{-1,1}) {
            put(side,5,3,Blocks.SMOOTH_QUARTZ_SLAB);
            put(side,4,3,Blocks.BLACK_CONCRETE);
            put(2*side,4,3,Blocks.SMOOTH_QUARTZ);
            put(side,3,3,Blocks.WHITE_TERRACOTTA);
        }
        blocks.put(pos(-2,2,3),Timber.STRIPE.block("wall_sign").defaultBlockState()
                .setValue(WallSignBlock.FACING,front).setValue(BlockStateProperties.WATERLOGGED,role.aquatic));
    }

    // 两侧长凳靠后墙的一端各留一个位置，柜台正面和行员身后的水道保持畅通
    private ArrayList<BlockPos> supplySlots() {
        var slots=new ArrayList<BlockPos>(2);
        slots.add(pos(-3,0,-2));
        slots.add(pos(3,0,-2));
        return slots;
    }

    private boolean build(WorldGenLevel level,ServerPlayer player) {
        if (!prepare(level,player)) return false;
        layout();
        // 汐海行员身宽 1.5，后退一格；地面行员紧靠半砖柜台，保持伸手可及。
        var feet=pos(0,0,role.aquatic ? 0 : 1);
        var npc=role.type.get().create(level.getLevel());
        if (npc==null) return false;
        npc.moveTo(feet.getX()+.5,feet.getY(),feet.getZ()+.5,front.toYRot(),0);
        npc.bindBankOutpost(feet);
        var slots=supplySlots();
        if (player!=null) {
            var world=player.serverLevel();
            var bounds=AABB.encapsulatingFullBlocks(center.offset(-3,-2,-3),center.offset(3,5,3));
            for (var e:world.getEntitiesOfClass(LivingEntity.class,bounds)) {
                if (e.getBoundingBox().intersects(npc.getBoundingBox())) return false;
                slots.removeIf(at->e.getBoundingBox().intersects(new AABB(at)));
                for (var entry:blocks.entrySet()) {
                    var at=entry.getKey();
                    if (e.getBoundingBox().intersects(new AABB(at)) && !entry.getValue().getCollisionShape(world,at).isEmpty())
                        return false;
                }
            }
        }
        if (!level.addFreshEntity(npc)) return false;
        var sign=pos(-2,2,3);
        var plaqueState=blocks.remove(sign);
        blocks.forEach((at,state)->level.setBlock(at,state,2));
        CityLoot.candidates(level,SUPPLIES,level.getSeed()^center.asLong(),slots);
        level.setBlock(sign,plaqueState,2);
        if (level.getBlockEntity(sign) instanceof SignBlockEntity plaque) {
            var text=plaque.getFrontText().setMessage(1,Component.literal(Bank.SIGN_ZH))
                    .setMessage(2,Component.literal(Bank.SIGN_EN)).setHasGlowingText(true);
            CityWorld.inscription(level,plaque,text);
            plaque.getPersistentData().putLong(MARK,center.asLong());
            if (player!=null) {
                plaque.setChanged();
                var state=level.getBlockState(sign);
                player.serverLevel().sendBlockUpdated(sign,state,state,2);
            }
        }
        return true;
    }

    // 从模板预计算所选材料对应的墙牌位置。普通地形立即返回，命中建筑材料也不遍历区块实体。
    private record Marker(BlockPos sign,BlockPos center) {}
    private static final class Scan {
        static final Map<Block,Set<Marker>> BY_BLOCK=new HashMap<>();
        static {
            for (String job:Bank.CLERKS) for (var face:Direction.Plane.HORIZONTAL) {
                var booth=new BankOutpost(BlockPos.ZERO,face,job);
                booth.layout();
                var sign=booth.pos(-2,2,3);
                booth.blocks.forEach((at,state)->BY_BLOCK.computeIfAbsent(state.getBlock(),block->new HashSet<>())
                        .add(new Marker(sign.subtract(at),BlockPos.ZERO.subtract(at))));
                for (var at:booth.supplySlots()) BY_BLOCK.computeIfAbsent(Blocks.CHEST,block->new HashSet<>())
                        .add(new Marker(sign.subtract(at),BlockPos.ZERO.subtract(at)));
            }
        }
    }

    static boolean scan(ServerLevel level,BlockPos hit) {
        var source=level.getChunkSource();
        var here=source.getChunkNow(hit.getX()>>4,hit.getZ()>>4);
        if (here==null) return false;
        var markers=Scan.BY_BLOCK.get(here.getBlockState(hit).getBlock());
        if (markers==null) return false;
        var wallSign=Timber.STRIPE.block("wall_sign");
        for (var marker:markers) {
            var p=hit.offset(marker.sign);
            int x=p.getX()>>4,z=p.getZ()>>4;
            var chunk=here.getPos().x==x && here.getPos().z==z ? here : source.getChunkNow(x,z);
            if (chunk!=null && chunk.getBlockState(p).is(wallSign) && chunk.getBlockEntity(p) instanceof SignBlockEntity plaque
                    && plaque.getPersistentData().contains(MARK)
                    && plaque.getPersistentData().getLong(MARK)==hit.offset(marker.center).asLong()) return true;
        }
        return false;
    }
}
