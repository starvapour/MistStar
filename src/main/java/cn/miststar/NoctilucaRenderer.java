package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class NoctilucaRenderer extends EntityRenderer<Noctiluca> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/noctiluca_microbe.png");
    private static final int[][] FACE={{6,4,5,7,0,0,1},{3,1,0,2,0,0,-1},{7,5,1,3,1,0,0},
            {2,0,4,6,-1,0,0},{2,6,7,3,0,1,0},{4,0,1,5,0,-1,0}};
    NoctilucaRenderer(EntityRendererProvider.Context ctx) { super(ctx); shadowRadius=0; }
    @Override public ResourceLocation getTextureLocation(Noctiluca e) { return SKIN; }
    private static float tail(int j,float time) {
        return j*.0051f*Mth.sin(time-j*.58f);
    }
    @Override public void render(Noctiluca e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (e.isInvisible()) return;
        boolean study=e.magnified();
        boolean far=e.isAddedToLevel() && entityRenderDispatcher.distanceToSqr(e)>24*24;
        float power=e.emission(),time=(e.tickCount+partial)*.13f;
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        int bright=LightTexture.pack(Math.max(LightTexture.block(light),Math.round(10*power)),LightTexture.sky(light));
        int tint=(Math.round(50+200*power)<<24)|0xffffff;
        var out=buffers.getBuffer(RenderType.entityTranslucentCull(SKIN));
        pose.pushPose();
        float scale=e.getScale();
        pose.translate(0,e.getBbHeight()/2,0);
        pose.scale(scale,scale,scale);
        if (study) pose.translate(-.625,0,0);
        var frame=pose.last();
        int index=0;
        for (var q:study?NoctilucaMesh.CELL:NoctilucaMesh.CLOUD) {
            int group=q[10];
            index++;
            if (!study && far && group>2) continue;
            float left=0,right=0,dz=0;
            if (study) {
                if (group>=3 && group<=14) {
                    left=tail(group-3,time);
                    right=tail(group-2,time);
                } else if (group==1 || group==2) dz=.039f*Mth.sin(time+index*.7f);
            } else {
                left=right=.028f*Mth.sin(time*.48f+index);
                dz=.016f*Mth.sin(time*.65f+index);
            }
            for (var face:FACE) for (int j=0;j<4;j++) {
                int bits=face[j];
                float x=q[(bits&1)*3]/256f,y=q[1+((bits>>1)&1)*3]/256f,z=q[2+((bits>>2)&1)*3]/256f;
                if (study && (group==1 || group==2)) x+=dz*(Math.abs(z)-.25f)*4;
                else z+=dz;
                float u=q[6+(j>=2?2:0)]/32f,v=q[7+(j==1||j==2?2:0)]/32f;
                out.addVertex(frame,x,y+((bits&1)==0?left:right),z).setColor(study?-1:tint).setUv(u,v)
                        .setOverlay(overlay).setLight(study?light:bright).setNormal(frame,face[4],face[5],face[6]);
            }
        }
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
