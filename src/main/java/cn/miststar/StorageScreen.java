package cn.miststar;

import java.util.ArrayList;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

import static cn.miststar.StorageMenu.*;

final class StorageScreen extends AbstractContainerScreen<StorageMenu> {
    private static final int INK=0xffecf7ff,SOFT=0xffaccad9,BLUE=0xff61bfff,ORANGE=0xffffb460,
            LIME=0xff80eab4,EDGE=0xff547785,DARK=0xff0b1823;
    private final Control[] controls=new Control[TAKE+1];
    private int pressed=-1;

    static void register(IEventBus bus) {
        bus.addListener((RegisterMenuScreensEvent event)->event.register(StorageMenu.TYPE.get(),StorageScreen::new));
    }

    private StorageScreen(StorageMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=232;
        imageHeight=menu.port?144:226;
    }

    @Override protected void init() {
        if (menu.warehouse) { initWarehouse(); return; }
        super.init();
        if (menu.port) {
            button(OFF,12,54,49,"off");
            button(INPUT,65,54,49,"in");
            button(OUTPUT,118,54,49,"out");
            button(BOTH,171,54,49,"both");
            button(TOGGLE,12,80,208,"passive");
        } else {
            button(STORE,98,109,59,"store");
            button(TAKE,161,109,59,"take");
        }
        refresh();
    }

    private void button(int id,int x,int y,int w,String key) {
        controls[id]=addRenderableWidget(new Control(id,leftPos+x,topPos+y,w,label(key)));
    }

    private void refresh() {
        if (menu.warehouse) {
            catalog.refresh();
            first=Math.min(first,maxRow());
            return;
        }
        for (var button:controls) if (button!=null) button.visible=menu.valid();
        if (!menu.valid()) return;
        if (menu.port) {
            boolean active=menu.value(AUTO)!=0;
            int mode=(int)menu.value(MODE);
            for (int id=OFF;id<=BOTH;id++) controls[id].active=mode!=id;
            var toggle=controls[TOGGLE];
            toggle.active=mode!=OFF && mode!=BOTH && menu.value(TIER)>=3;
            toggle.setMessage(label(mode==OFF?"closed":!active?"passive":mode==INPUT?"pull":"push"));
        } else {
            boolean held=!menu.getCarried().isEmpty();
            controls[STORE].active=!menu.overflow() && held;
            controls[TAKE].active=menu.value(AMOUNT)>0 && held;
        }
    }

    private final class Control extends Button {
        private final int id;
        Control(int id,int x,int y,int w,Component name) {
            super(x,y,w,19,name,b->{},DEFAULT_NARRATION);
            this.id=id;
        }
        @Override public void onPress() { menu.request(id,-1); }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial) {
            boolean chosen=menu.port && id<=BOTH && id==menu.value(MODE);
            int accent=switch (id) {
                case INPUT,STORE -> BLUE;
                case OUTPUT,TAKE -> ORANGE;
                case BOTH -> INK;
                case TOGGLE -> menu.value(AUTO)!=0?LIME:SOFT;
                default -> SOFT;
            };
            int x=getX(),y=getY();
            g.fill(x,y,x+width,y+height,active && isHoveredOrFocused()?INK:chosen?accent:EDGE);
            g.fill(x+1,y+1,x+width-1,y+height-1,chosen?0xff29465a:active?0xff193446:DARK);
            if (id==BOTH) {
                for (int dx=0;dx<width;dx+=4) {
                    int c=(dx&4)==0?BLUE:ORANGE;
                    g.fill(x+dx,y,x+Math.min(dx+4,width),y+1,c);
                    g.fill(x+dx,y+height-1,x+Math.min(dx+4,width),y+height,c);
                }
                for (int dy=1;dy<height-1;dy+=4) {
                    int c=(dy&4)==0?ORANGE:BLUE;
                    g.fill(x,y+dy,x+1,y+Math.min(dy+4,height-1),c);
                    g.fill(x+width-1,y+dy,x+width,y+Math.min(dy+4,height-1),c);
                }
            }
            if (chosen) g.fill(x+4,y+height-3,x+width-4,y+height-2,accent);
            fit(g,getMessage(),x+3,y+6,width-6,active || chosen || id==TOGGLE?accent:0xff748997,true);
        }
    }

    private static String number(long n) { return String.format(Locale.ROOT,"%,d",n); }
    private static String shortNumber(long n) {
        if (n<1000) return Long.toString(n);
        int i=0;
        while (n>=1_000_000) { n/=1000; i++; }
        long decimal=n/100%10;
        return n/1000+(n<10_000 && decimal>0?"."+decimal:"")+"kMGTPE".charAt(i);
    }

    private void fit(GuiGraphics g,Component text,int x,int y,int max,int color,boolean center) {
        int width=font.width(text);
        float scale=Math.min(1,(float)max/Math.max(1,width));
        g.pose().pushPose();
        g.pose().translate(x+(center?(max-width*scale)/2:0),y+4*(1-scale),0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,text,0,0,color,false);
        g.pose().popPose();
    }

    private WarehouseList catalog;
    private EditBox search;
    private int cols,lines,first;
    private double grab=-1,scroll;

    int columns() { return cols; }
    int rows() { return lines; }
    int offset() { return first; }
    int entryAt(int cell) {
        if (cell<0 || cell>=cols*lines) return -1;
        return catalog.id(first*cols+cell);
    }

    private void initWarehouse() {
        int anchor=first*cols;
        cols=Math.clamp((width-92)/18,12,16);
        cols=Math.min(cols,Math.max(9,(width-42)/18));
        if (menu.crafting) cols=Math.max(14,cols);
        lines=Math.clamp((height-130)/18,6,16);
        imageWidth=32+18*cols;
        imageHeight=126+18*lines;
        menu.moveInventory((imageWidth-(menu.crafting?264:160))/2,46+18*lines);
        super.init();
        String old=search==null?"":search.getValue();
        boolean editing=search!=null && search.isFocused();
        catalog=new WarehouseList(menu,minecraft.getLanguageManager().getSelected(),catalog);
        search=addRenderableWidget(new EditBox(font,leftPos+10,topPos+20,imageWidth-105,16,label("search")));
        search.setHint(label("search"));
        search.setMaxLength(96);
        search.setResponder(q->{
            catalog.filter(q);
            first=0;
            scroll=0;
        });
        search.setValue(old);
        if (editing) setFocused(search);
        first=anchor/cols;
        pressed=-1;
        grab=-1;
        refresh();
    }

    private int maxRow() { return Math.max(0,Math.ceilDiv(catalog.size(),cols)-lines); }

    private int thumb() { return Math.max(12,18*lines*lines/(lines+maxRow())); }

    private int thumbTop() { return maxRow()==0?40:40+Math.round((18*lines-thumb())*((float)first/maxRow())); }

    private void dragTo(double y) {
        if (maxRow()==0) return;
        double fraction=(y-topPos-40-grab)/(18*lines-thumb());
        first=Math.clamp(Math.round(fraction*maxRow()),0,maxRow());
    }

    private int index(double mx,double my) {
        int x=(int)Math.floor(mx)-leftPos-10,y=(int)Math.floor(my)-topPos-40;
        return menu.warehouse && x>=0 && y>=0 && x<18*cols && y<18*lines?x/18+y/18*cols:-1;
    }

    int transferX(boolean input) {
        int inset=(imageWidth-160)/2;
        return input?inset/2-10:imageWidth-inset/2-10;
    }
    int transferY() { return 51+18*lines; }
    private boolean overTransfer(boolean input,double x,double y) {
        return menu.media() && isHovering(transferX(input),transferY(),20,62,x,y);
    }

    Rect2i craftArea() {
        var slot=menu.getSlot(RESULT);
        return new Rect2i(leftPos+slot.x-1,topPos+slot.y-1,18,18);
    }

    boolean canRequestCraft() {
        return menu.crafting && menu.valid() && menu.getCarried().isEmpty() && minecraft.screen==this;
    }

    PdaIcons.Hit ingredientAt(double x,double y) {
        if (search==null || search.isFocused() || !menu.getCarried().isEmpty()) return null;
        int cell=index(x,y);
        int id=entryAt(cell);
        if (id<0 || menu.limited(id) || menu.sample(id).isEmpty()) return null;
        var area=new Rect2i(leftPos+10+18*(cell%cols),topPos+40+18*(cell/cols),18,18);
        return new PdaIcons.Hit(menu.sample(id),area);
    }

    private boolean clickWarehouse(double mx,double my,int button) {
        if (search.isMouseOver(mx,my)) {
            setFocused(search);
            if (button==1) search.setValue("");
            else search.mouseClicked(mx,my,button);
        } else {
            setFocused(null);
            int cell=index(mx,my);
            if (cell>=0) {
                int id=entryAt(cell);
                if (button<=1 && menu.valid()) {
                    if (menu.media()) {
                        if (menu.getCarried().isEmpty()) {
                            if (button==1) menu.request(MARK,-1);
                            else if (id>=0 && !menu.limited(id)) menu.request(MARK,marked(id)?-1:id);
                        } else if (id>=0 && !menu.limited(id) && button==0) menu.request(TAKE,id);
                        else if (!menu.overflow()) menu.request(STORE,-1);
                    } else if (!menu.getCarried().isEmpty()) {
                        if (!menu.overflow()) menu.request(button==1?STORE_ONE:STORE,-1);
                    } else if (id>=0 && !menu.limited(id)) {
                        menu.request(hasShiftDown()?QUICK:button==1?ONE:TAKE,id);
                    }
                }
            } else if (overTransfer(true,mx,my)) {
                if (button==0 && !menu.getCarried().isEmpty() && !menu.overflow()) menu.request(STORE,-1);
            } else if (overTransfer(false,mx,my)) {
                if (button==1 && menu.getCarried().isEmpty()) menu.request(MARK,-1);
                if (button==0 && !menu.getCarried().isEmpty()) menu.request(TAKE,-1);
            } else if (isHovering(imageWidth-20,40,10,18*lines,mx,my)) {
                if (button==0 && maxRow()>0) {
                    double local=my-topPos-thumbTop();
                    grab=local>=0 && local<thumb()?local:thumb()/2.0;
                    dragTo(my);
                }
            } else if (isHovering(imageWidth-91,20,82,16,mx,my)) {
                if (button==0) {
                    catalog.sort(mx>=leftPos+imageWidth-29);
                    first=0;
                    scroll=0;
                    refresh();
                }
            } else return false;
        }
        pressed=button;
        return true;
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (search!=null && search.isFocused()) {
            if (key==256 || key==257 || key==335) setFocused(null);
            else search.keyPressed(key,scan,modifiers);
            return true;
        }
        if (search!=null && key==70 && hasControlDown()) {
            setFocused(search);
            search.moveCursorToEnd(false);
            search.setHighlightPos(0);
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }

    @Override public boolean mouseClicked(double mx,double my,int button) {
        if (menu.warehouse && clickWarehouse(mx,my,button)) return true;
        for (var control:controls) if (control!=null && control.visible
                && mx>=control.getX() && mx<control.getX()+control.getWidth()
                && my>=control.getY() && my<control.getY()+control.getHeight()) {
            pressed=button;
            if (control.active && button==0) {
                control.playDownSound(minecraft.getSoundManager());
                control.onPress();
            }
            return true;
        }
        return super.mouseClicked(mx,my,button);
    }

    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy) {
        if (grab>=0 && b==0) dragTo(y);
        return pressed==b || super.mouseDragged(x,y,b,dx,dy);
    }

    @Override public boolean mouseReleased(double x,double y,int b) {
        if (b==pressed) { pressed=-1; grab=-1; return true; }
        return super.mouseReleased(x,y,b);
    }

    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        if (menu.warehouse && vertical!=0 && isHovering(9,19,imageWidth-18,21+lines*18,x,y)) {
            scroll-=vertical;
            int delta=(int)scroll;
            scroll-=delta;
            first=Math.clamp((long)first+delta,0,maxRow());
            return true;
        }
        return super.mouseScrolled(x,y,horizontal,vertical);
    }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {}

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        refresh();
        super.render(g,mx,my,partial);
        if (menu.warehouse) { warehouseTip(g,mx,my); return; }
        if (menu.ready() && menu.valid() && !menu.port && (isHovering(12,31,MachinePanel.METER_W,MachinePanel.HEIGHT,mx,my)
                || isHovering(38,37,182,17,mx,my))) {
            var quantity=number(menu.value(AMOUNT))+" / "+number(menu.value(CAPACITY))+" "+Storage.units(menu.kind());
            g.renderTooltip(font,Component.literal(quantity),mx,my);
        }
        else renderTooltip(g,mx,my);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        g.fill(0,0,imageWidth,imageHeight,0xff081018);
        g.fill(1,1,imageWidth-1,imageHeight-1,EDGE);
        g.fillGradient(2,2,imageWidth-2,imageHeight-2,0xff203745,0xff0c1925);
        for (var slot:menu.slots) {
            g.fill(slot.x-1,slot.y-1,slot.x+17,slot.y+17,0xff405968);
            g.fill(slot.x,slot.y,slot.x+16,slot.y+16,DARK);
        }
        if (menu.warehouse) {
            warehouse(g,mx,my);
            g.pose().popPose();
            return;
        }
        fit(g,title,11,10,menu.valid()?139:210,INK,false);
        if (menu.ready()) {
            if (menu.valid()) {
                fit(g,Component.literal(menu.value(WIDTH)+" × "+menu.value(DEPTH)+" × "+menu.value(HEIGHT)),
                        152,10,68,SOFT,true);
                if (menu.port) port(g);
                else contents(g);
            } else guide(g);
        }
        g.pose().popPose();
    }

    private void guide(GuiGraphics g) {
        g.fill(10,25,222,26,EDGE);
        fit(g,label("unformed"),12,34,208,ORANGE,false);
        String[] keys={"size","units","edge",menu.port?"wall":"open"};
        for (int i=0;i<keys.length;i++) fit(g,label(keys[i]),12,52+i*16,208,SOFT,false);
        fit(g,label("guide"),12,120,208,LIME,false);
    }

    private void port(GuiGraphics g) {
        g.fill(10,25,222,26,EDGE);
        var kind=kindName(menu.kind());
        var face=Component.translatable("conduit.miststar."+menu.face().getName());
        fit(g,label("side",kind,face),12,34,208,INK,false);
        boolean send=menu.value(MODE)==OUTPUT && menu.value(AUTO)!=0
                && (menu.kind()==Storage.Kind.LIQUID || menu.kind()==Storage.Kind.GAS);
        fit(g,label(menu.overflow()?"overflow":menu.value(MODE)==BOTH?"both_help":send?"mark_help":
                menu.value(TIER)==2?"iron":"wall"),12,107,208,menu.overflow()?ORANGE:SOFT,false);
        fit(g,rate(),12,123,208,SOFT,false);
    }

    private Component rate() {
        String n=number(menu.value(RATE));
        return menu.kind()==Storage.Kind.ITEM?label("items_rate",n):label("rate",n,Storage.units(menu.kind()));
    }

    private void contents(GuiGraphics g) {
        long stored=menu.value(AMOUNT),limit=menu.value(CAPACITY);
        int color=menu.overflow()?0xfffd876a:LIME;
        MachinePanel.meter(g,12,31,stored,limit,MachinePanel.CHARGE,MachinePanel.FE);
        g.renderItem(new ItemStack(Machines.item(Storage.id(Storage.Part.POWER,(int)menu.value(TIER)))),34,35);
        fit(g,label("cells",menu.value(CELLS)),55,40,165,color,false);
        fit(g,rate(),55,62,165,SOFT,false);
        fit(g,label("battery"),12,95,208,SOFT,false);
        int percent=limit<=0?0:(int)(100*Math.min(1,(double)stored/limit));
        fit(g,Component.literal(percent+"%"),12,114,80,color,true);
        fit(g,label(menu.overflow()?"overflow":"inventory"),12,132,208,menu.overflow()?ORANGE:SOFT,true);
    }

    private void warehouseTip(GuiGraphics g,int mx,int my) {
        int cell=index(mx,my);
        if (overTransfer(true,mx,my)) g.renderTooltip(font,label("media_in"),mx,my);
        else if (overTransfer(false,mx,my)) {
            var tip=new ArrayList<Component>();
            tip.add(menu.fluid().isEmpty()?label("unmarked"):menu.fluid().getHoverName());
            tip.add(label("media_out"));
            tip.add(label("mark_help"));
            g.renderComponentTooltip(font,tip,mx,my);
        } else if (cell>=0) {
            if (!menu.getCarried().isEmpty()) return;
            int id=entryAt(cell);
            if (menu.media()) {
                if (id<0 || menu.fluid(id).isEmpty()) return;
                var tip=new ArrayList<Component>();
                tip.add(menu.fluid(id).getHoverName());
                tip.add(Component.literal(number(menu.count(id))+" mB").withStyle(ChatFormatting.AQUA));
                if (marked(id)) tip.add(label("marked").copy().withStyle(ChatFormatting.GOLD));
                tip.add(label(menu.limited(id)?"limited":"media_select").copy().withStyle(ChatFormatting.GRAY));
                tip.add(label("container_help").copy().withStyle(ChatFormatting.GRAY));
                g.renderComponentTooltip(font,tip,mx,my);
                return;
            }
            if (id<0 || menu.sample(id).isEmpty()) return;
            var tip=new ArrayList<>(getTooltipFromContainerItem(menu.sample(id)));
            tip.add(label("quantity",number(menu.count(id))).copy().withStyle(ChatFormatting.AQUA));
            tip.add(label(menu.limited(id)?"limited":"select").copy().withStyle(menu.limited(id)?ChatFormatting.GOLD:ChatFormatting.GRAY));
            g.renderComponentTooltip(font,tip,mx,my);
        } else if (isHovering(10,4,imageWidth-20,14,mx,my)) {
            var summary=new ArrayList<Component>();
            summary.add(totals(false));
            summary.add(types(false));
            summary.add(label(menu.media()?"container_help":"deposit"));
            if (menu.overflow()) summary.add(label("overflow"));
            g.renderComponentTooltip(font,summary,mx,my);
        } else if (isHovering(imageWidth-91,20,60,16,mx,my))
            g.renderTooltip(font,label("sort_help",label(catalog.sortKey())),mx,my);
        else if (isHovering(imageWidth-28,20,19,16,mx,my))
            g.renderTooltip(font,label(catalog.descending()?"descending":"ascending"),mx,my);
        else if (search.isMouseOver(mx,my) && !search.isFocused())
            g.renderTooltip(font,label("search_help"),mx,my);
        else if (menu.crafting && menu.getCarried().isEmpty()
                && (isHovering(menu.getSlot(CRAFT).x,menu.getSlot(CRAFT).y-19,88,16,mx,my)
                    || !menu.getSlot(RESULT).hasItem() && craftArea().contains(mx,my))) {
            var tip=new ArrayList<Component>();
            tip.add(label("craft_help"));
            if (PdaIcons.enabled) tip.add(label("craft_jei").copy().withStyle(ChatFormatting.AQUA));
            g.renderComponentTooltip(font,tip,mx,my);
        }
        else renderTooltip(g,mx,my);
    }

    private Component totals(boolean abbreviated) {
        long n=menu.value(AMOUNT),max=menu.value(CAPACITY);
        String value=abbreviated?shortNumber(n)+"/"+shortNumber(max):number(n)+" / "+number(max);
        return menu.media()?Component.literal(value+" mB"):label("stacks",value);
    }

    private Component types(boolean abbreviated) {
        long n=menu.value(TYPES),max=menu.value(LIMIT);
        String value=abbreviated?shortNumber(n):number(n);
        return menu.media()?label("media_types",value):label("types",value,abbreviated?shortNumber(max):number(max));
    }

    private boolean marked(int id) {
        return !menu.fluid().isEmpty() && FluidStack.isSameFluidSameComponents(menu.fluid(),menu.fluid(id));
    }

    private void icon(GuiGraphics g,FluidStack sample,int x,int y) {
        var style=IClientFluidTypeExtensions.of(sample.getFluid());
        var texture=style.getStillTexture(sample);
        if (texture==null) texture=style.getFlowingTexture(sample);
        int tint=style.getTintColor(sample);
        if (texture==null) g.fill(x,y,x+16,y+16,0xff000000|tint);
        else {
            var sprite=minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(texture);
            g.blit(x,y,0,16,16,sprite,(tint>>16&255)/255f,(tint>>8&255)/255f,(tint&255)/255f,1);
        }
    }

    private void transfer(GuiGraphics g,boolean input,int mx,int my) {
        int x=transferX(input),y=transferY();
        int color=input?BLUE:ORANGE;
        var sample=input?FluidStack.EMPTY:menu.fluid();
        int tint=sample.isEmpty()?color:IClientFluidTypeExtensions.of(sample.getFluid()).getTintColor(sample);
        MachinePanel.tank(g,x,y,sample,sample.isEmpty()?0:1,1,tint,overTransfer(input,mx,my)?INK:color);
        if (sample.isEmpty()) {
            int dy=input?1:-1,tip=y+(input?30:20);
            g.fill(x+9,y+19,x+11,y+31,color);
            for (int i=0;i<5;i++) g.fill(x+9-i,tip-i*dy,x+11+i,tip-i*dy+1,color);
        }
        fit(g,label(input?"in":"out"),x-4,y+54,28,color,true);
    }

    private void warehouse(GuiGraphics g,int mx,int my) {
        boolean loading=!menu.ready() || menu.itemIds().size()<menu.value(TYPES);
        var stacks=totals(true);
        var types=types(true);
        int left=imageWidth*2/5,span=(imageWidth-left-9)/2;
        fit(g,title,10,7,left-14,INK,false);
        fit(g,stacks,left,7,span-3,menu.overflow()?ORANGE:SOFT,true);
        fit(g,types,left+span,7,span,loading?ORANGE:LIME,true);
        for (int i=0;i<2;i++) {
            int x=imageWidth-(i==0?91:28),w=i==0?60:19;
            boolean hover=isHovering(x,20,w,16,mx,my);
            g.fill(x,20,x+w,36,hover?INK:EDGE);
            g.fill(x+1,21,x+w-1,35,hover?0xff265367:0xff122635);
            if (i==0) fit(g,label(catalog.sortKey()),x+3,24,w-6,INK,true);
            else {
                g.fill(x+9,24,x+10,32,LIME);
                for (int j=0;j<4;j++) {
                    int y=catalog.descending()?31-j:24+j;
                    g.fill(x+9-j,y,x+10+j,y+1,LIME);
                }
            }
        }

        int bottom=40+18*lines;
        g.fill(9,39,11+18*cols,bottom+1,EDGE);
        int hover=index(mx,my);
        for (int cell=0;cell<cols*lines;cell++) {
            int x=10+cell%cols*18,y=40+cell/cols*18;
            g.fill(x,y,x+18,y+18,cell==hover?LIME:0xff314959);
            g.fill(x+1,y+1,x+17,y+17,cell==hover?0xff235060:DARK);
            int id=entryAt(cell);
            if (id<0) continue;
            if (menu.media()) {
                if (menu.fluid(id).isEmpty()) continue;
                if (marked(id)) g.fill(x,y,x+18,y+18,ORANGE);
                icon(g,menu.fluid(id),x+1,y+1);
                if (marked(id)) {
                    g.fill(x+1,y+1,x+6,y+6,DARK);
                    g.fill(x+2,y+2,x+5,y+5,ORANGE);
                }
            } else {
                if (menu.sample(id).isEmpty()) continue;
                g.renderItem(menu.sample(id),x+1,y+1);
            }
            long n=menu.count(id);
            if (n==1 && !menu.limited(id) && !menu.media()) continue;
            String value=menu.limited(id)?"!":shortNumber(n);
            float scale=Math.min(.75f,16f/font.width(value));
            g.pose().pushPose();
            g.pose().translate(x+17-font.width(value)*scale,y+17-8*scale,200);
            g.pose().scale(scale,scale,1);
            g.fill(-1,-1,font.width(value)+1,8,0x96061019);
            g.drawString(font,value,0,0,menu.limited(id)?ORANGE:INK,true);
            g.pose().popPose();
        }
        if (catalog.size()==0) {
            var msg=label(loading?"loading":menu.itemIds().isEmpty()?menu.media()?"media_vacant":"vacant":"no_match");
            int y=40+9*lines;
            g.fill(10,y-9,10+18*cols,y+9,0xf5102432);
            fit(g,msg,10,y-4,18*cols,SOFT,true);
        }
        int start=thumbTop(),right=imageWidth-10;
        g.fill(right-10,40,right,bottom,DARK);
        g.fill(right-9,start+1,right-1,start+thumb()-1,maxRow()==0?0xff2f4c5d:
                grab>=0 || isHovering(right-10,40,10,18*lines,mx,my)?INK:0xff54bdc2);
        if (menu.media()) {
            transfer(g,true,mx,my);
            transfer(g,false,mx,my);
            return;
        }
        if (!menu.crafting) return;
        var grid=menu.getSlot(CRAFT);
        var result=menu.getSlot(RESULT);
        int divider=grid.x-8;
        g.fill(divider,bottom+6,divider+1,bottom+80,EDGE);
        fit(g,Component.translatable("container.crafting"),grid.x,grid.y-15,86,LIME,false);
        for (int i=CRAFT;i<RESULT;i++) {
            var slot=menu.getSlot(i);
            g.renderOutline(slot.x-1,slot.y-1,18,18,0xff3887ae);
        }
        int x0=result.x-16,mid=result.y+8;
        g.fill(x0,mid-1,x0+8,mid+1,SOFT);
        for (int i=0;i<5;i++) g.fill(x0+7+i,mid-5+i,x0+8+i,mid+5-i,SOFT);
        g.renderOutline(result.x-2,result.y-2,20,20,ORANGE);
        g.renderOutline(result.x-1,result.y-1,18,18,ORANGE);
        for (int i=0;i<2;i++) {
            int x=left+i*span+3;
            g.fill(x,16,x+span-6,18,DARK);
            long used=menu.value(i==0?AMOUNT:TYPES),total=menu.value(i==0?CAPACITY:LIMIT);
            int fill=total>0?(int)Math.ceil((span-6)*Math.min(1d,(double)used/total)):0;
            if (fill>0) g.fill(x,16,x+fill,18,menu.overflow()?ORANGE:i==0?BLUE:LIME);
        }
    }
}
