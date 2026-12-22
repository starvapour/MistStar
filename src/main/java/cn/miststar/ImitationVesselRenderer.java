package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;

import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class ImitationVesselRenderer extends EntityRenderer<ImitationVessel> {
    private record Mesh(float[][] vertices,int[][] faces){}
    private static final ResourceLocation SKIN=Cocoon.id("textures/entity/imitation_vessel.png");
    private final Mesh mesh;
    private final float[][][] cache=new float[ImitationMotion.CYCLE*3][][];
    ImitationVesselRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=0;
        try(var stream=ImitationVesselRenderer.class.getResourceAsStream("/assets/miststar/assembly/imitation_vessel.json")) {
            mesh=new Gson().fromJson(new InputStreamReader(stream,StandardCharsets.UTF_8),Mesh.class);
        } catch (IOException failure){throw new UncheckedIOException(failure);}
    }
    @Override public ResourceLocation getTextureLocation(ImitationVessel mob){return SKIN;}
    @Override public void render(ImitationVessel mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(mob.isInvisible())return;
        int state=mob.mode();
        int phase=mob.studying()?state==2?10:20:Math.floorMod(mob.tickCount,ImitationMotion.CYCLE);
        int index=state*ImitationMotion.CYCLE+phase;
        if(cache[index]==null)cache[index]=ImitationMotion.pose(mesh.vertices,phase,state);
        var vertices=cache[index];
        int overlay=LivingEntityRenderer.getOverlayCoords(mob,0);
        pose.pushPose();
        if (!mob.studying()) {
            var eye=net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            pose.mulPose(Axis.YP.rotation((float)Math.atan2(eye.x-mob.getX(),eye.z-mob.getZ())));
        }
        pose.scale(mob.getScale(),mob.getScale(),mob.getScale());
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        var transform=pose.last();
        for(var q:mesh.faces) {

            float[] a=vertices[q[0]],b=vertices[q[1]],d=vertices[q[3]];
            float x=b[0]-a[0],y=b[1]-a[1],z=b[2]-a[2],u=d[0]-a[0],v=d[1]-a[1],w=d[2]-a[2];
            float nx=y*w-z*v,ny=z*u-x*w,nz=x*v-y*u;
            float length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
            if(length<1.e-8f)continue;
            int tile=q[4];
            for (int j=0;j<4;j++) {
                float[] p=vertices[q[j]];
                out.addVertex(transform,p[0],p[1],p[2]).setColor(-1)
                        .setUv(((tile%32)+.5f)/32,((tile/32)+.5f)/32)
                        .setOverlay(overlay).setLight(light).setNormal(transform,nx/length,ny/length,nz/length);
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
