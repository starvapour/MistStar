package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class SighWhaleRenderer extends EntityRenderer<SighWhale> {
    private static final ResourceLocation SKIN=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/sigh_whale.png");
    private static final ResourceLocation CALF=ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/sigh_whale_calf.png");
    private final ModelPart calf=SighWhaleParts.createLayer(true).bakeRoot();
    private final ModelPart adult=SighWhaleParts.bake();
    SighWhaleRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(SighWhale whale) { return whale.stage()==1 || whale.stage()==2?CALF:SKIN; }

    private static void vertex(PoseStack.Pose transform,com.mojang.blaze3d.vertex.VertexConsumer out,
            SighCradle.P p,SighCradle.P n,float u,float v,int light,int overlay) {
        out.addVertex(transform,(float)p.x(),(float)p.y(),(float)p.z()).setColor(0xffffffff).setUv(u/256,v/256)
                .setOverlay(overlay).setLight(light).setNormal(transform,(float)n.x(),(float)n.y(),(float)n.z());
    }

    @Override public void render(SighWhale mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (mob.isInvisible()) return;
        pose.pushPose();
        pose.translate(0,mob.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        float turn=mob.roll()==0?0:(24-mob.roll()+partial)/24;
        pose.mulPose(Axis.ZP.rotationDegrees(360*turn));
        pose.scale(1,-1,1);
        boolean bare=mob.stage()==1 || mob.stage()==2;
        var root=bare?calf:adult;
        float age=bare?(mob.tickCount+partial)*1.6f:GiantBody.cycle(mob,SighWhaleGeometry.CYCLE)+partial;
        SighWhaleParts.animate(root,age,1,bare);
        // 幼鲸交付骨架长 71.18 像素，初见和数日后分别长一格和 2.08 格
        float scale=bare?16f*(mob.stage()==1?1:2.08f)/71.18f:SighWhaleGeometry.SCALE*mob.getScale();
        root.xScale=root.yScale=root.zScale=scale;
        var body=root.getChild("body");
        body.getChild("peduncle").xRot+=.45f*Mth.sin(turn*Mth.TWO_PI);
        double hold=mob.fold(partial);
        if (!bare) for (int i=0;i<SighWhaleGeometry.WHISKERS;i++) {
            var strand=body.getChild("whisker"+i);
            strand.visible=hold<=0 || mob.isBaby();
            strand.yScale=mob.stage()==3?.22f:1;
            strand.xRot-=.44f*Mth.sin(turn*Mth.PI);
        }
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(mob))),light,LivingEntityRenderer.getOverlayCoords(mob,0));
        if (hold>0 && !mob.isBaby()) {
            // 手动顶点使用母体坐标。+Y 向上，原五根须已经在本帧单独隐藏。
            pose.pushPose();
            pose.scale(scale/16,-scale/16,scale/16);
            var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
            var transform=pose.last();
            int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
            SighCradle.draw(mob.tickCount+partial,hold,(strand,a,b,c,d)->{
                var n=b.add(a.times(-1)).cross(d.add(a.times(-1))).unit();
                vertex(transform,out,a,n,195,149,light,overlay);
                vertex(transform,out,b,n,195,155,light,overlay);
                vertex(transform,out,c,n,196,155,light,overlay);
                vertex(transform,out,d,n,196,149,light,overlay);
            });
            pose.popPose();
            if (mob.study()) {
                // 仅图鉴内附画初幼鲸。世界中的幼鲸是独立活体，不在母体上重复绘制。
                pose.pushPose();
                pose.translate(0,-SighCradle.HEIGHT*scale/16,SighCradle.Z*scale/16);
                SighWhaleParts.animate(calf,(mob.tickCount+partial)*1.6f,1,true);
                calf.xScale=calf.yScale=calf.zScale=16f/71.18f;
                calf.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(CALF)),light,overlay);
                pose.popPose();
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
