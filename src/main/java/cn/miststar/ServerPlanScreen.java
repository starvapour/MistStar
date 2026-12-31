package cn.miststar;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

// 整机预览使用成形模型，分层图和材料表与世界中的阵列共用同一份逐格布局。
final class ServerPlanScreen extends Screen {
    private static final int WIDTH=304,HEIGHT=220;
    private final Screen previous;
    final PdaIcons ingredients=new PdaIcons();
    private final PlanPick pick=new PlanPick();
    private Component modelTip;
    private record Material(ItemStack stack,Component name,int count) {}
    private final List<Material> materials=new ArrayList<>();
    private ComputeServer.Shape shape=ComputeServer.Shape.CLUSTER;
    private int tier,left,top,layer=-1;
    private float pitch,yaw,zoom;
    private boolean dragging;

    static void open(Screen previous,int tier) {
        Minecraft.getInstance().setScreen(new ServerPlanScreen(previous,tier));
    }

    private ServerPlanScreen(Screen previous,int tier) {
        super(Component.translatable("atlas.miststar.machine_server"));
        this.previous=previous;
        this.tier=tier;
        reset();
    }

    private static Component label(String key) {
        return Component.translatable("server.miststar.plan."+key);
    }

    private static Component common(String key,Object... args) {
        return Component.translatable("factory.miststar.plan."+key,args);
    }

    private void reset() {
        pitch=26;
        yaw=-31;
        zoom=1;
        layer=-1;
        dragging=false;
        countMaterials();
    }

    private void toggle() {
        shape=shape==ComputeServer.Shape.CLUSTER?ComputeServer.Shape.CENTER:ComputeServer.Shape.CLUSTER;
        reset();
    }

    private void cycle(int step) {
        int next=Math.floorMod(layer+step+1,shape.height+1)-1;
        if (next<0) {
            reset();
            return;
        }
        // 初次切入分层图时上北下南，逐层切换保留同一查看角度。
        if (layer<0) {
            pitch=68;
            yaw=0;
            zoom=1;
        }
        layer=next;
        countMaterials();
    }

    private void countMaterials() {
        materials.clear();
        var counts=new LinkedHashMap<String,Integer>();
        for (int y=0;y<shape.height;y++) {
            if (layer>=0 && layer!=y) continue;
            for (int z=0;z<shape.width;z++) for (int x=0;x<shape.width;x++)
                counts.merge(shape.id(tier,x,y,z),1,Integer::sum);
        }
        counts.forEach((id,count)->materials.add(new Material(MachineGuide.item(id).getDefaultInstance(),
                Component.translatable("atlas.miststar."+MachineGuide.source(id)),count)));
    }

    private void center(GuiGraphics g,Component text,int x,int y,int width,int color) {
        float size=Math.min(1f,(float)width/Math.max(1,font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x,y+4*(1-size),0);
        g.pose().scale(size,size,1);
        g.drawCenteredString(font,text,0,0,color);
        g.pose().popPose();
    }

    private void button(int x,int y,int w,Component label,Runnable action) {
        addRenderableWidget(Button.builder(label,b->action.run()).bounds(left+x,top+y,w,19).build());
    }

    @Override protected void init() {
        left=(width-WIDTH)/2;
        top=(height-HEIGHT)/2;
        button(7,7,19,Component.literal("<"),this::toggle);
        button(253,7,19,Component.literal(">"),this::toggle);
        button(278,7,19,Component.literal("×"),this::onClose);
        button(7,32,51,common("reset"),this::reset);
        button(61,32,17,Component.literal("<"),()->cycle(-1));
        button(146,32,17,Component.literal(">"),()->cycle(1));
        button(206,196,91,common("project"),()->FactoryProjection.start(shape,tier));
    }

    @Override public void renderBackground(GuiGraphics g,int x,int y,float delta) {
        ingredients.begin();
        g.fill(0,0,width,height,0x9a121820);
        g.pose().pushPose();
        g.pose().translate(left,top,0);
        g.fill(0,0,WIDTH,HEIGHT,0xff222222);
        g.fill(1,1,WIDTH-1,HEIGHT-1,0xff535353);
        g.fill(1,1,WIDTH-2,HEIGHT-2,0xffffffff);
        g.fill(2,2,WIDTH-2,HEIGHT-2,0xffc6c6c6);
        g.fill(5,5,299,28,0xff354654);
        center(g,shape.title().copy().append("   "+shape.width+" × "+shape.width+" × "+shape.height),139,12,218,0xffeffaff);
        g.fill(78,32,146,51,0xff354654);
        center(g,layer<0?common("whole"):common("layer",layer+1,shape.height),112,37,66,0xfff1ffff);
        g.fillGradient(7,53,163,191,0xff223241,0xff122633);
        preview(g,delta,x-left,y-top);
        center(g,common("gesture"),85,179,152,0xffc7efe7);
        g.fill(166,32,167,191,0xff909090);
        var selected=PdaMachinePreview.sample("machine_server",tier);
        g.fill(170,32,297,57,0xff354654);
        center(g,label("rules"),233,35,123,0xffd0edf9);
        center(g,label("orientation"),233,46,123,0xffd0edf9);
        g.fill(170,59,297,79,0xff233644);
        ingredients.draw(g,selected,172,61);
        ingredients.mark(g,selected,188,59,109,20);
        center(g,selected.getHoverName(),243,65,104,0xffecfdff);
        int hover=tierAt(x,y);
        for (int i=0;i<7;i++) {
            int u=170+i*18;
            g.fill(u,80,u+18,98,i==hover?0xffffffff:i==tier?0xffffc674:0xff294757);
            g.fill(u+1,81,u+17,97,i==tier?0xff346581:0xff081923);
            ingredients.draw(g,PdaMachinePreview.sample("machine_server",i),u+1,81);
        }
        g.fill(170,101,297,113,0xff354654);
        center(g,label(layer<0?"materials":"layer_materials"),233,103,123,0xffeffaff);
        int row=114;
        for (var part:materials) {
            boolean over=x-left>=170 && x-left<297 && y-top>=row && y-top<row+18;
            g.fill(170,row,297,row+18,over?0xffd0f1ff:0xffe4e8eb);
            ingredients.draw(g,part.stack,171,row+1);
            ingredients.mark(g,part.stack,188,row,109,18);
            float size=Math.min(1f,82f/Math.max(1,font.width(part.name)));
            g.pose().pushPose();
            g.pose().translate(190,row+9-4*size,0);
            g.pose().scale(size,size,1);
            g.drawString(font,part.name,0,0,0xff173c57,false);
            g.pose().popPose();
            String amount="×"+part.count;
            g.drawString(font,amount,294-font.width(amount),row+5,0xff173c57,false);
            row+=19;
        }
        if (layer>=0) {
            g.fill(170,row+1,297,190,0xff354654);
            center(g,label("placement"),233,row+7,123,0xffd0edf9);
            center(g,label("clearance"),233,row+21,123,0xffd0edf9);
        }
        g.fill(7,192,297,193,0xff858585);
        g.fill(7,196,203,215,0xff354654);
        var hint=ComputeServer.usable(tier)?label("ports"):label("display");
        center(g,hint,106,201,191,0xfffbffff);
        g.pose().popPose();
    }

    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        super.render(g,x,y,delta);
        int hover=tierAt(x,y);
        if (modelTip!=null) g.renderTooltip(font,font.split(modelTip,171),x,y);
        else if (hover>=0) g.renderTooltip(font,PdaMachinePreview.sample("machine_server",hover),x,y);
        else if (x-left>=170 && x-left<297 && y-top>=59 && y-top<79)
            g.renderTooltip(font,PdaMachinePreview.sample("machine_server",tier),x,y);
        else if (x-left>=170 && x-left<297 && y-top>=114) {
            int index=(y-top-114)/19;
            if (index<materials.size() && (y-top-114)%19<18)
                g.renderTooltip(font,materials.get(index).stack,x,y);
        }
    }

    private void preview(GuiGraphics g,float delta,int mx,int my) {
        var pose=g.pose();
        g.flush();
        g.enableScissor(left+8,top+54,left+162,top+176);
        PlanPreview.rotate(pose,85,shape.width,layer<0?shape.height:1,shape.width,zoom,pitch,yaw);
        pose.translate(-shape.width*.5,layer<0?-shape.height*.5:-.5,-shape.width*.5);
        var buffers=pick.begin(g.bufferSource(),left,top,162,mx,my,dragging);
        if (layer<0) {
            ComputeServerRenderer.preview(tier,shape,minecraft.player.tickCount+delta,pose,buffers,
                    LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
        } else {
            for (int x=0;x<shape.width;x++) for (int z=0;z<shape.width;z++) {
                var state=BuiltInRegistries.BLOCK.get(Cocoon.id(shape.id(tier,x,layer,z)))
                        .defaultBlockState().setValue(Machines.FACING,Direction.SOUTH);
                pose.pushPose();
                pose.translate(x+.025,.025,z+.025);
                pose.scale(.95f,.95f,.95f);
                minecraft.getBlockRenderer().renderSingleBlock(state,pose,buffers,
                        LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
        var point=pick.finish(pose);
        modelTip=null;
        if (point!=null) {
            int x=Math.clamp((int)Math.floor(point.x),0,shape.width-1);
            int y=layer<0?Math.clamp((int)Math.floor(point.y),0,shape.height-1):layer;
            int z=Math.clamp((int)Math.floor(point.z),0,shape.width-1);
            modelTip=MachineGuide.item(shape.id(tier,x,y,z)).getDefaultInstance().getHoverName();
        }
        pose.popPose();
        g.flush();
        g.disableScissor();
    }

    private int tierAt(double x,double y) {
        return x>=left+170 && x<left+296 && y>=top+80 && y<top+98?(int)(x-left-170)/18:-1;
    }

    private boolean model(double x,double y) {
        return x>=left+7 && x<left+163 && y>=top+53 && y<top+191;
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        int selected=tierAt(x,y);
        if (button==0 && selected>=0) {
            tier=selected;
            countMaterials();
            return true;
        }
        if (model(x,y)) {
            if (button==0) dragging=true;
            else if (button==1) reset();
            return true;
        }
        return super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (!dragging || button!=0) return super.mouseDragged(x,y,button,dx,dy);
        yaw+=dx*1.4f;
        pitch=Math.clamp(pitch+(float)dy*1.25f,-89f,89f);
        return true;
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        dragging=false;
        return super.mouseReleased(x,y,button);
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (vertical==0) return true;
        if (model(x,y) && !hasShiftDown()) zoom=Math.clamp(zoom*(float)Math.pow(1.15,vertical),.5f,3f);
        else cycle(vertical>0?1:-1);
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (minecraft.options.keyInventory.matches(key,scan)) onClose();
        else if (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT) toggle();
        else if (key==GLFW.GLFW_KEY_UP || key==GLFW.GLFW_KEY_DOWN) cycle(key==GLFW.GLFW_KEY_UP?1:-1);
        else return super.keyPressed(key,scan,modifiers);
        return true;
    }

    @Override public void onClose() { minecraft.setScreen(previous); }
    @Override public boolean isPauseScreen() { return false; }
}
