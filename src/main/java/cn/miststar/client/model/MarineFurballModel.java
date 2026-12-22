package cn.miststar.client.model;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.world.entity.Entity;
/** MC 1.21.1 client adapter, not registered. Anchor at entity feet via vanilla model convention. */
public final class MarineFurballModel<T extends Entity> extends EntityModel<T> {
    private final ModelPart nap;
    private final ModelPart[] pieces;
    public MarineFurballModel(ModelPart root) {
        nap=root.getChild("nap");
        pieces=MarineFurballGeometry.CELLS.stream().map(c->nap.getChild(c.id())).toArray(ModelPart[]::new);
    }
    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh=new MeshDefinition();
        PartDefinition group=mesh.getRoot().addOrReplaceChild("nap",CubeListBuilder.create(),PartPose.offset(0,22.45f,0));
        for(var c: MarineFurballGeometry.CELLS)
            group.addOrReplaceChild(c.id(), CubeListBuilder.create().texOffs(c.u(),c.v())
                .addBox(c.x(),c.y(),c.z(),c.w(),c.h(),c.d()),PartPose.ZERO);
        return LayerDefinition.create(mesh, MarineFurballGeometry.TEX, MarineFurballGeometry.TEX);
    }
    @Override public void setupAnim(T entity,float limbSwing,float amount,float age,float headYaw,float headPitch) {
        nap.xScale=nap.yScale=nap.zScale=MarineFurballGeometry.MODEL_SCALE;
        nap.zRot=.08f*(float)Math.sin(age*Math.PI/20);
        nap.xRot=.045f*(float)Math.cos(age*Math.PI/20);
        for(int i=0;i<pieces.length;i++){
            var c=MarineFurballGeometry.CELLS.get(i);
            pieces[i].x=c.axis()==1?c.offset(age):0;
            pieces[i].y=c.axis()==2?c.offset(age):0;
        }
    }
    @Override public void renderToBuffer(PoseStack transforms,VertexConsumer out,int light,int overlay,int tint){
        nap.render(transforms,out,light,overlay,tint);
    }
}
