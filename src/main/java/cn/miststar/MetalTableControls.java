package cn.miststar;

import java.lang.ref.WeakReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultSlot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class MetalTableControls {
    private static WeakReference<CraftingMenu> menu=new WeakReference<>(null);
    private static MetalTableChoices choices;

    static void receive(MetalTableChoices message) {
        var player=Minecraft.getInstance().player;
        if (player!=null && player.containerMenu instanceof CraftingMenu current && current.containerId==message.window()) {
            // 原版客户端会按第一条匹配配方预测余料，出现冲突时只向服务端发送取物点击
            var output=current.getSlot(CraftingMenu.RESULT_SLOT);
            if (message.count()>1 && output.getClass()==ResultSlot.class
                    && current.getSlot(1).container instanceof CraftingContainer grid) {
                var slot=new ResultSlot(player,grid,output.container,0,output.x,output.y) {
                    @Override public boolean mayPickup(Player user) {
                        return menu.get()!=current || choices.count()<2;
                    }
                };
                slot.index=CraftingMenu.RESULT_SLOT;
                current.slots.set(slot.index,slot);
            }
            menu=new WeakReference<>(current);
            choices=message;
        }
    }

    @SubscribeEvent public static void init(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof CraftingScreen screen) || !screen.getTitle().equals(MetalTable.BLOCK.get().getName())) return;
        event.addListener(new Arrow(screen,false));
        event.addListener(new Arrow(screen,true));
    }

    @SubscribeEvent public static void position(ScreenEvent.Render.Pre event) {
        if (event.getScreen() instanceof CraftingScreen screen && screen.getMenu()==menu.get())
            for (var child:screen.children()) if (child instanceof Arrow arrow) arrow.update(screen);
    }

    private static final class Arrow extends Button {
        private final boolean next;
        private MetalTableChoices shown;

        Arrow(CraftingScreen screen,boolean next) {
            super(0,0,15,14,Component.literal(next?">":"<"),b->{
                var mc=Minecraft.getInstance();
                if (mc.gameMode!=null && menu.get()==screen.getMenu() && choices.count()>1)
                    mc.gameMode.handleInventoryButtonClick(choices.window(),choices.revision()|(next?1:0));
            },DEFAULT_NARRATION);
            this.next=next;
            update(screen);
        }

        void update(CraftingScreen screen) {
            visible=menu.get()==screen.getMenu() && choices.count()>1
                    && (screen.width>=379 || !screen.getRecipeBookComponent().isVisible());
            active=visible && screen.getMenu().getCarried().isEmpty();
            if (!visible) return;
            setPosition(screen.getGuiLeft()+(next?151:98),screen.getGuiTop()+57);
            if (shown!=choices) {
                shown=choices;
                var title=Component.translatable("menu.miststar.metal_table."+(next?"next":"previous"));
                setTooltip(Tooltip.create(title.append("\n").append(Component.translatable(
                        "menu.miststar.metal_table.choice",shown.index()+1,shown.count(),shown.recipe()))));
            }
        }

        @Override protected void renderWidget(GuiGraphics g,int x,int y,float partial) {
            super.renderWidget(g,x,y,partial);
            if (next) return;
            var font=Minecraft.getInstance().font;
            String number=(shown.index()+1)+"/"+shown.count();
            float scale=Math.min(1f,35f/font.width(number));
            g.pose().pushPose();
            g.pose().translate(getX()+34,getY()+7,0);
            g.pose().scale(scale,scale,1);
            g.drawString(font,number,-font.width(number)/2,-4,0xff234f64,false);
            g.pose().popPose();
        }
    }
}
