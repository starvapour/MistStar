package cn.miststar;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

// 图鉴中的土壤剖面仅加载为模型，不注册可采收的土块
@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class DownrootView {
    private record Cell(int[] pos,ModelResourceLocation model) {}
    private static final java.util.List<Cell> PARTS=InvertedRoot.layout("inverted_root_whole_specimen","stand").stream()
            .map(c->new Cell(c.pos(),new ModelResourceLocation(ResourceLocation.parse(c.block()).withPrefix("block/"),"standalone"))).toList();

    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional event) {
        PARTS.stream().map(Cell::model).distinct().forEach(event::register);
    }

    static void render(GuiGraphics g) {
        var mc=Minecraft.getInstance();
        var out=g.bufferSource().getBuffer(Sheets.cutoutBlockSheet());
        for (var c:PARTS) {
            g.pose().pushPose();
            g.pose().translate(c.pos[0]-1.5,c.pos[1]-2,c.pos[2]);
            mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(c.model),ItemStack.EMPTY,
                    15728880,OverlayTexture.NO_OVERLAY,g.pose(),out);
            g.pose().popPose();
        }
    }
}
