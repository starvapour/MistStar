package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class BoatLotusRenderer extends EntityRenderer<BoatLotus> {
    private static final ModelResourceLocation PAD=new ModelResourceLocation(
            ResourceLocation.parse("miststar:item/boat_lotus_adrift"),"standalone");

    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional event) { event.register(PAD); }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(BoatLotus.TYPE.get(),BoatLotusRenderer::new);
    }

    private BoatLotusRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override public ResourceLocation getTextureLocation(BoatLotus mob) { return InventoryMenu.BLOCK_ATLAS; }

    @Override public void render(BoatLotus mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        var mc=Minecraft.getInstance();
        float time=mob.tickCount+partial+mob.getId()*17;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        if (mob.isInWater() || !mob.isAddedToLevel()) {
            pose.mulPose(Axis.XP.rotationDegrees(.47f*(float)Math.sin(time*.077)));
            pose.mulPose(Axis.ZP.rotationDegrees(.36f*(float)Math.cos(time*.091)));
        }
        pose.scale(1.03f,1,1.03f);
        pose.translate(-.5,0,-.5);
        mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(PAD),ItemStack.EMPTY,light,
                LivingEntityRenderer.getOverlayCoords(mob,0),pose,buffers.getBuffer(Sheets.cutoutBlockSheet()));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
