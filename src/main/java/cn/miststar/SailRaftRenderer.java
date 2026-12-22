package cn.miststar;

import java.io.*;
import java.nio.charset.StandardCharsets;
import com.google.gson.Gson;
import com.mojang.math.Axis;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

final class SailRaftRenderer extends EntityRenderer<SailRaft> {
    private static final ResourceLocation CLOTH=ResourceLocation.parse("miststar:textures/entity/"+SailRaft.ID+".png");
    private static final RaftRig NEAR,FAR;
    static {
        try(var stream=SailRaftRenderer.class.getResourceAsStream("/assets/miststar/assembly/"+SailRaft.ID+".json");
            var r=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
            var cells=new Gson().fromJson(r,int[][].class);
            NEAR=new RaftRig(cells,1);
            FAR=new RaftRig(cells,3);
        } catch(IOException ex) {throw new UncheckedIOException(ex);}
    }
    SailRaftRenderer(EntityRendererProvider.Context ctx) {super(ctx);shadowRadius=.8f;}
    @Override public ResourceLocation getTextureLocation(SailRaft boat) {return CLOTH;}
    private static void vertex(VertexConsumer out,PoseStack.Pose pose,int light,RaftRig.P n,RaftRig.P p,float u,float v) {
        out.addVertex(pose,p.x(),p.y(),p.z()).setColor(255,255,255,255).setUv(u,v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,n.x(),n.y(),n.z());
    }
    @Override public void render(SailRaft boat,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if(boat.isInvisible())return;
        pose.pushPose();
        pose.translate(0,.375,0);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        float hurt=boat.getHurtTime()-partial,damage=Math.max(0,boat.getDamage()-partial);
        if(hurt>0)pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(hurt)*hurt*damage*.1f*boat.getHurtDir()));
        float bubble=boat.getBubbleAngle(partial);
        if(!Mth.equal(bubble,0f))pose.mulPose(new Quaternionf().setAngleAxis(bubble*Mth.DEG_TO_RAD,1f,0f,1f));
        pose.translate(0,-.375,0);
        var p=pose.last();
        var out=buffers.getBuffer(RenderType.entityCutout(CLOTH));
        var rig=entityRenderDispatcher.distanceToSqr(boat)>24*24?FAR:NEAR;
        rig.draw(boat.trim(),boat.getRowingTime(0,partial),boat.getRowingTime(1,partial),f->{
            vertex(out,p,light,f.n(),f.a(),f.u(),f.v());
            vertex(out,p,light,f.n(),f.b(),f.U(),f.v());
            vertex(out,p,light,f.n(),f.c(),f.U(),f.V());
            vertex(out,p,light,f.n(),f.d(),f.u(),f.V());
        });
        pose.popPose();
        super.render(boat,yaw,partial,pose,buffers,light);
    }
}
