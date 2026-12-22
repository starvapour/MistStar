package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

final class DarkeyeRenderer extends EntityRenderer<Darkeye> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/darkeye_vault_runner.png");
    private static final ResourceLocation MASK=ResourceLocation.parse("miststar:textures/entity/darkeye_vault_runner_spray_reflection.png");
    private static final DarkeyeVaultRunnerGeometry.Face[] FACES=DarkeyeVaultRunnerGeometry.frame(0).quads()
            .toArray(DarkeyeVaultRunnerGeometry.Face[]::new);
    private static final DarkeyeVaultRunnerGeometry.Face[] SAC=java.util.Arrays.stream(FACES)
            .filter(f->f.surface()==DarkeyeVaultRunnerGeometry.Surface.TAIL_SAC).toArray(DarkeyeVaultRunnerGeometry.Face[]::new);
    private static final DarkeyePose.Pose[] CACHE=new DarkeyePose.Pose[DarkeyePose.FRAMES];
    static {for(int i=0;i<CACHE.length;i++)CACHE[i]=DarkeyePose.build(i);}
    DarkeyeRenderer(EntityRendererProvider.Context ctx){super(ctx);shadowRadius=.2f;}
    @Override public ResourceLocation getTextureLocation(Darkeye m){return SKIN;}
    @Override public void render(Darkeye m,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light){
        if(m.isInvisible())return;
        int frame=m.pose(partial);
        stack.pushPose();
        float angle=Mth.rotLerp(partial,m.yBodyRotO,m.yBodyRot);
        stack.mulPose(Axis.YP.rotationDegrees(180-angle));
        float size=m.getScale();
        stack.scale(size,size,size);
        var pose=stack.last();
        var model=CACHE[frame];
        draw(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN)),model,FACES,light,LivingEntityRenderer.getOverlayCoords(m,0));
        // 尾囊只在喷剂燃烧的三刻反光，沿用 84 个原面和原 UV
        if(SAC.length==84 && Darkeye.burning(frame)){
            int warm=LightTexture.pack(Math.max(11,LightTexture.block(light)),LightTexture.sky(light));
            draw(pose,buffers.getBuffer(RenderType.entityTranslucent(MASK)),model,SAC,warm,OverlayTexture.NO_OVERLAY);
        }
        stack.popPose();
        super.render(m,yaw,partial,stack,buffers,light);
    }
    private void draw(PoseStack.Pose pose,VertexConsumer out,DarkeyePose.Pose model,
                      DarkeyeVaultRunnerGeometry.Face[] faces,int light,int overlay){
        for(var face:faces)for(int j=0;j<4;j++){
            int i=face.vertex(j);
            var uv=face.uv(j);
            var v=model.points()[i];
            var n=model.normals()[i];
            out.addVertex(pose,(float)v.x(),(float)v.y(),(float)v.z()).setColor(0xffffffff)
                    .setUv(uv.u(),uv.v()).setOverlay(overlay).setLight(light)
                    .setNormal(pose,(float)n.x(),(float)n.y(),(float)n.z());
        }
    }
}
