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
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.glfw.GLFW;

final class ExpeditionPlanScreen extends Screen {
    private static final int ROWS=7;
    private record Piece(Factories.Cell cell,BlockState state) {}
    private record Entry(ItemStack stack,int amount) {}
    private final Screen parent;
    private final String key;
    private final List<Piece> pieces=new ArrayList<>();
    private final List<Entry> materials=new ArrayList<>();
    final PdaIcons ingredients=new PdaIcons();
    private final PlanPick pick=new PlanPick();
    private int left,top,layer=-1,scroll,w,h,d;
    private float yaw=-32,pitch=26,zoom=1;
    private boolean drag;
    private Component tip;

    static void open(Screen parent,String key) {
        Minecraft.getInstance().setScreen(new ExpeditionPlanScreen(parent,key));
    }

    private ExpeditionPlanScreen(Screen parent,String key) {
        super(Component.translatable("atlas.miststar."+key));
        this.parent=parent;
        this.key=key;
        for (var cell:ExpeditionGuide.layout(key)) {
            var state=BuiltInRegistries.BLOCK.get(Cocoon.id(cell.part())).defaultBlockState();
            if (state.hasProperty(Machines.FACING)) state=state.setValue(Machines.FACING,Direction.SOUTH);
            pieces.add(new Piece(cell,state));
            w=Math.max(w,2*Math.abs(cell.x())+1);
            h=Math.max(h,cell.y()+1);
            d=Math.max(d,cell.z()+1);
        }
        select(-1);
    }

    private void select(int value) {
        layer=value>h-1?-1:value< -1?h-1:value;
        scroll=0;
        materials.clear();
        var counts=new LinkedHashMap<String,Integer>();
        for (var p:pieces) if (layer<0 || p.cell.y()==layer) counts.merge(p.cell.part(),1,Integer::sum);
        counts.forEach((id,n)->materials.add(new Entry(new ItemStack(MachineGuide.item(id)),n)));
    }

    private void reset() {
        drag=false;
        pitch=26;
        yaw=-32;
        zoom=1;
        select(-1);
    }

    private static Component label(String id,Object... args) {
        return Component.translatable("factory.miststar.plan."+id,args);
    }

    private void button(int x,int y,int width,Component text,Runnable action) {
        addRenderableWidget(Button.builder(text,b->action.run()).bounds(left+x,top+y,width,19).build());
    }

    @Override protected void init() {
        left=(width-304)/2;
        top=(height-220)/2;
        button(278,7,19,Component.literal("×"),this::onClose);
        button(7,32,51,label("reset"),this::reset);
        button(61,32,17,Component.literal("<"),()->select(layer-1));
        button(146,32,17,Component.literal(">"),()->select(layer+1));
        button(206,196,91,label("project"),()->FactoryProjection.start(key));
    }

    private void center(GuiGraphics g,Component name,int x,int y,int width,int color) {
        center(g,name,x,y,width,color,true);
    }

    private void center(GuiGraphics g,Component name,int x,int y,int width,int color,boolean shadow) {
        int length=font.width(name);
        float scale=Math.min(1f,(float)width/Math.max(1,length));
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x,y+4*(1-scale),0);
        pose.scale(scale,scale,1);
        g.drawString(font,name,-length/2,0,color,shadow);
        pose.popPose();
    }

    @Override public void renderBackground(GuiGraphics g,int x,int y,float delta) {
        ingredients.begin();
        g.fill(0,0,width,height,0x9a121820);
        var pose=g.pose();
        pose.pushPose();
        pose.translate(left,top,0);
        g.fill(0,0,304,220,0xff222222);
        g.fill(1,1,303,219,0xff535353);
        g.fill(1,1,302,218,0xffffffff);
        g.fill(2,2,302,218,0xffc6c6c6);
        g.fill(5,5,299,28,0xff354654);
        center(g,title.copy().append("   "+w+" × "+d+" × "+h),139,12,255,0xffeffaff);
        g.fill(78,32,146,51,0xff354654);
        center(g,layer<0?label("whole"):label("layer",layer+1,h),112,37,66,0xfff1ffff);
        g.fillGradient(7,53,163,191,0xff223241,0xff122633);
        preview(g,x-left,y-top);
        center(g,label("gesture"),85,179,152,0xffc7efe7);
        g.fill(170,32,297,51,0xff354654);
        center(g,Component.translatable("server.miststar.plan."+(layer<0?"materials":"layer_materials")),233,37,123,0xffeffaff);
        for (int i=0;i<ROWS && scroll+i<materials.size();i++) {
            var part=materials.get(scroll+i);
            int row=53+19*i;
            boolean hot=x-left>=170 && x-left<297 && y-top>=row && y-top<row+18;
            g.fill(170,row,297,row+18,hot?0xffd0f1ff:0xffe4e8eb);
            ingredients.draw(g,part.stack,171,row+1);
            ingredients.mark(g,part.stack,188,row,109,18);
            String n="×"+part.amount;
            int end=294-font.width(n);
            center(g,part.stack.getHoverName(),(end+188)/2,row+5,end-191,0xff173c57,false);
            g.drawString(font,n,end,row+5,0xff173c57,false);
            if (hot) tip=part.stack.getHoverName();
        }
        if (materials.size()>ROWS) {
            g.fill(170,187,297,190,0xff919191);
            int min=170+127*scroll/materials.size();
            g.fill(min,187,170+127*(scroll+ROWS)/materials.size(),190,0xff266781);
        }
        g.fill(7,196,203,215,0xff354654);
        center(g,Component.translatable("pda.miststar.build_hint"),105,201,190,0xfffbffff);
        pose.popPose();
    }

    private void preview(GuiGraphics g,int mx,int my) {
        var pose=g.pose();
        g.flush();
        g.enableScissor(left+8,top+54,left+162,top+176);
        PlanPreview.rotate(pose,85,w,layer<0?h:1,d,zoom,pitch,yaw);
        pose.translate(0,layer<0?-h*.5:-.5,0);
        var buffers=pick.begin(g.bufferSource(),left,top,162,mx,my,drag);
        boolean formed=layer<0 && !RocketPlan.IDS.contains(key);
        if (formed) ResearchRenderer.preview(key.equals(Research.TRAP),pose,buffers,LightTexture.FULL_BRIGHT);
        else {
            for (var piece:pieces) {
                var p=piece.cell;
                if (layer<0?p.part().equals(key):p.y()!=layer) continue;
                pose.pushPose();
                pose.translate(p.x()-.47,(layer<0?p.y():0)+.03,d*.5-p.z()-.97);
                pose.scale(.94f,.94f,.94f);
                minecraft.getBlockRenderer().renderSingleBlock(piece.state,pose,buffers,LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }
        }
        if (layer<0 && RocketPlan.IDS.contains(key)) RocketVisuals.preview(key,pose,buffers,LightTexture.FULL_BRIGHT);
        var point=pick.finish(pose);
        tip=null;
        if (point!=null) {
            int x=(int)Math.floor(point.x+.5),y=layer<0?(int)Math.floor(point.y):layer,z=(int)Math.floor(d*.5-point.z);
            for (var piece:pieces) if (piece.cell.x()==x && piece.cell.y()==y && piece.cell.z()==z) {
                tip=piece.state.getBlock().getName();
                break;
            }
        }
        pose.popPose();
        g.flush();
        g.disableScissor();
    }

    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        super.render(g,x,y,delta);
        if (tip!=null) g.renderTooltip(font,font.split(tip,171),x,y);
    }

    private boolean previewArea(double x,double y) {
        return x>=left+7 && x<left+163 && y>=top+53 && y<top+191;
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (previewArea(x,y)) {
            if (button==0) drag=true;
            else if (button==1) reset();
            return true;
        }
        return super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (!drag || button!=0) return super.mouseDragged(x,y,button,dx,dy);
        yaw+=dx*1.4f;
        pitch=Math.clamp(pitch+(float)dy*1.25f,-89f,89f);
        return true;
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        drag=false;
        return super.mouseReleased(x,y,button);
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (vertical==0) return true;
        if (previewArea(x,y) && !hasShiftDown()) zoom=Math.clamp(zoom*(float)Math.pow(1.15,vertical),.5f,4f);
        else if (x>=left+170 && x<left+297 && materials.size()>ROWS && !hasShiftDown())
            scroll=Math.clamp(scroll+(vertical>0?-1:1),0,materials.size()-ROWS);
        else select(layer+(vertical>0?1:-1));
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (minecraft.options.keyInventory.matches(key,scan)) onClose();
        else if (key==GLFW.GLFW_KEY_UP || key==GLFW.GLFW_KEY_DOWN) select(layer+(key==GLFW.GLFW_KEY_UP?1:-1));
        else return super.keyPressed(key,scan,modifiers);
        return true;
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
