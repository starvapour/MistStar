package cn.miststar;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.util.Mth;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid="miststar")
final class BiomeCompass extends BlockItem {
    static final List<String> BIOMES=List.of("polar_ice","tianzhu_mountain","snow_grove","northern_plains","prairie","moonlight_forest",
            "indigo_glade","gulong_rainforest","tianming_valley","qiumo_desert","tianhuang_barrens","xundi_rift","dragon_volcano","nuclear_wasteland",
            "star_isles","xiankong_mountain","rainbow_shelf","abyss","polar_sea","wailing_gorge","river","deep_caverns","cloud_vault",
            "sacred_city","qiyue_ancestral_land","underground_great_wall","xun_city");
    private static final Map<ItemStack,Search> searches=new WeakHashMap<>();

    // 搜索结果持有世界，不能只等物品弱键回收。卸载时保留罗盘上记录的目标和坐标。
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) searches.values().removeIf(search->search.level==level);
    }

    BiomeCompass() { super(Miststar.DIAL.get(),new Properties().stacksTo(1)); }

    @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
        return context.isSecondaryUseActive()?super.useOn(context):InteractionResult.PASS;
    }

    static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
    }
    static boolean active(Level world) { return world.dimension()==Transit.STAR || Transit.home(world); }

    @Override public InteractionResultHolder<ItemStack> use(Level world,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (player instanceof ServerPlayer server) Survey.openCompass(server,hand,options(server.serverLevel()));
        return InteractionResultHolder.sidedSuccess(stack,world.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        var tag=data(stack);
        if (tag.contains("biome")) lines.add(name(tag.getString("biome")));
        lines.add(Component.translatable("compass.miststar.hint"));
        lines.add(Component.translatable("compass.miststar.place"));
        lines.add(Component.translatable("tooltip.miststar.admin_feather"));
    }

    // 岚星沿用原有的地理顺序，其他群系保留命名空间
    static List<String> options(ServerLevel level) {
        var result=new ArrayList<String>();
        for (var biome:level.getChunkSource().getGenerator().getBiomeSource().possibleBiomes()) {
            biome.unwrapKey().ifPresent(key->{
                var id=key.location();
                result.add(id.getNamespace().equals("miststar")?id.getPath():id.toString());
            });
        }
        result.sort(Comparator.<String>comparingInt(key->BIOMES.contains(key)?BIOMES.indexOf(key):BIOMES.size())
                .thenComparing(Comparator.naturalOrder()));
        return result;
    }

    static ResourceLocation location(String id) {
        return id.indexOf(':')<0?ResourceLocation.fromNamespaceAndPath("miststar",id):ResourceLocation.parse(id);
    }

    static net.minecraft.network.chat.MutableComponent name(String id) {
        var key=location(id);
        return Component.translatableWithFallback(key.toLanguageKey("biome"),key.toString());
    }

    static final int CLEAR=-1;
    static void choose(ServerPlayer player,InteractionHand hand,int index) {
        var stack=player.getItemInHand(hand);
        if (!stack.is(Miststar.COMPASS.get())) return;
        var level=player.serverLevel();
        var options=options(level);
        if (index<CLEAR || index>=options.size()) return;
        clear(stack);
        if (index==CLEAR) {
            player.displayClientMessage(Component.translatable("compass.miststar.cleared"),true);
            return;
        }
        var tag=data(stack);
        tag.putString("biome",options.get(index));
        tag.putString("dimension",level.dimension().location().toString());
        stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
    }

    private static void clear(ItemStack stack) {
        searches.remove(stack);
        var tag=data(stack);
        for (String key:List.of("biome","dimension","status","point")) tag.remove(key);
        if (tag.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
    }

    static void changedWorld(ServerPlayer player) {
        var inventory=player.getInventory();
        for (int i=0;i<inventory.getContainerSize();i++) {
            var item=inventory.getItem(i);
            if (item.is(Miststar.COMPASS.get())) clear(item);
        }
        var cursor=player.containerMenu.getCarried();
        if (cursor.is(Miststar.COMPASS.get())) clear(cursor);
    }

    static boolean local(Level level,CompoundTag tag) {
        var id=level.dimension().location();
        String dimension=tag.getString("dimension");
        int n=id.getNamespace().length();
        return dimension.length()==n+1+id.getPath().length() && dimension.charAt(n)==':'
                && dimension.startsWith(id.getNamespace()) && dimension.endsWith(id.getPath());
    }

    static double bearing(double dx,double dz,float yaw) {
        return Math.atan2(-dx,dz)/(2*Math.PI)-yaw/360.;
    }

    // 手持以视线为正上方，平放以北为正上方，挂墙保留手持画面方向
    static int dialFrame(ItemStack stack,Level level,Entity holder,boolean floor) {
        var tag=data(stack);
        if (!local(level,tag)) return CompassDial.IDLE;
        if (tag.getString("status").equals("inside")) return CompassDial.SPIN;
        if (!tag.getString("status").equals("found") || holder==null) return CompassDial.IDLE;
        var pos=BlockPos.of(tag.getLong("point"));
        double angle=bearing(pos.getX()+.5-holder.getX(),pos.getZ()+.5-holder.getZ(),floor?0:holder.getYRot());
        return Math.floorMod(Math.round(angle*32)+(floor?16:0),32);
    }

    static final class Search {
        final BlockPos origin;
        final ServerLevel level;
        final String target;
        final ResourceLocation id;
        int radius=0,index=0;
        BlockPos best;
        boolean done,travelling;

        Search(ServerLevel level,BlockPos origin,String target) {
            this.level=level;
            this.origin=origin;
            this.target=target;
            this.id=location(target);
        }

        // 直接取气候采样器，不访问远方区块。近处密查，远处分圈加大采样间隔
        void step() {
            if (done) return;
            var source=level.getChunkSource();
            var biomes=source.getGenerator().getBiomeSource();
            var sampler=source.randomState().sampler();
            boolean star=active(level);
            var kind=CityGrid.Kind.byId(target);
            if(star && kind!=null){
                var grid=CityGrid.lookup(source.randomState());
                int ox=CityGrid.index(origin.getX()),oz=CityGrid.index(origin.getZ());
                for(int count=0;count<4 && !done;count++){
                    int side=Math.max(1,2*radius),n=index%side-radius;
                    int x=ox+switch(index/side){case 0->n;case 1->radius;case 2->-n;default->-radius;};
                    int z=oz+switch(index/side){case 0->-radius;case 1->n;case 2->radius;default->-n;};
                    var c=grid.cell(x,z);
                    if(c!=null && c.kind()==kind){
                        var pos=switch(kind){
                            case WALL -> c.pos(-4,99,176);
                            case TREE -> c.pos(0,1,178);
                            case SEA -> c.pos(0,8,0);
                            case PORT -> c.pos(0,1,80);
                        };
                        if(level.getWorldBorder().isWithinBounds(pos) && origin.distSqr(pos)<32768L*32768 &&
                                (best==null || origin.distSqr(pos)<origin.distSqr(best))) best=pos;
                    }
                    if(++index>=side*4 || radius==0){
                        index=0;
                        radius++;
                        done=(radius-1)*CityGrid.step()>32768 || best!=null &&
                                Math.pow((radius-1)*CityGrid.step(),2)>origin.distSqr(best);
                    }
                }
                return;
            }
            // 短谷在远距离可能落在两条采样线之间，逐圈验证选址中心
            if (star && target.equals(Starplate.VALLEY) && biomes instanceof MultiNoiseBiomeSource) {
                for (int n=0;n<64 && !done;n++) {
                    int side=Math.max(1,radius*2),offset=index%side-radius;
                    int edge=index/side;
                    int x=Math.floorDiv(origin.getX(),384)+switch(edge) {case 0->offset;case 1->radius;case 2->-offset;default->-radius;};
                    int z=Math.floorDiv(origin.getZ(),384)+switch(edge) {case 0->-radius;case 1->offset;case 2->radius;default->-offset;};
                    var valley=GeoDensity.valley(source.randomState(),x*384,z*384);
                    if (valley!=null && biomes.getNoiseBiome(valley.x()>>2,48,valley.z()>>2,sampler).is(id)) {
                        var point=new BlockPos(valley.x(),192,valley.z());
                        if (origin.distSqr(point)<=32768L*32768 && (best==null || origin.distSqr(point)<origin.distSqr(best))) best=point;
                    }
                    if (++index>=4*side || radius==0) {
                        index=0;
                        radius++;
                        done=radius>86 || best!=null && Math.pow((radius-1)*384.,2)>origin.distSqr(best);
                    }
                }
                return;
            }
            boolean moon=Transit.lunar(level) && sampler.continentalness() instanceof LunarDensity;
            int[] heights=moon ? new int[]{72} : star ? new int[]{target.equals("deep_caverns") ? Math.min(0,origin.getY()) : target.equals("cloud_vault") ? 240 : 192}
                    : new int[]{origin.getY(),level.getSeaLevel()+1,level.getMinBuildHeight()+24,level.getSeaLevel()+64};
            for (int n=0;n<256/heights.length && !done;n++) {
                int stride=radius<128 ? 8 : radius<1024 ? 32 : radius<4096 ? 64 : radius<8192 ? 128 : 256;
                int side=Math.max(1,2*radius/stride);
                int offset=index%side*stride-radius;
                int edge=index/side;
                int x=origin.getX()+switch(edge) {case 0 -> offset; case 1 -> radius; case 2 -> -offset; default -> -radius;};
                int z=origin.getZ()+switch(edge) {case 0 -> -radius; case 1 -> offset; case 2 -> radius; default -> -offset;};
                for (int y:heights) {
                    if (level.isOutsideBuildHeight(y) || (long)offset*offset+(long)radius*radius>32768L*32768) continue;
                    if (!biomes.getNoiseBiome(x>>2,y>>2,z>>2,sampler).is(id)) continue;
                    if (moon && LunarDensity.ground(source.randomState(),x,z)<level.getSeaLevel()) continue;
                    var point=new BlockPos(x,y,z);
                    if (best==null || origin.distSqr(point)<origin.distSqr(best)) best=point;
                }
                if (++index>=4*side || radius==0) {
                    index=0;
                    radius+=stride;
                    done=radius>32768 || best!=null;
                }
            }
        }
    }

    private static boolean ready(ServerPlayer player,Search search) {
        var stack=player.getMainHandItem();
        if (!player.isCreative() || !player.isAlive() || player.isRemoved() || player.isPassenger() || player.isSleeping()
                || !stack.is(Miststar.COMPASS.get()) || search==null || searches.get(stack)!=search
                || !search.done || search.best==null || player.level()!=search.level
                || !player.blockPosition().closerThan(search.origin,48)) return false;
        var tag=data(stack);
        return local(search.level,tag) && tag.getString("status").equals("found") && tag.getString("biome").equals(search.target)
                && tag.contains("point") && tag.getLong("point")==search.best.asLong()
                && !search.level.getBiome(player.blockPosition()).is(search.id);
    }

    private static final net.minecraft.server.level.TicketType<Long> TRAVEL=
            net.minecraft.server.level.TicketType.create("miststar_compass",Long::compareTo);
    private static long serial;

    static boolean jump(ServerPlayer player) {
        var search=searches.get(player.getMainHandItem());
        if (!ready(player,search) || search.travelling) return false;
        search.travelling=true;
        player.displayClientMessage(Component.translatable("compass.miststar.preparing"),true);
        var chunks=new LinkedHashSet<LandingArea>();
        var center=landingCenter(search);
        queue(chunks,center);
        if (!center.equals(search.best)) {
            var city=destinationCity(search);
            queue(chunks,city!=null && city.kind()==CityGrid.Kind.WALL?city.pos(0,17,160):search.best);
        }
        // 所有标准落点都失败时才检查两格空隙，轮到该区块时重新验身位和权限
        var route=new ArrayList<>(chunks);
        for(var area:chunks)route.add(new LandingArea(area.center(),area.chunk(),true));
        prepare(player,search,route.iterator());
        return true;
    }

    private record LandingArea(BlockPos center,ChunkPos chunk,boolean gap) {}

    private static void queue(Set<LandingArea> chunks,BlockPos center) {
        for (var pos:BlockPos.spiralAround(center,16,Direction.EAST,Direction.SOUTH))
            chunks.add(new LandingArea(center,new ChunkPos(pos),false));
    }

    private static CityGrid.City destinationCity(Search search) {
        var kind=CityGrid.Kind.byId(search.target);
        if(kind==null || !active(search.level))return null;
        var city=CityWorld.find(search.level,search.best);
        return city!=null && city.kind()==kind?city:null;
    }

    // 生存仍指向地表倒树，创造落到地下南主廊。圣城的海面也在群系上方
    static BlockPos landingCenter(Search search) {
        var city=destinationCity(search);
        if(city==null)return valleyCenter(search);
        return switch(city.kind()){
            case WALL -> city.pos(0,1,120);
            case SEA -> city.pos(0,1,24);
            case TREE,PORT -> search.best;
        };
    }

    // 复用地形生成的雕谷权重，河槽和峭壁之间的低岸优先
    static double valleyScore(Climate.TargetPoint sample) {
        long w=Math.abs(sample.weirdness());
        double center=Mth.clamp((sample.continentalness()-10600)/1200.,0.,1.);
        return center+(w>=210 && w<=380?4:w<=170?1:0);
    }

    // 只在创造传送时细查气候，不改指南针记录的最近点，也不为打分加载区块
    static BlockPos valleyCenter(Search search) {
        var source=search.level.getChunkSource();
        if (!search.target.equals(Starplate.VALLEY) || !active(search.level)
                || !(source.getGenerator().getBiomeSource() instanceof MultiNoiseBiomeSource biomes)) return search.best;
        var sampler=source.randomState().sampler();
        var center=search.best;
        double best=-1;
        for (int dx=-64;dx<=64;dx+=16) for (int dz=-64;dz<=64;dz+=16) {
            var column=search.best.offset(dx,0,dz);
            if (!search.level.getWorldBorder().isWithinBounds(column)) continue;
            var sample=sampler.sample(column.getX()>>2,column.getY()>>2,column.getZ()>>2);
            if (!biomes.getNoiseBiome(sample).is(search.id)) continue;
            double score=valleyScore(sample);
            if (score>best || score==best && column.distSqr(search.best)<center.distSqr(search.best)) {
                center=column;
                best=score;
            }
        }
        return center;
    }

    private static void prepare(ServerPlayer player,Search search,Iterator<LandingArea> chunks) {
        var level=search.level;
        if (!chunks.hasNext()) {
            search.travelling=false;
            player.displayClientMessage(Component.translatable("compass.miststar.unsafe"),true);
            return;
        }
        var area=chunks.next();
        var chunk=area.chunk();
        if (!level.getWorldBorder().isWithinBounds(chunk)) {
            prepare(player,search,chunks);
            return;
        }
        // 异步请求目标区块，方块检查与传送始终回到服务器线程
        var source=level.getChunkSource();
        long ticket=++serial;
        source.addRegionTicket(TRAVEL,chunk,0,ticket);
        CompletableFuture.supplyAsync(()->source.getChunkFuture(chunk.x,chunk.z,ChunkStatus.FULL,true))
                .thenCompose(future->future).whenCompleteAsync((result,error)->{
                    source.removeRegionTicket(TRAVEL,chunk,0,ticket);
                    if (!ready(player,search)) {
                        search.travelling=false;
                        return;
                    }
                    Vec3 dest=null;
                    if(error==null && result.isSuccess())dest=area.gap()
                            ?gapLanding(search,chunk,area.center(),player.getAbilities().mayfly)
                            :landing(search,chunk,area.center());
                    if (dest==null) {
                        prepare(player,search,chunks);
                        return;
                    }
                    boolean hover=search.target.equals("cloud_vault") || area.gap() && !Transit.safe(level,dest);
                    search.travelling=false;
                    player.teleportTo(level,dest.x,dest.y,dest.z,player.getYRot(),player.getXRot());
                    if (hover && player.getAbilities().mayfly) {
                        player.getAbilities().flying=true;
                        player.onUpdateAbilities();
                    }
                    player.setDeltaMovement(Vec3.ZERO);
                    player.resetFallDistance();
                    searches.remove(player.getMainHandItem());
                },level.getServer());
    }

    static Vec3 landing(Search search,ChunkPos chunk) {
        return landing(search,chunk,landingCenter(search));
    }

    static Vec3 landing(Search search,ChunkPos chunk,BlockPos center) {
        var level=search.level;
        var city=destinationCity(search);
        if(city!=null){
            for(var feet:BlockPos.spiralAround(center,16,Direction.EAST,Direction.SOUTH)){
                if(feet.getX()>>4!=chunk.x || feet.getZ()>>4!=chunk.z || !level.getWorldBorder().isWithinBounds(feet))continue;
                var point=Vec3.atBottomCenterOf(feet);
                if(!city.layer(feet.getY()) || !level.getBiome(feet).is(search.id))continue;
                if(Transit.safe(level,point))return point;
                // 圣城没有干燥呼吸站。只认水体本身，不把含水台阶、玻璃、气泡柱当成街道
                if(city.kind()==CityGrid.Kind.SEA && level.getBlockState(feet).is(Blocks.WATER)
                        && level.getBlockState(feet.above()).is(Blocks.WATER)
                        && level.getBlockState(feet.below()).isFaceSturdy(level,feet.below(),Direction.UP)
                        && !level.getBlockState(feet.below()).is(Blocks.MAGMA_BLOCK)
                        && clearance(level,point))return point;
            }
            if(city.kind()==CityGrid.Kind.WALL || city.kind()==CityGrid.Kind.SEA)return null;
        }
        if (search.target.equals("cloud_vault")) {
            for (var column:BlockPos.spiralAround(search.best,16,Direction.EAST,Direction.SOUTH)) {
                if (column.getX()>>4!=chunk.x || column.getZ()>>4!=chunk.z) continue;
                // Search uses the climate grid at Y240. On mountains the first candidate
                // can still belong to the lower biome after vertical blending and biome zoom.
                if (!level.getWorldBorder().isWithinBounds(column)) continue;
                int start=vaultBottom(level,column);
                int limit=level.getMaxBuildHeight()-4;
                if (start>limit) continue;
                for (int y=start;;y=Math.min(y+8,limit)) {
                    var feet=column.atY(y);
                    if (level.getBiome(feet).is(search.id) && level.isEmptyBlock(feet) && level.isEmptyBlock(feet.above()))
                        return Vec3.atBottomCenterOf(feet);
                    if (y==limit || y>=start+16) break;
                }
            }
            return null;
        }
        boolean cave=search.target.equals("deep_caverns");
        boolean ceiling=level.dimensionType().hasCeiling();
        boolean layered=!active(level) && !Transit.lunar(level);
        for (var column:BlockPos.spiralAround(center,16,Direction.EAST,Direction.SOUTH)) {
            if (column.getX()>>4!=chunk.x || column.getZ()>>4!=chunk.z) continue;
            int top=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,column.getX(),column.getZ());
            if (cave) {
                var point=caveLanding(search,column,top);
                if (point!=null) return point;
                continue;
            }
            int start=ceiling ? Math.min(top,level.getMinBuildHeight()+level.dimensionType().logicalHeight()-2) : top;
            int bottom=layered ? level.getMinBuildHeight()+1 : top;
            for (int y=start;y>=bottom;y--) {
                var feet=column.atY(y);
                if (y<top && (!level.isEmptyBlock(feet) || !level.isEmptyBlock(feet.above())
                        || level.isEmptyBlock(feet.below()))) continue;
                var point=Vec3.atBottomCenterOf(feet);
                boolean water=level.getFluidState(feet.below()).is(FluidTags.WATER)
                        && level.isEmptyBlock(feet) && level.isEmptyBlock(feet.above());
                if (level.getWorldBorder().isWithinBounds(feet) && level.getBiome(feet).is(search.id)
                        && (water || Transit.safe(level,point))) return point;
            }
        }
        return null;
    }

    private static int vaultBottom(ServerLevel level,BlockPos column) {
        int x=column.getX(),z=column.getZ();
        int ground=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
        int canopy=level.getHeight(Heightmap.Types.MOTION_BLOCKING,x,z);
        return Math.max(Math.max(226,ground+122),canopy+120);
    }

    private static boolean clearance(ServerLevel level,Vec3 point) {
        var body=new AABB(point.x-.3,point.y,point.z-.3,point.x+.3,point.y+1.8,point.z+.3);
        return level.getWorldBorder().isWithinBounds(body) && level.noCollision(body);
    }

    // 只放宽地面支撑和出口数量。脚、头、实际群系、边界和相邻危险仍以当前世界为准
    static Vec3 gapLanding(Search search,ChunkPos chunk,BlockPos center,boolean mayFly) {
        var w=search.level;
        var city=destinationCity(search);
        boolean cave=search.target.equals("deep_caverns"),vault=search.target.equals("cloud_vault");
        for(var column:BlockPos.spiralAround(center,16,Direction.EAST,Direction.SOUTH)){
            if(column.getX()>>4!=chunk.x || column.getZ()>>4!=chunk.z || !w.getWorldBorder().isWithinBounds(column))continue;
            int low=w.getMinBuildHeight()+1,high=w.getMaxBuildHeight()-2;
            int top=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,column.getX(),column.getZ());
            int preferred=top;
            if(vault){
                low=vaultBottom(w,column);
                high=Math.min(high-2,low+16);
                preferred=low;
            } else if(cave){
                high=Math.min(Math.min(high,top-1),41);
                preferred=0;
            } else if(city!=null){
                preferred=center.getY();
                low=Math.max(low,preferred-64);
                high=Math.min(high,preferred+64);
            } else if(w.dimensionType().hasCeiling()){
                high=Math.min(high,w.getMinBuildHeight()+w.dimensionType().logicalHeight()-2);
                preferred=center.getY();
            } else if(active(w) || Transit.lunar(w)){
                low=Math.max(low,top-16);
                high=Math.min(high,top+16);
            } else preferred=center.getY();
            if(low>high)continue;
            int start=Math.clamp(preferred,low,high);
            int span=Math.max(start-low,high-start);
            for(int i=0;i<=2*span;i++){
                int y=start+(i%2==0?i/2:-(i+1)/2);
                if(y<low || y>high || city!=null && !city.layer(y))continue;
                var point=gapAt(search,column.atY(y),mayFly);
                if(point!=null)return point;
            }
        }
        return null;
    }

    static Vec3 gapAt(Search search,BlockPos feet,boolean mayFly) {
        var w=search.level;
        if(w.isOutsideBuildHeight(feet.above()) || w.isOutsideBuildHeight(feet.below())
                || !w.isEmptyBlock(feet) || !w.isEmptyBlock(feet.above()) || !w.getBiome(feet).is(search.id))return null;
        var floor=w.getBlockState(feet.below());
        if(!floor.getFluidState().isEmpty() || floor.is(Blocks.MAGMA_BLOCK) || floor.is(Blocks.POINTED_DRIPSTONE)
                || floor.is(Blocks.CACTUS) || floor.is(Blocks.CAMPFIRE) || floor.is(Blocks.SOUL_CAMPFIRE)
                || floor.is(Blocks.SWEET_BERRY_BUSH) || floor.is(Blocks.POWDER_SNOW)
                || floor.is(net.minecraft.tags.BlockTags.FIRE))return null;
        var point=Vec3.atBottomCenterOf(feet);
        if(!(mayFly?clearance(w,point):Transit.safe(w,point)))return null;
        return !search.target.equals("deep_caverns") || caveExits(w,feet,0)?point:null;
    }

    static Vec3 caveLanding(Search search,BlockPos column,int top) {
        int bottom=search.level.getMinBuildHeight()+1;
        int roof=Math.min(top-1,41);
        for (int y=Math.min(0,roof);y>=bottom;y-=2) {
            var point=cavePair(search,column.atY(y),bottom,roof);
            if (point!=null) return point;
        }
        // 幽窟气候最高采样层为 36，群系模糊投影最多向上延伸五格
        for (int y=2;y<=roof+1;y+=2) {
            var point=cavePair(search,column.atY(y),1,roof);
            if (point!=null) return point;
        }
        return null;
    }

    // 两个相邻脚位共用中格。中格为空时下格是否为空决定唯一可能的立足层
    private static Vec3 cavePair(Search search,BlockPos middle,int bottom,int roof) {
        var level=search.level;
        if (!level.isEmptyBlock(middle)) return null;
        var below=middle.below();
        boolean lower=level.isEmptyBlock(below);
        var feet=lower?below:middle;
        if (feet.getY()<bottom || feet.getY()>roof || (lower?level.isEmptyBlock(below.below()):!level.isEmptyBlock(middle.above()))
                || !level.getWorldBorder().isWithinBounds(feet) || !level.getBiome(feet).is(search.id)) return null;
        var point=Vec3.atBottomCenterOf(feet);
        return Transit.safe(level,point) && caveExits(level,feet)?point:null;
    }

    static boolean caveExits(ServerLevel level,BlockPos feet) {
        return caveExits(level,feet,2);
    }

    private static boolean caveExits(ServerLevel level,BlockPos feet,int required) {
        int exits=0;
        for (var direction:Direction.Plane.HORIZONTAL) {
            var side=feet.relative(direction);
            if (level.getChunkSource().getChunkNow(side.getX()>>4,side.getZ()>>4)==null) return false;
            for (int y=-1;y<=1;y++) {
                var state=level.getBlockState(side.above(y));
                if (state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.POINTED_DRIPSTONE)
                        || state.getFluidState().is(FluidTags.LAVA)) return false;
            }
            if (exits>=required || !level.isEmptyBlock(side.above())) continue;
            boolean stepUp=!level.isEmptyBlock(side);
            if (stepUp && (!level.isEmptyBlock(feet.above(2)) || !level.isEmptyBlock(side.above(2)))) continue;
            var next=stepUp?side.above():level.isEmptyBlock(side.below())?side.below():side;
            if (Transit.safe(level,Vec3.atBottomCenterOf(next))) exits++;
        }
        return exits>=required;
    }

    @Override public void inventoryTick(ItemStack stack,Level world,Entity entity,int slot,boolean selected) {
        if (!(world instanceof ServerLevel level) || !(entity instanceof ServerPlayer player)) return;
        var stored=stack.get(DataComponents.CUSTOM_DATA);
        if (stored==null) return;
        // 本次只读组件，状态或目标点改变时再通过 update 写入独立副本。
        var tag=stored.getUnsafe();
        var target=tag.getString("biome");
        if (target.isEmpty()) return;
        if (!local(level,tag)) { clear(stack); return; }
        if (!selected && player.getOffhandItem()!=stack) return;
        var pos=player.blockPosition();
        var biome=level.getBiome(pos);
        var search=searches.get(stack);
        String status;
        BlockPos point;
        if (biome.is(search!=null && target.equals(search.target)?search.id:location(target))) {
            status="inside";
            point=null;
            searches.remove(stack);
        } else {
            if (search==null || search.level!=level || !target.equals(search.target)
                    || !pos.closerThan(search.origin,search.done ? 48 : 512)) {
                search=new Search(level,pos,target);
                searches.put(stack,search);
            }
            search.step();
            if (search.travelling && level.getGameTime()%20==0)
                player.displayClientMessage(Component.translatable("compass.miststar.preparing"),true);
            if (!search.done && level.getGameTime()%20==0)
                player.displayClientMessage(Component.translatable("compass.miststar.progress",
                        name(target),search.radius),true);
            status=!search.done ? "search" : search.best==null ? "missing" : "found";
            point=search.done?search.best:null;
        }
        boolean moved=point!=null && (!tag.contains("point") || tag.getLong("point")!=point.asLong());
        if (!moved && status.equals(tag.getString("status"))) return;
        stack.set(DataComponents.CUSTOM_DATA,stored.update(copy->{
            if (moved) {
                copy.putLong("point",point.asLong());
                copy.remove("status");
            } else if (point==null) copy.remove("point");
            copy.putString("status",status);
        }));
        player.displayClientMessage(Component.translatable("compass.miststar."+status,name(target)),true);
    }
}
