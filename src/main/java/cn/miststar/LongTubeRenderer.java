package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** 依轴向第八格同步扭转，接缝共用位移。切开的两面只在旋镖破口时显示。 */
final class LongTubeRenderer {
    static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/porous_tubeworm_adult.png");
    private static final ResourceLocation FLUID=ResourceLocation.parse("miststar:textures/item/porous_tubeworm_exuded_fluid.png");
    private static final int[][] FACES={
            {2,3,7,6,0,1,0},{4,5,1,0,0,-1,0},{3,2,0,1,0,0,-1},{6,7,5,4,0,0,1},
            {2,6,4,0,-1,0,0},{7,3,1,5,1,0,0}};
    private final float[] x=new float[241],y=new float[241],z=new float[241];
    void draw(CurrentAnimal mob,float time,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        float flex=mob.state()==CurrentAnimal.FLEE?1f:mob.state()==CurrentAnimal.STILL?.04f:mob.horizontalCollision?.82f:.34f;
        float gap=mob.state()==CurrentAnimal.SPLIT?Math.min(.38f,.056f*(mob.deathTime+partial)):0;
        if(mob.deathTime>0)flex=0;
        for(int k=0;k<=240;k++){
            float s=(k-120)/120f;
            float a=time*.103f-k*.065f;
            x[k]=.082f*flex*Mth.sin(a)*(.15f+s*s*.85f);
            y[k]=.067f*flex*(1+Mth.sin(a*.9f))*(.15f+s*s*.85f);
            z[k]=14.85f*s+.05f*flex*Mth.sin(a*.61f);
        }
        float scale=mob.getScale();
        pose.pushPose();
        pose.scale(scale,scale,scale);
        for(int pass=0;pass<=(gap>0?1:0);pass++){
            var consumer=buffers.getBuffer(RenderType.entityCutoutNoCull(pass==0?SKIN:FLUID));
            float unit=pass==0?1/256f:1/16f;
            for(var piece:TubeSheet.PIECES)for(var box:piece){
                if(box[11]!=pass)continue;
                var side=FACES[box[6]];
                float dz=box[2]>=120?gap:-gap;
                for(int i=0;i<4;i++){
                    int bits=side[i];
                    int k=box[(bits&4)==0?2:5];
                    float X=(box[(bits&1)==0?0:3]-12.5f)*.118f+x[k];
                    float Y=box[(bits&2)==0?1:4]*.125f+y[k];
                    consumer.addVertex(pose.last(),X,Y,z[k]+dz).setColor(-1)
                            .setUv(box[i==1||i==2?9:7]*unit,box[i>1?10:8]*unit)
                            .setOverlay(overlay).setLight(light).setNormal(pose.last(),side[4],side[5],side[6]);
                }
            }
        }
        pose.popPose();
    }
}
