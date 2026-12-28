package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class MachineScreen extends MachinePanel<MachineMenu> {
    private static final Item[] ROCK={Items.COBBLESTONE,Items.STONE,Items.OBSIDIAN};
    private static final Item[] FILL={Items.WATER_BUCKET,Items.BUCKET};
    private static final Item[] ICE={Items.ICE,Items.SNOW_BLOCK,Items.SNOWBALL,Items.POWDER_SNOW_BUCKET,Items.PACKED_ICE};
    private Slot sampleSlot;
    private ItemStack sample=ItemStack.EMPTY;

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(MachineMenu.TYPE.get(),MachineScreen::new);
    }

    private MachineScreen(MachineMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title,menu.bodyWidth,menu.height,menu.tier,menu::value);
    }
    @Override int tabX() { return menu.hasMarker()?menu.bodyWidth-48:super.tabX(); }

    @Override protected void init() {
        super.init();
        sampleSlot=null;
        sample=ItemStack.EMPTY;
        if (menu.hasMarker()) control(15,103,85,126);
        if (menu.freezer) for (int i=0;i<ICE.length;i++)
            mode(i,51+25*i,85,ICE[i],Component.translatable("machine.miststar.mode."+i));
        if (menu.kind.equals("rock_former") || menu.kind.equals("filler")) {
            var icons=menu.kind.equals("filler")?FILL:ROCK;
            for (int i=0;i<icons.length;i++) mode(i,130+25*i,107,icons[i],label(menu.kind+"."+i));
        }
    }

    // JEI 与背包共用一个标记区域，标记不占用容器槽
    public Rect2i markArea() { return new Rect2i(leftPos+147,topPos+6,20,20); }
    public boolean canMark(ItemStack stack) { return menu.value(0)==0 && menu.canMark(stack); }
    public void mark(ItemStack stack) {
        if (canMark(stack)) send(MachineMenu.MARK+Item.getId(stack.getItem()));
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        if (menu.hasMarker() && (button==0 || button==1)) {
            if (markArea().contains((int)x,(int)y)) {
                captureControl(button);
                if (button==0) mark(menu.getCarried());
                else if (menu.value(0)==0 && menu.value(14)>=0) send(MachineMenu.CLEAR);
                return true;
            }
            if (button==0 && !hasShiftDown() && menu.getCarried().isEmpty())
                for (var slot:menu.slots) {
                    if (slot.index<4 || slot.index>=MachineMenu.SECONDARY || !isHovering(slot.x,slot.y,16,16,x,y) || !canMark(slot.getItem())) continue;
                    sampleSlot=slot;
                    sample=slot.getItem().copyWithCount(1);
                    return true;
                }
        }
        return super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        return sampleSlot!=null || super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if (button!=0 || sampleSlot==null) return super.mouseReleased(x,y,button);
        if (markArea().contains((int)x,(int)y) || isHovering(sampleSlot.x,sampleSlot.y,16,16,x,y)) mark(sample);
        sampleSlot=null;
        sample=ItemStack.EMPTY;
        return true;
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        if (sampleSlot!=null) {
            g.pose().pushPose();
            g.pose().translate(0,0,300);
            g.renderItem(sample,mx-8,my-8);
            g.pose().popPose();
            return;
        }
        Component tip=null;
        if (menu.hasMarker() && markArea().contains(mx,my)) {
            var recipe=menu.locked();
            if (menu.value(0)>0) tip=label("busy");
            else if (menu.value(14)<0) tip=label("mark_help");
            else tip=recipe==null?label("missing"):label("marked",recipe.output().getHoverName());
        } else if (menu.tier>=2 && isHovering(8,26,14,45,mx,my))
            tip=label("charge",menu.energy(),menu.energyCapacity(),menu.value(16));
        else if (menu.freezer && isHovering(24,26,11,45,mx,my))
            tip=label("water",menu.value(4),menu.fluidCapacity());
        else if (menu.fluidIn && fluidHover(true,mx,my)) tip=fluidTip(true);
        else if (menu.fluidOut && fluidHover(false,mx,my)) tip=fluidTip(false);
        else if (isHovering(arrow(),42,31,19,mx,my)) tip=label("progress",menu.value(0),menu.value(1));
        else if (portsOpen() && isHovering(menu.bodyWidth+30,45,22,20,mx,my)) tip=label("front_help");
        else if (hoveredSlot!=null && !hoveredSlot.hasItem()) {
            int slot=hoveredSlot.index;
            if (slot==3) tip=label("supply");
            else if (slot>=MachineMenu.SECONDARY) tip=label("extra");
            else if (slot==0 && menu.freezer && menu.value(5)<4) tip=label("bucket");
            else if (slot<3 && menu.hasMarker()) {
                var preview=preview(menu.locked(),slot);
                if (!preview.isEmpty()) tip=label("quantity",preview.getHoverName(),preview.getCount());
            }
        }
        if (tip==null) renderTooltip(g,mx,my);
        else g.renderTooltip(font,font.split(tip,184),mx,my);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panels(g);
        fit(g,title,8,11,menu.tier>=2?tabX()-12:menu.bodyWidth-16,DARK,false);
        var recipe=menu.locked();
        if (menu.hasMarker()) {
            int color=markArea().contains(mx,my) || sampleSlot!=null?0xfffff2b9:0xffffcc57;
            well(g,149,8,color);
            if (recipe!=null) g.renderItem(recipe.output(),149,8);
            else if (menu.value(14)>=0) g.drawString(font,"?",155,12,0xffffd8a6,true);
            else {
                g.fill(156,11,158,21,color);
                g.fill(152,15,162,17,color);
            }
        }
        if (menu.inputs>0) fit(g,label("input"),wide()?67:63,29,48,0xff00567a,true);
        else fit(g,label("intake"),67,46,50,0xff00567a,true);
        fit(g,label("output"),menu.sawmill?165:wide()?161:142,29,46,0xff803600,true);
        for (var slot:menu.slots) {
            if (!slot.isActive()) continue;
            int i=slot.index;
            well(g,slot.x,slot.y,i<2?IN:i==2 || i>=MachineMenu.SECONDARY?OUT:i==3?FE:0);
            if (slot.hasItem()) continue;
            if (i==3) bolt(g,slot.x,slot.y);
            if (i<3 && recipe!=null) {
                var hint=preview(recipe,i);
                if (hint.isEmpty()) continue;
                g.renderItem(hint,slot.x,slot.y);
                g.fill(slot.x,slot.y,slot.x+16,slot.y+16,170,0x958b8b8b);
                g.renderItemDecorations(font,hint,slot.x,slot.y);
            }
        }
        progress(g);
        if (menu.tier>=2) electric(g);
        else manual(g);
        if (menu.fluidIn) fluid(g,true);
        if (menu.fluidOut) fluid(g,false);
        g.fill(8,imageHeight-100,menu.bodyWidth-8,imageHeight-99,0xff999999);
        int inventoryX=(menu.bodyWidth-160)/2;
        g.drawString(font,playerInventoryTitle,inventoryX,imageHeight-95,DARK,false);
        if (menu.lineHead && menu.value(21)>0 && menu.value(21)<=Factories.PLANS.size()) {
            var plan=Factories.PLANS.get(menu.value(21)-1);
            var factory=Component.translatable("block.miststar.factory_"+plan.id());
            fit(g,label("connected",factory),inventoryX+108,imageHeight-95,104,0xff22562c,true);
        }
        g.pose().popPose();
    }

    private ItemStack preview(MachineRecipe recipe,int slot) {
        if (recipe==null) return ItemStack.EMPTY;
        if (slot==2) return recipe.output();
        // 两种粉可换位，另一格已有原料时按实物决定空格应放什么
        var other=menu.getSlot(1-slot).getItem();
        if (!other.isEmpty() && !(slot==0?recipe.second():recipe.first()).test(other)) slot=1-slot;
        Ingredient ingredient=slot==0?recipe.first():recipe.second();
        ItemStack[] variants=ingredient.getItems();
        if (variants.length==0) return ItemStack.EMPTY;
        int frame=minecraft.player.tickCount/30%variants.length;
        return variants[frame].copyWithCount(slot==0?recipe.firstCount():recipe.secondCount());
    }

    private boolean wide() { return menu.bodyWidth>176; }
    private int arrow() { return wide()?99:91; }

    private boolean fluidHover(boolean input,int mx,int my) {
        return isHovering(input?25:193,27,11,44,mx,my) || isHovering(input?36:130,65,62,24,mx,my);
    }

    private Component fluidTip(boolean input) {
        var fluid=menu.fluid(input);
        var name=fluid.isEmpty()?Component.translatable("hint.miststar.tank_empty"):fluid.getHoverName();
        return label(input?"fluid_in":"fluid_out",name,fluid.getAmount(),menu.fluidCapacity());
    }

    private void fluid(GuiGraphics g,boolean input) {
        var fluid=menu.fluid(input);
        int x=input?26:194,center=input?67:161;
        int color=input?IN:OUT;
        if (!fluid.isEmpty()) color=0xff000000 | IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(fluid);
        gauge(g,x,9,fluid.getAmount(),menu.fluidCapacity(),color);
        g.fill(x-1,73,x+10,75,input?IN:OUT);
        var name=fluid.isEmpty()?label(input?"liquid_in":"liquid_out"):fluid.getHoverName();
        fit(g,name,center,66,60,input?0xff00567a:0xff803600,true);
        fit(g,Component.literal(fluid.getAmount()+" mB"),center,78,60,DARK,true);
    }

    private void electric(GuiGraphics g) {
        gauge(g,10,10,menu.energy(),menu.energyCapacity(),FE);
        if (wide()) {
            fit(g,Component.literal(menu.energy()+" FE"),65,104,78,DARK,true);
            if (!menu.kind.equals("rock_former") && !menu.kind.equals("filler") && (menu.fluidIn || menu.fluidOut))
                fit(g,label("transfer"),156,104,90,DARK,true);
            return;
        }
        fit(g,Component.literal(menu.energy()+" FE"),63,64,50,DARK,true);
        if (menu.freezer) {
            gauge(g,25,9,menu.value(4),menu.fluidCapacity(),0xff43a8ff);
            fit(g,Component.literal(menu.value(4)+" mB"),142,64,48,DARK,true);
        } else if (menu.hasMarker()) {
            if (menu.value(14)<0) fit(g,label("mark"),103,81,128,DARK,true);
            else if (menu.value(15)==2)
                fit(g,Component.translatable("block.miststar.factory_vacuum"),103,81,128,DARK,true);
        } else fit(g,label("supply_short"),101,81,132,DARK,true);
    }

    private void manual(GuiGraphics g) {
        boolean mode=menu.kind.equals("rock_former") || menu.kind.equals("filler");
        if (mode) fit(g,label("crank"),59,91,104,DARK,true);
        else if (wide()) fit(g,label("crank"),143,104,118,DARK,true);
        else fit(g,label("crank"),88,78,160,DARK,true);
        if (menu.tier!=0) return;
        int left=Mth.clamp(8-menu.value(6),0,8);
        fit(g,label("wear",left),9,wide()?102:65,72,DARK,false);
        for (int i=0;i<8;i++) {
            int x=9+9*i,y=wide()?114:90;
            g.fill(x,y,x+8,y+4,i>=left?0xff797979:left>2?0xff478b37:0xffe44940);
        }
    }

    private void progress(GuiGraphics g) {
        int percent=menu.value(1)>0?Mth.clamp((int)(100L*menu.value(0)/menu.value(1)),0,100):0;
        for (int i=0;i<30;i++) {
            int x=arrow()+i,h=i<20?3:30-i;
            boolean done=i*100<percent*30;
            g.fill(x,51-h,x+1,51+h,done?0xffed9f20:0xff858585);
            g.fill(x,51-h,x+1,51-h+1,done?0xfffff2a2:DARK);
            g.fill(x,50+h,x+1,51+h,done?0xffbe690e:0xffffffff);
        }
        fit(g,Component.literal(percent+"%"),arrow()+15,64,30,DARK,true);
    }
}

abstract class MachinePanel<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    static final int DARK=0xff373737, FACE=0xffc6c6c6, IN=0xff36a8ed, OUT=0xffff9739, FE=0xff4fc66e;
    private static final int[] PORT={0xff777777,IN,OUT,FE};
    private final List<Control> controls=new ArrayList<>();
    private final IntUnaryOperator data;
    private final int body,tier;
    private int controlButtons;
    private boolean expanded;
    private List<Rect2i> portBounds=List.of();

    MachinePanel(T menu,Inventory inventory,Component title,int body,int height,int tier,IntUnaryOperator data) {
        super(menu,inventory,title);
        this.body=body;
        this.tier=tier;
        this.data=data;
        imageWidth=body;
        imageHeight=height;
    }

    static Component label(String key,Object... args) {
        return Component.translatable("menu.miststar.machine."+key,args);
    }

    int portCount() { return PORT.length; }
    int portColor(int state) { return PORT[state]; }
    void portMark(GuiGraphics g,int x,int y,int w,int state) {}
    int tabX() { return body-23; }
    final boolean portsOpen() { return expanded; }
    public final List<Rect2i> portAreas() { return expanded?portBounds:List.of(); }
    Component portLabel(int state) { return label("port."+state); }
    Component ironHint() { return label("passive"); }

    @Override protected void init() {
        super.init();
        controls.clear();
        controlButtons=0;
        if (tier<2) return;
        // 保持按钮、机身与槽位在同一位置，小窗口预留展开所需的右侧空间。
        leftPos=Math.max(0,Math.min((width-body)/2,width-body-84));
        portBounds=List.of(new Rect2i(leftPos+body,topPos,84,imageHeight));
        addRenderableWidget(new PortTab());
        // 从操作面正视机器，左下角折出背面
        control(9,body+41,32,22);
        control(10,body+41,78,22);
        control(11,body+17,55,22);
        control(12,body+65,55,22);
        control(13,body+17,78,22);
        if (tier>=3) {
            control(7,body+41,161,72);
            control(8,body+41,183,72);
        }
    }

    private void togglePorts() {
        expanded=!expanded;
        imageWidth=body+(expanded?84:0);
        for (var control:controls) control.update();
    }

    private final class PortTab extends Button {
        PortTab() {
            super(leftPos+tabX(),topPos+5,18,15,label("ports"),button->togglePorts(),DEFAULT_NARRATION);
            setTooltip(Tooltip.create(label("ports")));
        }
        @Override public boolean mouseClicked(double x,double y,int button) {
            if (!super.mouseClicked(x,y,button)) return false;
            captureControl(button);
            return true;
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY();
            g.fill(x,y,x+18,y+15,isHoveredOrFocused()?0xffffffff:DARK);
            g.fill(x+1,y+1,x+17,y+14,expanded?0xff414141:0xff626262);
            g.fill(x+3,y+3,x+9,y+5,IN);
            g.fill(x+3,y+7,x+9,y+9,OUT);
            g.fill(x+3,y+11,x+9,y+13,FE);
            for (int i=0;i<4;i++) {
                int px=x+(expanded?11+i:14-i);
                g.fill(px,y+7-i,px+1,y+8+i,0xffffffff);
            }
        }
    }

    void control(int id,int x,int y,int width) {
        controls.add(addRenderableWidget(new Control(id,leftPos+x-width/2,topPos+y-10,width,ItemStack.EMPTY)));
    }

    void mode(int index,int x,int y,Item icon,Component name) {
        var control=new Control(index+20,leftPos+x-11,topPos+y-10,22,new ItemStack(icon));
        control.setMessage(name);
        control.setTooltip(Tooltip.create(name));
        controls.add(addRenderableWidget(control));
    }

    void send(int id) {
        if (minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
    }

    // 控件接管按下后也要接管同一鼠标键的松开，否则原版容器会在落点放下或丢出手持物
    final void captureControl(int button) { controlButtons|=1<<button; }

    @Override public boolean mouseClicked(double x,double y,int button) {
        controlButtons&=~(1<<button);
        return super.mouseClicked(x,y,button);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        return (controlButtons&(1<<button))!=0 || super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if ((controlButtons&(1<<button))==0) return super.mouseReleased(x,y,button);
        controlButtons&=~(1<<button);
        setDragging(false);
        return true;
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}

    void panels(GuiGraphics g) {
        for (var control:controls) control.update();
        panel(g,0,body);
        if (!expanded) return;
        panel(g,body,84);
        g.pose().pushPose();
        g.pose().translate(body,0,0);
        fit(g,label("ports"),41,9,70,DARK,true);
        g.fill(30,45,52,65,0xffa8a8a8);
        fit(g,label("front"),41,51,20,DARK,true);
        for (int i=0;i<portCount();i++) {
            int y=93+i*11;
            g.fill(9,y,18,y+8,DARK);
            g.fill(10,y+1,17,y+7,portColor(i));
            fit(g,portLabel(i),22,y,56,DARK,false);
        }
        fit(g,Component.literal(data.applyAsInt(16)+" FE/t"),41,139,70,0xff18582e,true);
        if (tier==2) fit(g,ironHint(),41,165,70,DARK,true);
        g.pose().popPose();
    }

    static void gauge(GuiGraphics g,int x,int width,int value,int max,int color) {
        int top=70-Math.clamp(value*42L/Math.max(1,max),0,42);
        g.fill(x-1,27,x+width+1,71,DARK);
        g.fill(x,28,x+width,70,0xff535353);
        g.fill(x,top,x+width,70,color);
        g.fill(x,top,x+2,70,0x4affffff);
        for (int y=33;y<70;y+=6) g.fill(x+width-4,y,x+width,y+1,0x88000000);
    }

    static void bolt(GuiGraphics g,int x,int y) {
        for (int i=0;i<6;i++) {
            g.fill(x+7-i/2,y+2+i,x+11-i/2,y+3+i,0xfff7df69);
            g.fill(x+7-i/2,y+8+i,x+11-i/2,y+9+i,0xfff6bc36);
        }
    }

    private void panel(GuiGraphics g,int x,int width) {
        g.fill(x+2,0,x+width-2,imageHeight,0xff101010);
        g.fill(x,2,x+width,imageHeight-2,0xff101010);
        g.fill(x+1,1,x+width-1,imageHeight-1,0xff565656);
        g.fill(x+1,1,x+width-3,imageHeight-3,0xffffffff);
        g.fill(x+3,3,x+width-3,imageHeight-3,FACE);
    }

    static void well(GuiGraphics g,int x,int y,int edge) {
        if (edge!=0) g.fill(x-3,y-3,x+19,y+19,edge);
        g.fill(x-1,y-1,x+17,y+17,0xffffffff);
        g.fill(x-1,y-1,x+16,y+16,DARK);
        g.fill(x,y,x+16,y+16,0xff8b8b8b);
    }

    void fit(GuiGraphics g,Component line,int x,int y,int limit,int color,boolean centered) {
        int width=font.width(line);
        float scale=Math.min(1f,(float)limit/Math.max(1,width));
        g.pose().pushPose();
        g.pose().translate(x-(centered?Math.round(width*scale/2):0),y+Math.round(4*(1-scale)),0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,line,0,0,color,false);
        g.pose().popPose();
    }

    private final class Control extends Button {
        private final int id;
        private final ItemStack icon;
        private int state=-1,station;

        Control(int id,int x,int y,int width,ItemStack icon) {
            super(x,y,width,20,Component.empty(),b->send(id),DEFAULT_NARRATION);
            this.id=id;
            this.icon=icon;
            update();
        }

        @Override public boolean mouseClicked(double x,double y,int button) {
            if (!super.mouseClicked(x,y,button)) return false;
            captureControl(button);
            return true;
        }

        void update() {
            int value=data.applyAsInt(id>=20?5:id);
            visible=(id<7 || id>13 || expanded) && (id!=15 || data.applyAsInt(14)>=0 && value!=2);
            active=visible && (id<15 || data.applyAsInt(0)==0);
            if (id>=9 && id<=13) value=Mth.clamp(value,0,portCount()-1);
            // 风力和水力机组收起燃料口时保留配置，悬停提示仍需随机组刷新
            int line=id>=9 && id<=13 && menu instanceof GridPowerMenu grid?grid.value(21):0;
            if (state==value && station==line) return;
            station=line;
            state=value;
            Component message;
            Component tip;
            if (id>=20) return;
            if (id==15) {
                message=label(state==0?"ratio":"premix");
                tip=label("switch");
            } else if (id<9) {
                message=label(id==7?"pull":"push");
                tip=label(state==0?"off":"on",message);
            } else {
                message=label("side."+id);
                tip=label("change",message,portLabel(state));
            }
            setMessage(message);
            setTooltip(Tooltip.create(tip));
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY(),w=getWidth();
            boolean selected=id>=20?state==id-20:id<9 && state!=0;
            int color=id>=9 && id<=13?portColor(state):selected && id<9?portColor(id==8?2:1):selected?IN:0xffacacac;
            g.fill(x,y,x+w,y+20,isHoveredOrFocused()?0xffffffff:DARK);
            g.fill(x+1,y+1,x+w-1,y+19,selected?DARK:0xffeeeeee);
            g.fill(x+2,y+2,x+w-1,y+19,0xff676767);
            g.fill(x+2,y+2,x+w-2,y+18,color);
            if (id>=9 && id<=13) portMark(g,x,y,w,state);
            if (id>=20) g.renderItem(icon,x+3,y+2);
            else {
                if (id<9) {
                    g.fill(x+5,y+6,x+13,y+14,DARK);
                    g.fill(x+6,y+7,x+12,y+13,0xffededed);
                    if (selected) g.fill(x+7,y+8,x+11,y+12,DARK);
                }
                int ink=!active?0xff636363:color==PORT[0]?0xffffffff:0xff161616;
                fit(g,getMessage(),x+w/2+(id<9?5:0),y+6,id<9?52:w-5,ink,true);
            }
        }
    }
}
