package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class MousePupView {
    private static final ModelResourceLocation BODY=part("body"), TAIL=part("tail"),
            A=part("stride_a"), B=part("stride_b");
    private static final ModelResourceLocation FRUIT=new ModelResourceLocation(
            ResourceLocation.fromNamespaceAndPath("miststar","block/vapor_cloud_fruit"),"standalone");

    private static ModelResourceLocation part(String id) {
        return new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("miststar","block/forest_mouse_juvenile_"+id),"standalone");
    }

    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional event) {
        for (var model:java.util.List.of(BODY,TAIL,A,B,FRUIT)) event.register(model);
    }

    static void render(Understory mouse,float yaw,float age,float walk,PoseStack pose,MultiBufferSource buffers,int light) {
        var mc=Minecraft.getInstance();
        var out=buffers.getBuffer(Sheets.cutoutBlockSheet());
        int overlay=LivingEntityRenderer.getOverlayCoords(mouse,0);
        float phase=age*1.35f, step=Mth.sin(phase)*walk;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.scale(.32f,.32f,.32f);
        pose.translate(-.5,-2d/16,-.5);
        for (int side=-1;side<=1;side+=2) {
            pose.pushPose();
            pose.translate(0,Math.max(0,side*Mth.cos(phase))*walk*.024,side*step*.044);
            mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(side<0?A:B),ItemStack.EMPTY,light,overlay,pose,out);
            pose.popPose();
        }
        pose.translate(0,Math.abs(step)*.014+.004*Mth.sin(age*.22f),0);
        mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(BODY),ItemStack.EMPTY,light,overlay,pose,out);
        pose.pushPose();
        pose.translate(.5,0,.25);
        pose.mulPose(Axis.YP.rotation(.16f*Mth.sin(age*.24f)+step*.13f));
        pose.translate(-.5,0,-.25);
        mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(TAIL),ItemStack.EMPTY,light,overlay,pose,out);
        pose.popPose();
        if (mouse.state()==1) {
            pose.translate(.35,.175,.79);
            pose.scale(.3f,.3f,.3f);
            mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(FRUIT),ItemStack.EMPTY,light,overlay,pose,out);
        }
        pose.popPose();
    }
}
