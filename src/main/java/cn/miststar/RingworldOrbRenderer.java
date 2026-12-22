package cn.miststar;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.io.*;
import java.nio.charset.StandardCharsets;

import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

final class RingworldOrbRenderer extends EntityRenderer<RingworldOrb> {
    private record Mesh(float[][] vertices,int[][] faces){}
    private static final ResourceLocation SKIN=Cocoon.id("textures/entity/ringworld_orb.png");
    private final Mesh mesh;
    private final float[][] cache=new float[OrbMotion.CYCLE*4][];
    RingworldOrbRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius=0;
        try(var stream=RingworldOrbRenderer.class.getResourceAsStream("/assets/miststar/assembly/ringworld_orb.json")) {
            mesh=new Gson().fromJson(new InputStreamReader(stream,StandardCharsets.UTF_8),Mesh.class);
        } catch (IOException failure){throw new UncheckedIOException(failure);}
    }
    @Override public ResourceLocation getTextureLocation(RingworldOrb mob){return SKIN;}
    @Override public void render(RingworldOrb mob,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(mob.isInvisible())return;
        int state=mob.mode();
        int phase=mob.frame();
        int index=state*OrbMotion.CYCLE+phase;
        if(cache[index]==null) {
            var pts=OrbMotion.pose(mesh.vertices,phase,state);
            float[] packed=new float[pts.length*3];
            for (int i=0;i<pts.length;i++)System.arraycopy(pts[i],0,packed,3*i,3);
            cache[index]=packed;
        }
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
            if (!OrbMotion.visible(q[5],state)) continue;
            int glow=switch(q[5]){case 0,4 ->15;case 2 ->13;case 3 ->8;default ->0;};
            int local=glow==0?light:LightTexture.pack(Math.max(glow,LightTexture.block(light)),LightTexture.sky(light));

            int a=q[0]*3,b=q[1]*3,d=q[3]*3;
            float x=vertices[b]-vertices[a],y=vertices[b+1]-vertices[a+1],z=vertices[b+2]-vertices[a+2];
            float u=vertices[d]-vertices[a],v=vertices[d+1]-vertices[a+1],w=vertices[d+2]-vertices[a+2];
            float nx=y*w-z*v,ny=z*u-x*w,nz=x*v-y*u;
            float length=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
            if(length<1.e-8f)continue;
            int tile=q[4];
            for (int j=0;j<4;j++) {
                int p=3*q[j];
                out.addVertex(transform,vertices[p],vertices[p+1],vertices[p+2]).setColor(-1)
                        .setUv(((tile%32)+.5f)/32,((tile/32)+.5f)/32)
                        .setOverlay(overlay).setLight(local).setNormal(transform,nx/length,ny/length,nz/length);
            }
        }
        pose.popPose();
        super.render(mob,yaw,partial,pose,buffers,light);
    }
}
