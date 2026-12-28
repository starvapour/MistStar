package cn.miststar;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashSet;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.lwjgl.glfw.GLFW;

// 仅客户端使用的装配图。只读取已经同步的方块状态，不改世界，不向服务器模拟放置
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class FactoryProjection {
    private static final String PREFIX="projection.miststar.";
    private static FactoryProjection current;
    private static KeyMapping pin,rotate,cycle,stop;
    private static final IKeyConflictContext CONTEXT=new IKeyConflictContext() {
        @Override public boolean isActive() { return active() && KeyConflictContext.IN_GAME.isActive(); }
        @Override public boolean conflicts(IKeyConflictContext other) {
            return other==this || KeyConflictContext.IN_GAME.conflicts(other);
        }
    };

    private enum Status {
        MISSING(0x66e1ff), WRONG(0xff795d), TURN(0xffb366), SEPARATE(0xff795d), OUTSIDE(0xff795d),
        ROTOR(0xff795d), UNKNOWN(0xacb9c9), MATCH(0x71efab);
        final int rgb;
        Status(int rgb) { this.rgb=rgb; }
    }
    private record Part(Factories.Cell cell,Block block,int socket) {}
    private record Mark(BlockPos pos,Part part,Status status) {}
    private final ClientLevel level;
    private final Factories.Plan plan;
    private final boolean ice;
    private final List<Part> parts=new ArrayList<>();
    private final List<Mark> marks=new ArrayList<>();
    private final Map<BakedModel,List<BakedQuad>> models=new IdentityHashMap<>();
    private int top,layer=-1,missing,wrong,unknown,matches;
    private BlockPos origin;
    private Direction facing;
    private boolean locked,manual;
    private Mark focus;

    private FactoryProjection(Minecraft mc,Factories.Plan plan,int coreTier,boolean ice,List<String> plugins) {
        this.level=mc.level;
        this.plan=plan;
        this.ice=ice;
        this.facing=mc.player.getDirection().getOpposite();
        int tier=ice?6:Math.clamp(coreTier,plan.tier(),5);
        String core=ice?plan.core(true):MachineGuide.TIERS.get(tier)+"_"+plan.kind();
        add(new Factories.Cell(0,0,0,core),core,-1);
        String prefix=ice?"ice_factory_":"factory_";
        for (var cell:plan.members()) add(cell,prefix+cell.part(),-1);
        if (plan.id().equals("wind")) top=7;
        for (int i=0;i<Math.min(plugins.size(),plan.unlocked(tier));i++) {
            String plugin=plugins.get(i);
            if ("drive".equals(plugin) || "return".equals(plugin) || "catch".equals(plugin))
                add(plan.sockets().get(i),prefix+plugin,i);
        }
    }

    private void add(Factories.Cell cell,String id,int socket) {
        parts.add(new Part(cell,BuiltInRegistries.BLOCK.getOptional(Cocoon.id(id)).orElseThrow(),socket));
        top=Math.max(top,cell.y());
    }

    static void start(Factories.Plan plan,int coreTier,boolean ice) {
        start(plan,coreTier,ice,List.of());
    }

    static void start(Factories.Plan plan,int coreTier,boolean ice,List<String> plugins) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || mc.player==null || !mc.player.isAlive()) return;
        current=new FactoryProjection(mc,plan,coreTier,ice,plugins);
        if (mc.player.containerMenu!=mc.player.inventoryMenu) mc.player.closeContainer();
        else if (mc.screen!=null) mc.setScreen(null);
        current.refresh(mc);
    }

    static boolean active() { return current!=null; }
    static boolean locked() { return active() && current.locked; }
    static BlockPos origin() { return active()?current.origin:null; }
    static Direction facing() { return active()?current.facing:null; }
    static int layer() { return active()?current.layer:-1; }
    static int missing() { return active()?current.missing:0; }
    static int wrong() { return active()?current.wrong:0; }
    static boolean complete() {
        return active() && current.origin!=null && current.matches==current.parts.size()
                && current.wrong==0 && current.unknown==0;
    }
    static void cancel() { current=null; }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (active() && event.getLevel()==current.level) cancel();
    }

    private static KeyMapping key(RegisterKeyMappingsEvent event,String id,int code) {
        var mapping=new KeyMapping("key.miststar.projection."+id,CONTEXT,InputConstants.Type.KEYSYM,code,"key.categories.gameplay");
        event.register(mapping);
        return mapping;
    }

    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) {
        pin=key(event,"pin",GLFW.GLFW_KEY_K);
        rotate=key(event,"rotate",GLFW.GLFW_KEY_RIGHT);
        cycle=key(event,"layer",GLFW.GLFW_KEY_UP);
        stop=key(event,"stop",GLFW.GLFW_KEY_BACKSPACE);
    }

    private static boolean pressed(KeyMapping key) {
        if (key==null || !key.consumeClick()) return false;
        while (key.consumeClick()) {}
        return true;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var p=current;
        if (p==null) return;
        var mc=Minecraft.getInstance();
        if (mc.level!=p.level || mc.player==null || !mc.player.isAlive()) {
            cancel();
            return;
        }
        boolean end=pressed(stop),move=pressed(pin),turn=pressed(rotate),next=pressed(cycle);
        if (mc.screen!=null || mc.getCameraEntity()!=mc.player) return;
        if (end) {
            cancel();
            return;
        }
        if (move && p.origin!=null) p.locked=!p.locked;
        if (turn) {
            p.facing=p.facing.getClockWise();
            p.manual=true;
        }
        if (next) p.layer=p.layer==p.top?-1:p.layer+1;
        p.refresh(mc);
    }

    private BlockState read(BlockPos pos) {
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return chunk==null?null:chunk.getBlockState(pos);
    }

    private void track(Minecraft mc) {
        origin=null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType()!=HitResult.Type.BLOCK) return;
        var pos=hit.getBlockPos();
        var state=read(pos);
        if (state==null) return;
        if (plan.accepts(state,ice)
                || state.getBlock() instanceof Machines.Processor processor && processor.kind.equals(plan.kind())
                || state.getBlock() instanceof GridPower.Unit unit && unit.kind.equals(plan.kind())) {
            origin=pos;
            if (!manual) facing=state.getValue(Machines.FACING);
        } else if (state.getBlock() instanceof Factories.Head head && head.ice==ice && head.part.equals(plan.id())) {
            if (!manual) facing=state.getValue(Machines.FACING);
            origin=pos.relative(facing.getClockWise());
        } else {
            origin=state.canBeReplaced()?pos:pos.relative(hit.getDirection());
        }
    }

    private Status inspect(Part part,BlockState state,int available) {
        if (state==null) return Status.UNKNOWN;
        if (part.cell.x()==0) {
            if (plan.accepts(state,ice)) {
                if (state.getValue(Machines.FACING)!=facing) return Status.TURN;
                if (parts.getLast().socket>=available) return Status.WRONG;
                return Status.MATCH;
            }
        } else if (state.is(part.block)) {
            return part.block instanceof Factories.Head && state.getValue(Machines.FACING)!=facing?Status.TURN:Status.MATCH;
        }
        return state.isAir() || state.canBeReplaced()?Status.MISSING:Status.WRONG;
    }

    private void refresh(Minecraft mc) {
        if (!locked) track(mc);
        marks.clear();
        focus=null;
        matches=missing=wrong=unknown=0;
        if (origin==null) return;
        BlockState core=read(origin);
        int available=core!=null && core.getBlock() instanceof Machines.Housing h?plan.unlocked(h.tier):0;
        var cursor=new BlockPos.MutableBlockPos();
        for (var part:parts) {
            var pos=part.cell.locate(cursor,origin,facing).immutable();
            Status status=level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    ?Status.OUTSIDE:inspect(part,read(pos),available);
            switch (status) {
                case MATCH -> matches++;
                case MISSING -> missing++;
                case UNKNOWN -> unknown++;
                default -> wrong++;
            }
            marks.add(new Mark(pos,part,status));
        }
        // 与服务端使用同一条留缝规则。边界区块未同步时不提前报告完成
        var seen=new HashSet<BlockPos>();
        for (var edge:plan.border()) {
            var pos=edge.locate(cursor,origin,facing).immutable();
            if (!seen.add(pos) || pos.equals(origin)) continue;
            var state=read(pos);
            if (state==null) unknown++;
            else if (state.getBlock() instanceof Factories.Module module && module.ice==ice
                    && (module instanceof Factories.Head || module.part.equals("bed"))) {
                marks.add(new Mark(pos,null,Status.SEPARATE));
                wrong++;
            }
        }
        if (plan.id().equals("wind")) {
            var head=origin.relative(facing.getCounterClockWise());
            checkRotor(head.above(5));
            var center=head.relative(facing);
            for (int dx=-2;dx<=2;dx++) for (int y=3;y<=7;y++)
                checkRotor(center.relative(facing.getCounterClockWise(),dx).above(y));
        }
        var aim=mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK?hit:null;
        int best=-1;
        for (var mark:marks) {
            if (mark.status==Status.MATCH || !visible(mark)) continue;
            int rank=mark.status==Status.MISSING?1:mark.status==Status.UNKNOWN?0:2;
            if (aim!=null && (mark.pos.equals(aim.getBlockPos()) || mark.pos.equals(aim.getBlockPos().relative(aim.getDirection())))) rank+=4;
            if (rank>best) {
                best=rank;
                focus=mark;
            }
        }
    }

    private void checkRotor(BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
            marks.add(new Mark(pos,null,Status.OUTSIDE));
            wrong++;
            return;
        }
        var state=read(pos);
        if (state==null) unknown++;
        else if (!state.isAir()) {
            marks.add(new Mark(pos,null,Status.ROTOR));
            wrong++;
        }
    }

    private boolean visible(Mark mark) { return layer<0 || mark.pos.getY()-origin.getY()==layer; }

    private static Component text(String key,Object... args) {
        return Component.translatable(PREFIX+key,args);
    }

    @SubscribeEvent public static void layers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(Cocoon.id("factory_projection"),(graphics,delta)->{
            var mc=Minecraft.getInstance();
            if (active() && current.shown(mc)) current.hud(mc,graphics);
        });
    }

    private boolean shown(Minecraft mc) {
        return mc.level==level && mc.player!=null && mc.player==mc.getCameraEntity() && mc.screen==null && !mc.options.hideGui;
    }

    private void hud(Minecraft mc,GuiGraphics g) {
        var title=Component.translatable("factory.miststar.plan."+plan.id());
        var direction=Component.translatable("direction.miststar."+facing.getName());
        var floor=layer<0?text("all"):Component.translatable("factory.miststar.plan.layer",layer+1,top+1);
        var header=text("header",title,direction,floor,matches,parts.size());
        var info=origin==null?text("aim"):complete()?text("done"):unknown>0?text("unloaded"):text("count",missing,wrong);
        if (focus!=null && focus.status!=Status.UNKNOWN) {
            var p=focus.pos;
            var name=focus.part==null?Component.empty():focus.part.block.getName();
            var detail=switch (focus.status) {
                case SEPARATE -> text("gap");
                case ROTOR -> text("rotor");
                case OUTSIDE -> text("outside");
                case TURN -> text("turn",name,direction);
                case MISSING -> text("add",name);
                default -> text("replace",name);
            };
            info=Component.empty().append(info).append("   ").append(detail).append("  "+p.getX()+" "+p.getY()+" "+p.getZ());
        }
        var controls=text(locked?"locked":"move",pin.getTranslatedKeyMessage(),rotate.getTranslatedKeyMessage(),
                cycle.getTranslatedKeyMessage(),stop.getTranslatedKeyMessage());
        int width=Math.max(mc.font.width(header),Math.max(mc.font.width(info),mc.font.width(controls)))+20;
        float scale=Math.min(1f,(g.guiWidth()-12f)/width);
        int accent=complete()?0xff71efab:wrong>0?0xffff9070:0xff77e1fa;
        g.pose().pushPose();
        g.pose().translate((g.guiWidth()-width*scale)*.5f,Math.max(7,g.guiHeight()-79-43*scale),0);
        g.pose().scale(scale,scale,1);
        g.fillGradient(0,0,width,43,0xe00a1a25,0xc306111a);
        g.fill(0,0,2,43,accent);
        g.fill(2,0,width,1,0x70678ca6);
        g.drawString(mc.font,header,9,5,0xffedfaff,false);
        g.drawString(mc.font,info,9,17,accent,false);
        g.drawString(mc.font,controls,9,30,0xffc0d3df,false);
        g.pose().popPose();
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (!active() || current.origin==null || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc=Minecraft.getInstance();
        if (current.shown(mc)) current.draw(mc,event);
    }

    private List<BakedQuad> quads(Minecraft mc,Block block) {
        var model=mc.getItemRenderer().getModel(new ItemStack(block),level,mc.player,0);
        if (models.size()>32) models.clear();
        return models.computeIfAbsent(model,m->{
            var faces=new ArrayList<BakedQuad>();
            var random=RandomSource.create(42);
            for (var face:Direction.values()) faces.addAll(m.getQuads(null,face,random,ModelData.EMPTY,null));
            faces.addAll(m.getQuads(null,null,random,ModelData.EMPTY,null));
            return faces;
        });
    }

    private void draw(Minecraft mc,RenderLevelStageEvent event) {
        var eye=event.getCamera().getPosition();
        if (origin.distToCenterSqr(eye)>48*48) return;
        var pose=new PoseStack();
        var buffers=mc.renderBuffers().bufferSource();
        RenderType skin=RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS);
        var out=buffers.getBuffer(skin);
        for (var mark:marks) {
            if (!visible(mark) || mark.status!=Status.MISSING || !event.getFrustum().isVisible(new AABB(mark.pos))) continue;
            var pos=mark.pos;
            pose.pushPose();
            pose.translate(pos.getX()+.5-eye.x,pos.getY()+.5-eye.y,pos.getZ()+.5-eye.z);
            pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
            pose.scale(.963f,.963f,.963f);
            pose.translate(-.5,-.5,-.5);
            float alpha=mark==focus?.55f:mark.part.cell.y()==0?.32f:.21f;
            for (var quad:quads(mc,mark.part.block))
                out.putBulkData(pose.last(),quad,.55f,.91f,1,alpha,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        buffers.endBatch(skin);
        var lines=buffers.getBuffer(RenderType.lines());
        if (plan.id().equals("wind") && (layer<0 || layer>=3)) {
            var middle=origin.relative(facing.getCounterClockWise()).relative(facing);
            int low=layer<0?3:layer,high=layer<0?7:layer;
            var area=new AABB(middle.relative(facing.getClockWise(),2).above(low)).minmax(
                    new AABB(middle.relative(facing.getCounterClockWise(),2).above(high)));
            LevelRenderer.renderLineBox(pose,lines,area.move(-eye.x,-eye.y,-eye.z),1,.79f,.36f,.68f);
            if (layer<0 || layer==5) LevelRenderer.renderLineBox(pose,lines,
                    new AABB(middle.relative(facing.getOpposite()).above(5)).move(-eye.x,-eye.y,-eye.z),1,.79f,.36f,.68f);
        }
        for (var mark:marks) {
            if (!visible(mark) || mark.status==Status.UNKNOWN || !event.getFrustum().isVisible(new AABB(mark.pos))) continue;
            int color=mark.status.rgb;
            var bounds=new AABB(mark.pos).move(-eye.x,-eye.y,-eye.z);
            boolean installed=mark.status==Status.MATCH;
            if (!installed || complete() || mark.pos.equals(origin))
                LevelRenderer.renderLineBox(pose,lines,bounds.inflate(mark.status==Status.MISSING?-.02:.005),
                        (color>>16)/255f,((color>>8)&255)/255f,(color&255)/255f,installed?.36f:mark==focus?1:.72f);
            if (mark.pos.equals(origin)) {
                var center=origin.getCenter().relative(facing,.53).subtract(eye);
                var point=center.relative(facing,.26);
                LevelRenderer.renderLineBox(pose,lines,new AABB(center,point).inflate(.075),1,.8f,.29f,1);
                LevelRenderer.renderLineBox(pose,lines,new AABB(point,point).inflate(.115),1,.8f,.29f,1);
            }
        }
        buffers.endBatch(RenderType.lines());
    }
}
