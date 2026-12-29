package cn.miststar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Underdeep extends Structure {
    static final List<String> IDS=List.of("salt_crescent","glare_cut","lignite_line","flooded_gallery",
            "refraction_shaft","transfer_shaft","timber_maze","echo_basin","basalt_flue","tide_lock",
            "fault_stairs","rope_yard","sluice_hall","compass_pit","helix_hoist");
    private static final MapCodec<Underdeep> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
            settingsCodec(i), Codec.STRING.fieldOf("site").forGetter(s->s.id),
            ResourceLocation.CODEC.listOf().fieldOf("columns").forGetter(s->s.columns),
            Codec.intRange(-48,48).fieldOf("bottom").forGetter(s->s.bottom),
            Codec.intRange(-48,48).fieldOf("top").forGetter(s->s.top)).apply(i,Underdeep::new));
    private static final StructureType<Underdeep> TYPE=()->CODEC;
    static final StructurePieceType.ContextlessType PIECE=UnderdeepPiece::new;
    final String id;
    final List<ResourceLocation> columns;
    private final int bottom,top;

    static void register(IEventBus bus) {
        var types=DeferredRegister.create(Registries.STRUCTURE_TYPE,"miststar");
        var pieces=DeferredRegister.create(Registries.STRUCTURE_PIECE,"miststar");
        types.register("underdeep",()->TYPE);
        pieces.register("underdeep",()->PIECE);
        types.register(bus);
        pieces.register(bus);
        UnderdeepEncounters.register();
        UnderdeepJournal.register();
    }

    private Underdeep(StructureSettings settings,String id,List<ResourceLocation> columns,int bottom,int top) {
        super(settings);
        this.id=id;
        this.columns=List.copyOf(columns);
        this.bottom=bottom;
        this.top=top;
    }

    @Override public StructureType<?> type() { return TYPE; }

    private static ResourceLocation biome(GenerationContext ctx,int x,int y,int z) {
        return ctx.biomeSource().getNoiseBiome(x>>2,y>>2,z>>2,ctx.randomState().sampler()).unwrapKey().orElseThrow().location();
    }

    static ResourceLocation district(GenerationContext ctx,int x,int z) {
        var city=CityGrid.lookup(ctx.randomState()).cell(CityGrid.index(x),CityGrid.index(z));
        if (city!=null) {
            int edge=city.edge(x,z);
            // 长城本身贯穿深层，旧矿只能分布在外围岩带
            if (city.kind()==CityGrid.Kind.WALL && edge<=192 || edge<=0 && CityFringe.urban(city,x,z))
                return Cocoon.id(city.kind().id);
        }
        // 一列只抽一个来源，云穹的挑战落在其下的岩层，绝不向天空或山顶写方块
        long draw=RandomSupport.mixStafford13(ctx.seed()^ChunkPos.asLong(x>>4,z>>4))&7;
        if (draw==0 && biome(ctx,x,-32,z).equals(Cocoon.id("deep_caverns"))) return Cocoon.id("deep_caverns");
        if (draw==1 && biome(ctx,x,316,z).equals(Cocoon.id("cloud_vault"))) return Cocoon.id("cloud_vault");
        return biome(ctx,x,192,z);
    }

    private static NoiseColumn column(GenerationContext ctx,Map<Long,NoiseColumn> terrain,int x,int z) {
        return terrain.computeIfAbsent(ChunkPos.asLong(x,z),
                key->ctx.chunkGenerator().getBaseColumn(x,z,ctx.heightAccessor(),ctx.randomState()));
    }

    // 同种和异种遗址都按种子与起点竞争，起点自身不参与避让
    static boolean precedes(long seed,ChunkPos a,String first,ChunkPos b,String second) {
        long left=RandomSupport.mixStafford13(seed^a.toLong()^RandomSupport.mixStafford13(first.hashCode()));
        long right=RandomSupport.mixStafford13(seed^b.toLong()^RandomSupport.mixStafford13(second.hashCode()));
        return left<right || left==right && first.compareTo(second)<0;
    }

    private static final int[] EXITS={3,9,16,UnderdeepPlan.MAX_EXIT};
    private static final Map<UnderdeepPlan,BoundingBox[][]> CLEARANCE=new ConcurrentHashMap<>();

    private static BoundingBox[][] clearance(UnderdeepPlan plan) {
        var result=new BoundingBox[EXITS.length][4];
        for (int i=0;i<EXITS.length;i++) for (var turn:Rotation.values())
            result[i][turn.ordinal()]=plan.box(BlockPos.ZERO,turn,EXITS[i]).inflatedBy(16,0,16);
        return result;
    }

    // 短接洞优先，同样长度再按种子排序。长巷包含所有更短的入口范围，四种朝向都要留岩层
    record Neighbor(int x,int z,BoundingBox[][] bounds,boolean ahead) {
        Neighbor(int x,int z,UnderdeepPlan plan,boolean ahead) {
            this(x,z,CLEARANCE.computeIfAbsent(plan,Underdeep::clearance),ahead);
        }

        boolean blocks(BoundingBox box,int index) {
            int stage=ahead?index:index-1;
            if (stage<0) return false;
            for (var other:bounds[stage])
                if (box.intersects(x+other.minX(),z+other.minZ(),x+other.maxX(),z+other.maxZ())) return true;
            return false;
        }
    }

    private List<Neighbor> neighbors(GenerationContext ctx,int x0,int z0,int radius) {
        var result=new ArrayList<Neighbor>();
        var zones=new HashMap<Long,ResourceLocation>();
        var sets=ctx.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        var structures=ctx.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (String other:IDS) {
            var key=Cocoon.id(other);
            var set=sets.get(key);
            if (set==null || !(set.placement() instanceof RandomSpreadStructurePlacement grid)
                    || !(structures.get(key) instanceof Underdeep site)) continue;
            var plan=UnderdeepPlan.of(other);
            int margin=plan.reach()+16+radius;
            int step=grid.spacing();
            for (int i=Math.floorDiv((x0-margin)>>4,step);i<=Math.floorDiv((x0+margin)>>4,step);i++)
                for (int j=Math.floorDiv((z0-margin)>>4,step);j<=Math.floorDiv((z0+margin)>>4,step);j++) {
                    var pos=grid.getPotentialStructureChunk(ctx.seed(),i*step,j*step);
                    int x=pos.getMiddleBlockX(),z=pos.getMiddleBlockZ();
                    if (Math.abs(x-x0)>margin || Math.abs(z-z0)>margin || other.equals(id) && pos.equals(ctx.chunkPos())
                            || !grid.applyAdditionalChunkRestrictions(pos.x,pos.z,ctx.seed())
                            || !site.columns.contains(zones.computeIfAbsent(pos.toLong(),k->district(ctx,x,z)))) continue;
                    result.add(new Neighbor(x,z,plan,precedes(ctx.seed(),pos,other,ctx.chunkPos(),id)));
                }
        }
        return result;
    }

    private static boolean conflict(List<Neighbor> neighbors,BoundingBox box,int index) {
        for (var other:neighbors) if (other.blocks(box,index)) return true;
        return false;
    }

    private static boolean reservoir(GenerationContext ctx,BoundingBox box,UnderdeepPlan plan,BlockPos center,
                                     Rotation facing,int distance) {
        var limit=box.inflatedBy(24,7,24);
        var inverse=Rotation.values()[(-facing.ordinal())&3];
        for (int i=Math.floorDiv((box.minX()-24)>>4,12);i<=Math.floorDiv((box.maxX()+24)>>4,12);i++)
            for (int j=Math.floorDiv((box.minZ()-24)>>4,12);j<=Math.floorDiv((box.maxZ()+24)>>4,12);j++) {
                var p=PetroleumFeature.oilCenter(ctx.seed(),new ChunkPos(i*12,j*12));
                if (limit.isInside(p) && plan.nearOil(p.subtract(center).rotate(inverse),distance)) return true;
            }
        return false;
    }

    static boolean clearOfCity(CityGrid.City city,BoundingBox box) {
        int r=city.kind().radius+16;
        if (!box.intersects(city.x()-r,city.z()-r,city.x()+r-1,city.z()+r-1)) return true;
        // 海底城连同港区、树根均留出保护层，长城还需保护从地下通往地面的竖井
        return switch (city.kind()) {
            case SEA -> box.maxY()<=-14;
            case TREE,PORT -> box.maxY()<=28;
            case WALL -> false;
        };
    }

    private static boolean reserved(GenerationContext ctx,BoundingBox box) {
        var cities=CityGrid.lookup(ctx.randomState());
        for (int i=CityGrid.index(box.minX());i<=CityGrid.index(box.maxX());i++)
            for (int j=CityGrid.index(box.minZ());j<=CityGrid.index(box.maxZ());j++) {
                var city=cities.cell(i,j);
                if (city!=null && !clearOfCity(city,box)) return true;
            }
        return false;
    }

    private static boolean roof(NoiseColumn column,int y) {
        return column.getBlock(y+4).getFluidState().isEmpty()
                && (column.getBlock(y+4).isSolid() || column.getBlock(y+9).isSolid());
    }

    private static boolean covered(GenerationContext ctx,Map<Long,NoiseColumn> terrain,BoundingBox box) {
        var middle=box.getCenter();
        if (!roof(column(ctx,terrain,middle.getX(),middle.getZ()),box.maxY())) return false;
        for (int x:new int[]{box.minX(),box.maxX()}) for (int z:new int[]{box.minZ(),box.maxZ()})
            if (!roof(column(ctx,terrain,x,z),box.maxY())) return false;
        return true;
    }

    // 起点已按正式分区选中天荒古地，还要用种子对应的实际三维群系核准岩室所在列。
    private static boolean barrensPocket(GenerationContext ctx,String id,BlockPos center,Rotation facing) {
        var slot=UnderdeepPiece.barrensGuard(id);
        if (slot==null) return false;
        var feet=center.offset(slot.pos().rotate(facing));
        var manager=new BiomeManager((x,y,z)->ctx.biomeSource().getNoiseBiome(x,y,z,ctx.randomState().sampler()),
                BiomeManager.obfuscateSeed(ctx.seed()));
        return manager.getBiome(feet).is(GlowEyeVulture.CAVE)
                && manager.getBiome(feet.atY(192)).is(Cocoon.id("tianhuang_barrens"));
    }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        if (!(ctx.chunkGenerator() instanceof NoiseBasedChunkGenerator noise)
                || !noise.generatorSettings().is(Cocoon.id("mist_star"))) return Optional.empty();
        int x=ctx.chunkPos().getMiddleBlockX(),z=ctx.chunkPos().getMiddleBlockZ();
        var district=district(ctx,x,z);
        if (!columns.contains(district)) return Optional.empty();
        boolean deep=district.equals(Cocoon.id("deep_caverns"));
        var plan=UnderdeepPlan.of(id);
        // 预选只查一次相邻网格，四个朝向和接洞长度共用这批边界
        var neighbors=neighbors(ctx,x,z,plan.reach());
        var origin=new BlockPos(x,0,z);
        var terrain=new HashMap<Long,NoiseColumn>();
        int turn=ctx.random().nextInt(4);
        // 用既有洞道的实心底与上方空气确定入口层，短掘进段把模板口接至天然洞
        int blocked=0;
        for (int i=0;i<EXITS.length;i++) for (int n=0;n<4;n++) {
            if ((blocked & 1<<n)!=0) continue;
            int distance=EXITS[i];
            Rotation facing=Rotation.values()[(turn+n)&3];
            if (conflict(neighbors,plan.box(origin,facing,distance),i)) {
                blocked|=1<<n;
                continue;
            }
            var mouth=plan.entrance.west(distance).rotate(facing).offset(x,0,z);
            int a=mouth.getX(),b=mouth.getZ();
            var cave=column(ctx,terrain,a,b);
            for (int y=top;y>=bottom;y--) {
                if (!cave.getBlock(y).isSolid() || !cave.getBlock(y+1).isAir() || !cave.getBlock(y+2).isAir()
                        || !cave.getBlock(y+3).isAir()) continue;
                var outside=mouth.relative(facing.rotate(Direction.WEST),2);
                var next=column(ctx,terrain,outside.getX(),outside.getZ());
                if (!next.getBlock(y+2).isAir() || !next.getBlock(y+3).isAir()) continue;
                // 柱面只决定候选种类，归入幽窟的遗址起点与天然接洞层都要落在真实幽窟
                if (deep && (!biome(ctx,x,y,z).equals(district) || !biome(ctx,a,y+1,b).equals(district))) continue;
                var center=new BlockPos(x,y,z);
                var box=plan.box(center,facing,distance);
                if (box.minY()<ctx.heightAccessor().getMinBuildHeight()+6 || reserved(ctx,box)
                        || reservoir(ctx,box,plan,center,facing,distance) || !roof(cave,box.maxY())) continue;
                if (!covered(ctx,terrain,box)) continue;
                boolean barrens=district.equals(Cocoon.id("tianhuang_barrens")) && barrensPocket(ctx,id,center,facing);
                var piece=new UnderdeepPiece(id,center,facing,distance,box,barrens);
                return Optional.of(new GenerationStub(center,builder->builder.addPiece(piece)));
            }
        }
        return Optional.empty();
    }

    record Spawn(BlockPos pos,String species,BlockPos key) {
        Spawn(BlockPos pos,String species) { this(pos,species,pos); }
    }

    // 只查已加载的结构起点，不借图鉴或伏击加载边界外的区块
    static UnderdeepPiece at(ServerLevel level,BlockPos pos) {
        if (!Starplate.onStar(level)) return null;
        var source=level.getChunkSource();
        var chunk=source.getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (chunk==null) return null;
        for (var entry:chunk.getAllReferences().entrySet()) {
            if (!(entry.getKey() instanceof Underdeep)) continue;
            for (long key:entry.getValue()) {
                var home=source.getChunkNow(ChunkPos.getX(key),ChunkPos.getZ(key));
                if (home==null) continue;
                var start=home.getStartForStructure(entry.getKey());
                if (start!=null) for (var p:start.getPieces())
                    if (p instanceof UnderdeepPiece piece && piece.getBoundingBox().isInside(pos)) return piece;
            }
        }
        return null;
    }

    static String site(ServerLevel level,BlockPos pos) {
        var piece=at(level,pos);
        return piece!=null && piece.contains(pos)?piece.id:"";
    }

    static String chestSite(ServerLevel level,BlockPos pos) {
        var piece=at(level,pos);
        if (piece!=null) for (var chest:piece.plan().chests)
            if (piece.absolute(chest.pos()).equals(pos)) return piece.id;
        return "";
    }

    static List<Spawn> nearby(ServerLevel level,BlockPos pos) {
        if (!Starplate.onStar(level)) return List.of();
        var out=new ArrayList<Spawn>();
        var source=level.getChunkSource();
        int cx=pos.getX()>>4,cz=pos.getZ()>>4;
        for (int i=cx-9;i<=cx+9;i++) for (int j=cz-9;j<=cz+9;j++) {
            var chunk=source.getChunkNow(i,j);
            if (chunk==null) continue;
            for (var start:chunk.getAllStarts().values()) {
                if (!(start.getStructure() instanceof Underdeep)) continue;
                for (var p:start.getPieces()) if (p instanceof UnderdeepPiece piece) {
                    for (var mob:piece.guards()) {
                        var point=piece.absolute(mob.pos());
                        if (point.distSqr(pos)>6400 || !level.hasChunkAt(point)) continue;
                        if (piece.barrensGuard(mob)) {
                            if (!level.hasChunksAt(point.offset(-4,0,-4),point.offset(4,0,4))) continue;
                            // 岩室若被照亮或改建，退回原先的丝足判定，仍共用地面的单次结清记录。
                            if (!level.getBiome(point).is(GlowEyeVulture.CAVE)
                                    || !level.getBiome(point.atY(192)).is(Cocoon.id("tianhuang_barrens"))
                                    || !UnderdeepEncounters.room(level,point,Darkeye.ID)) {
                                out.add(new Spawn(point.above(2),Silkfoot.ID,point));
                                continue;
                            }
                        }
                        out.add(new Spawn(point,mob.species()));
                    }
                    for (var mob:piece.plan().regional) {
                        var point=piece.absolute(mob.pos());
                        if (point.distSqr(pos)<=6400 && UnderdeepEncounters.regional(level,point,mob.species()))
                            out.add(new Spawn(point,mob.species()));
                    }
                }
            }
        }
        return out;
    }
}

