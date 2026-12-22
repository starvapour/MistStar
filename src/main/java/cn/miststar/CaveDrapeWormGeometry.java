package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

final class CaveDrapeWormGeometry {
    private CaveDrapeWormGeometry() {}
    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var seg0=root.addOrReplaceChild("seg0",CubeListBuilder.create().texOffs(1,1)
                .addBox(-2.5f,0f,-3f,5,3,3),PartPose.offset(0f,0f,0f));
        var seg1=seg0.addOrReplaceChild("seg1",CubeListBuilder.create().texOffs(18,1)
                .addBox(-1.5f,-0.35f,-1f,3,5,2),PartPose.offset(0f,1.35f,-2.8f));
        var seg2=seg1.addOrReplaceChild("seg2",CubeListBuilder.create().texOffs(29,1)
                .addBox(-2.5f,-0.35f,-0.5f,5,5,1),PartPose.offset(0f,3.8f,0f));
        var seg3=seg2.addOrReplaceChild("seg3",CubeListBuilder.create().texOffs(42,1)
                .addBox(-3f,-0.35f,-0.5f,6,6,1),PartPose.offset(0f,4.25f,0f));
        var seg4=seg3.addOrReplaceChild("seg4",CubeListBuilder.create().texOffs(1,9)
                .addBox(-3f,-0.35f,-0.5f,6,5,1),PartPose.offset(0f,5.25f,0f));
        var seg5=seg4.addOrReplaceChild("seg5",CubeListBuilder.create().texOffs(16,9)
                .addBox(-2.5f,-0.35f,-0.5f,5,5,1),PartPose.offset(0f,4.25f,0f));
        var seg6=seg5.addOrReplaceChild("seg6",CubeListBuilder.create().texOffs(29,9)
                .addBox(-2f,-0.35f,-0.5f,4,5,1),PartPose.offset(0f,4.25f,0f));
        seg6.addOrReplaceChild("seg7",CubeListBuilder.create().texOffs(40,9)
                .addBox(-1f,-0.35f,-0.5f,2,5,1),PartPose.offset(0f,4.25f,0f));
        return LayerDefinition.create(mesh,64,32).bakeRoot();
    }
}
