package cn.miststar;

import com.mojang.blaze3d.platform.InputConstants;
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
        @Override public boolean isActive() {
            return (active() || StoragePlanProjection.active()) && KeyConflictContext.IN_GAME.isActive();
        }
        @Override public boolean conflicts(IKeyConflictContext other) {
            return other==this || KeyConflictContext.IN_GAME.conflicts(other);
        }
    };

    private enum Status {
        MISSING(0x66e1ff), WRONG(0xff795d), TURN(0xffb366), SEPARATE(0xff795d), INCOMPATIBLE(0xff795d), OUTSIDE(0xff795d),
        ROTOR(0xff795d), CLEARANCE(0xff795d), UNKNOWN(0xacb9c9), MATCH(0x71efab);
        final int rgb;
        Status(int rgb) { this.rgb=rgb; }
    }
    private record Part(Factories.Cell cell,Block block) {}
    private record Mark(BlockPos pos,Part part,Status status,AABB bounds) {
        Mark(BlockPos pos,Part part,Status status) { this(pos,part,status,new AABB(pos)); }
    }
    private final ClientLevel level;
    private final Factories.Plan plan;
    private final ComputeServer.Shape servers;
    private String blueprint;
    private final List<Factories.Cell> border;
    private final boolean ice;
    private final int tier;
    private final List<Part> parts=new ArrayList<>();
    private final List<Factories.Cell> emptySockets=new ArrayList<>();
    private final List<Mark> marks=new ArrayList<>();
    private Mark[] previous;
    private BlockPos lastOrigin;
    private Direction lastFacing;
    private final List<Mark> visibleMarks=new ArrayList<>();
    private final Map<Block,ItemStack> samples=new IdentityHashMap<>();
    private final Map<Block,List<BakedQuad>> frameModels=new IdentityHashMap<>();
    private final Map<BakedModel,List<BakedQuad>> models=new IdentityHashMap<>();
    private int left,right,back,top,layer=-1,missing,wrong,unknown,matches;
    private AABB extent;
    private BlockPos origin;
    private Direction facing;
    private boolean locked,manual;
    private Mark focus;

    private FactoryProjection(Minecraft mc,Factories.Plan plan,int coreTier,boolean ice,List<String> plugins) {
        this.level=mc.level;
        this.plan=plan;
        this.servers=null;
        this.border=plan.border();
        this.ice=ice || coreTier==6;
        this.facing=mc.player.getDirection().getOpposite();
        this.tier=this.ice?6:coreTier;
        String core=plan.core(tier);
        add(new Factories.Cell(0,0,0,core),core);
        for (var cell:plan.members()) add(cell,Factories.id(cell.part(),tier));
        if (rotor()) top=7;
        for (int i=0;i<plan.sockets().size();i++) {
            var slot=plan.sockets().get(i);
            String plugin=i<plugins.size() && i<plan.unlocked(tier)?plugins.get(i):"";
            if (!plugin.isEmpty()) {
                var block=BuiltInRegistries.BLOCK.get(Cocoon.id(plugin));
                if (block instanceof Factories.Module module && module.option()) {
                    int grade=this.ice?6:module.ice?tier:module.tier;
                    add(slot,Factories.id(module.part,grade));
                    continue;
                }
            }
            emptySockets.add(slot);
            if (i<plan.unlocked(tier)) top=Math.max(top,slot.y());
        }
    }

    private FactoryProjection(Minecraft mc,ComputeServer.Shape shape,int tier) {
        this.level=mc.level;
        this.plan=null;
        this.servers=shape;
        this.ice=tier==6;
        this.tier=tier;
        // 阵列以西北下角定位，按世界坐标从西到东、从北到南识别，单柜朝向不参与。
        this.facing=Direction.NORTH;
        border=new ArrayList<>();
        for (int y=-1;y<=shape.height;y++) for (int z=-1;z<=shape.width;z++) for (int x=-1;x<=shape.width;x++) {
            int outside=(x<0 || x==shape.width?1:0)+(y<0 || y==shape.height?1:0)+(z<0 || z==shape.width?1:0);
            // Cell 的横轴是朝向的左手侧，朝北时取负值才沿世界 +X。
            if (outside==0) {
                String id=shape.id(tier,x,y,z);
                add(new Factories.Cell(-x,y,z,id),id);
            } else if (outside==1) border.add(new Factories.Cell(-x,y,z,""));
        }
    }

    private FactoryProjection(Minecraft mc,String key) {
        level=mc.level;
        blueprint=key;
        plan=null;
        servers=null;
        border=List.of();
        facing=mc.player.getDirection().getOpposite();
        tier=0;
        ice=false;
        for (var cell:ExpeditionGuide.layout(key)) add(cell,cell.part());
    }

    static void start(String key) {
        var mc=Minecraft.getInstance();
        if (mc.level!=null && mc.player!=null && mc.player.isAlive()) show(mc,new FactoryProjection(mc,key));
    }

    private boolean rotor() { return plan!=null && plan.id().equals("wind"); }

    private void add(Factories.Cell cell,String id) {
        parts.add(new Part(cell,BuiltInRegistries.BLOCK.getOptional(Cocoon.id(id)).orElseThrow()));
        left=Math.min(left,cell.x());
        right=Math.max(right,cell.x());
        back=Math.max(back,cell.z());
        top=Math.max(top,cell.y());
    }

    static void start(Factories.Plan plan,int coreTier,boolean ice) {
        start(plan,coreTier,ice,List.of());
    }

    static void start(Factories.Plan plan,int coreTier,boolean ice,List<String> plugins) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || mc.player==null || !mc.player.isAlive()) return;
        show(mc,new FactoryProjection(mc,plan,coreTier,ice,plugins));
    }

    static void start(ComputeServer.Shape shape,int tier) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || mc.player==null || !mc.player.isAlive()) return;
        show(mc,new FactoryProjection(mc,shape,tier));
    }

    private static void show(Minecraft mc,FactoryProjection projection) {
        StoragePlanProjection.cancel();
        current=projection;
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
        StoragePlanProjection.unload(event.getLevel());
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
        if (p==null) {
            if (StoragePlanProjection.active())
                StoragePlanProjection.tick(pressed(stop),pressed(pin),pressed(rotate),pressed(cycle));
            return;
        }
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
        if (turn && p.servers==null) {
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
        if (servers!=null) {
            if (state.getBlock() instanceof ComputeServer.Unit unit && unit.tier==tier && state.getValue(ComputeServer.FORMED)
                    && level.getBlockEntity(pos) instanceof ComputeServer.Entity server && server.shape==servers)
                origin=server.origin;
            else origin=state.is(parts.getFirst().block) || state.canBeReplaced()?pos:pos.relative(hit.getDirection());
        } else if (blueprint!=null) {
            boolean head=state.is(parts.getFirst().block);
            if (head) origin=pos.below(parts.getFirst().cell.y());
            else if (RocketPlan.IDS.contains(blueprint) && state.is(Rocket.block("rocket_foundation"))) origin=pos;
            else origin=state.canBeReplaced()?pos:pos.relative(hit.getDirection());
            if (head && !manual) facing=state.getValue(Machines.FACING);
        } else if (state.getBlock() instanceof Machines.Housing housing && plan.accepts(state,housing.tier)) {
            origin=pos;
            if (!manual) facing=state.getValue(Machines.FACING);
        } else if (state.getBlock() instanceof Factories.Head head && head.part.equals(plan.id())) {
            if (!manual) facing=state.getValue(Machines.FACING);
            origin=pos.relative(facing.getClockWise());
        } else {
            origin=state.canBeReplaced()?pos:pos.relative(hit.getDirection());
        }
    }

    private Status inspect(Part part,BlockState state) {
        if (state==null) return Status.UNKNOWN;
        if (state.is(part.block)) {
            // 核心和专件要朝向同一面，附机、底座及改装模块只核对图中选定的方块
            boolean oriented=servers==null && (part==parts.getFirst() || part.block instanceof Factories.Head);
            return oriented && state.getValue(Machines.FACING)!=facing?Status.TURN:Status.MATCH;
        }
        return state.isAir() || state.canBeReplaced()?Status.MISSING:Status.WRONG;
    }

    private void refresh(Minecraft mc) {
        if (!locked) track(mc);
        marks.clear();
        focus=null;
        matches=missing=wrong=unknown=0;
        if (origin==null) return;
        boolean moved=facing!=lastFacing || !origin.equals(lastOrigin);
        if (previous==null) previous=new Mark[parts.size()];
        lastOrigin=origin;
        lastFacing=facing;
        // 大型站从后排接近时以最近的场地边界决定可见距离，不能只量到远端的核心。
        if (moved && (blueprint!=null || plan!=null && plan.id().equals("solar"))) {
            var across=facing.getCounterClockWise();
            extent=new AABB(origin.relative(across,left)).minmax(
                    new AABB(origin.relative(across,right).relative(facing,-back).above(top)));
        }
        var cursor=new BlockPos.MutableBlockPos();
        // 固定投影只复用坐标、包围盒与相同的标记。每刻仍查实际方块与加载状态。
        for (int i=0;i<parts.size();i++) {
            var part=parts.get(i);
            var last=previous[i];
            var pos=moved || last==null?part.cell.locate(cursor,origin,facing).immutable():last.pos;
            Status status=level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    ?Status.OUTSIDE:inspect(part,read(pos));
            switch (status) {
                case MATCH -> matches++;
                case MISSING -> missing++;
                case UNKNOWN -> unknown++;
                default -> wrong++;
            }
            if (last==null || moved) previous[i]=new Mark(pos,part,status);
            else if (last.status!=status) previous[i]=new Mark(pos,part,status,last.bounds);
            marks.add(previous[i]);
        }
        // 试装时未指定的插槽也检查冰制属性，不把错误模块误报成机组共用底座。
        for (var slot:emptySockets) {
            var pos=slot.locate(cursor,origin,facing);
            if (Factories.incompatibleOption(read(pos),ice)==null) continue;
            marks.add(new Mark(pos.immutable(),null,Status.INCOMPATIBLE));
            wrong++;
        }
        // 图纸边界已经去重。只保存冲突点，边界区块未同步时不提前报告完成。
        for (var edge:border) {
            var pos=edge.locate(cursor,origin,facing);
            var state=read(pos);
            if (state==null) unknown++;
            else if (servers!=null?state.getBlock() instanceof ComputeServer.Unit unit && unit.tier==tier
                    :state.getBlock() instanceof Factories.Module module && module.ice==ice
                    && (module instanceof Factories.Head || module.part.equals("bed"))) {
                marks.add(new Mark(pos.immutable(),null,Status.SEPARATE));
                wrong++;
            }
        }
        // 相邻的两组设备可能各自齐件却共用同一辅机或外侧底座
        if (plan!=null && complete()) {
            var issue=plan.problem(level,origin,facing,tier,cursor);
            if (issue!=null) {
                var shared=issue.locate(cursor,origin,facing).immutable();
                if (marks.removeIf(mark->mark.pos.equals(shared))) matches--;
                marks.add(new Mark(shared,null,Status.SEPARATE));
                wrong++;
            }
        }
        if (blueprint!=null && RocketPlan.IDS.contains(blueprint) && complete()) {
            var obstruction=RocketPlan.clearance(level,origin,facing,blueprint);
            if (obstruction!=null) {
                marks.add(new Mark(obstruction,null,Status.CLEARANCE));
                wrong++;
            }
        }
        if (rotor()) {
            var head=origin.relative(facing.getCounterClockWise());
            checkRotor(head.above(5));
            var center=head.relative(facing);
            for (int dx=-2;dx<=2;dx++) for (int y=3;y<=7;y++)
                checkRotor(center.relative(facing.getCounterClockWise(),dx).above(y));
        }
        var aim=mc.hitResult instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK?hit:null;
        var adjacent=aim==null?null:aim.getBlockPos().relative(aim.getDirection());
        int best=-1;
        for (var mark:marks) {
            if (mark.status==Status.MATCH || !visible(mark)) continue;
            int rank=mark.status==Status.MISSING?1:mark.status==Status.UNKNOWN?0:2;
            if (aim!=null && (mark.pos.equals(aim.getBlockPos()) || mark.pos.equals(adjacent))) rank+=4;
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

    static void drawHud(Minecraft mc,GuiGraphics g,int y) {
        if (active() && current.shown(mc)) current.hud(mc,g,y);
        else if (StoragePlanProjection.active()) StoragePlanProjection.drawHud(mc,g,y);
    }

    // 投影存续期间始终显示当前绑定，按西北角定位的机房没有旋转操作
    static Component controls(boolean locked,boolean server) {
        String mode=locked?"locked":"move";
        return server?Component.translatable("server.miststar.plan."+mode,
                pin.getTranslatedKeyMessage(),cycle.getTranslatedKeyMessage(),stop.getTranslatedKeyMessage())
                :text(mode,pin.getTranslatedKeyMessage(),rotate.getTranslatedKeyMessage(),
                cycle.getTranslatedKeyMessage(),stop.getTranslatedKeyMessage());
    }

    static float fitScale(GuiGraphics g,int y,int height,float scale) {
        // y 已包含扫描栏与环境面板的实际高度，底部给快捷栏和状态条留出空位
        return Math.min(scale,(g.guiHeight()-y-48f)/height);
    }

    private boolean shown(Minecraft mc) {
        return mc.level==level && mc.player!=null && mc.player==mc.getCameraEntity() && mc.screen==null && !mc.options.hideGui;
    }

    private void hud(Minecraft mc,GuiGraphics g,int y) {
        var font=mc.font;
        var title=servers!=null?servers.title():blueprint!=null?parts.getFirst().block.getName():Component.translatable("factory.miststar.plan."+plan.id());
        var direction=Component.translatable("direction.miststar."+facing.getName());
        var floor=layer<0?text("all"):Component.translatable("factory.miststar.plan.layer",layer+1,top+1);
        var mode=text(locked?"fixed":"follow");
        var heading=servers!=null?Component.translatable("server.miststar.plan.header",mode,floor)
                :text("header",mode,direction,floor);
        var info=origin==null?text("aim"):complete()?text("done"):unknown>0?text("unloaded"):text("count",missing,wrong);
        if (origin==null && servers!=null) info=Component.translatable("server.miststar.plan.aim");
        if (complete() && servers!=null && !ComputeServer.usable(tier)) info=Component.translatable("server.miststar.plan.display");
        if (complete() && plan!=null && tier<plan.tier()) info=Component.translatable("factory.miststar.plan.display",
                Machines.item(plan.core(plan.tier())).getDescription());
        int accent=complete()?0xff71efab:wrong>0?0xffff9070:0xff77e1fa;

        // 尽量让字形落在整数像素上，行宽不随准星指向的部件变化
        int gui=(int)mc.getWindow().getGuiScale();
        float scale=gui>=3?Math.round(gui*.8f)/(float)gui:1f;
        int width=Math.clamp((int)(g.guiWidth()*.36f/scale),138,186);
        int inner=width-16;
        String count=matches+" / "+parts.size();
        var names=font.split(title,inner-font.width(count)-6);
        var state=font.split(heading,inner);
        var status=font.split(info,inner);
        var detail=Component.empty();
        if (focus!=null && focus.status!=Status.UNKNOWN) {
            var name=focus.part==null?Component.empty():focus.part.block.getName();
            detail.append(switch (focus.status) {
                case SEPARATE -> servers!=null?Component.translatable("server.miststar.plan.gap"):text("gap");
                case INCOMPATIBLE -> Component.translatable("factory.miststar.plan.module_match");
                case ROTOR -> text("rotor");
                case CLEARANCE -> Component.translatable("pda.miststar.build_clearance");
                case OUTSIDE -> text("outside");
                case TURN -> text("turn",name,direction);
                case MISSING -> text("add",name);
                default -> text("replace",name);
            });
            detail.append("\n"+focus.pos.toShortString());
        }
        var target=font.split(detail,inner);
        var keys=font.split(controls(locked,servers!=null),inner);
        int h=18+(names.size()+state.size()+status.size()+target.size()+keys.size())*11;
        scale=fitScale(g,y,h,scale);
        if (scale<=0) return;
        g.pose().pushPose();
        g.pose().translate(6,y,0);
        g.pose().scale(scale,scale,1);
        g.fillGradient(0,0,width,h,0xd00a2334,0xae051322);
        g.fill(0,0,2,h,accent);
        g.fill(2,0,width,1,0x6653b5c7);
        g.drawString(font,count,width-8-font.width(count),5,accent,false);
        int row=5;
        for (var line:names) {
            g.drawString(font,line,8,row,0xffedfaff,false);
            row+=11;
        }
        g.fill(8,row,width-8,row+2,0xaa345467);
        g.fill(8,row,8+inner*matches/parts.size(),row+2,accent);
        row+=6;
        for (var line:state) {
            g.drawString(font,line,8,row,0xffafd4e4,false);
            row+=11;
        }
        for (var line:status) {
            g.drawString(font,line,8,row,accent,false);
            row+=11;
        }
        for (var line:target) {
            g.drawString(font,line,8,row,0xffedfaff,false);
            row+=11;
        }
        g.fill(8,row+1,width-8,row+2,0x6653b5c7);
        row+=5;
        for (var line:keys) {
            g.drawString(font,line,8,row,0xffb2cedb,false);
            row+=11;
        }
        g.pose().popPose();
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (!active() || current.origin==null || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc=Minecraft.getInstance();
        if (current.shown(mc)) current.draw(mc,event);
    }

    private List<BakedQuad> quads(Minecraft mc,Block block) {
        // 镜阵的同款底座只查询一次模型。下一帧仍解析当前模型，资源重载后不会沿用旧图集。
        var ready=frameModels.get(block);
        if (ready!=null) return ready;
        var model=mc.getItemRenderer().getModel(samples.computeIfAbsent(block,ItemStack::new),level,mc.player,0);
        if (models.size()>32) models.clear();
        var quads=models.computeIfAbsent(model,m->{
            var faces=new ArrayList<BakedQuad>();
            var random=RandomSource.create(42);
            for (var face:Direction.values()) faces.addAll(m.getQuads(null,face,random,ModelData.EMPTY,null));
            faces.addAll(m.getQuads(null,null,random,ModelData.EMPTY,null));
            return faces;
        });
        frameModels.put(block,quads);
        return quads;
    }

    private void draw(Minecraft mc,RenderLevelStageEvent event) {
        var eye=event.getCamera().getPosition();
        if ((extent==null?origin.distToCenterSqr(eye):extent.distanceToSqr(eye))>48*48) return;
        var pose=new PoseStack();
        var buffers=mc.renderBuffers().bufferSource();
        RenderType skin=RenderType.entityTranslucentCull(InventoryMenu.BLOCK_ATLAS);
        var out=buffers.getBuffer(skin);
        visibleMarks.clear();
        frameModels.clear();
        var turn=Axis.YP.rotationDegrees(-facing.toYRot());
        for (var mark:marks) {
            if (!visible(mark) || mark.status==Status.UNKNOWN || !event.getFrustum().isVisible(mark.bounds)) continue;
            visibleMarks.add(mark);
            if (mark.status!=Status.MISSING) continue;
            var pos=mark.pos;
            pose.pushPose();
            pose.translate(pos.getX()+.5-eye.x,pos.getY()+.5-eye.y,pos.getZ()+.5-eye.z);
            pose.mulPose(turn);
            pose.scale(.963f,.963f,.963f);
            pose.translate(-.5,-.5,-.5);
            float alpha=mark==focus?.55f:mark.part.cell.y()==0?.32f:.21f;
            for (var quad:quads(mc,mark.part.block))
                out.putBulkData(pose.last(),quad,.55f,.91f,1,alpha,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        buffers.endBatch(skin);
        var lines=buffers.getBuffer(RenderType.lines());
        if (rotor() && (layer<0 || layer>=3)) {
            var middle=origin.relative(facing.getCounterClockWise()).relative(facing);
            int low=layer<0?3:layer,high=layer<0?7:layer;
            var area=new AABB(middle.relative(facing.getClockWise(),2).above(low)).minmax(
                    new AABB(middle.relative(facing.getCounterClockWise(),2).above(high)));
            LevelRenderer.renderLineBox(pose,lines,area.move(-eye.x,-eye.y,-eye.z),1,.79f,.36f,.68f);
            if (layer<0 || layer==5) LevelRenderer.renderLineBox(pose,lines,
                    new AABB(middle.relative(facing.getOpposite()).above(5)).move(-eye.x,-eye.y,-eye.z),1,.79f,.36f,.68f);
        }
        for (var mark:visibleMarks) {
            int color=mark.status.rgb;
            var bounds=mark.bounds.move(-eye.x,-eye.y,-eye.z);
            boolean installed=mark.status==Status.MATCH;
            boolean anchor=blueprint==null?mark.pos.equals(origin):mark.part==parts.getFirst();
            if (!installed || complete() || anchor)
                LevelRenderer.renderLineBox(pose,lines,bounds.inflate(mark.status==Status.MISSING?-.02:.005),
                        (color>>16)/255f,((color>>8)&255)/255f,(color&255)/255f,installed?.36f:mark==focus?1:.72f);
            if (servers==null && anchor) {
                var center=mark.pos.getCenter().relative(facing,.53).subtract(eye);
                var point=center.relative(facing,.26);
                LevelRenderer.renderLineBox(pose,lines,new AABB(center,point).inflate(.075),1,.8f,.29f,1);
                LevelRenderer.renderLineBox(pose,lines,new AABB(point,point).inflate(.115),1,.8f,.29f,1);
            }
        }
        buffers.endBatch(RenderType.lines());
    }
}
