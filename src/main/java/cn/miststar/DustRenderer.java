package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3f;

final class DustRenderer extends EntityRenderer<FractalDust> {
    private static final ResourceLocation MASK=ResourceLocation.parse("miststar:textures/entity/fractal_veil_dust.png");
    DustRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public ResourceLocation getTextureLocation(FractalDust e) { return MASK; }

    @Override public void render(FractalDust e,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        var camera=entityRenderDispatcher.camera;
        boolean sample=e.study()>=0;
        double distance=sample?8:camera.getPosition().distanceTo(e.getBoundingBox().getCenter());
        double close=sample?(e.study()==1?1:0):FractalDust.noise(camera.getEntity() instanceof Player p?p:null,distance);
        stack.pushPose();
        stack.translate(0,e.getBbHeight()*.5,0);
        stack.scale(e.getScale(),e.getScale(),e.getScale());
        var pose=stack.last();
        var right=new Vector3f(1,0,0);
        var up=new Vector3f(0,1,0);
        if (sample) {
            var inverse=new org.joml.Matrix3f(pose.pose()).invert();
            right.mul(inverse).normalize();
            up.mul(inverse).normalize();
        } else {
            var view=entityRenderDispatcher.cameraOrientation();
            right.rotate(view);
            up.rotate(view);
        }
        var out=buffers.getBuffer(RenderType.entityTranslucentEmissive(MASK,false));
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        DustShape.draw(e.tickCount+partial,e.focus(partial),close,distance>22,(x,y,z,r,color,alpha,halo)->{
            for (int corner=0;corner<4;corner++) {
                float a=corner==0 || corner==3?-r:r,b=corner<2?-r:r;
                float u=(halo?0:.5f)+(a<0?0:.5f),v=b<0?1:0;
                out.addVertex(pose,x+right.x*a+up.x*b,y+right.y*a+up.y*b,z+right.z*a+up.z*b)
                        .setColor(color>>16,(color>>8)&255,color&255,alpha).setUv(u,v).setOverlay(overlay)
                        .setLight(0xf000f0).setNormal(pose,0,0,1);
            }
        });
        stack.popPose();
        super.render(e,yaw,partial,stack,buffers,light);
    }
}
