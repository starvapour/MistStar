package cn.miststar;

import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;

final class ThermocolorFishGeometry {
    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var head=root.addOrReplaceChild("head",CubeListBuilder.create(),PartPose.ZERO);
        head.addOrReplaceChild("rest",CubeListBuilder.create()
                .texOffs(0,0).addBox(-2,-2,-16,4,5,2)
                .texOffs(13,0).addBox(-3,-4,-14,6,8,6),PartPose.ZERO);
        head.addOrReplaceChild("flash",CubeListBuilder.create()
                .texOffs(128,0).addBox(-2,-2,-16,4,5,2)
                .texOffs(141,0).addBox(-3,-4,-14,6,8,6),PartPose.ZERO);
        var chest=root.addOrReplaceChild("chest",CubeListBuilder.create(),PartPose.ZERO);
        chest.addOrReplaceChild("rest",CubeListBuilder.create()
                .texOffs(38,0).addBox(-3.5f,-5,-8,7,10,7)
                .texOffs(67,0).addBox(-0.5f,-7,-6,1,3,7),PartPose.ZERO);
        chest.addOrReplaceChild("flash",CubeListBuilder.create()
                .texOffs(166,0).addBox(-3.5f,-5,-8,7,10,7)
                .texOffs(195,0).addBox(-0.5f,-7,-6,1,3,7),PartPose.ZERO);
        var saddle=root.addOrReplaceChild("saddle",CubeListBuilder.create(),PartPose.ZERO);
        saddle.addOrReplaceChild("rest",CubeListBuilder.create()
                .texOffs(84,0).addBox(-3.5f,-5,-1,7,10,5)
                .texOffs(109,0).addBox(-0.5f,-6,1,1,2,4)
                .texOffs(0,18).addBox(-0.5f,4.5f,0,1,2,5),PartPose.ZERO);
        saddle.addOrReplaceChild("flash",CubeListBuilder.create()
                .texOffs(212,0).addBox(-3.5f,-5,-1,7,10,5)
                .texOffs(237,0).addBox(-0.5f,-6,1,1,2,4)
                .texOffs(128,18).addBox(-0.5f,4.5f,0,1,2,5),PartPose.ZERO);
        var port=root.addOrReplaceChild("port",CubeListBuilder.create(),PartPose.offset(-3,1,-6));
        port.addOrReplaceChild("rest",CubeListBuilder.create()
                .texOffs(13,18).addBox(-4,0,0,4,1,5),PartPose.ZERO);
        port.addOrReplaceChild("flash",CubeListBuilder.create()
                .texOffs(141,18).addBox(-4,0,0,4,1,5),PartPose.ZERO);
        var star=root.addOrReplaceChild("star",CubeListBuilder.create(),PartPose.offset(3,1,-6));
        star.addOrReplaceChild("rest",CubeListBuilder.create()
                .texOffs(13,18).addBox(0,0,0,4,1,5),PartPose.ZERO);
        star.addOrReplaceChild("flash",CubeListBuilder.create()
                .texOffs(141,18).addBox(0,0,0,4,1,5),PartPose.ZERO);
        var shank=root.addOrReplaceChild("shank",CubeListBuilder.create(),PartPose.offset(0,0,3));
        shank.addOrReplaceChild("rest",CubeListBuilder.create()
                .texOffs(32,18).addBox(-2.5f,-3.5f,0,5,7,4),PartPose.ZERO);
        shank.addOrReplaceChild("flash",CubeListBuilder.create()
                .texOffs(160,18).addBox(-2.5f,-3.5f,0,5,7,4),PartPose.ZERO);
        var wrist=shank.addOrReplaceChild("wrist",CubeListBuilder.create(),PartPose.offset(0,0,3));
        wrist.addOrReplaceChild("rest",CubeListBuilder.create()
                .texOffs(51,18).addBox(-1.5f,-2.5f,0,3,5,3),PartPose.ZERO);
        wrist.addOrReplaceChild("flash",CubeListBuilder.create()
                .texOffs(179,18).addBox(-1.5f,-2.5f,0,3,5,3),PartPose.ZERO);
        var fork=wrist.addOrReplaceChild("fork",CubeListBuilder.create(),PartPose.offset(0,0,2));
        fork.addOrReplaceChild("rest",CubeListBuilder.create()
                .texOffs(64,18).addBox(-1,-2,0,2,5,3),PartPose.ZERO);
        fork.addOrReplaceChild("flash",CubeListBuilder.create()
                .texOffs(192,18).addBox(-1,-2,0,2,5,3),PartPose.ZERO);
        var upper=fork.addOrReplaceChild("upper",CubeListBuilder.create(),PartPose.offsetAndRotation(0,-1.2f,1,0.52f,0,0));
        upper.addOrReplaceChild("rest",CubeListBuilder.create()
                .texOffs(75,18).addBox(-0.5f,-1.5f,0,1,3,5),PartPose.ZERO);
        upper.addOrReplaceChild("flash",CubeListBuilder.create()
                .texOffs(203,18).addBox(-0.5f,-1.5f,0,1,3,5),PartPose.ZERO);
        var lower=fork.addOrReplaceChild("lower",CubeListBuilder.create(),PartPose.offsetAndRotation(0,1.2f,1,-0.52f,0,0));
        lower.addOrReplaceChild("rest",CubeListBuilder.create()
                .texOffs(75,18).addBox(-0.5f,-1.5f,0,1,3,5),PartPose.ZERO);
        lower.addOrReplaceChild("flash",CubeListBuilder.create()
                .texOffs(203,18).addBox(-0.5f,-1.5f,0,1,3,5),PartPose.ZERO);
        return LayerDefinition.create(mesh,256,128).bakeRoot();
    }
}
