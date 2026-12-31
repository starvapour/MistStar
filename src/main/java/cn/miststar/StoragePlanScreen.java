package cn.miststar;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import static cn.miststar.Storage.Part;

final class StoragePlanScreen extends Screen {
    private static final int WIDTH=304,HEIGHT=220,INK=0xff343434,BLUE=0xff114f66;
    private final Screen previous;
    final PdaIcons ingredients=new PdaIcons();
    private final PlanPick pick=new PlanPick();
    private final List<Area> controls=new ArrayList<>();
    private final EnumMap<Part,ItemStack> samples=new EnumMap<>(Part.class);
    private StoragePlan plan;
    private int left,top,mx,my,layer=-1;
    private float yaw,pitch,zoom;
    private boolean flat,dragging;
    private Component tip;

    static void open(Screen previous,Storage.Kind kind,int tier) {
        Minecraft.getInstance().setScreen(new StoragePlanScreen(previous,kind,tier));
    }

    private StoragePlanScreen(Screen previous,Storage.Kind kind,int tier) {
        super(label("title"));
        this.previous=previous;
        plan=new StoragePlan(kind,tier<0 || tier>6?2:tier);
        reset();
    }

    static Component label(String key,Object... args) {
        return Component.translatable("storage.miststar.plan."+key,args);
    }
    static Component name(Storage.Kind kind) {
        return Component.translatable("atlas.miststar.storage_"+kind.name().toLowerCase(Locale.ROOT));
    }
    private static Component common(String key,Object... args) {
        return Component.translatable("factory.miststar.plan."+key,args);
    }

    private void reset() {
        yaw=-31;
        pitch=26;
        zoom=1;
        dragging=false;
    }
    private void select(int step) {
        var kinds=Storage.Kind.values();
        plan=new StoragePlan(kinds[Math.floorMod(plan.kind.ordinal()+step,kinds.length)],plan.tier);
        samples.clear();
        layer=flat?1:-1;
        reset();
    }
    private void change(int axis,int step) {
        int n=axis<3 && hasShiftDown()?step*16:step;
        plan=plan.resize(plan.width+(axis==0?n:0),plan.depth+(axis==1?n:0),plan.height+(axis==2?n:0),
                axis==3?Math.floorMod(plan.tier+step,7):plan.tier);
        layer=Math.min(plan.height-1,layer);
        if (axis==3) samples.clear();
    }
    private void cycle(int step) {
        layer=flat?Math.floorMod(layer+step,plan.height):Math.floorMod(layer+step+1,plan.height+1)-1;
    }
    private void toggleView() {
        flat=!flat;
        dragging=false;
        if (flat && layer<0) layer=1;
        else if (!flat) layer=-1;
    }
    private ItemStack icon(Part part) {
        return samples.computeIfAbsent(part,p->new ItemStack(plan.blocks.get(p)));
    }
    private record Area(int x,int y,int w,int h,Runnable action) {
        boolean hit(double a,double b) { return a>=x && a<x+w && b>=y && b<y+h; }
    }

    private void text(GuiGraphics g,Component title,int x,int y,int width,int color,boolean center) {
        int size=font.width(title);
        float scale=Math.min(1f,(float)width/Math.max(1,size));
        g.pose().pushPose();
        g.pose().translate(x+(center?Math.round((width-size*scale)/2):0),y+Math.round(4*(1-scale)),0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,title,0,0,color,false);
        g.pose().popPose();
    }
    private static void panel(GuiGraphics g,int x,int y,int w,int h,int color) {
        g.fill(x,y,x+w,y+h,0xff222222);
        g.fill(x+1,y+1,x+w-1,y+h-1,0xff535353);
        g.fill(x+1,y+1,x+w-2,y+h-2,0xffffffff);
        g.fill(x+2,y+2,x+w-2,y+h-2,color);
    }
    private boolean button(GuiGraphics g,int x,int y,int w,int h,Component title,boolean selected,Runnable run) {
        var area=new Area(x,y,w,h,run);
        controls.add(area);
        boolean hover=area.hit(mx,my);
        panel(g,x,y,w,h,hover?0xffb9ecff:selected?0xff83cadd:0xffa4a4a4);
        text(g,title,x+2,y+(h-8)/2,w-4,INK,true);
        return hover;
    }
    private void arrow(GuiGraphics g,int x,int y,int w,int h,String symbol,Runnable action) {
        button(g,x,y,w,h,Component.literal(symbol),false,action);
    }

    @Override protected void init() {
        left=(width-WIDTH)/2;
        top=(height-HEIGHT)/2;
    }

    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        ingredients.begin();
        mx=x-left;
        my=y-top;
        controls.clear();
        tip=null;
        g.fill(0,0,g.guiWidth(),g.guiHeight(),0x9a121820);
        g.pose().pushPose();
        g.pose().translate(left,top,0);
        panel(g,0,0,WIDTH,HEIGHT,0xffc6c6c6);
        g.fill(5,5,299,28,0xff354654);
        arrow(g,7,7,19,19,"<",()->select(-1));
        text(g,getTitle().copy().append(" · ").append(name(plan.kind)),29,12,179,0xffeffaff,true);
        arrow(g,212,7,19,19,">",()->select(1));
        if (button(g,234,7,40,19,common(flat?"model":"flat"),true,this::toggleView))
            tip=flat?common("model_help"):label("edit");
        arrow(g,278,7,19,19,"×",this::onClose);
        diagram(g);
        list(g);
        g.fill(7,195,297,196,0xff858585);
        var hint=plan.display()?label("display"):flat?label("edit"):label("assembly");
        text(g,hint,8,202,203,INK,true);
        if (mx>=7 && mx<213 && my>=196 && my<216) tip=label("rules");
        if (button(g,216,197,81,19,common("project"),true,()->StoragePlanProjection.start(plan)))
            tip=label("project");
        g.pose().popPose();
        if (tip!=null) g.renderTooltip(font,font.split(tip,171),x,y);
    }

    private void diagram(GuiGraphics g) {
        button(g,7,32,51,18,flat?common("whole"):common("reset"),false,()->{
            if (flat) toggleView();
            reset();
            layer=-1;
        });
        arrow(g,61,32,17,18,"<",()->cycle(-1));
        text(g,layer<0?common("whole"):common("layer",layer+1,plan.height),79,37,66,INK,true);
        arrow(g,146,32,17,18,">",()->cycle(1));
        g.fillGradient(7,53,163,191,0xff223241,0xff122633);
        if (flat) grid(g);
        else preview(g);
    }

    private void preview(GuiGraphics g) {
        var pose=g.pose();
        g.flush();
        g.enableScissor(left+8,top+54,left+162,top+176);
        PlanPreview.rotate(pose,85,plan.width,layer<0?plan.height:1,plan.depth,zoom,pitch,yaw);
        pose.translate(-plan.width*.5,layer<0?-plan.height*.5:-layer-.5,plan.depth*.5-1);
        var buffers=pick.begin(g.bufferSource(),left,top,162,mx,my,dragging);
        if (layer<0) {
            pose.pushPose();
            pose.translate(plan.width/2,1,0);
            StorageRenderer.preview(plan,pose,buffers,LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        if (layer>=0) for (var slot:plan.slots) {
            var pos=slot.local();
            if (slot.part()==null || pos.getY()!=layer) continue;
            if (buffers==pick) pick.piece(icon(slot.part()));
            pose.pushPose();
            pose.translate(pos.getX(),pos.getY(),-pos.getZ());
            minecraft.getBlockRenderer().renderSingleBlock(plan.state(slot),pose,buffers,
                    LightTexture.FULL_BRIGHT,OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        var point=pick.finish(pose);
        if (point!=null) {
            if (pick.piece()!=null) tip=pick.piece().getHoverName();
            else {
                int x=Math.clamp((int)Math.floor(point.x),0,plan.width-1);
                int y=Math.clamp((int)Math.floor(point.y),0,plan.height-1);
                int z=Math.clamp((int)Math.floor(1-point.z),0,plan.depth-1);
                var slot=plan.slots.get((y*plan.depth+z)*plan.width+x);
                if (slot.part()!=null) tip=icon(slot.part()).getHoverName();
            }
        }
        pose.popPose();
        g.flush();
        g.disableScissor();
        text(g,common("gesture"),9,179,152,0xffc7efe7,true);
        if (mx>=7 && mx<163 && my>=176 && my<191) tip=label("gesture");
    }

    private void grid(GuiGraphics g) {
        text(g,common("back"),9,56,152,0xffb3d3e8,true);
        text(g,label("front"),9,179,152,0xffa9fff0,true);
        int size=Math.min(27,Math.min(148/plan.width,110/plan.depth));
        int x0=85-plan.width*size/2,y0=121-plan.depth*size/2;
        for (var slot:plan.slots) {
            var p=slot.local();
            if (p.getY()!=layer) continue;
            int x=x0+p.getX()*size,y=y0+(plan.depth-1-p.getZ())*size;
            var part=slot.part();
            var area=new Area(x,y,size,size,()->plan.toggle(slot));
            boolean edit=plan.editable(slot);
            if (edit) controls.add(area);
            boolean hover=area.hit(mx,my);
            int edge=part==plan.unit?0xff8ad99a:part==Part.PORT?0xffffbb52:
                    part==null?0xff384d5a:0xff8395a6;
            g.fill(x,y,x+size-1,y+size-1,hover && edit?0xffffffff:edge);
            g.fill(x+1,y+1,x+size-2,y+size-2,hover && edit?0xff558b96:part==null?0xff1d3141:0xff364953);
            if (part!=null) {
                float scale=Math.min(1,(size-3)/16f);
                g.pose().pushPose();
                g.pose().translate(x+(size-1-scale*16)/2,y+(size-1-scale*16)/2,0);
                g.pose().scale(scale,scale,1);
                ingredients.draw(g,icon(part),0,0);
                g.pose().popPose();
            }
            if (hover) {
                var hint=part==null?label("empty"):icon(part).getHoverName();
                if (edit) hint=hint.copy().append("\n").append(label(part==Part.PORT?"remove_port":
                        part==Part.SHELL?"add_port":part==plan.unit?"remove_cell":"add_cell"));
                else if (part==plan.unit) hint=hint.copy().append("\n").append(label("minimum"));
                tip=hint;
            }
        }
    }

    private void list(GuiGraphics g) {
        g.fill(166,32,167,191,0xff909090);
        arrow(g,170,32,16,17,"<",()->change(3,-1));
        text(g,icon(plan.unit).getHoverName(),188,36,90,BLUE,true);
        arrow(g,281,32,16,17,">",()->change(3,1));
        if (mx>=170 && mx<297 && my>=32 && my<49) tip=label("tier");
        int[] sizes={plan.width,plan.depth,plan.height};
        for (int i=0;i<3;i++) {
            int x=170+43*i,axis=i;
            text(g,label("axis"+i),x,52,41,BLUE,true);
            arrow(g,x,63,12,15,"-",()->change(axis,-1));
            text(g,Component.literal(String.valueOf(sizes[i])),x+12,66,17,INK,true);
            arrow(g,x+29,63,12,15,"+",()->change(axis,1));
            if (mx>=x && mx<x+41 && my>=51 && my<78) tip=label("size",axis==2?16:11);
        }
        text(g,label("list"),170,83,65,BLUE,false);
        if (plan.inner>1) {
            boolean fill=plan.count(plan.unit)<plan.inner;
            if (button(g,233,80,64,14,label(fill?"fill":"clear"),false,()->plan.fill(fill))) tip=label("cell_help");
        } else text(g,label("inner",plan.inner),234,83,63,BLUE,true);
        int y=95;
        for (var part:List.of(plan.unit,Part.SHELL,Part.PORT)) {
            var stack=icon(part);
            var area=new Area(170,y,127,16,()->{
                flat=true;
                layer=part==Part.SHELL?0:1;
                for (var s:plan.slots) if (s.part()==part) { layer=s.local().getY(); break; }
            });
            controls.add(area);
            if (area.hit(mx,my)) {
                g.fill(170,y,297,y+16,0xffa8e1ed);
                tip=stack.getHoverName().copy().append(" × "+plan.count(part)).append("\n").append(
                        part==plan.unit?label("cell_help"):part==Part.PORT?label("port_help"):label("locate"));
            }
            ingredients.draw(g,stack,170,y);
            text(g,stack.getHoverName(),188,y+4,78,INK,false);
            text(g,Component.literal("×"+plan.count(part)),267,y+4,30,BLUE,true);
            y+=16;
        }
        int rate=StorageConfig.rate(plan.kind,plan.tier);
        var transfer=plan.kind==Storage.Kind.ITEM?label("item_rate",number(rate)):
                label("rate",number(rate),Storage.units(plan.kind));
        text(g,plan.display()?label("inner",plan.inner):transfer,170,147,127,BLUE,true);
        if (mx>=170 && mx<297 && my>=144 && my<161) tip=label("port_help");
        g.fill(170,161,297,191,0xff354654);
        text(g,plan.display()?label("show"):amount(plan.capacity()),173,165,121,0xff91efc0,true);
        var info=plan.display()?label("display"):plan.kind==Storage.Kind.ITEM?label("types",number(plan.types())):
                label("cells",plan.count(plan.unit),plan.inner);
        text(g,info,173,178,121,0xffd0edf9,true);
        if (mx>=170 && mx<297 && my>=161 && my<191) {
            if (plan.display()) tip=label("display");
            else {
                var details=label("unit",icon(plan.unit).getHoverName(),amount(StorageConfig.unit(plan.kind,plan.tier)))
                        .copy().append("\n").append(label("cells",plan.count(plan.unit),plan.inner));
                if (plan.kind==Storage.Kind.ITEM) details.append("\n").append(label("rack",number(StorageConfig.types(plan.tier))));
                if (plan.kind==Storage.Kind.LIQUID || plan.kind==Storage.Kind.GAS)
                    details.append("\n").append(label("medium"));
                tip=details;
            }
        }
    }

    private static String number(long n) { return String.format(Locale.ROOT,"%,d",n); }
    private Component amount(long n) {
        return switch (plan.kind) {
            case ITEM -> label("stacks",number(n));
            case POWER -> Component.literal(number(n)+" FE");
            case LIQUID,GAS -> Component.literal(number(n)+" mB");
        };
    }

    private boolean inModel(double x,double y) {
        return !flat && x>=left+7 && x<left+163 && y>=top+53 && y<top+191;
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (inModel(x,y)) {
            if (button==0) dragging=true;
            else if (button==1) reset();
            return true;
        }
        if (button==0) for (var area:controls) if (area.hit(x-left,y-top)) {
            area.action.run();
            break;
        }
        return true;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (button==0 && dragging) {
            yaw+=dx*1.4f;
            pitch=Math.clamp(pitch+(float)dy*1.25f,-89f,89f);
        }
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button) { dragging=false; return true; }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (vertical==0) return true;
        if (inModel(x,y) && !hasShiftDown()) zoom=Math.clamp(zoom*(float)Math.pow(1.15,vertical),.5f,3f);
        else cycle(vertical>0?1:-1);
        return true;
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (key==GLFW.GLFW_KEY_ESCAPE || minecraft.options.keyInventory.matches(key,scan)) onClose();
        else if (key==GLFW.GLFW_KEY_SPACE) toggleView();
        else if (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT) select(key==GLFW.GLFW_KEY_LEFT?-1:1);
        else if (key==GLFW.GLFW_KEY_UP || key==GLFW.GLFW_KEY_DOWN) cycle(key==GLFW.GLFW_KEY_UP?1:-1);
        else return super.keyPressed(key,scan,modifiers);
        return true;
    }
    @Override public void onClose() { minecraft.setScreen(previous); }
    @Override public boolean isPauseScreen() { return false; }
}
