package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class EraserRenderer extends EntityRenderer<Eraser> {
    private record Mesh(float[][] vertices,int[][] faces){}
    private static final ResourceLocation SKIN=Cocoon.id("textures/entity/eraser_construct_neutral.png");
    private final Mesh mesh;
    private final float[][][] cache=new float[EraserMotion.CYCLE*3][][];
    EraserRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=.36f;
        try(var stream=EraserRenderer.class.getResourceAsStream("/assets/miststar/assembly/eraser_construct_neutral.json")) {
            mesh=new Gson().fromJson(new InputStreamReader(stream,StandardCharsets.UTF_8),Mesh.class);
        } catch (IOException failure){throw new UncheckedIOException(failure);}
    }
    @Override public ResourceLocation getTextureLocation(Eraser mob){return SKIN;}
    @Override public void render(Eraser mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(mob.isInvisible())return;
        int state=mob.mode();
        float opening=mob.aperture(partial);
        int phase=Math.floorMod(mob.tickCount+(mob.isAddedToLevel()?mob.getId():0),EraserMotion.CYCLE);
        int poseState=opening>0?Eraser.NEAR:state==Eraser.NEAR?Eraser.LOCK:state;
        int index=poseState*EraserMotion.CYCLE+phase;
        if(cache[index]==null)cache[index]=EraserMotion.pose(mesh.vertices,phase,poseState);
        var vertices=cache[index];
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(mob.getScale(),mob.getScale(),mob.getScale());
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        var transform=pose.last();
        for(var q:mesh.faces) {
            if(q[4]==10 && opening<=0)continue;
            float[] a=vertices[q[0]],b=vertices[q[1]],d=vertices[q[3]];
            float x=b[0]-a[0],y=b[1]-a[1],z=b[2]-a[2],u=d[0]-a[0],v=d[1]-a[1],w=d[2]-a[2];
            float nx=y*w-z*v,ny=z*u-x*w,nz=x*v-y*u;
            float length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
            if(length<1.e-8f)continue;
            boolean red=state!=0 && q[5]==1;
            int material=red?q[4]+12:q[4];
            int around=red && state==2?LightTexture.pack(Math.max(9,LightTexture.block(light)),LightTexture.sky(light)):light;
            for(int j=0;j<4;j++) {
                float[] p=vertices[q[j]];
                float xx=p[0];
                if(opening>0 && opening<1 && mesh.vertices[q[j]][3]!=0) {
                    float neutral=mesh.vertices[q[j]][0]/16;
                    xx=neutral+(xx-neutral)*opening;
                }
                out.addVertex(transform,xx,p[1],p[2]).setColor(-1)
                        .setUv((material%4+(j==1||j==2?.8f:.2f))/4,(material/4+(j>=2?.8f:.2f))/4)
                        .setOverlay(overlay).setLight(around).setNormal(transform,nx/length,ny/length,nz/length);
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
