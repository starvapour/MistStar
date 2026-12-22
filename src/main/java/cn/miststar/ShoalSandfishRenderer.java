package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.ShoalSandfishGeometry.*;

final class ShoalSandfishRenderer extends EntityRenderer<ShoalSandfish> {
    private static final ResourceLocation SKIN=ResourceLocation.parse(TEXTURE);
    private final Quad[][][] frames=new Quad[4][CYCLE/3][];
    ShoalSandfishRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(ShoalSandfish fish) { return SKIN; }
    @Override public void render(ShoalSandfish fish,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        int mode=fish.mode();
        int frame=Math.floorMod((fish.tickCount+fish.getId())*(mode>=ShoalSandfish.RISE?2:1),CYCLE)/3;
        boolean buried=mode==ShoalSandfish.BURIED;
        boolean rise=mode==ShoalSandfish.RISE;
        if (frames[mode][frame]==null)
            frames[mode][frame]=sample(frame*3,rise?1:0,buried?0:mode==ShoalSandfish.SWIM?.42f:1).faces().toArray(Quad[]::new);
        pose.pushPose();
        // 出沙由实际位移承担，抵消母包预览的局部升高
        pose.translate(0,buried?.002:fish.getBbHeight()*.5-(rise?14.57f*SCALE/16:0),0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        pose.translate(0,0,-3*SCALE/16);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(fish,0);
        for (var face:frames[mode][frame]) quad(pose.last(),out,face,light,overlay);
        pose.popPose();
        super.render(fish,yaw,partial,pose,buffers,light);
    }
    private static void quad(PoseStack.Pose p,VertexConsumer into,Quad f,int l,int o) {
        var n=f.normal();
        emit(p,into,f.a(),n,f.u()+.5f,f.v()+.5f,l,o);
        emit(p,into,f.b(),n,f.u()+f.w()-.5f,f.v()+.5f,l,o);
        emit(p,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,l,o);
        if(f.c().equals(f.d()))emit(p,into,f.c(),n,f.u()+f.w()-.5f,f.v()+f.h()-.5f,l,o);
        else emit(p,into,f.d(),n,f.u()+.5f,f.v()+f.h()-.5f,l,o);
    }
    private static void emit(PoseStack.Pose p,VertexConsumer into,Vec q,Vec n,float u,float v,int l,int o){
        float k=SCALE/16;
        into.addVertex(p,q.x()*k,q.y()*k,q.z()*k).setColor(255,255,255,255).setUv(u/ATLAS,v/ATLAS)
            .setOverlay(o).setLight(l).setNormal(p,n.x(),n.y(),n.z());
    }
}
