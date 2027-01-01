package cn.miststar;

import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.fluids.FluidStack;

final class KitchenScreen extends AbstractContainerScreen<KitchenMenu> {
    private static final int INK=0xff40291d, CREAM=0xffffebc9, WATER=0xff4987dd;
    private static final FluidStack SAMPLE=new FluidStack(Fluids.WATER,1);
    private record Page(List<ItemStack> inputs,ItemStack dish,int servings,int ticks) {
        Page(KitchenBook.Recipe recipe) {
            this(recipe.inputs().stream().map(Item::getDefaultInstance).toList(),
                    recipe.plate().getDefaultInstance(),recipe.dish().servings(),recipe.dish().ticks());
        }
    }
    private final List<Page> pages;
    private final ItemStack bowl=new ItemStack(Items.BOWL),coal=new ItemStack(Items.COAL),bucket=new ItemStack(Items.WATER_BUCKET);
    private int page,previous=-1;

    static void register(IEventBus bus) {
        bus.addListener((RegisterMenuScreensEvent event)->event.register(Kitchen.MENU.get(),KitchenScreen::new));
    }

    KitchenScreen(KitchenMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        imageWidth=222;
        imageHeight=212;
        pages=KitchenBook.of(menu.station).recipes.stream().map(Page::new).toList();
    }

    @Override protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.literal("<"),b->page=Math.floorMod(page-1,pages.size()))
                .bounds(leftPos+9,topPos+21,22,20).build());
        addRenderableWidget(Button.builder(Component.literal(">"),b->page=(page+1)%pages.size())
                .bounds(leftPos+191,topPos+21,22,20).build());
    }

    @Override protected void renderLabels(GuiGraphics g,int x,int y) {}

    private void fit(GuiGraphics g,Component label,int x,int y,int width,int color) {
        int length=font.width(label);
        float scale=Math.min(1f,(float)width/Math.max(1,length));
        g.pose().pushPose();
        g.pose().translate(x,y+Math.round(4*(1-scale)),0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,label,0,0,color,false);
        g.pose().popPose();
    }

    private void preview(GuiGraphics g) {
        int selected=menu.selected();
        if (previous!=selected && selected>=0 && selected<pages.size()) page=selected;
        previous=selected;
        var sample=pages.get(page);
        fit(g,title,10,8,76,CREAM);
        fit(g,sample.dish.getHoverName(),89,8,95,CREAM);
        var count=(page+1)+"/"+pages.size();
        g.drawString(font,count,212-font.width(count),8,CREAM,false);
        g.fill(33,21,189,41,0xff945034);
        g.fill(34,22,188,40,0xfff9deb0);
        for (int i=0;i<sample.inputs.size();i++) g.renderFakeItem(sample.inputs.get(i),36+i*18,23);
        g.renderFakeItem(bowl,126,23);
        arrow(g,146,26,16,INK);
        g.renderFakeItem(sample.dish,168,23);
    }

    private static void arrow(GuiGraphics g,int x,int y,int size,int color) {
        g.fill(x,y+4,x+size-5,y+7,color);
        for (int i=0;i<6;i++) g.fill(x+size-6+i,y+i,x+size-5+i,y+11-i,color);
    }

    private void hint(GuiGraphics g,int index,ItemStack icon) {
        var slot=menu.slots.get(index);
        if (slot.hasItem()) return;
        g.renderFakeItem(icon,slot.x,slot.y);
        g.pose().pushPose();
        g.pose().translate(0,0,180);
        g.fill(slot.x,slot.y,slot.x+16,slot.y+16,0xa0888888);
        g.pose().popPose();
    }

    private int gaugeX() { return menu.wet?112:124; }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.pose().pushPose();
        g.pose().translate(leftPos,topPos,0);
        g.fill(1,1,221,211,0xff301f19);
        g.fill(2,2,220,210,0xff966044);
        g.fill(2,2,218,208,0xffffda99);
        g.fill(4,4,218,208,0xffe9c08a);
        g.fill(5,5,217,19,0xff71422a);
        g.fill(7,45,215,104,0xffc79465);
        g.fill(8,46,214,103,0xfff8daad);
        g.fill(7,121,215,122,0xffac6e4a);
        g.fill(7,122,215,123,0xffffdcab);
        preview(g);
        for (var slot:menu.slots) MachinePanel.well(g,slot.x,slot.y,
                slot.index>=menu.machineSlots?0:slot.index==KitchenCore.RESULT?MachinePanel.OUT:MachinePanel.IN);
        hint(g,KitchenCore.BOWL,bowl);
        hint(g,KitchenCore.FUEL,coal);
        if (menu.wet) {
            hint(g,KitchenCore.BUCKET,bucket);
            MachinePanel.tank(g,126,50,SAMPLE,menu.water(),KitchenCore.CAPACITY,WATER,MachinePanel.IN);
        }
        MachinePanel.meter(g,gaugeX(),50,menu.heat(),menu.total(),0xffee6821,MachinePanel.IN);
        arrow(g,153,69,24,0xff926341);
        if (menu.selected()>=0 && menu.selected()<pages.size()) {
            int pct=Math.clamp(menu.progress()*100/pages.get(menu.selected()).ticks,0,100);
            int width=pct*24/100;
            if (width>0) {
                g.fill(153,73,153+Math.min(18,width),76,0xffffaf32);
                if (width>18) for (int i=0;i<width-18;i++) g.fill(171+i,69+i,172+i,80-i,0xffffaf32);
            }
            String label=pct+"%";
            g.drawString(font,label,165-font.width(label)/2,85,INK,false);
        }
        fit(g,Kitchen.text("phase."+menu.phase().name().toLowerCase(Locale.ROOT)),10,109,202,INK);
        g.pose().popPose();
    }

    private Component tip(int x,int y) {
        var sample=pages.get(page);
        if (y>=21 && y<41 && x>=34 && x<188) {
            int input=(x-36)/18;
            if (input>=0 && input<sample.inputs.size()) return sample.inputs.get(input).getHoverName();
            if (x>=126 && x<143) return bowl.getHoverName();
            if (x>=166) return Kitchen.text("dish",sample.dish.getHoverName(),sample.servings,sample.ticks/20);
            return Kitchen.text("preview");
        }
        if (y>=50 && y<100) {
            if (x>=gaugeX() && x<gaugeX()+8) return Kitchen.text("heat",menu.heat(),menu.total());
            if (menu.wet && x>=126 && x<146) return Kitchen.text("water",menu.water(),KitchenCore.CAPACITY,KitchenCore.WATER_COST);
            if (x>=150 && x<=180 && menu.selected()>=0 && menu.selected()<pages.size()) {
                var current=pages.get(menu.selected());
                return Kitchen.text("progress",current.dish.getHoverName(),menu.progress(),current.ticks);
            }
        }
        if (hoveredSlot!=null && hoveredSlot.index<menu.machineSlots && !hoveredSlot.hasItem())
            return Kitchen.text(switch (hoveredSlot.index) {
                case KitchenCore.BOWL -> "bowl";
                case KitchenCore.FUEL -> "fuel";
                case KitchenCore.BUCKET -> "bucket";
                case KitchenCore.RESULT -> "result";
                default -> "inputs";
            });
        return null;
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        super.render(g,mx,my,partial);
        var tooltip=tip(mx-leftPos,my-topPos);
        if (tooltip!=null && menu.getCarried().isEmpty()) g.renderTooltip(font,font.split(tooltip,182),mx,my);
        else renderTooltip(g,mx,my);
    }
}
