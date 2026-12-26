package cn.miststar;

import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.minecraft.ChatFormatting;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class RingScreen extends AbstractContainerScreen<RiftRing.Socket> {
    private static final ResourceLocation PANEL=ResourceLocation.withDefaultNamespace("textures/gui/container/dispenser.png");
    private static KeyMapping use;

    @SubscribeEvent public static void setup(RegisterMenuScreensEvent e) {
        e.register(RiftRing.menu(),RingScreen::new);
        e.register(Miststar.TOWEL_MENU.get(),TowelScreen::new);
        e.register(Miststar.REMEDY_MENU.get(),net.minecraft.client.gui.screens.inventory.ContainerScreen::new);
    }

    @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e) {
        use=new KeyMapping("key.miststar.ring.activate",GLFW.GLFW_KEY_V,"key.categories.gameplay");
        e.register(use);
        NeoForge.EVENT_BUS.addListener(RingScreen::onKeyTick);
    }

    @SubscribeEvent public static void hint(ItemTooltipEvent event) {
        if (Accessories.builtin()) {
            var labels=Component.empty();
            for (String type:AccessoryMenu.categories(event.getItemStack())) {
                if (!labels.getSiblings().isEmpty()) labels.append(" / ");
                labels.append(Component.translatable("accessories.miststar."+type));
            }
            if (!labels.getSiblings().isEmpty())
                event.getToolTip().add(Component.translatable("accessories.miststar.slot",labels).withStyle(ChatFormatting.GOLD));
        }
        if (use!=null && event.getItemStack().getItem() instanceof RiftRing)
            event.getToolTip().add(Component.translatable("ring.miststar.worn",use.getTranslatedKeyMessage())
                    .withStyle(ChatFormatting.GRAY));
    }

    private static void onKeyTick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        while (use.consumeClick()) {
            if (mc.screen==null && mc.player!=null && !mc.player.isSpectator())
                RiftRing.worn(mc.player.isShiftKeyDown());
        }
    }

    RingScreen(RiftRing.Socket menu,Inventory inventory,Component title) {
        super(menu,inventory,title);
        titleLabelX=(imageWidth-Minecraft.getInstance().font.width(title))/2;
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int x,int y) {
        int l=leftPos,t=topPos;
        g.blit(PANEL,l,t,0,0,imageWidth,imageHeight);
        g.fill(l+60,t+15,l+116,t+71,0xffc6c6c6);
        // 两侧断开的星轨围绕唯一镶嵌位
        for (int side:new int[]{-1,1}) {
            int cx=l+88+side*27;
            g.fill(cx-15,t+42,cx+16,t+43,0xff667389);
            g.fill(cx-3,t+41,cx+4,t+44,0xff526080);
            g.fill(cx-1,t+39,cx+2,t+46,0xff526080);
            g.fill(cx-1,t+41,cx+2,t+44,0xffbdfffc);
        }
        g.fill(l+77,t+32,l+99,t+54,0xff52576e);
        g.fill(l+78,t+33,l+98,t+53,0xff91e7df);
        g.blit(PANEL,l+79,t+34,79,34,18,18);
        var label=Component.translatable("ring.miststar.socket");
        g.drawString(font,label,l+(imageWidth-font.width(label))/2,t+58,0x404050,false);
    }

    @Override public void render(GuiGraphics g,int x,int y,float partial) {
        super.render(g,x,y,partial);
        renderTooltip(g,x,y);
    }
}
