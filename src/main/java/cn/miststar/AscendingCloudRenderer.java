package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import static cn.miststar.AscendingCloudGeometry.*;

final class AscendingCloudRenderer extends EntityRenderer<AscendingCloud> {
    private static final ResourceLocation SKIN=ResourceLocation.parse("miststar:textures/entity/ascending_cloud.png");
    private final ModelPart[] parts=new ModelPart[CUBES.size()];
    AscendingCloudRenderer(EntityRendererProvider.Context context){
        super(context);
        shadowRadius=1.42f;
        var mesh=new MeshDefinition();
        for(var b:CUBES)mesh.getRoot().addOrReplaceChild(b.name(),
                CubeListBuilder.create().texOffs(b.u(),b.v()).addBox(0,0,0,b.width(),b.height(),b.depth()),PartPose.ZERO);
        var root=LayerDefinition.create(mesh,WIDTH,HEIGHT).bakeRoot();
        for(int i=0;i<parts.length;i++)parts[i]=root.getChild(CUBES.get(i).name());
    }
    @Override public ResourceLocation getTextureLocation(AscendingCloud e){return SKIN;}
    @Override public void render(AscendingCloud e,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        if(e.isInvisible())return;
        float age=e.tickCount+partial,opening=e.seam(partial),jet=e.reversing()?1:0;
        float k=e.getScale();
        pose.pushPose();
        if(e.isAddedToLevel())pose.mulPose(Axis.YP.rotationDegrees(180-yaw));
        pose.translate(0,1.94*k,0);
        pose.scale(-k,-k,k);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(SKIN));
        int overlay=LivingEntityRenderer.getOverlayCoords(e,0);
        for(int i=0;i<parts.length;i++){
            var b=CUBES.get(i);
            if(b.wave()==12 && opening>.35f)continue;
            if(e.cutaway() && (b.y()>8 || b.name().startsWith("r_") && b.x()>14))continue;
            var p=parts[i];
            p.x=b.x()+deltaX(b,opening);
            p.y=-b.y()-b.height()-deltaY(b,age,jet);
            p.z=b.z()-1.5f;
            int lit=b.name().contains("phosphor")?LightTexture.pack(Math.max(6,LightTexture.block(light)),LightTexture.sky(light)):light;
            p.render(pose,out,lit,overlay);
        }
        pose.popPose();
        super.render(e,yaw,partial,pose,buffers,light);
    }
}
