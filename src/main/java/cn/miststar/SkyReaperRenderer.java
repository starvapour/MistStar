package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class SkyReaperRenderer extends EntityRenderer<SkyReaper> {
    private static final ResourceLocation TEXTURE=ResourceLocation.parse("miststar:textures/entity/pale_hover_orb.png");
    private final ModelPart root=PaleHoverOrbParts.bake(),orb=root.getChild("orb");
    private final ModelPart[] hooks=new ModelPart[12];

    SkyReaperRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        for (int i=0;i<12;i++) hooks[i]=orb.getChild(PaleHoverOrbGeometry.SECTIONS.get(i+1).id());
    }
    @Override public ResourceLocation getTextureLocation(SkyReaper mob) { return TEXTURE; }
    @Override public void render(SkyReaper mob,float yaw,float partial,PoseStack pose,MultiBufferSource draw,int light) {
        if (mob.isInvisible()) return;
        float time=mob.tickCount+partial;
        var rest=PaleHoverOrbGeometry.pose(PaleHoverOrbGeometry.SECTIONS.getFirst(),time);
        orb.setPos(0,rest.y(),0);
        orb.xRot=rest.pitch()+(mob.mode()==SkyReaper.DIVE?1.42f:mob.mode()==SkyReaper.FOCUS?.44f:mob.mode()==SkyReaper.RISE?-.42f:0);
        orb.yRot=rest.yaw();
        orb.zRot=rest.roll();
        float flex=switch(mob.mode()) {
            case SkyReaper.FOCUS -> .22f;
            case SkyReaper.DIVE -> -.56f;
            default -> .042f*Mth.sin(time*.15f);
        };
        for (int i=0;i<hooks.length;i++) {
            var s=PaleHoverOrbGeometry.SECTIONS.get(i+1);
            var joint=hooks[i];
            var pivot=PaleHoverOrbGeometry.SECTIONS.get(i<6?1:7);
            float a=i<6?-flex:flex,dx=s.x()-pivot.x(),dy=s.y()-pivot.y();
            joint.setPos(pivot.x()+dx*Mth.cos(a)-dy*Mth.sin(a),pivot.y()+dx*Mth.sin(a)+dy*Mth.cos(a),s.z());
            joint.zRot=s.roll()+a;
        }
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.46,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float width=mob.getBbWidth();
        pose.scale(-width,-width,width);
        root.render(pose,draw.getBuffer(RenderType.entityCutout(TEXTURE)),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        pose.popPose();
        super.render(mob,yaw,partial,pose,draw,light);
    }
}
