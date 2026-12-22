package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

final class AbyssalLanternSquidGeometry {
    private AbyssalLanternSquidGeometry() {}

    // 八根腕足沿方形头部边缘错落排列，体侧黑眼与吸盘不随身体斑点变色
    static ModelPart bake(float inflate) {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var bias=new CubeDeformation(inflate);
        var body=CubeListBuilder.create()
                .texOffs(0,0).addBox(-5,-4,-.5f,10,8,14,bias)
                .texOffs(49,0).addBox(-4.5f,-3.5f,-6,9,7,6,bias)
                .texOffs(80,0).addBox(-5.5f,-4.5f,-1,11,9,2,bias)
                .texOffs(49,14).addBox(-4,-3,13,8,6,3,bias);
        for(int s:new int[]{-1,1}) {
            body.texOffs(107,0).addBox(s<0?-5.25f:4.25f,-2.25f,-5.5f,1,4,4);
            var fin=CubeListBuilder.create()
                    .texOffs(80,12).addBox(s<0?-4:0,-.5f,-4,4,1,8,bias)
                    .texOffs(105,12).addBox(s<0?-3:0,-.35f,3.5f,3,1,4,bias);
            root.addOrReplaceChild("fin"+s,fin,PartPose.offset(4.3f*s,.25f,8.5f));
        }
        root.addOrReplaceChild("mantle",body,PartPose.ZERO);
        for(int i=0;i<8;i++) {
            var arm=root.addOrReplaceChild("arm"+i,CubeListBuilder.create()
                    .texOffs(0,24).addBox(-1,-1,-6,2,2,6,bias),PartPose.ZERO);
            arm.addOrReplaceChild("tip",CubeListBuilder.create()
                    .texOffs(17,24).addBox(-1,-1,-6,2,2,6,bias)
                    .texOffs(34,24).addBox(-1.5f,-1.65f,-5.75f,3,1,3),PartPose.offset(0,0,-5.65f));
        }
        return LayerDefinition.create(mesh,128,32).bakeRoot();
    }
}
