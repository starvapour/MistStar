package cn.miststar;

import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;

final class ShoalSandfishGeometry {
    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        root.addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-2.5f,-2.5f,-7,5,5,4)
                .texOffs(19,0).addBox(-1.5f,-0.5f,-8,3,3,1)
                .texOffs(28,0).addBox(-2,-2,-3,4,4,6),PartPose.ZERO);
        root.addOrReplaceChild("ridge",CubeListBuilder.create()
                .texOffs(49,0).addBox(-0.5f,-2,0,1,2,4),PartPose.offset(0,-1.5f,-2));
        root.addOrReplaceChild("port",CubeListBuilder.create()
                .texOffs(0,11).addBox(-2,0,0,2,2,3),PartPose.offset(-1.7f,0,-3));
        root.addOrReplaceChild("star",CubeListBuilder.create()
                .texOffs(0,11).addBox(0,0,0,2,2,3),PartPose.offset(1.7f,0,-3));
        var stalk=root.addOrReplaceChild("stalk",CubeListBuilder.create()
                .texOffs(11,11).addBox(-1,-1.5f,0,2,3,3),PartPose.offset(0,0,2));
        stalk.addOrReplaceChild("fan",CubeListBuilder.create()
                .texOffs(22,11).addBox(-0.5f,-2,0,1,4,4),PartPose.offset(0,0,2));
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }
}
