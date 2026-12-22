package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomModelData;

final class SpireRenderer extends EntityRenderer<LivingSpire> {
    private final net.minecraft.client.model.geom.ModelPart offering=CaveScavengerBeetleParts.bake();
    private final ItemRenderer items;
    private final ItemStack still=body(1),dent=body(2);

    private static ItemStack body(int model) {
        var piece=new ItemStack(Wildlife.get(LivingSpire.SAMPLE));
        piece.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(model));
        return piece;
    }
    SpireRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=.31f;
        items=context.getItemRenderer();
    }
    @Override public ResourceLocation getTextureLocation(LivingSpire mob) { return InventoryMenu.BLOCK_ATLAS; }
    @Override public void render(LivingSpire mob,float yaw,float partial,PoseStack poses,MultiBufferSource draw,int light) {
        if (mob.isInvisible()) return;
        boolean preview=!mob.isAddedToLevel();
        boolean active=preview?mob.tickCount%88>=53:mob.phase()!=LivingSpire.STONE;
        poses.pushPose();
        if (!preview) poses.mulPose(Axis.YP.rotationDegrees(-yaw));
        float flex=active?.022f*(float)Math.sin((mob.tickCount+partial)*.57f):0;
        poses.scale(1+flex,1-flex*.75f,1+flex);
        if (mob.phase()==LivingSpire.OFFERED) {
            poses.pushPose();
            poses.translate(0,.47,.22);
            poses.scale(.45f,-.45f,.45f);
            CaveScavengerBeetleParts.animate(offering,mob.tickCount+partial,1,0);
            offering.render(poses,draw.getBuffer(RenderType.entityCutoutNoCull(CaveBeetleRenderer.SKIN)),light,
                    net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
            poses.popPose();
        }
        poses.translate(0,.5,0);
        items.renderStatic(active?dent:still,ItemDisplayContext.NONE,light,LivingEntityRenderer.getOverlayCoords(mob,0),
                poses,draw,mob.level(),0);
        poses.popPose();
        super.render(mob,yaw,partial,poses,draw,light);
    }
}
