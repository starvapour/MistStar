package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class UnderstoryRenderer extends EntityRenderer<Understory> {
    private final ModelPart body;
    private final ForestMouseRig mouse;
    private final ResourceLocation skin;
    UnderstoryRenderer(EntityRendererProvider.Context context,String id) {
        super(context);
        skin=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/"+id+".png");
        body=switch(id) {
            case "silkbind_spider" -> SilkbindSpiderParts.bake();
            case "hollow_gourd" -> HollowGourdParts.bake();
            case "whitestone_clam" -> WhitestoneClamParts.bake();
            case "forest_mouse" -> ForestMouseParts.bake();
            default -> MossCrawlerParts.bake();
        };
        mouse=ForestMouseGeometry.ID.equals(id)?new ForestMouseRig(body):null;
        shadowRadius=id.equals("hollow_gourd")?1.05f:id.equals("moss_crawler")?.86f:.19f;
    }
    @Override public ResourceLocation getTextureLocation(Understory mob) { return skin; }
    private static float bodyScale(Understory mob) { return mob.spider() || mob.clam()?mob.getScale():1; }
    @Override protected float getShadowRadius(Understory mob) { return shadowRadius*bodyScale(mob); }

    @Override public void render(Understory mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        float age=mob.tickCount+partial;
        float walk=Math.min(1,mob.walkAnimation.speed(partial)*3);
        if (mob.isBaby()) {
            MousePupView.render(mob,yaw,age,walk,pose,buffers,light);
            super.render(mob,yaw,partial,pose,buffers,light);
            return;
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float scale=bodyScale(mob);
        pose.scale(scale,-scale,scale);
        if (mob.gourd()) {
            float shake=mob.hurtTime>0?1-(mob.hurtTime-partial)/10:0;
            HollowGourdParts.animate(body,age,shake,mob.state()/4f,mob.primed(),0);
        } else if (mob.mouse()) mouse.animate(age,walk,Math.max(0,walk*2-1),mob.state()==1);
        else if (mob.spider()) SilkbindSpiderParts.animate(body,age,walk,1-walk,mob.state(),mob.state()==1);
        else if (mob.clam()) {
            // 贝壳稿以格为单位，ModelPart 绘制时会再除以十六
            pose.scale(16,16,16);
            WhitestoneClamParts.animate(body,mob.state()==1?0:.45f+.25f*Mth.sin(age*.045f));
        } else MossCrawlerParts.animate(body,age,walk);
        body.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(skin)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
