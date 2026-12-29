package cn.miststar;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import static cn.miststar.NpcRole.*;

public enum Settlement {
    BERTH(13,11,7,280,XIHAI_MECHANIC,XIHAI_CONVOY,"abyss"),
    WATCH(9,9,6,260,XIHAI_WANDERER,null,"abyss","rainbow_shelf"),
    MEMORIAL(11,11,7,340,XIHAI_ATTENDANT,null,"moonlight_forest"),
    ALTAR(13,13,8,320,QIYUE_PRIEST,null,"moonlight_forest"),
    CAMP(11,9,5,240,QIYUE_FORAGER,QIYUE_SCOUT,"prairie","moonlight_forest"),
    OUTPOST(9,9,7,260,QIYUE_SENTINEL,null,"snow_grove","northern_plains"),
    LOFT(11,9,6,220,XINYU_RESIDENT,XINYU_RESIDENT,"xiankong_mountain"),
    DOCK(12,9,5,240,XINYU_VOYAGER,null,"star_isles"),
    TEA(11,10,6,300,XINYU_HOST,null,"prairie","moonlight_forest"),
    LAB(11,9,6,260,XINYU_FIELD,QIYUE_APPRENTICE,"river"),
    CLINIC(13,11,6,280,HENGGUANG_PHYSICIAN,HENGGUANG_CHILD,"gulong_rainforest"),
    FERRY(9,9,5,240,HENGGUANG_GUIDE,null,"gulong_rainforest","river"),
    DYE(11,11,6,260,HENGGUANG_TRAVELER,HENGGUANG_CHILD,"indigo_glade");

    public final String id = name().toLowerCase(Locale.ROOT);
    public final int width, depth, height, spacing;
    final NpcRole primary, partner;
    private final Set<String> biomes;
    static final List<Settlement> ALL = List.of(values());
    private static final Set<String> HABITATS = new HashSet<>();
    static {
        for (var site : ALL) HABITATS.addAll(site.biomes);
    }

    Settlement(int width,int depth,int height,int spacing,NpcRole primary,NpcRole partner,String... biomes) {
        this.width = width;
        this.depth = depth;
        this.height = height;
        this.spacing = spacing;
        this.primary = primary;
        this.partner = partner;
        this.biomes = Set.of(biomes);
    }

    public boolean accepts(String path) { return biomes.contains(path); }
    static boolean allowed(String path) { return HABITATS.contains(path); }

    // 世界生成线程仅写入区块实体，主线程在居民首次加载时登记永久地标
    static void register() {
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent event) -> {
            if (event.getEntity() instanceof LanxingNpc npc && npc.homePos()!=null
                    && event.getLevel() instanceof ServerLevel level) {
                var data = Anchors.get(level);
                var positions = npc.settlement()==null ? data.homes : data.sites.get(npc.settlement());
                if (positions.add(npc.homePos())) data.setDirty();
            }
        });
    }

    private static final class Anchors extends SavedData {
        final Map<Settlement,Set<BlockPos>> sites = new EnumMap<>(Settlement.class);
        final Set<BlockPos> homes = new HashSet<>();
        Anchors() {
            for (var site : values()) sites.put(site,new HashSet<>());
        }
        static Anchors get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Anchors::new,(tag,lookup)->{
                var data = new Anchors();
                for (long pos : tag.getLongArray("homes")) data.homes.add(BlockPos.of(pos));
                for (var site : values())
                    for (long pos : tag.getLongArray(site.id)) data.sites.get(site).add(BlockPos.of(pos));
                return data;
            },null),"miststar_settlements");
        }
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
            sites.forEach((site,positions)->tag.putLongArray(site.id,positions.stream().mapToLong(BlockPos::asLong).toArray()));
            tag.putLongArray("homes",homes.stream().mapToLong(BlockPos::asLong).toArray());
            return tag;
        }
    }

    static BlockPos nearest(ServerLevel level, BlockPos origin) {
        var data=Anchors.get(level);
        return java.util.stream.Stream.concat(data.homes.stream(),data.sites.values().stream().flatMap(Set::stream))
                .min(Comparator.comparingDouble(origin::distSqr)).orElse(null);
    }

    public static boolean nearby(ServerLevel level,BlockPos pos,Settlement site,int radius) {
        for (var home : Anchors.get(level).sites.get(site)) {
            double dx = home.getX()-pos.getX(), dz = home.getZ()-pos.getZ();
            if (dx*dx+dz*dz<=radius*radius) return true;
        }
        return false;
    }

    boolean place(WorldGenLevel level,BlockPos feet,RandomSource random) {
        return place(level,feet,random,Rotation.NONE);
    }

    boolean place(WorldGenLevel level,BlockPos feet,RandomSource random,Rotation rotation) {
        var key = Grove.biomeAt(level,feet).unwrapKey().orElseThrow().location();
        if (!key.getNamespace().equals("miststar") || !accepts(key.getPath())) return false;
        return construct(level,feet,random,false,rotation);
    }

    boolean admin(ServerLevel level,BlockPos feet) {
        return construct(level,feet,level.random,true,Rotation.NONE);
    }

    private boolean construct(WorldGenLevel level,BlockPos feet,RandomSource random,boolean admin,Rotation rotation) {
        if (feet.getY()+height>=level.getMaxBuildHeight() || feet.getY()-2<level.getMinBuildHeight()) return false;
        var floor = BlockPos.betweenClosed(feet.offset(new BlockPos(-width/2,-1,-depth/2).rotate(rotation)),
                feet.offset(new BlockPos((width-1)/2,-1,(depth-1)/2).rotate(rotation)));
        var roots = new ArrayList<BlockPos>();
        // 先检查全部柱面与承托，避免在禁区边缘或深洞上方留下半座建筑
        for (var p : floor) {
            if (admin && (!level.hasChunkAt(p) || !level.getWorldBorder().isWithinBounds(p))) return false;
            if (primary.aquatic && !level.isWaterAt(p.above(height))) return false;
            var base = p.below();
            while (true) {
                var state = level.getBlockState(base);
                if (state.isSolidRender(level,base) && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)) break;
                if (base.getY()<=level.getMinBuildHeight() || state.hasBlockEntity()) return false;
                base = base.below();
            }
            // 地板在脚下，屋脊与清空范围均以脚部高度为起点
            for (var q = base.above(); q.getY()<feet.getY()+height; q=q.above()) {
                var key = level.getBiome(q).unwrapKey().orElseThrow().location();
                // 羽毛允许跨群系展示样板，但仍避开四座城市。
                if (admin ? key.getNamespace().equals("miststar") && CityGrid.Kind.byId(key.getPath())!=null
                        : !allowed(key.getPath())) return false;
                // 码头整地可能只切掉一侧藤根，发现任何一节都换落点
                var previous=level.getBlockState(q);
                if (previous.hasBlockEntity() || previous.is(JawreedArch.BLOCK.get())) return false;
            }
            roots.add(base);
        }
        var fill = (primary.aquatic ? Blocks.WATER : Blocks.AIR).defaultBlockState();
        for (var base : roots) {
            var q = base.above();
            while (q.getY()<feet.getY()-1) {
                level.setBlock(q,Blocks.STONE_BRICKS.defaultBlockState(),2);
                q = q.above();
            }
            for (;q.getY()<feet.getY()+height;q=q.above()) level.setBlock(q,fill,2);
        }
        BlockPos station = SettlementBuildings.build(level,feet,this,random,rotation);
        if (!admin) {
            SettlementBuildings.frontSteps(level,feet,this,rotation);
            CityDiscoveries.mark(level,feet,null,this);
        }
        int chance = switch (this) {
            case CLINIC -> 25;
            case DYE -> 35;
            case LOFT -> 50;
            default -> 100;
        };
        return spawn(level,feet,primary,partner!=null && random.nextInt(100)<chance ? partner : null,this,station,rotation);
    }

    static boolean adminNpc(ServerLevel level,BlockPos feet,NpcRole role,boolean paired) {
        if (role.young()) return spawn(level,feet,role.guardian(),role,null,null,Rotation.NONE);
        if (paired) {
            for (var site : values()) {
                if (site.primary==role || site.partner==role) return spawn(level,feet,role,
                        site.primary==role ? site.partner : site.primary,null,null,Rotation.NONE);
            }
        }
        return spawn(level,feet,role,null,null,null,Rotation.NONE);
    }

    private static boolean spawn(WorldGenLevel level,BlockPos feet,NpcRole first,NpcRole second,Settlement site,
                                 BlockPos station,Rotation rotation) {
        var group = new ArrayList<LanxingNpc>();
        var across = rotation.rotate(Direction.EAST);
        var front = rotation.rotate(Direction.SOUTH);
        for (int i=0;i<(second==null ? 1 : 2);i++) {
            var role = i==0 ? first : second;
            var npc = role.type.get().create(level.getLevel());
            double x = second==null ? 0 : (i==0 ? -1.25 : 1.25);
            double z = i==1 ? .375 : 0;
            npc.moveTo(feet.getX()+.5+x*across.getStepX()+z*front.getStepX(),feet.getY(),
                    feet.getZ()+.5+x*across.getStepZ()+z*front.getStepZ(),front.toYRot(),0);
            if (site!=null) npc.bindHome(site,feet.immutable(),station.immutable());
            else {
                var server = level.getLevel();
                if (!server.noCollision(npc)) return false;
                var box = npc.getBoundingBox().deflate(.001);
                for (var p : BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                        BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
                    if (role.aquatic ? !server.isWaterAt(p) : !server.getFluidState(p).isEmpty()) return false;
                    if (!role.aquatic && p.getY()==feet.getY() && !server.getBlockState(p.below()).entityCanStandOn(server,p.below(),npc)) return false;
                }
            }
            npc.setPersistenceRequired();
            group.add(npc);
        }
        if (second!=null) group.getFirst().pairWith(group.getLast());
        for (var npc : group) {
            if (!level.addFreshEntity(npc)) {
                group.getFirst().discard();
                return false;
            }
        }
        return true;
    }
}
