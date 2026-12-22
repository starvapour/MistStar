package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;

/** Living fragment only. The bed is the actual block beneath it. */
final class ReefSprout {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/reef_sprout.png");
    static void draw(PoseStack stack,MultiBufferSource buffers,RoamingReef reef,int light,int overlay){
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        float k=reef.getScale();
        var p=stack.last();
        for(var patch:ReefSproutMesh.FACES)for(var q:patch){
            int a=q[0]/2,n=(q[0]&1)==0?1:-1;
            for(int i=0;i<4;i++){
                int du=i==1 || i==2?q[4]:0;
                int dv=i>1?q[5]:0;
                int x=a==0?q[1]:q[2]+du;
                int y=a==1?q[1]:a==0?q[2]+du:q[3]+dv;
                int z=a==2?q[1]:q[3]+dv;
                out.addVertex(p,(x-11.5f)*.032f*k,(y*.027f-.34375f)*k,(z-11.5f)*.024f*k)
                        .setColor(-1).setUv((q[6]+du)/128f,(q[7]+dv)/128f)
                        .setOverlay(overlay).setLight(light).setNormal(p,a==0?n:0,a==1?n:0,a==2?n:0);
            }
        }
    }
}
