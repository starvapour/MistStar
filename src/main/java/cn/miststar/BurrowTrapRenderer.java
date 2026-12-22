package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class BurrowTrapRenderer extends EntityRenderer<BurrowTrap> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/burrow_trap_beast.png");
    private static final int[][] FACES={{0,2,3,1,0,0,-1},{1,3,7,5,1,0,0},{5,7,6,4,0,0,1},
            {4,6,2,0,-1,0,0},{4,0,1,5,0,-1,0},{2,6,7,3,0,1,0}};
    BurrowTrapRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=0;}
    @Override public ResourceLocation getTextureLocation(BurrowTrap m){return SKIN;}
    @Override public void render(BurrowTrap mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(mob.isInvisible()) return;
        pose.pushPose();
        if(mob.display)pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180-mob.yBodyRot));
        var buf=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        float k=mob.getScale()/16;
        for(var b:BurrowMouth.sample(mob.gap(partial))) {
            int u=(b.tile()%4)*16,v=b.tile()/4*16;
            for(var f:FACES){
                int w=Math.clamp(Math.round(f[4]!=0?b.d():b.w()),1,14);
                int h=Math.clamp(Math.round(f[5]!=0?b.d():b.h()),1,14);
                for(int j=0;j<4;j++){
                    int i=f[j];
                    buf.addVertex(pose.last(),(b.x()+((i&1)==0?0:b.w()))*k,(b.y()+((i&2)==0?0:b.h()))*k,(b.z()+((i&4)==0?0:b.d()))*k)
                        .setColor(255,255,255,255).setUv((u+1+(j>=2?w:0))/64f,(v+1+(j==1||j==2?h:0))/64f)
                        .setOverlay(overlay).setLight(light).setNormal(pose.last(),f[4],f[5],f[6]);
                }
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
