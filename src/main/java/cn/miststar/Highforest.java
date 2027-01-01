package cn.miststar;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.*;

/** Xi, chapters 908–911. A single sessile plant and a living upper deck. */
final class Highforest extends Block implements HarvestTempo.Growth {
    static final String ID="highforest_shell_grove",BUD=ID+"_observation",PLATE=ID+"_chitin";
    static final String ROOT=ID+"_root",SEAM=ID+"_suture",CORE=ID+"_core";
    static final BooleanProperty HEART=BooleanProperty.create("heart"),NEW=BooleanProperty.create("new_shell"),RIPE=BooleanProperty.create("ripe");
    private static final List<String> PARTS=List.of("root","basal","core","flange","lamina","face","rim","fresh","suture");
    private record Cell(int x,int y,int z,String id) {}
    private record Layout(Map<String,Cell[]> templates) {}
    private static final List<List<Cell>> FORMS=load();
    private static final List<Set<BlockPos>> SEAMS=FORMS.stream().map(Highforest::seams).toList();
    private static Set<BlockPos> seams(List<Cell> cells) {
        var map=new HashMap<BlockPos,String>();
        for (var c:cells) map.put(new BlockPos(c.x,c.y,c.z),c.id);
        var active=new HashSet<BlockPos>();
        map.forEach((p,id)->{
            if (!id.equals("miststar:"+SEAM)) return;
            for (var q=p.below();q.getY()>0;q=q.below()) if (!("miststar:"+CORE).equals(map.get(q))) return;
            if (("miststar:"+ROOT).equals(map.get(p.atY(0)))) active.add(p);
        });
        return active;
    }
    private static List<List<Cell>> load() {
        try (var in=Highforest.class.getResourceAsStream("/assets/miststar/assembly/"+ID+".json");
             var reader=new InputStreamReader(Objects.requireNonNull(in,ID),StandardCharsets.UTF_8)) {
            var data=new Gson().fromJson(reader,Layout.class).templates();
            return List.of(List.of(data.get("shoal")),List.of(data.get("long_reef")));
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
    // Only full cubes are used here. Cache face locations, never baked models or texture handles.
    record Panel(BlockState state,Direction normal) {}
    private static final class Preview {
        static final List<Map<Panel,List<BlockPos>>> FORMS=List.of(faces(0),faces(1));
        private static Map<Panel,List<BlockPos>> faces(int form) {
            var cells=new LinkedHashMap<BlockPos,BlockState>();
            structure(BlockPos.ZERO,form,cells::put);
            Map<Panel,List<BlockPos>> visible=new LinkedHashMap<>();
            var sides=Direction.values();
            cells.forEach((p,s)->{
                for (var side:sides) if (!cells.containsKey(p.relative(side)))
                    visible.computeIfAbsent(new Panel(s,side),ignored->new ArrayList<>()).add(p);
            });
            visible.replaceAll((panel,positions)->List.copyOf(positions));
            return Map.copyOf(visible);
        }
    }
    static Map<Panel,List<BlockPos>> preview(int form) { return Preview.FORMS.get(form); }
    static boolean part(String key) { return key.startsWith(ID+"_") && PARTS.contains(key.substring(ID.length()+1)); }
    private static Properties shell() {
        return Properties.of().strength(1.5f,4).sound(SoundType.BONE_BLOCK).pushReaction(PushReaction.BLOCK);
    }
    static void register() {
        for (var part:PARTS) {
            String id=ID+"_"+part;
            Shore.parts.put(id,Miststar.BLOCKS.register(id,()->switch(id) {
                case SEAM -> new Highforest();
                case ROOT -> new Root();
                default -> new Block(shell());
            }));
        }
        Wildlife.item(BUD,Bud::new);
        Wildlife.item(PLATE,()->new Item(new Item.Properties()));
    }
    private static final class Root extends Block {
        Root() { super(shell()); registerDefaultState(defaultBlockState().setValue(HEART,false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(HEART); }
    }
    private Highforest() { super(shell()); registerDefaultState(defaultBlockState().setValue(NEW,false).setValue(RIPE,false)); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(NEW,RIPE); }

    static int top(int form) { return form==0?5:8; }
    static BlockPos centre(BlockPos near,Direction look,int form) {
        int distance=switch(look) {
            case NORTH -> form==0?7:8;
            case SOUTH -> form==0?8:10;
            case WEST -> form==0?13:22;
            case EAST -> form==0?12:21;
            default -> throw new IllegalArgumentException();
        };
        return near.relative(look,distance);
    }
    static void structure(BlockPos base,int form,BiConsumer<BlockPos,BlockState> put) {
        for (var c:FORMS.get(form)) {
            var state=Shore.block(c.id.substring("miststar:".length())).defaultBlockState();
            if (c.x==0 && c.y==0 && c.z==0) state=state.setValue(HEART,true);
            if (state.is(Shore.block(SEAM)) && SEAMS.get(form).contains(new BlockPos(c.x,c.y,c.z))) state=state.setValue(RIPE,true);
            put.accept(base.offset(c.x,c.y,c.z),state);
        }
    }
    private static boolean inside(ServerLevel w,BlockPos q) {
        return !w.isOutsideBuildHeight(q) && w.hasChunkAt(q) && w.getWorldBorder().isWithinBounds(q);
    }
    private static boolean support(LevelReader w,BlockPos p) {
        var s=w.getBlockState(p);
        return s.getFluidState().isEmpty() && !s.hasBlockEntity() && s.isFaceSturdy(w,p,Direction.UP);
    }
    static boolean plant(ServerPlayer player,BlockPos ground,int form) {
        var w=player.serverLevel();
        if (w.dimension()==Cocoon.KEY || !player.mayBuild() || player.isSpectator()
                || !inside(w,ground) || !w.mayInteract(player,ground) || !support(w,ground)) return false;
        var base=centre(ground.above(),player.getDirection(),form);
        int height=top(form);
        var box=new AABB(Vec3.atLowerCornerOf(base.offset(form==0?-11:-20,0,form==0?-7:-9)),
                Vec3.atLowerCornerOf(base.offset(form==0?13:22,height+1,form==0?7:8)));
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        structure(base,form,plan::put);
        var originals=new HashMap<BlockPos,BlockState>();
        for (var q:plan.keySet()) {
            if (!inside(w,q) || !w.mayInteract(player,q) || !w.isEmptyBlock(q) || w.getBlockState(q).hasBlockEntity()) return false;
            originals.put(q,w.getBlockState(q));
            if (q.getY()==base.getY() && (!inside(w,q.below()) || !support(w,q.below()))) return false;
            if (q.getY()==base.getY()+height) for (int i=1;i<=2;i++) {
                var clear=q.above(i);
                if (!inside(w,clear) || !w.isEmptyBlock(clear)) return false;
            }
        }
        // Includes dropped items and non-solid decorations. No displacement or replacement.
        for (var e:w.getEntities((net.minecraft.world.entity.Entity)null,box)) {
            var b=e.getBoundingBox().intersect(box);
            var low=BlockPos.containing(b.minX,b.minY,b.minZ);
            var high=BlockPos.containing(Math.nextDown(b.maxX),Math.nextDown(b.maxY),Math.nextDown(b.maxZ));
            for (var q:BlockPos.betweenClosed(low,high)) if (plan.containsKey(q)) return false;
        }
        var written=new ArrayList<BlockPos>();
        for (var entry:plan.entrySet()) {
            var p=entry.getKey();
            if (w.getBlockState(p)!=originals.get(p) || !w.setBlock(p,entry.getValue(),UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE)) {
                for (int i=written.size()-1;i>=0;i--) {
                    var q=written.get(i);
                    if (w.getBlockState(q)==plan.get(q)) w.setBlock(q,originals.get(q),UPDATE_CLIENTS|UPDATE_KNOWN_SHAPE);
                }
                return false;
            }
            written.add(p);
        }
        return true;
    }
    private static final class Bud extends Item {
        Bud() { super(new Properties()); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var p=ctx.getPlayer();
            if (p==null || ctx.getClickedFace()!=Direction.UP || ctx.getLevel().dimension()==Cocoon.KEY) return InteractionResult.FAIL;
            if (p instanceof ServerPlayer sp) {
                if (!sp.isShiftKeyDown() || !sp.mayUseItemAt(ctx.getClickedPos().above(),Direction.UP,ctx.getItemInHand()) || !plant(sp,ctx.getClickedPos(),1)) {
                    sp.displayClientMessage(Component.translatable("message.miststar.highforest_room"),true);
                    return InteractionResult.FAIL;
                }
                ctx.getItemInHand().consume(1,sp);
            }
            return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
        }
    }

    // Only a seam connected through the core to an intact, supported root can be shed.
    static boolean connected(LevelReader w,BlockPos p) {
        for (int i=1;i<=9;i++) {
            var q=p.below(i);
            var s=w.getBlockState(q);
            if (s.is(Shore.block(ROOT))) {
                if ((i!=5 && i!=8) || !support(w,q.below())) return false;
                // A seam also needs the heart of its original root pad. Never load a neighbour to look for it.
                for (var offset:SEAMS.get(i==5?0:1)) {
                    var centre=p.subtract(offset);
                    if (!w.hasChunkAt(centre)) continue;
                    var root=w.getBlockState(centre);
                    if (root.is(Shore.block(ROOT)) && root.getValue(HEART) && support(w,centre.below())) return true;
                }
                return false;
            }
            if (!s.is(Shore.block(CORE))) return false;
        }
        return false;
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level w,BlockPos p,
            Player player,InteractionHand hand,BlockHitResult hit) {
        if (!stack.is(Items.SHEARS)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!state.getValue(RIPE) || !player.mayBuild() || player.isSpectator() || w.dimension()==Cocoon.KEY
                || !w.mayInteract(player,p) || hit.getDirection()!=Direction.UP || !w.isEmptyBlock(p.above()) || !connected(w,p))
            return ItemInteractionResult.FAIL;
        if (state.getValue(NEW)) {
            HarvestTempo.waiting(w,p,this,player,"message.miststar.harvest.plant.chitin");
            return ItemInteractionResult.FAIL;
        }
        if (w instanceof ServerLevel level) {
            if (!level.setBlockAndUpdate(p,state.setValue(NEW,true))) return ItemInteractionResult.FAIL;
            HarvestTempo.start(level,p,HarvestTempo.Cycle.TOUGH);
            popResource(level,p.above(),new ItemStack(Wildlife.get(PLATE)));
            stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            level.playSound(null,p,SoundEvents.SHEEP_SHEAR,SoundSource.BLOCKS,.8f,.68f);
            Wildlife.award(player,"forest_above");
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        if (!w.isEmptyBlock(p.above()) || !connected(w,p)) return false;
        if (stage==2 && s.getValue(NEW) && s.getValue(RIPE)) w.setBlockAndUpdate(p,s.setValue(NEW,false));
        return true;
    }
}
