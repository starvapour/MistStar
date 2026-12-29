package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

import static cn.miststar.StoragePlanScreen.label;

// 仅比对客户端已加载的方块。图中选定的端口与内腔布局只用于引导这一张图纸。
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class StoragePlanProjection {
    private enum Status { OK, MISSING, WRONG, CLEAR, OUTSIDE, UNKNOWN }
    private static final class Mark {
        final StoragePlan.Slot slot;
        final BlockPos pos;
        final AABB box;
        Status status;
        Mark(StoragePlan.Slot slot,BlockPos pos) {
            this.slot=slot;
            this.pos=pos;
            box=new AABB(pos);
        }
    }
    private record Model(BakedModel source,boolean simple,List<BakedQuad> faces) {}
    private static StoragePlanProjection current;
    private final ClientLevel level;
    private final StoragePlan plan;
    private final List<Mark> marks=new ArrayList<>(),visible=new ArrayList<>();
    private final Map<BlockState,Model> cache=new IdentityHashMap<>();
    private final int total;
    private BlockPos origin;
    private Direction front;
    private AABB bounds;
    private boolean locked,formed;
    private int layer=-1,missing,wrong,unknown,placed,first;
    private Mark focus;

    private StoragePlanProjection(Minecraft mc,StoragePlan plan) {
        level=mc.level;
        this.plan=plan;
        front=Direction.NORTH;
        total=plan.width*plan.depth*plan.height-plan.inner+plan.count(plan.unit);
    }

    static void start(StoragePlan plan) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || mc.player==null || !mc.player.isAlive()) return;
        FactoryProjection.cancel();
        current=new StoragePlanProjection(mc,plan);
        if (mc.player.containerMenu!=mc.player.inventoryMenu) mc.player.closeContainer();
        else if (mc.screen!=null) mc.setScreen(null);
        current.refresh(mc);
    }

    static boolean active() { return current!=null; }
    static void cancel() { current=null; }
    static void unload(LevelAccessor level) { if (active() && current.level==level) cancel(); }
    static boolean locked() { return active() && current.locked; }
    static BlockPos origin() { return active()?current.origin:null; }
    static Direction facing() { return active()?current.front:null; }
    static int layer() { return active()?current.layer:-1; }
    static int missing() { return active()?current.missing:0; }
    static int wrong() { return active()?current.wrong:0; }
    static boolean complete() {
        return origin()!=null && current.placed==current.total && current.wrong==0 && current.unknown==0;
    }

    static void tick(boolean stop,boolean pin,boolean rotate,boolean next) {
        var p=current;
        var mc=Minecraft.getInstance();
        if (mc.level!=p.level || mc.player==null || !mc.player.isAlive()) {
            cancel();
            return;
        }
        if (mc.screen!=null || mc.getCameraEntity()!=mc.player) return;
        if (stop) {
            cancel();
            return;
        }
        if (pin && p.origin!=null) p.locked=!p.locked;
        if (rotate) {
            p.front=p.front.getClockWise();
            p.marks.clear();
        }
        if (next) p.layer=p.layer==p.plan.height-1?-1:p.layer+1;
        p.refresh(mc);
    }

    private BlockState read(BlockPos pos) {
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return chunk==null?null:chunk.getBlockState(pos);
    }

    private BlockPos aim(Minecraft mc) {
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType()!=HitResult.Type.BLOCK) return null;
        var pos=hit.getBlockPos();
        var state=read(pos);
        if (state==null) return null;
        // 前墙底边中点仅为图纸的定位参照，不要求放置特定部件。
        if (state.is(plan.blocks.get(Storage.Part.SHELL)) && hit.getDirection()==Direction.UP) return pos.above();
        return (state.canBeReplaced()?pos:pos.relative(hit.getDirection())).above();
    }

    private Status inspect(Mark mark) {
        if (level.isOutsideBuildHeight(mark.pos) || !level.getWorldBorder().isWithinBounds(mark.pos)) return Status.OUTSIDE;
        var state=read(mark.pos);
        if (state==null) return Status.UNKNOWN;
        var part=mark.slot.part();
        if (part==null) return state.isAir()?Status.OK:Status.CLEAR;
        if (state.is(plan.blocks.get(part))) {
            if (part==plan.unit && state.getValue(Storage.FORMED)) formed=true;
            return Status.OK;
        }
        return state.isAir() || state.canBeReplaced()?Status.MISSING:Status.WRONG;
    }

    private void refresh(Minecraft mc) {
        var previous=origin;
        var oldFront=front;
        if (!locked) origin=aim(mc);
        focus=null;
        formed=false;
        placed=wrong=missing=unknown=0;
        if (origin==null) return;
        if (marks.isEmpty() || !origin.equals(previous) || front!=oldFront) {
            marks.clear();
            for (var slot:plan.slots) marks.add(new Mark(slot,slot.locate(origin,front,plan.width)));
            bounds=marks.getFirst().box.minmax(marks.getLast().box);
        }
        int rank=-1;
        var look=mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK?hit:null;
        var near=look==null?null:look.getBlockPos().relative(look.getDirection());
        first=plan.height;
        for (var mark:marks) {
            mark.status=inspect(mark);
            switch (mark.status) {
                case OK -> { if (mark.slot.part()!=null) placed++; continue; }
                case UNKNOWN -> { unknown++; continue; }
                case MISSING -> missing++;
                default -> wrong++;
            }
            first=Math.min(first,mark.slot.local().getY());
            if (layer>=0 && mark.slot.local().getY()!=layer) continue;
            int priority=mark.status==Status.MISSING?0:1;
            if (mark.pos.equals(near)) priority+=3;
            if (look!=null && mark.pos.equals(look.getBlockPos())) priority+=5;
            if (priority>rank) {
                focus=mark;
                rank=priority;
            }
        }
    }

    private static Component text(String key,Object... args) {
        return Component.translatable("projection.miststar."+key,args);
    }
    private boolean shown(Minecraft mc) {
        return mc.level==level && mc.player!=null && mc.getCameraEntity()==mc.player && mc.screen==null && !mc.options.hideGui;
    }
    private Component detail() {
        if (focus==null) return Component.empty();
        var block=plan.blocks.get(focus.slot.part());
        return switch (focus.status) {
            case CLEAR -> label("obstructed");
            case OUTSIDE -> text("outside");
            case MISSING -> text("add",block.getName());
            case WRONG -> text("replace",block.getName());
            default -> Component.empty();
        };
    }
    static void drawHud(Minecraft mc,GuiGraphics g,int y,KeyMapping pin,KeyMapping rotate,KeyMapping cycle,KeyMapping stop) {
        if (current.shown(mc)) current.hud(mc,g,y,pin,rotate,cycle,stop);
    }

    private void hud(Minecraft mc,GuiGraphics g,int y,KeyMapping pin,KeyMapping rotate,KeyMapping cycle,KeyMapping stop) {
        var font=mc.font;
        var direction=Component.translatable("direction.miststar."+front.getName());
        var floor=layer<0?text("all"):Component.translatable("factory.miststar.plan.layer",layer+1,plan.height);
        var header=text("header",text(locked?"fixed":"follow"),direction,floor);
        var info=origin==null?label("aim"):unknown>0?text("unloaded"):!complete()?text("count",missing,wrong):
                !formed?label("pending"):plan.display()?label("display"):text("done");
        int accent=complete() && formed?0xff71efab:wrong>0?0xffff9070:0xff77e1fa;
        var keys=text(locked?"locked":"move",pin.getTranslatedKeyMessage(),rotate.getTranslatedKeyMessage(),
                cycle.getTranslatedKeyMessage(),stop.getTranslatedKeyMessage());
        var title=StoragePlanScreen.name(plan.kind).copy().append("  "+placed+" / "+total);
        var lines=List.of(title,header,info,detail(),
                focus==null?Component.empty():Component.literal(focus.pos.toShortString()),keys);
        int[] colors={0xffedfaff,0xffbcdfea,accent,0xffedfaff,0xffaacae0,0xffb2cedb};
        int width=Math.min(190,Math.max(138,g.guiWidth()*2/5)),row=6;
        int count=0;
        for (var c:lines) if (!c.getString().isEmpty()) count+=font.split(c,width-15).size();
        int h=16+count*11;
        float scale=Math.min(1f,(g.guiHeight()-y-6f)/h);
        if (scale<=0) return;
        g.pose().pushPose();
        g.pose().translate(6,y,0);
        g.pose().scale(scale,scale,1);
        g.fillGradient(0,0,width,h,0xd00a2334,0xae051322);
        g.fill(0,0,2,h,accent);
        for (int i=0;i<lines.size();i++) {
            var value=lines.get(i);
            if (value.getString().isEmpty()) continue;
            for (var line:font.split(value,width-15)) {
                g.drawString(font,line,8,row,colors[i],false);
                row+=11;
            }
            if (i==0) {
                g.fill(8,row,width-7,row+2,0xaa345467);
                g.fill(8,row,8+(width-15)*placed/total,row+2,accent);
                row+=5;
            }
        }
        g.pose().popPose();
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (!active() || origin()==null || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc=Minecraft.getInstance();
        if (current.shown(mc)) current.draw(mc,event);
    }

    private List<BakedQuad> quads(Minecraft mc,BlockState state) {
        var model=mc.getBlockRenderer().getBlockModel(state);
        boolean simple=ModelPreferences.simpleMachines();
        var known=cache.get(state);
        if (known!=null && model==known.source && simple==known.simple) return known.faces;
        var faces=new ArrayList<BakedQuad>();
        var random=RandomSource.create(42);
        for (var side:Direction.values()) faces.addAll(model.getQuads(state,side,random,ModelData.EMPTY,null));
        faces.addAll(model.getQuads(state,null,random,ModelData.EMPTY,null));
        cache.put(state,new Model(model,simple,faces));
        return faces;
    }

    private void draw(Minecraft mc,RenderLevelStageEvent event) {
        var eye=event.getCamera().getPosition();
        if (bounds.distanceToSqr(eye)>48*48) return;
        var pose=new PoseStack();
        var buffers=mc.renderBuffers().bufferSource();
        var skin=RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS);
        var out=buffers.getBuffer(skin);
        var turn=Axis.YP.rotationDegrees(-front.toYRot());
        visible.clear();
        for (var m:marks) {
            if (m.status==Status.UNKNOWN || m.status==Status.OK) continue;
            int floor=m.slot.local().getY();
            if (layer>=0 && floor!=layer || !event.getFrustum().isVisible(m.box)) continue;
            // 最大阵列有 1936 格。整机视图重点画最先缺件的一层，其余保留外框、端口和冲突位置。
            boolean overview=layer<0 && total>240 && floor!=first && focus!=m;
            if (overview && m.status==Status.MISSING) {
                if (m.slot.part()==plan.unit) continue;
                if (m.slot.part()==Storage.Part.SHELL && m.slot.face()!=null) continue;
            }
            visible.add(m);
            if (m.status!=Status.MISSING || overview && m.slot.part()==Storage.Part.SHELL) continue;
            pose.pushPose();
            pose.translate(m.pos.getX()+.5-eye.x,m.pos.getY()+.5-eye.y,m.pos.getZ()+.5-eye.z);
            pose.mulPose(turn);
            pose.scale(.964f,.964f,.964f);
            pose.translate(-.5,-.5,-.5);
            float opacity=m==focus?.62f:m.slot.part()==Storage.Part.SHELL?.24f:.42f;
            for (var quad:quads(mc,plan.state(m.slot)))
                out.putBulkData(pose.last(),quad,.64f,.92f,1,opacity,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        buffers.endBatch(skin);
        var lines=buffers.getBuffer(RenderType.lines());
        if (layer<0) LevelRenderer.renderLineBox(pose,lines,bounds.move(-eye.x,-eye.y,-eye.z).inflate(.009),
                .37f,.93f,.87f,.68f);
        for (var m:visible) {
            int rgb=m.status!=Status.MISSING?0xff795d:
                    m.slot.part()==Storage.Part.PORT?0xffbb52:m.slot.part()==plan.unit?0x93f597:0x66e1ff;
            var box=m.box.move(-eye.x,-eye.y,-eye.z).inflate(m.status==Status.MISSING?-.02:.005);
            LevelRenderer.renderLineBox(pose,lines,box,(rgb>>16)/255f,((rgb>>8)&255)/255f,(rgb&255)/255f,m==focus?1:.65f);
        }
        if (layer<0 || layer==0) {
            var center=origin.below().getCenter().relative(front,.53).subtract(eye);
            var point=center.relative(front,.26);
            LevelRenderer.renderLineBox(pose,lines,new AABB(center,point).inflate(.075),1,.8f,.29f,1);
            LevelRenderer.renderLineBox(pose,lines,new AABB(point,point).inflate(.115),1,.8f,.29f,1);
        }
        buffers.endBatch(RenderType.lines());
    }
}
