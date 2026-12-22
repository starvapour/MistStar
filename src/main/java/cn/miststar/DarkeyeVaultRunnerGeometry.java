package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

final class DarkeyeVaultRunnerGeometry {
    private DarkeyeVaultRunnerGeometry() {}
    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(1,1).addBox(-2.5f,-2.5f,-9,5,5,9)
                .texOffs(30,1).addBox(-2,-2,-1,4,4,8)
                .texOffs(55,1).addBox(-1.5f,1.7f,-7,3,1,11),PartPose.offset(0,0,0));
        var neck=body.addOrReplaceChild("neck",CubeListBuilder.create()
                .texOffs(84,1).addBox(-1.5f,-2,-7,3,4,8),PartPose.offset(0,0,-8));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(26,16).addBox(-3.5f,-2,-5,7,4,6)
                .texOffs(1,29).addBox(-2.5f,1.55f,-6,5,1,6)
                .texOffs(60,29).addBox(-1.5f,0,-7,3,2,3),PartPose.offset(0,0,-6));
        head.addOrReplaceChild("eye",CubeListBuilder.create()
                .texOffs(73,29).addBox(-4,-1.5f,-5.5f,2,2,3)
                .texOffs(84,29).addBox(2,-1.5f,-5.5f,2,2,3),PartPose.offset(0,0,0));
        head.addOrReplaceChild("lid",CubeListBuilder.create()
                .texOffs(95,29).addBox(-4,-1.5f,-5.5f,2,2,3)
                .texOffs(106,29).addBox(2,-1.5f,-5.5f,2,2,3),PartPose.offset(0,0,0));
        body.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(1,16).addBox(-1,0,-1,2,2,10)
                .texOffs(53,16).addBox(-2.5f,-0.6f,7.55f,5,4,6)
                .texOffs(117,29).addBox(-1.5f,-0.1f,13.55f,3,3,2),PartPose.offset(0,0,5.35f));
        var hip0=body.addOrReplaceChild("hip0",CubeListBuilder.create()
                .texOffs(76,16).addBox(-1,-1,-1.5f,2,5,3),PartPose.offset(2,0,-6.7f));
        var shin0=hip0.addOrReplaceChild("shin0",CubeListBuilder.create()
                .texOffs(24,29).addBox(-1,-0.5f,-1,2,4,2),PartPose.offset(-0.2f,3.5f,0));
        shin0.addOrReplaceChild("foot0",CubeListBuilder.create()
                .texOffs(1,37).addBox(-1.5f,0,-3,3,1,4),PartPose.offset(0,3.5f,0));
        var hip1=body.addOrReplaceChild("hip1",CubeListBuilder.create()
                .texOffs(87,16).addBox(-1,-1,-1.5f,2,5,3),PartPose.offset(-2,0,-6.7f));
        var shin1=hip1.addOrReplaceChild("shin1",CubeListBuilder.create()
                .texOffs(33,29).addBox(-1,-0.5f,-1,2,4,2),PartPose.offset(0.2f,3.5f,0));
        shin1.addOrReplaceChild("foot1",CubeListBuilder.create()
                .texOffs(16,37).addBox(-1.5f,0,-3,3,1,4),PartPose.offset(0,3.5f,0));
        var hip2=body.addOrReplaceChild("hip2",CubeListBuilder.create()
                .texOffs(98,16).addBox(-1,-1,-1.5f,2,5,3),PartPose.offset(2,0,4.25f));
        var shin2=hip2.addOrReplaceChild("shin2",CubeListBuilder.create()
                .texOffs(42,29).addBox(-1,-0.5f,-1,2,4,2),PartPose.offset(-0.2f,3.5f,0));
        shin2.addOrReplaceChild("foot2",CubeListBuilder.create()
                .texOffs(31,37).addBox(-1.5f,0,-3,3,1,4),PartPose.offset(0,3.5f,0));
        var hip3=body.addOrReplaceChild("hip3",CubeListBuilder.create()
                .texOffs(109,16).addBox(-1,-1,-1.5f,2,5,3),PartPose.offset(-2,0,4.25f));
        var shin3=hip3.addOrReplaceChild("shin3",CubeListBuilder.create()
                .texOffs(51,29).addBox(-1,-0.5f,-1,2,4,2),PartPose.offset(0.2f,3.5f,0));
        shin3.addOrReplaceChild("foot3",CubeListBuilder.create()
                .texOffs(46,37).addBox(-1.5f,0,-3,3,1,4),PartPose.offset(0,3.5f,0));
        return LayerDefinition.create(mesh,128,64).bakeRoot();
    }
}
