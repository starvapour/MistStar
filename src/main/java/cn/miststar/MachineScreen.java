package cn.miststar;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class MachineScreen extends AbstractContainerScreen<MachineMenu> {
    private static final int DARK=0xff373737, FACE=0xffc6c6c6, IN=0xff36c3ed, OUT=0xffff9739, FE=0xffe44940;
    private static final int[] PORT={0xff777777,IN,OUT,FE};
    private static final Item[] ICE={Items.ICE,Items.SNOW_BLOCK,Items.SNOWBALL,Items.POWDER_SNOW_BUCKET,Items.PACKED_ICE};
    private Slot sampleSlot;
    private ItemStack sample=ItemStack.EMPTY;

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(MachineMenu.TYPE.get(),MachineScreen::new);
    }

    private MachineScreen(MachineMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=menu.tier>=2?260:176;
        imageHeight=198;
    }

    private static Component label(String key,Object... args) {
        return Component.translatable("menu.miststar.machine."+key,args);
    }

    @Override protected void init() {
        super.init();
        sampleSlot=null;
        sample=ItemStack.EMPTY;
        if (menu.tier<2) return;
        // 从操作面正视机器，左下角折出背面
        control(9,217,32,22);
        control(10,217,78,22);
        control(11,193,55,22);
        control(12,241,55,22);
        control(13,193,78,22);
        if (menu.tier>=3) {
            control(7,217,161,72);
            control(8,217,183,72);
        }
        if (menu.hasMarker()) control(15,103,85,126);
        if (menu.freezer) for (int i=0;i<ICE.length;i++) control(20+i,51+25*i,85,22);
    }

    private void control(int id,int x,int y,int width) {
        addRenderableWidget(new Control(id,leftPos+x-width/2,topPos+y-10,width));
    }

    private void send(int id) {
        if (minecraft.gameMode!=null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);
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
                if (button==0) mark(menu.getCarried());
                else if (menu.value(0)==0 && menu.value(14)>=0) send(MachineMenu.CLEAR);
                return true;
            }
            if (button==0 && !hasShiftDown() && menu.getCarried().isEmpty())
                for (var slot:menu.slots) {
                    if (slot.index<4 || !isHovering(slot.x,slot.y,16,16,x,y) || !canMark(slot.getItem())) continue;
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
            tip=label("charge",menu.energy(),MachineEntity.CAPACITY,menu.value(16));
        else if (menu.freezer && isHovering(24,26,11,45,mx,my))
            tip=label("water",menu.value(4),MachineEntity.WATER);
        else if (isHovering(91,42,31,19,mx,my)) tip=label("progress",menu.value(0),menu.value(1));
        else if (menu.tier>=2 && isHovering(206,45,22,20,mx,my)) tip=label("front_help");
        else if (hoveredSlot!=null && !hoveredSlot.hasItem()) {
            int slot=hoveredSlot.index;
            if (slot==3) tip=label("supply");
            else if (slot==0 && menu.freezer && menu.value(5)<4) tip=label("bucket");
            else if (slot<3 && menu.hasMarker()) {
                var preview=preview(menu.locked(),slot);
                if (!preview.isEmpty()) tip=label("quantity",preview.getHoverName(),preview.getCount());
            }
        }
        if (tip==null) renderTooltip(g,mx,my);
        else g.renderTooltip(font,font.split(tip,184),mx,my);
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        for (var widget:children()) if (widget instanceof Control c) c.update();
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        panel(g,0,176);
        fit(g,title,8,11,menu.hasMarker()?135:160,DARK,false);
        if (menu.tier>=2) sidebar(g);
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
        fit(g,label("input"),63,29,48,0xff00567a,true);
        fit(g,label("output"),142,29,46,0xff803600,true);
        for (var slot:menu.slots) {
            if (!slot.isActive()) continue;
            int i=slot.index;
            well(g,slot.x,slot.y,i<2?IN:i==2?OUT:i==3?FE:0);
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
        g.fill(8,98,168,99,0xff999999);
        g.drawString(font,playerInventoryTitle,8,103,DARK,false);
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

    private void sidebar(GuiGraphics g) {
        panel(g,176,84);
        fit(g,label("ports"),217,9,70,DARK,true);
        g.fill(206,45,228,65,0xffa8a8a8);
        fit(g,label("front"),217,51,20,DARK,true);
        for (int i=0;i<PORT.length;i++) {
            int y=93+i*11;
            g.fill(185,y,194,y+8,DARK);
            g.fill(186,y+1,193,y+7,PORT[i]);
            g.drawString(font,label("port."+i),198,y,DARK,false);
        }
        fit(g,Component.literal(menu.value(16)+" FE/t"),217,139,70,0xff82251f,true);
        if (menu.tier==2) fit(g,label("passive"),217,165,70,DARK,true);
    }

    private void electric(GuiGraphics g) {
        gauge(g,10,10,menu.energy(),MachineEntity.CAPACITY,FE);
        fit(g,Component.literal(menu.energy()+" FE"),63,64,50,DARK,true);
        if (menu.freezer) {
            gauge(g,25,9,menu.value(4),MachineEntity.WATER,0xff43a8ff);
            fit(g,Component.literal(menu.value(4)+" mB"),142,64,48,DARK,true);
        } else if (menu.hasMarker()) {
            if (menu.value(14)<0) fit(g,label("mark"),103,81,128,DARK,true);
        } else fit(g,label("supply_short"),101,81,132,DARK,true);
    }

    private void manual(GuiGraphics g) {
        fit(g,label("crank"),88,78,160,DARK,true);
        if (menu.tier!=0) return;
        int left=Mth.clamp(8-menu.value(6),0,8);
        fit(g,label("wear",left),9,65,72,DARK,false);
        for (int i=0;i<8;i++) {
            int x=9+9*i;
            g.fill(x,90,x+8,94,i>=left?0xff797979:left>2?0xff478b37:FE);
        }
    }

    private void progress(GuiGraphics g) {
        int percent=menu.value(1)>0?Mth.clamp((int)(100L*menu.value(0)/menu.value(1)),0,100):0;
        for (int i=0;i<30;i++) {
            int x=91+i,h=i<20?3:30-i;
            boolean done=i*100<percent*30;
            g.fill(x,51-h,x+1,51+h,done?0xffed9f20:0xff858585);
            g.fill(x,51-h,x+1,51-h+1,done?0xfffff2a2:DARK);
            g.fill(x,50+h,x+1,51+h,done?0xffbe690e:0xffffffff);
        }
        fit(g,Component.literal(percent+"%"),106,64,30,DARK,true);
    }

    private static void gauge(GuiGraphics g,int x,int width,int value,int max,int color) {
        int top=70-Mth.clamp(value*42/max,0,42);
        g.fill(x-1,27,x+width+1,71,DARK);
        g.fill(x,28,x+width,70,0xff535353);
        g.fill(x,top,x+width,70,color);
        g.fill(x,top,x+2,70,0x4affffff);
        for (int y=33;y<70;y+=6) g.fill(x+width-4,y,x+width,y+1,0x88000000);
    }

    private static void bolt(GuiGraphics g,int x,int y) {
        for (int i=0;i<6;i++) {
            g.fill(x+7-i/2,y+2+i,x+11-i/2,y+3+i,0xfff7df69);
            g.fill(x+7-i/2,y+8+i,x+11-i/2,y+9+i,0xfff6bc36);
        }
    }

    private static void panel(GuiGraphics g,int x,int width) {
        g.fill(x+2,0,x+width-2,198,0xff101010);
        g.fill(x,2,x+width,196,0xff101010);
        g.fill(x+1,1,x+width-1,197,0xff565656);
        g.fill(x+1,1,x+width-3,195,0xffffffff);
        g.fill(x+3,3,x+width-3,195,FACE);
    }

    private static void well(GuiGraphics g,int x,int y,int edge) {
        if (edge!=0) g.fill(x-3,y-3,x+19,y+19,edge);
        g.fill(x-1,y-1,x+17,y+17,0xffffffff);
        g.fill(x-1,y-1,x+16,y+16,DARK);
        g.fill(x,y,x+16,y+16,0xff8b8b8b);
    }

    private void fit(GuiGraphics g,Component line,int x,int y,int limit,int color,boolean centered) {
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
        private int state=-1;

        Control(int id,int x,int y,int width) {
            super(x,y,width,20,Component.empty(),b->send(id),DEFAULT_NARRATION);
            this.id=id;
            icon=id>=20?new ItemStack(ICE[id-20]):ItemStack.EMPTY;
            update();
        }

        void update() {
            visible=id!=15 || menu.value(14)>=0;
            active=visible && (id<15 || menu.value(0)==0);
            int value=menu.value(id>=20?5:id);
            if (id>=9 && id<=13) value=Mth.clamp(value,0,PORT.length-1);
            if (state==value) return;
            state=value;
            Component message;
            Component tip;
            if (id>=20) {
                message=Component.translatable("machine.miststar.mode."+(id-20));
                tip=message;
            } else if (id==15) {
                message=label(state==0?"ratio":"premix");
                tip=label("switch");
            } else if (id<9) {
                message=label(id==7?"pull":"push");
                tip=label(state==0?"off":"on",message);
            } else {
                message=label("side."+id);
                tip=label("change",message,label("port."+state));
            }
            setMessage(message);
            setTooltip(Tooltip.create(tip));
        }

        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            int x=getX(),y=getY(),w=getWidth();
            boolean selected=id>=20?state==id-20:id<9 && state!=0;
            int color=id>=9 && id<=13?PORT[state]:selected?id==8?OUT:IN:0xffacacac;
            g.fill(x,y,x+w,y+20,isHoveredOrFocused()?0xffffffff:DARK);
            g.fill(x+1,y+1,x+w-1,y+19,selected?DARK:0xffeeeeee);
            g.fill(x+2,y+2,x+w-1,y+19,0xff676767);
            g.fill(x+2,y+2,x+w-2,y+18,color);
            if (id>=20) g.renderItem(icon,x+3,y+2);
            else {
                if (id<9) {
                    g.fill(x+5,y+6,x+13,y+14,DARK);
                    g.fill(x+6,y+7,x+12,y+13,0xffededed);
                    if (selected) g.fill(x+7,y+8,x+11,y+12,DARK);
                }
                int ink=!active?0xff636363:color==PORT[0] || color==FE?0xffffffff:0xff161616;
                fit(g,getMessage(),x+w/2+(id<9?5:0),y+6,id<9?52:w-5,ink,true);
            }
        }
    }
}
