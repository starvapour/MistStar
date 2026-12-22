package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class FruitMimicBugRenderer extends EntityRenderer<FruitMimicBug> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/fruit_mimic_bug.png");
    private static final ModelResourceLocation BODY=part("body"), HEAD=part("head");
    private static ModelResourceLocation part(String id) {
        return new ModelResourceLocation(ResourceLocation.fromNamespaceAndPath("miststar","block/fruit_mimic_larva_"+id),"standalone");
    }

    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional event) {
        event.register(BODY);
        event.register(HEAD);
    }

    private static final ResourceLocation HOLLOW=ResourceLocation.parse("miststar:textures/entity/hollow_vine_fruit_mimic.png");
    private final net.minecraft.client.model.geom.ModelPart hollow=HollowVineFruitMimicParts.bake();
    private final FruitMimicBugParts model=new FruitMimicBugParts();
    FruitMimicBugRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius=.22f;
    }
    @Override public ResourceLocation getTextureLocation(FruitMimicBug mob) { return mob.melonForm()?MelonMimic.SKIN:mob.fromHollow()?HOLLOW:SKIN; }
    @Override public void render(FruitMimicBug mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        pose.pushPose();
        if(mob.melonForm()){
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            float open=mob.isAddedToLevel()?mob.opening(partial):mob.displayed()?1:0;
            MelonMimic.draw(mob,age,open,pose,buffers,light,LivingEntityRenderer.getOverlayCoords(mob,0));
        } else if (mob.fromHollow()) {
            pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
            pose.scale(1,-1,1);
            HollowVineFruitMimicParts.show(hollow,mob.displayed()?HollowVineFruitMimicGeometry.View.DISPLAY:HollowVineFruitMimicGeometry.View.CLOSED);
            hollow.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(HOLLOW)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        } else if (mob.isBaby()) {
            var mc=Minecraft.getInstance();
            var out=buffers.getBuffer(Sheets.cutoutBlockSheet());
            int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            pose.scale(.5f,.5f+.025f*Mth.sin(age*.2f),.5f);
            pose.translate(-.5,-3d/16,-.5);
            mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(BODY),ItemStack.EMPTY,light,overlay,pose,out);
            pose.translate(5d/16,0,10d/16);
            pose.mulPose(Axis.YP.rotation(.12f*Mth.sin(age*.32f)));
            pose.translate(-5d/16,0,-10d/16);
            mc.getItemRenderer().renderModelLists(mc.getModelManager().getModel(HEAD),ItemStack.EMPTY,light,overlay,pose,out);
        } else {
            renderAdult(mob,yaw,partial,pose,buffers,light,age);
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }

    private void renderAdult(FruitMimicBug mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light,float age) {
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float opening=mob.isAddedToLevel() ? mob.opening(partial) : .5f-.5f*Mth.cos(age*.1f);
        model.animate(age,opening);
        pose.scale(1,-1,1);
        model.root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
    }
}
