package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.ThermocolorFishGeometry.*;

final class ThermocolorFishRenderer extends EntityRenderer<ThermocolorFish> {
    private static final ResourceLocation[] SKINS=new ResourceLocation[9];
    private final Quad[][] frames=new Quad[CYCLE][];
    static {
        for (int i=0;i<SKINS.length;i++) SKINS[i]=ResourceLocation.parse("miststar:textures/entity/thermocolor_fish_"+i+".png");
    }
    ThermocolorFishRenderer(EntityRendererProvider.Context ctx) { super(ctx); }
    @Override public ResourceLocation getTextureLocation(ThermocolorFish fish) { return SKINS[fish.shade()]; }
    @Override public void render(ThermocolorFish fish,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        if (fish.isInvisible()) return;
        pose.pushPose();
        pose.translate(0,fish.getBbHeight()*.5,0);
        pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.scale(-1,-1,1);
        pose.translate(0,0,-3.2f*SCALE/16);
        int frame=fish.isAddedToLevel()?Math.floorMod(fish.tickCount+fish.getId(),CYCLE):0;
        if (frames[frame]==null) frames[frame]=sample(frame).faces().toArray(Quad[]::new);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(fish)));
        int overlay=LivingEntityRenderer.getOverlayCoords(fish,0);
        float sweep=-15+3.6f*(fish.flashAge()+partial);
        for (var face:frames[frame]) {
            // 色斑沿鱼体纵轴扫过，右半张图只改变遮罩限定的色斑
            float z=(face.a().z()+face.b().z()+face.c().z()+face.d().z())*.25f;
            float u=face.u()+(Math.abs(z-sweep)<4?ATLAS:0);
            float v=face.v(),right=u+face.w()-.5f,bottom=v+face.h()-.5f;
            var n=face.normal();
            emit(pose.last(),out,face.a(),n,u+.5f,v+.5f,light,overlay);
            emit(pose.last(),out,face.b(),n,right,v+.5f,light,overlay);
            emit(pose.last(),out,face.c(),n,right,bottom,light,overlay);
            emit(pose.last(),out,face.d(),n,face.c().equals(face.d())?right:u+.5f,bottom,light,overlay);
        }
        pose.popPose();
        super.render(fish,yaw,partial,pose,buffers,light);
    }
    private static void emit(PoseStack.Pose p,VertexConsumer out,Vec q,Vec n,float u,float v,int light,int overlay) {
        float k=SCALE/16;
        out.addVertex(p,q.x()*k,q.y()*k,q.z()*k).setColor(255,255,255,255).setUv(u/(2*ATLAS),v/ATLAS)
                .setOverlay(overlay).setLight(light).setNormal(p,n.x(),n.y(),n.z());
    }
}
