package cn.miststar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** 装配图和服务器共用同一套结构表，试装只改变这张图里的样品。 */
final class FactoryPlansScreen extends Screen {
    private static final int WIDTH=304,HEIGHT=220;
    private static final int INK=0xff343434,PAPER=0xffc6c6c6,BLUE=0xff114f66;
    private static final int AMBER=0xffffb23d,TEAL=0xff37d9c7;
    private static final List<String> LINES=Factories.PLANS.stream().map(Factories.Plan::id).distinct().toList();
    private static final String[] OPTIONS={"","drive","return","catch"};
    private static final String[] STATS={"","speed","saving","recovery"};
    private final Screen previous;
    private final Map<String,ItemStack> icons=new LinkedHashMap<>();
    private final Map<String,Integer> counts=new LinkedHashMap<>();
    private final List<Area> buttons=new ArrayList<>();
    private List<Factories.Plan> layouts;
    private Factories.Plan plan;
    private int[] options;
    private int line,layout,layer,layers,wide,deep,left,top,mx,my,coreTier;
    private boolean ice;
    private Component tooltip;

    private record Area(int x,int y,int w,int h,Runnable left,Runnable right) {
        boolean hit(double a,double b) { return a>=x && a<x+w && b>=y && b<y+h; }
    }

    static void open(Screen previous,String kind) {
        Minecraft.getInstance().setScreen(new FactoryPlansScreen(previous,kind));
    }

    FactoryPlansScreen(Screen previous,String kind) {
        super(label("title"));
        this.previous=previous;
        // 在加工机菜单内嵌时不调用 setScreen，避免关闭服务端容器
        minecraft=Minecraft.getInstance();
        font=minecraft.font;
        var first=Factories.PLANS.stream().filter(p->p.id().equals(kind) || p.kind().equals(kind))
                .findFirst().orElse(Factories.PLANS.getFirst());
        int current=previous instanceof MachineScreen machine?machine.getMenu().value(21):
                previous instanceof GridPowerScreen grid?grid.getMenu().value(21):0;
        if (current>0 && current<=Factories.PLANS.size()) {
            var installed=Factories.PLANS.get(current-1);
            if (installed.kind().equals(first.kind())) first=installed;
        }
        select(LINES.indexOf(first.id()),0);
        if (layouts.indexOf(first)>0) select(line,layouts.indexOf(first));
    }

    private static Component label(String suffix,Object... args) {
        return Component.translatable("factory.miststar.plan."+suffix,args);
    }

    private void select(int process,int index) {
        var previousPlan=plan;
        line=Math.floorMod(process,LINES.size());
        layouts=Factories.PLANS.stream().filter(p->p.id().equals(LINES.get(line))).toList();
        layout=Math.floorMod(index,layouts.size());
        plan=layouts.get(layout);
        if (previousPlan==null || !previousPlan.id().equals(plan.id())) {
            coreTier=plan.tier();
            if (previous instanceof MachineScreen owner && owner.getMenu().kind.equals(plan.kind()))
                coreTier=Math.max(coreTier,owner.getMenu().tier);
            else if (previous instanceof GridPowerScreen grid && plan.kind().equals("generator"))
                coreTier=Math.max(coreTier,grid.getMenu().tier);
        }
        layer=wide=deep=0;
        layers=2;
        counts.clear();
        for (var cell:plan.members()) {
            layers=Math.max(layers,cell.y()+1);
            wide=Math.max(wide,cell.x()+1);
            deep=Math.max(deep,cell.z()+1);
            counts.merge(cell.part(),1,Integer::sum);
        }
        options=new int[plan.sockets().size()];
    }

    private void changeLayer(int direction) { layer=Math.floorMod(layer+direction,layers); }
    private ItemStack icon(String id) { return icons.computeIfAbsent(id,key->new ItemStack(Machines.item(key))); }
    private ItemStack part(String part) { return icon((ice?"ice_":"")+"factory_"+part); }
    private ItemStack core(int tier) { return icon((tier==6?"ice":MachineGuide.TIERS.get(tier))+"_"+plan.kind()); }
    private int unlocked() { return plan.unlocked(ice?6:coreTier); }

    private void changeCore(int step) {
        if (step==0) ice=!ice;
        else if (!ice) coreTier=plan.tier()+Math.floorMod(coreTier-plan.tier()+step,MachineGuide.TIERS.size()-plan.tier());
        // 降档及退出冰雕预览后，锁定位置不能残留试装样品
        Arrays.fill(options,unlocked(),options.length,0);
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

    private static void panel(GuiGraphics g,int x,int y,int w,int h,int face) {
        g.fill(x,y,x+w,y+h,0xff222222);
        g.fill(x+1,y+1,x+w-1,y+h-1,0xff535353);
        g.fill(x+1,y+1,x+w-2,y+h-2,0xffffffff);
        g.fill(x+2,y+2,x+w-2,y+h-2,face);
    }

    private boolean button(GuiGraphics g,int x,int y,int w,int h,Component text,boolean selected,Runnable action) {
        var area=new Area(x,y,w,h,action,action);
        buttons.add(area);
        boolean hover=area.hit(mx,my);
        panel(g,x,y,w,h,hover?0xffb9ecff:selected?0xff83cadd:0xffa4a4a4);
        if (text!=null) text(g,text,x+3,y+(h-8)/2,w-6,INK,true);
        return hover;
    }

    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        int sw=minecraft.getWindow().getGuiScaledWidth(),sh=minecraft.getWindow().getGuiScaledHeight();
        left=(sw-WIDTH)/2;
        top=(sh-HEIGHT)/2;
        mx=x-left;
        my=y-top;
        buttons.clear();
        tooltip=null;
        g.fill(0,0,sw,sh,0x9a121820);
        g.pose().pushPose();
        g.pose().translate(left,top,0);
        panel(g,0,0,WIDTH,HEIGHT,PAPER);
        g.fill(5,5,299,28,0xff354654);
        button(g,7,7,19,19,Component.literal("<"),false,()->select(line-1,0));
        button(g,254,7,19,19,Component.literal(">"),false,()->select(line+1,0));
        button(g,278,7,19,19,Component.literal("×"),false,this::onClose);
        var title=label("title").copy().append("  ·  ").append(label(plan.id())).append("   "+(line+1)+"/"+LINES.size());
        text(g,title,30,12,220,0xffeffaff,true);
        diagram(g);
        materials(g);
        g.fill(7,195,297,196,0xff858585);
        text(g,label(ice?"frozen":layer!=1?"hint":unlocked()==0?"unlock":
                plan.kind().equals("generator")?"grid":"sockets"),8,202,288,INK,true);
        g.pose().popPose();
        if (tooltip!=null) g.renderTooltip(font,font.split(tooltip,156),x,y);
    }

    private void diagram(GuiGraphics g) {
        if (layouts.size()>1)
            button(g,7,32,66,18,label("layout",layout+1,layouts.size()),false,()->select(line,layout+1));
        else text(g,label("single"),7,37,66,BLUE,true);
        button(g,76,32,16,18,Component.literal("<"),false,()->changeLayer(-1));
        text(g,label("layer",layer+1,layers),93,37,48,INK,true);
        button(g,142,32,16,18,Component.literal(">"),false,()->changeLayer(1));
        g.fill(7,53,158,191,0xff273542);
        text(g,label("back"),9,56,147,0xffa7bdcb,true);
        text(g,label("front"),9,179,147,0xffc7efe7,true);
        // 屏幕上缘朝后，核心在左下角。逐层切换时不移动或缩放格网
        int side=Math.min(26,Math.min(144/wide,110/deep));
        int x0=82-wide*side/2,y0=121-deep*side/2;
        for (int z=0;z<deep;z++) for (int x=0;x<wide;x++) {
            int u=x0+x*side,v=y0+(deep-z-1)*side;
            g.fill(u,v,u+side-1,v+side-1,0xff3a4a59);
            if (x==0 && z==0) {
                g.fill(u,v+side-2,u+side-1,v+side,0xff73deff);
                if (layer==0) tile(g,u,v,side,core(ice?6:coreTier),0xff73deff);
            }
        }
        for (var cell:plan.members()) if (cell.y()==layer) {
            int u=x0+cell.x()*side,v=y0+(deep-cell.z()-1)*side;
            tile(g,u,v,side,part(cell.part()),0xffafc0cf);
        }
        if (layer!=1) return;
        for (int i=0;i<options.length;i++) {
            int index=i;
            var cell=plan.sockets().get(i);
            int u=x0+cell.x()*side,v=y0+(deep-cell.z()-1)*side;
            if (i>=unlocked()) {
                tile(g,u,v,side,ItemStack.EMPTY,0xff7d8791);
                int cx=u+side/2,cy=v+side/2;
                g.fill(cx-3,cy-6,cx+3,cy,0xffc3cbd0);
                g.fill(cx-1,cy-4,cx+1,cy,0xff465564);
                g.fill(cx-5,cy-1,cx+5,cy+5,0xffc3cbd0);
                g.fill(cx-1,cy+1,cx+1,cy+4,0xff465564);
                if (mx>=u && mx<u+side && my>=v && my<v+side)
                    tooltip=label("locked",core(i<plan.unlocked(4)?4:5).getHoverName());
                continue;
            }
            boolean fast=cell.part().equals("+");
            int color=fast?AMBER:TEAL;
            int installed=options[i];
            var stack=installed==0?ItemStack.EMPTY:part(OPTIONS[installed]);
            tile(g,u,v,side,stack,color);
            if (installed==0) text(g,Component.literal(fast?"=":"◇"),u,v+(side-9)/2,side-1,color,true);
            var area=new Area(u,v,side,side,()->{
                if (index<unlocked()) options[index]=(options[index]+1)%OPTIONS.length;
            },()->{ if (index<unlocked()) options[index]=0; });
            buttons.add(area);
            if (area.hit(mx,my)) tooltip=label("tip",label(fast?"parallel":"series"),
                    installed==0?label("empty"):stack.getHoverName());
        }
    }

    private void tile(GuiGraphics g,int x,int y,int side,ItemStack stack,int color) {
        int pad=(side-16)/2;
        boolean hover=mx>=x && mx<x+side && my>=y && my<y+side;
        g.fill(x,y,x+side-1,y+side-1,color);
        g.fill(x+1,y+1,x+side-2,y+side-2,hover?0xff8095a2:0xff465564);
        if (stack.isEmpty()) return;
        g.renderItem(stack,x+pad,y+pad);
        if (hover) tooltip=stack.getHoverName();
    }

    private void materials(GuiGraphics g) {
        g.fill(161,32,162,191,0xff909090);
        boolean adjustable=!ice && plan.tier()<5;
        text(g,label(adjustable || ice?"core":"minimum"),167,37,78,BLUE,false);
        button(g,247,32,49,18,label(ice?"working":"ice"),ice,()->changeCore(0));
        var core=core(ice?6:coreTier);
        if (adjustable) {
            var area=new Area(166,51,130,19,()->changeCore(1),()->changeCore(-1));
            buttons.add(area);
            boolean hover=area.hit(mx,my);
            panel(g,166,51,130,19,hover?0xffb9ecff:0xffa4a4a4);
            text(g,Component.literal(">"),283,56,10,INK,true);
            if (hover) tooltip=label("change_core",core(plan.tier()).getHoverName());
        }
        g.renderItem(core,168,52);
        text(g,core.getHoverName(),187,56,adjustable?94:109,INK,false);
        text(g,label("required"),167,71,129,BLUE,false);
        int x=166;
        for (var entry:counts.entrySet()) {
            var icon=part(entry.getKey());
            tile(g,x,82,22,icon,0xffe2e6e8);
            g.renderItemDecorations(font,icon,x+4,85,entry.getValue().toString());
            if (mx>=x && mx<x+22 && my>=82 && my<104) tooltip=icon.getHoverName().copy().append(" × "+entry.getValue());
            x+=26;
        }
        int active=unlocked();
        text(g,ice?label("options"):label("active",active,options.length),167,108,129,BLUE,false);
        for (int i=0;i<OPTIONS.length;i++) {
            int option=i;
            x=166+(i==0?0:44+(i-1)*30);
            int width=i==0?42:27;
            boolean hover;
            if (active==0) {
                g.fill(x,119,x+width,141,0xff999999);
                if (i==0) text(g,label("clear"),x,126,width,INK,true);
                hover=mx>=x && mx<x+width && my>=119 && my<141;
                if (hover) tooltip=label("unlock");
            } else {
                boolean selected=Arrays.stream(options,0,active).allMatch(n->n==option);
                hover=button(g,x,119,width,22,i==0?label("clear"):null,selected,()->{
                    Arrays.fill(options,0,unlocked(),option);
                    layer=1;
                });
            }
            if (i>0) {
                var icon=part(OPTIONS[i]);
                g.renderItem(icon,x+5,122);
                if (hover && active>0) tooltip=label("fill",icon.getHoverName());
            }
        }
        int[] totals=new int[OPTIONS.length];
        if (!ice) for (int i=0;i<active;i++) {
            int option=options[i];
            totals[option]+=plan.sockets().get(i).bonus(OPTIONS[option]);
        }
        g.fill(166,145,296,191,0xff354654);
        if (plan.kind().equals("generator")) {
            var line=new Factories.Line(plan.id(),totals[1],totals[2],totals[3]);
            int power=ice?0:PowerStation.production(line,coreTier);
            text(g,label("power"),171,150,55,0xffedf6fc,false);
            text(g,Component.literal(power+" FE/t"),228,150,65,AMBER,true);
            text(g,label("speed"),171,164,84,0xffedf6fc,false);
            text(g,Component.literal("+"+line.speed()+"%"),257,164,36,AMBER,true);
            text(g,label("efficiency"),171,178,84,0xffedf6fc,false);
            text(g,Component.literal("+"+(line.saving()+line.recovery())+"%"),257,178,36,TEAL,true);
            return;
        }
        for (int i=1;i<OPTIONS.length;i++) {
            int y=150+(i-1)*14,color=i==1?AMBER:TEAL;
            text(g,label(STATS[i]),171,y,84,0xffedf6fc,false);
            text(g,Component.literal("+"+totals[i]+"%"),257,y,36,color,true);
        }
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        for (var area:buttons) if (area.hit(x-left,y-top)) {
            if (button==0) area.left.run();
            else if (button==1) area.right.run();
            break;
        }
        return true;
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (vertical!=0) changeLayer(vertical>0?1:-1);
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (key==GLFW.GLFW_KEY_ESCAPE || minecraft.options.keyInventory.matches(key,scan)) onClose();
        else if (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT) select(line+(key==GLFW.GLFW_KEY_LEFT?-1:1),0);
        else if (key==GLFW.GLFW_KEY_UP || key==GLFW.GLFW_KEY_DOWN) changeLayer(key==GLFW.GLFW_KEY_UP?1:-1);
        return true;
    }

    @Override public void onClose() {
        if (previous instanceof MachineScreen owner && minecraft.screen==owner) owner.closePlans();
        else if (previous instanceof GridPowerScreen grid && minecraft.screen==grid) grid.closePlans();
        else minecraft.setScreen(previous);
    }

    @Override public boolean isPauseScreen() { return false; }
}
