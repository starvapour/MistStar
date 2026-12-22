package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;

import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class EversleeperRenderer extends EntityRenderer<Eversleeper> {
    private record Mesh(float[][] vertices,int[][] faces){}
    private static final ResourceLocation SKIN=Cocoon.id("textures/entity/eversleeper.png");
    private final Mesh mesh;
    private final float[][] cache=new float[EversleeperMotion.CYCLE*4][];
    EversleeperRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=.88f;
        try(var stream=EversleeperRenderer.class.getResourceAsStream("/assets/miststar/assembly/eversleeper.json")) {
            mesh=new Gson().fromJson(new InputStreamReader(stream,StandardCharsets.UTF_8),Mesh.class);
        } catch (IOException failure){throw new UncheckedIOException(failure);}
    }
    @Override public ResourceLocation getTextureLocation(Eversleeper mob){return SKIN;}
    @Override public void render(Eversleeper mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(mob.isInvisible())return;
        int state=mob.mode();
        int phase=mob.studying()?(state==2?9:20):Math.floorMod(state==Eversleeper.FOLD?mob.tickCount*2:mob.tickCount,EversleeperMotion.CYCLE);
        int index=state*EversleeperMotion.CYCLE+phase;
        if(cache[index]==null) {
            var pts=EversleeperMotion.pose(mesh.vertices,phase,state);
            float[] packed=new float[pts.length*3];
            for (int i=0;i<pts.length;i++)System.arraycopy(pts[i],0,packed,3*i,3);
            cache[index]=packed;
        }
        var vertices=cache[index];
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-net.minecraft.util.Mth.rotLerp(partial,mob.yBodyRotO,mob.yBodyRot)));
        pose.scale(mob.getScale(),mob.getScale(),mob.getScale());
        var out=buffers.getBuffer(RenderType.entitySolid(SKIN));
        var transform=pose.last();
        double distance=net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera()
                .getPosition().distanceTo(mob.getBoundingBox().getCenter());
        double opacity=mob.studying()?.28:Math.clamp((distance-5.1)/11,0.,1.);
        boolean glass=false;
        for(var q:mesh.faces) {
            int g=q[5];
            if(g>=100 && !glass) {
                if (mob.studying() && state!=0 || !mob.studying() && distance<4.7)break;
                out=buffers.getBuffer(RenderType.entityTranslucentCull(SKIN));
                glass=true;
            }
            int alpha=g==100?8+(int)(202*opacity):g>=101?58+(int)(181*opacity):255;
            int material=q[4]/32;
            int glow=material==4?10+Math.min(5,q[4]%32):material==6?12:material==3?q[4]%32:0;
            int packed=(light&~240)|Math.max(light&240,glow<<4);

            int a=q[0]*3,b=q[1]*3,d=q[3]*3;
            float x=vertices[b]-vertices[a],y=vertices[b+1]-vertices[a+1],z=vertices[b+2]-vertices[a+2];
            float u=vertices[d]-vertices[a],v=vertices[d+1]-vertices[a+1],w=vertices[d+2]-vertices[a+2];
            float nx=y*w-z*v,ny=z*u-x*w,nz=x*v-y*u;
            float length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
            if(length<1.e-8f)continue;
            int tile=q[4];
            for (int j=0;j<4;j++) {
                int p=3*q[j];
                out.addVertex(transform,vertices[p],vertices[p+1],vertices[p+2]).setColor(255,255,255,alpha)
                        .setUv(((tile%32)+.5f)/32,((tile/32)+.5f)/32)
                        .setOverlay(glass?net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY:overlay).setLight(packed).setNormal(transform,nx/length,ny/length,nz/length);
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
