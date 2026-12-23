package cn.miststar;

import com.mojang.datafixers.util.Either;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid = "miststar", value = Dist.CLIENT)
public record FeatherCaption(Component text) implements TooltipComponent, ClientTooltipComponent {
    private static final float SCALE = .82F;

    @SubscribeEvent
    public static void gather(RenderTooltipEvent.GatherComponents event) {
        if (!(event.getItemStack().getItem() instanceof AdminFeather)) return;
        var lines = event.getTooltipElements();
        for (int i=0; i<lines.size(); i++) {
            if (lines.get(i).left().orElse(null) instanceof Component line
                    && line.getContents() instanceof TranslatableContents key && key.getKey().equals("tooltip.miststar.authority"))
                lines.set(i,Either.right(new FeatherCaption(line)));
        }
    }

    @Override public int getHeight() { return 9; }
    @Override public int getWidth(Font font) { return (int)Math.ceil(font.width(text)*SCALE); }
    @Override public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        graphics.pose().pushPose();
        graphics.pose().translate(x,y,0);
        graphics.pose().scale(SCALE,SCALE,1);
        graphics.drawString(font,text,0,0,0xFFADBCC7,false);
        graphics.pose().popPose();
    }
}
