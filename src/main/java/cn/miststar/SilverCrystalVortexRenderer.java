package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.SilverCrystalVortexGeometry.*;

final class SilverCrystalVortexRenderer extends EntityRenderer<SilverCrystalVortex> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/silver_crystal_vortex.png");
    private static final ResourceLocation HAZE=ResourceLocation.parse("miststar:textures/entity/silver_crystal_vortex_geometric_mist.png");
    SilverCrystalVortexRenderer(EntityRendererProvider.Context c) { super(c); shadowRadius=.12f; }
    @Override public ResourceLocation getTextureLocation(SilverCrystalVortex e) { return SKIN; }
    @Override public void render(SilverCrystalVortex e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        stack.pushPose();
        stack.mulPose(Axis.YP.rotationDegrees(180-yaw));
        stack.scale(e.getScale(),e.getScale(),e.getScale());
        var pose=stack.last();
        float g=e.gesture(partial);
        float stride=g<0 && !e.perched()?Math.min(1,e.walkAnimation.speed(partial)*3):0;
        boolean haze=g>=0 && (!e.isAddedToLevel() || e.level().noCollision(e,e.getBoundingBox().inflate(.18*e.getScale(),0,.18*e.getScale())));
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        var skin=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        // Geometry always visits the mist last. Do not change buffers while writing a body part.
        VertexConsumer[] mist={null};
        sample(e.tickCount+partial,g,e.perched(),stride,haze,(id,m,a,b,c,d,n,u,v,size,uv,warm)->{
            boolean cloud=m==Surface.MIST;
            if (cloud && mist[0]==null) mist[0]=buffers.getBuffer(RenderType.entityCutoutNoCull(HAZE));
            var out=cloud?mist[0]:skin;
            float width=cloud?32:256,height=cloud?16:256;
            int tint=color(warm);
            float dx=(u+size-.015f)/width,dy=(v+size-.015f)/height,x=(u+.015f)/width,y=(v+.015f)/height;
            vertex(pose,out,a,n,x,y,light,overlay,tint);
            vertex(pose,out,b,n,dx,y,light,overlay,tint);
            vertex(pose,out,c,n,dx,dy,light,overlay,tint);
            vertex(pose,out,d,n,x,dy,light,overlay,tint);
        });
        stack.popPose();
        super.render(e,yaw,partial,stack,buffers,light);
    }
    private static void vertex(PoseStack.Pose pose,VertexConsumer out,P p,P n,float u,float v,int light,int overlay,int tint) {
        out.addVertex(pose,(float)p.x()*UNIT,(GROUND-(float)p.y())*UNIT,(float)p.z()*UNIT)
            .setColor(tint).setUv(u,v).setOverlay(overlay).setLight(light)
            .setNormal(pose,(float)n.x(),-(float)n.y(),(float)n.z());
    }
}
