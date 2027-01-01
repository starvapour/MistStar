package cn.miststar;

import com.mojang.datafixers.util.Either;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public record HarvestFoodTooltip(int nutrition,String label) implements TooltipComponent,ClientTooltipComponent {
    private static final ResourceLocation EMPTY=ResourceLocation.withDefaultNamespace("hud/food_empty");
    private static final ResourceLocation HALF=ResourceLocation.withDefaultNamespace("hud/food_half");
    private static final ResourceLocation FULL=ResourceLocation.withDefaultNamespace("hud/food_full");
    private static final boolean EXTERNAL=ModList.get().isLoaded("appleskin") || ModList.get().isLoaded("applecore");

    @SubscribeEvent public static void register(RegisterClientTooltipComponentFactoriesEvent event) {
        if (!EXTERNAL) event.register(HarvestFoodTooltip.class,tooltip->tooltip);
    }

    @SubscribeEvent public static void gather(RenderTooltipEvent.GatherComponents event) {
        if (event.getItemStack().isEmpty()) return;
        var dish=FeastBlock.dish(event.getItemStack());
        if (dish!=null) {
            var label=Component.translatable("tooltip.miststar.feast.portion",dish.nutrition());
            // 分食方块本身没有可手持食用的 FoodProperties，外部模组启用时保留每份数字。
            if (EXTERNAL) event.getTooltipElements().add(Either.left(label));
            else event.getTooltipElements().add(Either.right(new HarvestFoodTooltip(dish.nutrition(),label.getString())));
            return;
        }
        var hint=TableFood.hint(event.getItemStack());
        if (hint!=null) event.getTooltipElements().add(Either.left(hint.copy().withColor(0x9ec8cf)));
        if (EXTERNAL) return;
        var food=event.getItemStack().getFoodProperties(Minecraft.getInstance().player);
        if (food!=null) {
            int n=food.nutrition();
            event.getTooltipElements().add(Either.right(new HarvestFoodTooltip(n,n>0?"+"+n:Integer.toString(n))));
        } else if (event.getItemStack().is(Items.CAKE)) {
            event.getTooltipElements().add(Either.right(new HarvestFoodTooltip(2,Component.translatable("tooltip.miststar.harvest.slice",2).getString())));
        }
    }

    private int icons() { return (Math.clamp(nutrition,1,20)+1)/2; }
    @Override public int getHeight() { return 11; }
    @Override public int getWidth(Font font) { return 9*icons()+2+font.width(label()); }

    @Override public void renderImage(Font font,int x,int y,GuiGraphics graphics) {
        int count=icons();
        for (int i=0;i<count;i++) {
            int left=x+9*i;
            graphics.blitSprite(EMPTY,left,y,9,9);
            if (nutrition>0) graphics.blitSprite(nutrition>2*i+1?FULL:HALF,left,y,9,9);
        }
        graphics.drawString(font,label(),x+9*count+2,y+1,0xffefc792,false);
    }
}
