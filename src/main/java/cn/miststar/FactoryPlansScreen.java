package cn.miststar;

import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

/** 装配图和服务器共用同一套结构表，试装只改变这张图里的样品。 */
final class FactoryPlansScreen extends Screen {
    private static final int WIDTH=304,HEIGHT=220;
    private static final int INK=0xff343434,PAPER=0xffc6c6c6,BLUE=0xff114f66;
    private static final int AMBER=0xffffb23d,TEAL=0xff37d9c7;
    private static final String[] OPTIONS={"","drive","return","catch"};
    private static final String[] STATS={"","speed","saving","recovery"};
    private final Screen previous;
    private final List<String> lines;
    private final String ownerKind;
    private final int ownerTier;
    private final Map<String,ItemStack> icons=new LinkedHashMap<>();
    private final Map<String,Integer> counts=new LinkedHashMap<>();
    private final List<Area> buttons=new ArrayList<>();
    private List<Factories.Plan> layouts;
    private Factories.Plan plan;
    private int[] options;
    private int line,layout,layer,layers,wide,deep,left,top,mx,my,coreTier;
    private boolean ice,dragging,model=true,assembled=true;
    private float yaw,pitch,zoom;
    private Component tooltip;

    private record Area(int x,int y,int w,int h,Runnable left,Runnable right) {
        boolean hit(double a,double b) { return a>=x && a<x+w && b>=y && b<y+h; }
    }

    static void open(Screen previous,String id) {
        open(previous,id,0,false);
    }

    static void open(Screen previous,String id,int tier,boolean ice) {
        var choices=Factories.PLANS.stream().filter(p->p.id().equals(id) || p.kind().equals(id)).toList();
        if (choices.isEmpty()) return;
        var plan=choices.stream().filter(p->p.tier()<=tier).findFirst().orElse(choices.getFirst());
        Minecraft.getInstance().setScreen(new FactoryPlansScreen(previous,plan,plan.kind().equals(id),tier,ice));
    }

    static void open(Screen previous,Factories.Plan plan) {
        Minecraft.getInstance().setScreen(new FactoryPlansScreen(previous,plan,false,plan.tier(),false));
    }

    private FactoryPlansScreen(Screen previous,Factories.Plan first,boolean filter,int tier,boolean ice) {
        super(label("title"));
        this.previous=previous;
        this.ice=ice;
        ownerKind=first.kind();
        ownerTier=tier==6?first.tier():tier;
        lines=Factories.PLANS.stream().filter(p->!filter || p.kind().equals(first.kind()))
                .map(Factories.Plan::id).distinct().toList();
        int index=Factories.PLANS.stream().filter(p->p.id().equals(first.id())).toList().indexOf(first);
        select(lines.indexOf(first.id()),index);
    }

    private static Component label(String suffix,Object... args) {
        return Component.translatable("factory.miststar.plan."+suffix,args);
    }

    private static String source(String id) {
        return switch (id) {
            case "generator","turbine","combined_cycle" -> "thermal";
            default -> id.replace("_generator","");
        };
    }

    static Component powerHint(String id) {
        return id.equals("solar")?label("operation.tower",PowerTuning.waterUse()):label("operation."+source(id));
    }
    static Component powerDetail(String id) {
        return id.equals("solar")?label("need.tower",PowerTuning.waterUse(),PowerTuning.waterCapacity()):label("need."+source(id));
    }
    static Component upgradeHint(boolean renewable) { return label(renewable?"renewable":"grid"); }
    static Component upgradeHint(Factories.Plan plan) {
        return upgradeHint(PowerStation.renewable(new Factories.Line(plan.id(),0,0,0),plan.kind()));
    }

    private void select(int process,int index) {
        var previousPlan=plan;
        line=Math.floorMod(process,lines.size());
        layouts=Factories.PLANS.stream().filter(p->p.id().equals(lines.get(line))).toList();
        layout=Math.floorMod(index,layouts.size());
        plan=layouts.get(layout);
        if (previousPlan==null || !previousPlan.id().equals(plan.id())) {
            coreTier=plan.tier();
            if (plan.kind().equals(ownerKind)) coreTier=Math.max(coreTier,ownerTier);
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
        if (plan.id().equals("wind") && !ice) layers=8;
        options=new int[plan.sockets().size()];
        resetView();
    }

    private void resetView() {
        yaw=31;
        pitch=26;
        zoom=1;
        assembled=true;
        dragging=false;
    }

    private void changeLayer(int direction) {
        int next=Math.floorMod((model && assembled?layers:layer)+direction,layers+(model?1:0));
        assembled=next==layers;
        layer=assembled?0:next;
    }
    private ItemStack icon(String id) { return icons.computeIfAbsent(id,key->new ItemStack(Machines.item(key))); }
    private ItemStack part(String part) { return icon((ice?"ice_":"")+"factory_"+part); }
    private ItemStack core(int tier) { return icon((tier==6?"ice":MachineGuide.TIERS.get(tier))+"_"+plan.kind()); }
    private int unlocked() { return plan.unlocked(ice?6:coreTier); }

    private void changeCore(int step) {
        if (step==0) {
            ice=!ice;
            if (plan.id().equals("wind")) {
                layers=ice?5:8;
                layer=Math.min(layer,layers-1);
            }
        } else if (!ice) coreTier=plan.tier()+Math.floorMod(coreTier-plan.tier()+step,MachineGuide.TIERS.size()-plan.tier());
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
        if (lines.size()>1) {
            button(g,7,7,19,19,Component.literal("<"),false,()->select(line-1,0));
            button(g,254,7,19,19,Component.literal(">"),false,()->select(line+1,0));
        }
        button(g,278,7,19,19,Component.literal("×"),false,this::onClose);
        if (button(g,216,7,35,19,label(model?"flat":"model"),false,this::toggleView))
            tooltip=label(model?"flat_help":"model_help");
        var title=label("title").copy().append("  ·  ").append(label(plan.id()));
        if (lines.size()>1) title.append("   "+(line+1)+"/"+lines.size());
        text(g,title,30,12,182,0xffeffaff,true);
        diagram(g);
        materials(g);
        g.fill(7,195,297,196,0xff858585);
        text(g,hint(),8,202,203,INK,true);
        if (mx>=7 && mx<214 && my>=196 && my<216)
            tooltip=plan.power() && !ice?powerDetail(plan.id()):hint();
        if (button(g,216,197,81,19,label("project"),true,this::project))
            tooltip=label("project_help");
        g.pose().popPose();
        if (tooltip!=null) g.renderTooltip(font,font.split(tooltip,156),x,y);
    }

    private void toggleView() {
        model=!model;
        dragging=false;
        assembled=model;
    }

    private void project() {
        var plugins=Arrays.stream(options).mapToObj(i->OPTIONS[i]).toList();
        FactoryProjection.start(plan,ice?6:coreTier,ice,plugins);
    }

    private Component hint() {
        if (ice) return label("frozen");
        if (layer!=1 || model && assembled) return plan.power()?powerHint(plan.id()):label("hint");
        if (unlocked()==0) return label("unlock");
        return plan.power()?upgradeHint(plan):label("sockets");
    }

    private void diagram(GuiGraphics g) {
        if (layouts.size()>1)
            button(g,7,32,66,18,label("layout",layout+1,layouts.size()),false,()->select(line,layout+1));
        else if (model) button(g,7,32,66,18,label("reset"),false,this::resetView);
        else text(g,label("single"),7,37,66,BLUE,true);
        button(g,76,32,16,18,Component.literal("<"),false,()->changeLayer(-1));
        text(g,model && assembled?label("whole"):label("layer",layer+1,layers),93,37,48,INK,true);
        button(g,142,32,16,18,Component.literal(">"),false,()->changeLayer(1));
        g.fill(7,53,158,191,0xff273542);
        if (model) {
            preview(g);
            return;
        }
        text(g,label("back"),9,56,147,0xffa7bdcb,true);
        text(g,label("front"),9,179,147,0xffc7efe7,true);
        // 屏幕上缘朝后，额外标出机头前方和水轮外侧的环境位置
        boolean rotor=!ice && plan.id().equals("wind");
        int columns=wide+(!ice && plan.id().equals("hydro") || rotor?1:0);
        int rows=deep+(!ice && (plan.id().equals("wind") || plan.id().equals("fission"))?1:0);
        int side=Math.min(26,Math.min(144/columns,110/rows));
        int x0=82-columns*side/2+(rotor?side:0),y0=121-rows*side/2;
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
        if (plan.power() && !ice) site(g,x0,y0+(deep-1)*side,side);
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

    private void site(GuiGraphics g,int x,int y,int side) {
        switch (plan.id()) {
            case "wind" -> {
                if (layer==5) marker(g,x+side,y,side,"air");
                if (layer>=3) for (int i=-1;i<=3;i++)
                    marker(g,x+i*side,y+side,side,i==1 && layer==7?"sky":"air");
            }
            case "hydro" -> {
                marker(g,x+4*side,y,side,layer==0?"water":"air");
                marker(g,x+4*side,y-side,side,layer==0?"fall":"air");
            }
            case "fission" -> {
                if (layer==0) for (int i=1;i<=2;i++) marker(g,x+i*side,y+side,side,"water");
            }
            case "solar" -> {
                if (layer>1) for (int dx=1;dx<=5;dx+=2) for (int dz=1;dz<=5;dz+=2)
                    if (dx!=3 || dz!=3) marker(g,x+dx*side,y-dz*side,side,"sky");
            }
        }
    }

    private void preview(GuiGraphics g) {
        // 模型正面朝南，深度沿负 Z 增长，机头与核心各占完整一格
        boolean rotor=plan.id().equals("wind");
        int width=wide+(rotor || plan.id().equals("hydro")?1:0);
        int height=rotor?8:layers,front=rotor?1:0;
        double diagonal=Math.hypot(width,deep+front);
        float scale=(float)Math.min(142/diagonal,105/(height*.9+diagonal*.45))*zoom;
        var pose=g.pose();
        g.flush();
        g.enableScissor(left+8,top+54,left+157,top+176);
        pose.pushPose();
        pose.translate(82,115,170);
        pose.scale(scale,-scale,scale);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.translate(-width*.5+(rotor?1:0),-height*.5,(deep-front)*.5-1);
        piece(g,core(ice?6:coreTier),0,0,0);
        for (var cell:plan.members()) if (assembled || cell.y()<=layer)
            piece(g,part(cell.part()),cell.x(),cell.y(),cell.z());
        if (assembled || layer>=1) for (int i=0;i<unlocked();i++) if (options[i]>0) {
            var cell=plan.sockets().get(i);
            piece(g,part(OPTIONS[options[i]]),cell.x(),cell.y(),cell.z());
        }
        if (assembled || rotor && layer>=5) {
            pose.translate(1,0,0);
            FactoryRenderer.preview(pose,g.bufferSource(),plan,ice);
        }
        pose.popPose();
        g.flush();
        g.disableScissor();
        text(g,label("gesture"),9,179,147,0xffc7efe7,true);
        if (!dragging && mx>=8 && mx<158 && my>=176 && my<191) tooltip=label("model_help");
    }

    private void piece(GuiGraphics g,ItemStack stack,int x,int y,int z) {
        var pose=g.pose();
        pose.pushPose();
        pose.translate(x+.5,y+.5,.5-z);
        minecraft.getItemRenderer().renderStatic(stack,ItemDisplayContext.NONE,LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY,pose,g.bufferSource(),minecraft.level,0);
        pose.popPose();
    }

    private void marker(GuiGraphics g,int x,int y,int side,String key) {
        int u=x+side/2,v=y+side/2;
        boolean water=key.equals("water") || key.equals("fall");
        tile(g,x,y,side,ItemStack.EMPTY,water?0xff549aef:0xff6fbed3);
        if (water) {
            g.fill(x+1,y+1,x+side-2,y+side-2,0xff225699);
            for (int dy=-4;dy<=4;dy+=4) {
                g.fill(u-6,v+dy,u,v+dy+2,0xff80dafa);
                g.fill(u,v+dy-1,u+5,v+dy+1,0xff80dafa);
            }
            if (key.equals("fall")) {
                g.fill(u-2,v-4,u+1,v+6,0xffffffff);
                for (int i=0;i<4;i++) g.fill(u-i-1,v-6+i,u+i,v-4+i,0xffffffff);
            }
        } else if (key.equals("sky")) {
            g.fill(u-4,v-4,u+3,v+3,AMBER);
            g.fill(u-3,v-3,u+2,v+2,0xffffffb0);
            for (int offset=-7;offset<=5;offset+=12) {
                g.fill(u-1,v+offset,u,v+offset+2,AMBER);
                g.fill(u+offset,v-1,u+offset+2,v,AMBER);
            }
        } else {
            g.fill(u-6,v-4,u+2,v-3,0xffb8f3ff);
            g.fill(u-3,v-1,u+6,v,0xffb8f3ff);
            g.fill(u-5,v+2,u+3,v+3,0xffb8f3ff);
        }
        if (mx>=x && mx<x+side && my>=y && my<y+side)
            tooltip=label("site."+key).copy().append("\n").append(powerDetail(plan.id()));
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
                    if (model) assembled=true;
                    else layer=1;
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
        if (plan.power()) {
            var line=new Factories.Line(plan.id(),totals[1],totals[2],totals[3]);
            int power=ice?0:PowerStation.production(line,plan.kind(),coreTier);
            text(g,label("power"),171,150,55,0xffedf6fc,false);
            text(g,Component.literal(power+" FE/t"),228,150,65,AMBER,true);
            text(g,label("speed"),171,164,84,0xffedf6fc,false);
            text(g,Component.literal("+"+line.speed()+"%"),257,164,36,AMBER,true);
            text(g,label(PowerStation.renewable(line,plan.kind())?"boost":"efficiency"),171,178,84,0xffedf6fc,false);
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
        if (model && inModel(x,y)) {
            if (button==0) dragging=true;
            if (button==1) resetView();
            return true;
        }
        for (var area:buttons) if (area.hit(x-left,y-top)) {
            if (button==0) area.left.run();
            else if (button==1) area.right.run();
            break;
        }
        return true;
    }

    private boolean inModel(double x,double y) {
        return x>=left+7 && x<left+158 && y>=top+53 && y<top+191;
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (dragging && button==0) {
            yaw+=dx*1.45f;
            pitch=Math.clamp(pitch+(float)dy*1.25f,-89f,89f);
        }
        return true;
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        dragging=false;
        return true;
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (model && inModel(x,y) && !hasShiftDown())
            zoom=Math.clamp(zoom*(float)Math.pow(1.15,vertical),.5f,3f);
        else if (vertical!=0) changeLayer(vertical>0?1:-1);
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (key==GLFW.GLFW_KEY_ESCAPE || minecraft.options.keyInventory.matches(key,scan)) onClose();
        else if (key==GLFW.GLFW_KEY_SPACE) toggleView();
        else if (lines.size()>1 && (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT))
            select(line+(key==GLFW.GLFW_KEY_LEFT?-1:1),0);
        else if (key==GLFW.GLFW_KEY_UP || key==GLFW.GLFW_KEY_DOWN) changeLayer(key==GLFW.GLFW_KEY_UP?1:-1);
        return true;
    }

    @Override public void onClose() { minecraft.setScreen(previous); }

    @Override public boolean isPauseScreen() { return false; }
}
