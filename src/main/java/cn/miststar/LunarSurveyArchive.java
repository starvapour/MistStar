package cn.miststar;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid="miststar")
final class LunarSurveyArchive {
    private LunarSurveyArchive() {}

    private static final String PULSE="Pulse", VACANT="Vacant";
    private static final AABB ROOM=new AABB(-6,-47,-6,7,-37,7);
    private static final AABB DOOR=new AABB(-7,-47,-1,-6,-44,2);
    private static final Map<ServerLevel,Set<BlockPos>> ACTIVE=new WeakHashMap<>();
    private static final Map<BlockPos,Integer> NORTH=sequence(-2),SOUTH=sequence(2);

    // 同一张连通的银纹由左右掌印分别向外铺开，门扇和三对白灯按先后响应
    private static Map<BlockPos,Integer> sequence(int side) {
        var trace=new HashSet<BlockPos>();
        for (int s:List.of(-1,1)) {
            for (int x=-7;x<=7;x++) {
                trace.add(new BlockPos(x,-43,7*s));
                trace.add(new BlockPos(7*s,-43,x));
                if (x<=5) trace.add(new BlockPos(x,-48,s));
            }
            for (int y=-48;y<=-44;y++) trace.add(new BlockPos(-7,y,2*s));
            trace.add(new BlockPos(-7,-44,s));
        }
        trace.add(new BlockPos(-7,-48,0));
        trace.add(new BlockPos(-7,-44,0));
        var distance=new HashMap<BlockPos,Integer>();
        var queue=new ArrayDeque<BlockPos>();
        var start=new BlockPos(-7,-46,side);
        queue.add(start);
        distance.put(start,0);
        int last=0;
        while (!queue.isEmpty()) {
            var pos=queue.remove();
            last=distance.get(pos);
            for (Direction dir:Direction.values()) {
                var next=pos.relative(dir);
                if (trace.contains(next) && distance.putIfAbsent(next,last+1)==null) queue.add(next);
            }
        }
        int steps=last;
        distance.replaceAll((p,d)->Math.round(29f*d/steps));
        for (int y=-47;y<=-45;y++) for (int z=-1;z<=1;z++) distance.put(new BlockPos(-7,y,z),30);
        for (int s:List.of(-1,1)) {
            distance.put(new BlockPos(-4,-38,3*s),31);
            distance.put(new BlockPos(1,-38,3*s),35);
            distance.put(new BlockPos(6,-47,2*s),39);
        }
        return Map.copyOf(distance);
    }

    static void stage(LunarPlot plot) {
        for (var p:NORTH.keySet()) plot.put(p.getX(),p.getY(),p.getZ(),LunarMaterials.block("module_hull"));
    }

    private static boolean loaded(ServerLevel world,BlockPos center,boolean entities) {
        for (int cx=(center.getX()-7)>>4;cx<=(center.getX()+7)>>4;cx++)
            for (int cz=(center.getZ()-7)>>4;cz<=(center.getZ()+7)>>4;cz++) {
                var tag=LunarSurveyGuard.data(world.getChunkSource().getChunkNow(cx,cz));
                if (tag==null || tag.getLong("Center")!=center.asLong()
                        || entities && !world.areEntitiesLoaded(ChunkPos.asLong(cx,cz))) return false;
            }
        return true;
    }

    // 验证完整的交互射线，玻璃、墙壁、实体都能挡住手和试电叉
    static BlockPos control(ServerPlayer player,BlockPos pos) {
        var world=player.serverLevel();
        var tag=LunarSurveyGuard.data(world,pos);
        if (tag==null || player.isSpectator() || !player.isAlive() || !player.canInteractWithBlock(pos,0)
                || !world.mayInteract(player,pos) || !world.getBlockState(pos).is(LunarMaterials.block("module_hull"))) return null;
        var center=BlockPos.of(tag.getLong("Center"));
        var local=pos.subtract(center);
        if (local.getX()!=-7 || local.getY()!=-46 || Math.abs(local.getZ())!=2) return null;
        var eye=player.getEyePosition();
        double reach=Math.min(player.blockInteractionRange(),4.5);
        var end=eye.add(player.getViewVector(1).scale(reach));
        var line=new AABB(eye,end);
        if (!world.hasChunksAt(BlockPos.containing(line.minX,line.minY,line.minZ),
                BlockPos.containing(line.maxX,line.maxY,line.maxZ))) return null;
        if (!(player.pick(reach,1,false) instanceof BlockHitResult hit)
                || hit.getType()!=HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)) return null;
        var entity=ProjectileUtil.getEntityHitResult(player,eye,hit.getLocation(),line.inflate(1),
                e->!e.isSpectator() && e.isPickable(),eye.distanceToSqr(hit.getLocation()));
        return entity==null?center:null;
    }

    private static boolean visitors(ServerLevel level,BlockPos center,boolean doorOnly) {
        var door=DOOR.move(center);
        var room=ROOM.move(center);
        for (var visitor:level.players()) {
            if (!visitor.isAlive() || visitor.isSpectator()) continue;
            var box=visitor.getBoundingBox();
            if (door.intersects(box) || !doorOnly && room.intersects(box)) return true;
        }
        return false;
    }

    static String status(ServerLevel level,BlockPos center) {
        if (!loaded(level,center,false)) return "unreadable";
        int phase=Math.abs(LunarSurveyGuard.data(level,center).getInt(PULSE))-1;
        if (phase<0) return "closed";
        if (phase<30) return "tracing";
        return visitors(level,center,false)?"occupied":"open";
    }

    @SubscribeEvent
    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand()==InteractionHand.MAIN_HAND && event.getItemStack().isEmpty()
                && event.getEntity() instanceof ServerPlayer player && touch(player,event.getPos())) {
            event.setCancellationResult(InteractionResult.CONSUME);
            event.setCanceled(true);
        }
    }

    static boolean touch(ServerPlayer player,BlockPos pos) {
        if (!player.getMainHandItem().isEmpty()) return false;
        var center=control(player,pos);
        if (center==null) return false;
        var level=player.serverLevel();
        if (!status(level,center).equals("closed")) return false;
        show(level,center,pos.getZ()<center.getZ()?-1:1,0,false);
        activate(level,center);
        player.displayClientMessage(Component.translatable("moon.miststar.tracing"),true);
        Wildlife.award(player,"silver_at_a_touch");
        return true;
    }

    // 存档只保存演示的方向和帧号，不依赖玩家是否在线，也不持有区块引用
    private static void show(ServerLevel world,BlockPos center,int side,int age,boolean refresh) {
        var chunk=world.getChunkSource().getChunkNow(center.getX()>>4,center.getZ()>>4);
        var tag=LunarSurveyGuard.data(chunk);
        if (tag==null) return;
        var hull=LunarMaterials.block("module_hull").defaultBlockState();
        var glowing=hull.setValue(BlockStateProperties.LIT,true);
        for (var entry:(side<0?NORTH:SOUTH).entrySet()) {
            int when=entry.getValue();
            if (!refresh && age!=when) continue;
            var pos=center.offset(entry.getKey());
            var before=world.getBlockState(pos);
            if (!before.is(hull.getBlock()) && !(when==30?before.isAir():when>30 && before.is(Blocks.SEA_LANTERN))) continue;
            var after=age<when?hull:when<30?glowing:when==30?Blocks.AIR.defaultBlockState():Blocks.SEA_LANTERN.defaultBlockState();
            if (before!=after) LunarSurveyGuard.display(world,pos,after);
        }
        if (age<0) tag.remove(PULSE);
        else tag.putInt(PULSE,side*(age+1));
        chunk.setUnsaved(true);
    }

    static void update(ServerLevel level,BlockPos center) {
        var tag=LunarSurveyGuard.data(level,center);
        if (tag==null) return;
        if (!loaded(level,center,false)) {
            tag.remove(VACANT);
            return;
        }
        int pulse=tag.getInt(PULSE);
        int side=pulse<0?-1:1;
        int age=Math.abs(pulse)-1;
        if (age<30 && visitors(level,center,true)) {
            show(level,center,side,39,true);
            age=39;
        } else if (age>=0 && age<39) show(level,center,side,++age,false);
        if (age<30) return;
        // 尚未恢复实体数据也视为有人，防止区块重载时误关门
        if (!loaded(level,center,true) || visitors(level,center,false)
                || !level.getEntities((Entity)null,DOOR.move(center),e->e.isAlive() && e.isPickable()).isEmpty()) {
            tag.remove(VACANT);
        } else if (!tag.contains(VACANT)) tag.putInt(VACANT,0);
        else if (tag.getInt(VACANT)<99) tag.putInt(VACANT,tag.getInt(VACANT)+1);
        else {
            tag.remove(VACANT);
            show(level,center,side,-1,true);
        }
    }

    private static void activate(ServerLevel world,BlockPos center) {
        ACTIVE.computeIfAbsent(world,k->new HashSet<>()).add(center);
    }

    @SubscribeEvent
    public static void restore(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel world) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        var tag=LunarSurveyGuard.data(chunk);
        if (tag==null || !tag.contains(PULSE)) return;
        var center=BlockPos.of(tag.getLong("Center"));
        tag.remove(VACANT);
        activate(world,center);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel world) || world.dimension()!=Transit.MOONS.get("to_storm")) return;
        // 区块加载回调可能早于主区块就绪，访客抵达时再续接已记录的演示
        for (var p:world.players()) {
            var tag=LunarSurveyGuard.data(world,p.blockPosition());
            if (tag==null) continue;
            var center=BlockPos.of(tag.getLong("Center"));
            var hub=LunarSurveyGuard.data(world,center);
            if (hub!=null && (hub.contains(PULSE) || DOOR.move(center).intersects(p.getBoundingBox())))
                activate(world,center);
        }
        var active=ACTIVE.get(world);
        if (active==null) return;
        var it=active.iterator();
        while (it.hasNext()) {
            var center=it.next();
            var data=LunarSurveyGuard.data(world,center);
            if (data!=null) update(world,center);
            if (data==null || !data.contains(PULSE)) it.remove();
        }
    }
}
