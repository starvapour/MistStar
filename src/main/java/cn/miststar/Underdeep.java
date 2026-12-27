package cn.miststar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

final class Underdeep extends Structure {
    static final List<String> IDS=List.of("salt_crescent","glare_cut","lignite_line","flooded_gallery",
            "refraction_shaft","transfer_shaft");
    private static final MapCodec<Underdeep> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
            settingsCodec(i), Codec.STRING.fieldOf("site").forGetter(s->s.id),
            ResourceLocation.CODEC.fieldOf("surface").forGetter(s->s.surface),
            Codec.intRange(-48,48).fieldOf("bottom").forGetter(s->s.bottom),
            Codec.intRange(-48,48).fieldOf("top").forGetter(s->s.top)).apply(i,Underdeep::new));
    private static final StructureType<Underdeep> TYPE=()->CODEC;
    static final StructurePieceType.ContextlessType PIECE=UnderdeepPiece::new;
    final String id;
    private final ResourceLocation surface;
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

    private Underdeep(StructureSettings settings,String id,ResourceLocation surface,int bottom,int top) {
        super(settings);
        this.id=id;
        this.surface=surface;
        this.bottom=bottom;
        this.top=top;
    }

    @Override public StructureType<?> type() { return TYPE; }

    private boolean habitat(GenerationContext ctx,int x,int z) {
        int y=id.equals("flooded_gallery")?ctx.chunkGenerator().getSeaLevel():192;
        return ctx.biomeSource().getNoiseBiome(x>>2,y>>2,z>>2,ctx.randomState().sampler()).is(surface);
    }

    private static NoiseColumn column(GenerationContext ctx,int x,int z) {
        return ctx.chunkGenerator().getBaseColumn(x,z,ctx.heightAccessor(),ctx.randomState());
    }

    // 同类靠随机网格的最小间距分开，不同类在群系边缘按固定顺序让出空间，绝不读取邻区块
    private boolean conflict(GenerationContext ctx,BoundingBox box) {
        var sets=ctx.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        var structures=ctx.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (String other:IDS) {
            if (other.equals(id)) break;
            var key=Cocoon.id(other);
            var set=sets.get(key);
            if (set==null || !(set.placement() instanceof RandomSpreadStructurePlacement grid)
                    || !(structures.get(key) instanceof Underdeep site)) continue;
            var bounds=UnderdeepPlan.of(other).bounds;
            int margin=48+Math.max(bounds.getXSpan(),bounds.getZSpan())/2+32;
            int step=grid.spacing();
            for (int i=Math.floorDiv((box.minX()-margin)>>4,step);i<=Math.floorDiv((box.maxX()+margin)>>4,step);i++)
                for (int j=Math.floorDiv((box.minZ()-margin)>>4,step);j<=Math.floorDiv((box.maxZ()+margin)>>4,step);j++) {
                    var pos=grid.getPotentialStructureChunk(ctx.seed(),i*step,j*step);
                    int x=pos.getMiddleBlockX(),z=pos.getMiddleBlockZ();
                    if (box.intersects(x-margin,z-margin,x+margin,z+margin) && site.habitat(ctx,x,z)) return true;
                }
        }
        return false;
    }

    private static boolean reservoir(GenerationContext ctx,BoundingBox box) {
        for (int i=Math.floorDiv((box.minX()-24)>>4,12);i<=Math.floorDiv((box.maxX()+24)>>4,12);i++)
            for (int j=Math.floorDiv((box.minZ()-24)>>4,12);j<=Math.floorDiv((box.maxZ()+24)>>4,12);j++) {
                var p=PetroleumFeature.oilCenter(ctx.seed(),new ChunkPos(i*12,j*12));
                if (box.inflatedBy(24,5,24).isInside(p)) return true;
            }
        return false;
    }

    private boolean covered(GenerationContext ctx,BoundingBox box) {
        var cities=CityGrid.lookup(ctx.randomState());
        for (int x:new int[]{box.minX(),box.maxX()}) for (int z:new int[]{box.minZ(),box.maxZ()}) {
            if (cities.at(x,z)!=null) return false;
            var roof=column(ctx,x,z);
            if (roof.getBlock(box.maxY()+4).isAir() && roof.getBlock(box.maxY()+9).isAir()) return false;
            if (!roof.getBlock(box.maxY()+4).getFluidState().isEmpty()) return false;
        }
        return true;
    }

    @Override protected Optional<GenerationStub> findGenerationPoint(GenerationContext ctx) {
        if (!(ctx.chunkGenerator() instanceof NoiseBasedChunkGenerator noise)
                || !noise.generatorSettings().is(Cocoon.id("mist_star"))) return Optional.empty();
        int x=ctx.chunkPos().getMiddleBlockX(),z=ctx.chunkPos().getMiddleBlockZ();
        if (!habitat(ctx,x,z) || CityGrid.lookup(ctx.randomState()).at(x,z)!=null) return Optional.empty();
        var plan=UnderdeepPlan.of(id);
        int turn=ctx.random().nextInt(4);
        // 用既有洞道的实心底与上方空气确定入口层。短掘进段把模板口接至天然洞，不向地表开井
        for (int distance:new int[]{3,9,16,24}) for (int n=0;n<4;n++) {
            Rotation facing=Rotation.values()[(turn+n)&3];
            var mouth=plan.entrance.west(distance).rotate(facing).offset(x,0,z);
            int a=mouth.getX(),b=mouth.getZ();
            if (CityGrid.lookup(ctx.randomState()).at(a,b)!=null) continue;
            var cave=column(ctx,a,b);
            for (int y=top;y>=bottom;y--) {
                if (!cave.getBlock(y).isSolid() || !cave.getBlock(y+1).isAir() || !cave.getBlock(y+2).isAir()
                        || !cave.getBlock(y+3).isAir()) continue;
                var outside=mouth.relative(facing.rotate(Direction.WEST),2);
                var next=column(ctx,outside.getX(),outside.getZ());
                if (!next.getBlock(y+2).isAir() || !next.getBlock(y+3).isAir()) continue;
                var center=new BlockPos(x,y,z);
                var box=plan.box(center,facing,distance);
                if (box.minY()<ctx.heightAccessor().getMinBuildHeight()+6 || reservoir(ctx,box)
                        || conflict(ctx,box) || !covered(ctx,box)) continue;
                var piece=new UnderdeepPiece(id,center,facing,distance,box);
                return Optional.of(new GenerationStub(center,builder->builder.addPiece(piece)));
            }
        }
        return Optional.empty();
    }

    record Spawn(BlockPos pos,String species) {}

    // 只查已加载的结构起点，不借图鉴或伏击加载边界外的区块
    private static UnderdeepPiece at(ServerLevel level,BlockPos pos) {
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
                for (var p:start.getPieces()) if (p instanceof UnderdeepPiece piece)
                    for (var mob:piece.plan().mobs) {
                        var point=piece.absolute(mob.pos());
                        if (point.distSqr(pos)<=6400 && level.hasChunkAt(point)) out.add(new Spawn(point,mob.species()));
                    }
            }
        }
        return out;
    }
}

