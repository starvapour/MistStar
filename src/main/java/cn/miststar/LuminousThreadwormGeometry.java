package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

final class LuminousThreadwormGeometry {
    private LuminousThreadwormGeometry() {}
    record Pose(float phase,float flex,float width) {}
    static Pose mesh(float age,float flex,double width) {
        return new Pose((float)((age%88)*Math.PI/44),flex,(float)width);
    }
    static final int[] LENGTHS={4,5,6,5,6,5,6,4,3};
    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        root.addOrReplaceChild("seg0",CubeListBuilder.create().texOffs(1,1)
                .addBox(0f,-1.5f,-1.5f,4,3,3),PartPose.offset(0f,0f,0f));
        root.addOrReplaceChild("seg1",CubeListBuilder.create().texOffs(16,1)
                .addBox(0f,-1f,-1f,5,2,2),PartPose.offset(0f,0f,0f));
        root.addOrReplaceChild("seg2",CubeListBuilder.create().texOffs(31,1)
                .addBox(0f,-1f,-1f,6,2,2),PartPose.offset(0f,0f,0f));
        root.addOrReplaceChild("seg3",CubeListBuilder.create().texOffs(48,1)
                .addBox(0f,-1f,-1f,5,2,2),PartPose.offset(0f,0f,0f));
        root.addOrReplaceChild("seg4",CubeListBuilder.create().texOffs(1,8)
                .addBox(0f,-1f,-1f,6,2,2),PartPose.offset(0f,0f,0f));
        root.addOrReplaceChild("seg5",CubeListBuilder.create().texOffs(18,8)
                .addBox(0f,-1f,-1f,5,2,2),PartPose.offset(0f,0f,0f));
        root.addOrReplaceChild("seg6",CubeListBuilder.create().texOffs(33,8)
                .addBox(0f,-1f,-1f,6,2,2),PartPose.offset(0f,0f,0f));
        root.addOrReplaceChild("seg7",CubeListBuilder.create().texOffs(50,8)
                .addBox(0f,-0.5f,-0.5f,4,1,1),PartPose.offset(0f,0f,0f));
        root.addOrReplaceChild("seg8",CubeListBuilder.create().texOffs(1,13)
                .addBox(0f,-0.5f,-0.5f,3,1,1),PartPose.offset(0f,0f,0f));
        return LayerDefinition.create(mesh,64,32).bakeRoot();
    }
}
