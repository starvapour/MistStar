package cn.miststar;

import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;

final class SiltMimicModel {
    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        root.addOrReplaceChild("fold0",CubeListBuilder.create().texOffs(0,0).addBox(-4.5f,-5f,-2f,9f,6f,3f),PartPose.ZERO);
        root.addOrReplaceChild("fold1",CubeListBuilder.create().texOffs(24,0).addBox(-4.0f,-6f,-1.85f,7f,1f,2f),PartPose.ZERO);
        root.addOrReplaceChild("fold2",CubeListBuilder.create().texOffs(0,10).addBox(-2.5f,-4f,1f,6f,4f,2f),PartPose.ZERO);
        root.addOrReplaceChild("fold3",CubeListBuilder.create().texOffs(20,10).addBox(-4.5f,-3f,1f,2f,3f,1f),PartPose.ZERO);
        root.addOrReplaceChild("fold4",CubeListBuilder.create().texOffs(36,10).addBox(-3.0f,1f,-1.55f,6f,1f,1f),PartPose.ZERO);
        root.addOrReplaceChild("fold5",CubeListBuilder.create().texOffs(36,10).addBox(-3.0f,-4.5f,1f,2f,1f,1f),PartPose.ZERO);
        root.addOrReplaceChild("fold6",CubeListBuilder.create().texOffs(36,10).addBox(3.5f,-3.5f,-1.5f,2f,3f,2f),PartPose.ZERO);
        var a0=root.addOrReplaceChild("a0",CubeListBuilder.create().texOffs(0,18).addBox(-1.0f,0f,-1f,2f,2f,2f),PartPose.offset(-4.4f,-0.35f,-0.64f));
        a0.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(0,24).addBox(-0.5f,-0.12f,-0.5f,1f,2f,1f),PartPose.offset(0,2f,0));
        a0.addOrReplaceChild("pad",CubeListBuilder.create().texOffs(0,28).addBox(-0.5f,0.5f,-1.5f,1f,1f,1f),PartPose.ZERO);
        var a1=root.addOrReplaceChild("a1",CubeListBuilder.create().texOffs(10,18).addBox(-1.0f,0f,-1f,2f,3f,2f),PartPose.offset(-2.65f,0.45f,0.35f));
        a1.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(10,24).addBox(-0.5f,-0.12f,-0.5f,1f,2f,1f),PartPose.offset(0,3f,0));
        a1.addOrReplaceChild("pad",CubeListBuilder.create().texOffs(10,28).addBox(-0.5f,0.5f,-1.5f,1f,1f,1f),PartPose.ZERO);
        var a2=root.addOrReplaceChild("a2",CubeListBuilder.create().texOffs(20,18).addBox(-1.0f,0f,-1f,2f,3f,2f),PartPose.offset(-1.05f,0.55f,-0.53f));
        a2.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(20,24).addBox(-0.5f,-0.12f,-0.5f,1f,3f,1f),PartPose.offset(0,3f,0));
        a2.addOrReplaceChild("pad",CubeListBuilder.create().texOffs(20,28).addBox(-0.5f,0.5f,-1.5f,1f,1f,1f),PartPose.ZERO);
        var a3=root.addOrReplaceChild("a3",CubeListBuilder.create().texOffs(30,18).addBox(-1.0f,0f,-1f,2f,3f,2f),PartPose.offset(0.6f,0.35f,0.5f));
        a3.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(30,24).addBox(-0.5f,-0.12f,-0.5f,1f,3f,1f),PartPose.offset(0,3f,0));
        a3.addOrReplaceChild("pad",CubeListBuilder.create().texOffs(30,28).addBox(-0.5f,0.5f,-1.5f,1f,1f,1f),PartPose.ZERO);
        var a4=root.addOrReplaceChild("a4",CubeListBuilder.create().texOffs(40,18).addBox(-1.0f,0f,-1f,2f,3f,2f),PartPose.offset(2.38f,0.65f,-0.47f));
        a4.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(40,24).addBox(-0.5f,-0.12f,-0.5f,1f,2f,1f),PartPose.offset(0,3f,0));
        a4.addOrReplaceChild("pad",CubeListBuilder.create().texOffs(40,28).addBox(-0.5f,0.5f,-1.5f,1f,1f,1f),PartPose.ZERO);
        var a5=root.addOrReplaceChild("a5",CubeListBuilder.create().texOffs(50,18).addBox(-1.0f,0f,-1f,2f,2f,2f),PartPose.offset(4.05f,-0.1f,0.56f));
        a5.addOrReplaceChild("tip",CubeListBuilder.create().texOffs(50,24).addBox(-0.5f,-0.12f,-0.5f,1f,2f,1f),PartPose.offset(0,2f,0));
        a5.addOrReplaceChild("pad",CubeListBuilder.create().texOffs(50,28).addBox(-0.5f,0.5f,-1.5f,1f,1f,1f),PartPose.ZERO);
        return LayerDefinition.create(mesh,64,32).bakeRoot();
    }
    static void pose(ModelPart root,float f,float t) {
        bend(root.getChild("a0"),0,-0.21f,f,t);
        bend(root.getChild("a1"),1,0.12f,f,t);
        bend(root.getChild("a2"),2,-0.09f,f,t);
        bend(root.getChild("a3"),3,0.07f,f,t);
        bend(root.getChild("a4"),4,-0.15f,f,t);
        bend(root.getChild("a5"),5,0.21f,f,t);
    }
    private static void bend(ModelPart arm,int i,float s,float f,float t) {
        arm.xRot=.04f+f*(.77f+.12f*(float)Math.sin(t+i));
        arm.getChild("tip").xRot=.10f+f*(.43f+.13f*(float)Math.sin(t*1.2-i));
        arm.zRot=-s*(.65f+.35f*f);
    }
}
