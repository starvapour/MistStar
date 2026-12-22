package cn.miststar;

import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;

final class ConetoothCaveFishGeometry {
    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        root.addOrReplaceChild("shell",CubeListBuilder.create()
                .texOffs(0,0).addBox(-18,-12,-15,36,23,34)
                .texOffs(141,0).addBox(-14,-14,-12,28,2,27)
                .texOffs(0,58).addBox(-16,-10,-39,32,20,24)
                .texOffs(113,58).addBox(-13,-8,-56,26,8,17)
                .texOffs(200,58).addBox(-10,-6,-62,20,6,6)
                .texOffs(0,103).addBox(-11,-0.4f,-55,22,1,16)
                .texOffs(77,103).addBox(-10,0,-44,20,5,5)
                .texOffs(128,103).addBox(-9.5f,-0.1f,-61,3,3,3)
                .texOffs(141,103).addBox(-8.5f,2.9f,-60,1,2,1)
                .texOffs(128,103).addBox(-5.5f,-0.1f,-61,3,3,3)
                .texOffs(141,103).addBox(-4.5f,2.9f,-60,1,2,1)
                .texOffs(128,103).addBox(-1.5f,-0.1f,-61,3,3,3)
                .texOffs(141,103).addBox(-0.5f,2.9f,-60,1,2,1)
                .texOffs(128,103).addBox(2.5f,-0.1f,-61,3,3,3)
                .texOffs(141,103).addBox(3.5f,2.9f,-60,1,2,1)
                .texOffs(128,103).addBox(6.5f,-0.1f,-61,3,3,3)
                .texOffs(141,103).addBox(7.5f,2.9f,-60,1,2,1)
                .texOffs(146,103).addBox(-16.5f,-6,-38,2,8,10)
                .texOffs(171,103).addBox(-17,-8,-38,3,3,14)
                .texOffs(206,103).addBox(-18.6f,-9,-25,3,15,7)
                .texOffs(227,103).addBox(-19,-8,-16,2,16,3)
                .texOffs(238,103).addBox(-19,-7,-12,2,14,3)
                .texOffs(0,126).addBox(-19,-6,-8,2,12,3)
                .texOffs(128,103).addBox(-12.5f,-0.2f,-56,3,3,3)
                .texOffs(141,103).addBox(-11.5f,2.8f,-55,1,2,1)
                .texOffs(128,103).addBox(-12.5f,-0.2f,-50,3,3,3)
                .texOffs(141,103).addBox(-11.5f,2.8f,-49,1,2,1)
                .texOffs(128,103).addBox(-12.5f,-0.2f,-44,3,3,3)
                .texOffs(141,103).addBox(-11.5f,2.8f,-43,1,2,1)
                .texOffs(146,103).addBox(14.5f,-6,-38,2,8,10)
                .texOffs(171,103).addBox(14,-8,-38,3,3,14)
                .texOffs(206,103).addBox(15.6f,-9,-25,3,15,7)
                .texOffs(227,103).addBox(17,-8,-16,2,16,3)
                .texOffs(238,103).addBox(17,-7,-12,2,14,3)
                .texOffs(0,126).addBox(17,-6,-8,2,12,3)
                .texOffs(128,103).addBox(9.5f,-0.2f,-56,3,3,3)
                .texOffs(141,103).addBox(10.5f,2.8f,-55,1,2,1)
                .texOffs(128,103).addBox(9.5f,-0.2f,-50,3,3,3)
                .texOffs(141,103).addBox(10.5f,2.8f,-49,1,2,1)
                .texOffs(128,103).addBox(9.5f,-0.2f,-44,3,3,3)
                .texOffs(141,103).addBox(10.5f,2.8f,-43,1,2,1),PartPose.ZERO);
        root.addOrReplaceChild("jaw",CubeListBuilder.create()
                .texOffs(11,126).addBox(-12,0,-18,24,5,19)
                .texOffs(98,126).addBox(-10,0,-23,20,4,5)
                .texOffs(0,103).addBox(-11,-0.8f,-18,22,1,16)
                .texOffs(128,103).addBox(-9.5f,-2.6f,-16,3,3,3)
                .texOffs(149,126).addBox(-8.5f,-3.6f,-15,1,1,1)
                .texOffs(128,103).addBox(-9.5f,-2.6f,-10,3,3,3)
                .texOffs(149,126).addBox(-8.5f,-3.6f,-9,1,1,1)
                .texOffs(128,103).addBox(-9.5f,-2.6f,-4,3,3,3)
                .texOffs(149,126).addBox(-8.5f,-3.6f,-3,1,1,1)
                .texOffs(128,103).addBox(6.5f,-2.6f,-16,3,3,3)
                .texOffs(149,126).addBox(7.5f,-3.6f,-15,1,1,1)
                .texOffs(128,103).addBox(6.5f,-2.6f,-10,3,3,3)
                .texOffs(149,126).addBox(7.5f,-3.6f,-9,1,1,1)
                .texOffs(128,103).addBox(6.5f,-2.6f,-4,3,3,3)
                .texOffs(149,126).addBox(7.5f,-3.6f,-3,1,1,1),PartPose.offset(0,4,-37));
        root.addOrReplaceChild("crest",CubeListBuilder.create()
                .texOffs(154,126).addBox(-2,-6,0,4,7,18)
                .texOffs(199,126).addBox(-1,-10,5,2,4,10),PartPose.offsetAndRotation(0,-12,1,0.16f,0,0));
        root.addOrReplaceChild("port",CubeListBuilder.create()
                .texOffs(0,152).addBox(-12,-1,-1,12,3,16)
                .texOffs(57,152).addBox(-19,-0.5f,4,8,2,12)
                .texOffs(98,152).addBox(-21,0,9,3,1,9),PartPose.offset(-16,4,-10));
        root.addOrReplaceChild("star",CubeListBuilder.create()
                .texOffs(0,152).addBox(0,-1,-1,12,3,16)
                .texOffs(57,152).addBox(11,-0.5f,4,8,2,12)
                .texOffs(98,152).addBox(18,0,9,3,1,9),PartPose.offset(16,4,-10));
        var mid=root.addOrReplaceChild("mid",CubeListBuilder.create()
                .texOffs(123,152).addBox(-13,-10,0,26,19,22)
                .texOffs(0,194).addBox(-8,-7,22,16,13,15)
                .texOffs(63,194).addBox(-1,5,25,2,4,9),PartPose.offset(0,0,17));
        var peduncle=mid.addOrReplaceChild("peduncle",CubeListBuilder.create()
                .texOffs(86,194).addBox(-5,-4,0,10,8,16),PartPose.offset(0,0,35));
        var fork=peduncle.addOrReplaceChild("fork",CubeListBuilder.create()
                .texOffs(139,194).addBox(-3,-5,0,6,10,9),PartPose.offset(0,0,14));
        fork.addOrReplaceChild("upper",CubeListBuilder.create()
                .texOffs(170,194).addBox(-2,-5,-1,4,10,15)
                .texOffs(209,194).addBox(-1,-4,14,2,6,7),PartPose.offsetAndRotation(0,-2,3,0.72f,0,0));
        fork.addOrReplaceChild("lower",CubeListBuilder.create()
                .texOffs(0,223).addBox(-2,-4,-1,4,8,14)
                .texOffs(37,223).addBox(-1,-2,13,2,4,5),PartPose.offsetAndRotation(0,2,3,-0.68f,0,0));
        return LayerDefinition.create(mesh,256,256).bakeRoot();
    }
}
