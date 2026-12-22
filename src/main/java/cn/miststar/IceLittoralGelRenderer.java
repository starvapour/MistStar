package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import static cn.miststar.LittoralSkin.*;

final class IceLittoralGelRenderer extends EntityRenderer<IceLittoralGel> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/ice_littoral_gel.png");
    private final float[] xyz=new float[STEPS*RINGS*3];
    private final Vector3f n=new Vector3f(),edge=new Vector3f();
    IceLittoralGelRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(IceLittoralGel g) { return SKIN; }
    private void point(VertexConsumer out,PoseStack.Pose pose,int r,int j,int light,int overlay,int alpha) {
        int a=index(r,j);
        out.addVertex(pose,xyz[a],xyz[a+1],xyz[a+2]).setColor(255,255,255,alpha)
                .setUv((float)j/STEPS,(float)r/(RINGS-1)).setOverlay(overlay).setLight(light).setNormal(n.x,n.y,n.z);
    }
    @Override public void render(IceLittoralGel g,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light) {
        if (g.isInvisible()) return;
        var peak=g.crest();
        float pressure=g.pressure(partial);
        sample(xyz,g.tickCount+partial,pressure,peak.x,peak.y,peak.z);
        var player=Minecraft.getInstance().player;
        boolean show=!g.isAddedToLevel() || player!=null && player.isHolding(Miststar.PDA.get());
        int overlay=LivingEntityRenderer.getOverlayCoords(g,0);
        stack.pushPose();
        float k=g.getScale();
        stack.scale(k,k,k);
        var pose=stack.last();
        var out=buffers.getBuffer(RenderType.entityNoOutline(SKIN));
        for(int i=0;i<RINGS-1;i++) for(int j=0;j<STEPS;j++) {
            int a=index(i,j),b=index(i,j+1),c=index(i+1,j+1),d=index(i+1,j);
            n.set(xyz[c]-xyz[a],xyz[c+1]-xyz[a+1],xyz[c+2]-xyz[a+2]);
            edge.set(xyz[d]-xyz[b],xyz[d+1]-xyz[b+1],xyz[d+2]-xyz[b+2]);
            n.cross(edge).normalize();
            pose.normal().transform(n).normalize();
            float rim=1-Math.abs(n.z);
            int alpha=Math.round((show?250:98+66*pressure)*(.36f+.64f*rim*rim));
            point(out,pose,i,j,light,overlay,alpha);
            point(out,pose,i,j+1,light,overlay,alpha);
            point(out,pose,i+1,j+1,light,overlay,alpha);
            point(out,pose,i+1,j,light,overlay,alpha);
        }
        stack.popPose();
        super.render(g,yaw,partial,stack,buffers,light);
    }
}
