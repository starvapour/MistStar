package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

final class IcebergTurtleGeometry {
    private IcebergTurtleGeometry() {}

    // 腹板、宽甲缘、左右肩盾与纵向背脊分开，侧板整块外倾
    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var shell=CubeListBuilder.create()
                .texOffs(0,0).addBox(-13.5f,-10,-15,27,6,30)
                .texOffs(116,0).addBox(-11,-5,-13,22,3,26)
                .texOffs(0,39).addBox(-7,-14.5f,-12,14,5,24)
                .texOffs(78,39).addBox(-4,-16,-9,8,2,18);
        root.addOrReplaceChild("shell",shell,PartPose.ZERO);
        root.addOrReplaceChild("nape",CubeListBuilder.create().texOffs(198,39).addBox(-9,-1,-5,18,3,5),
                PartPose.offsetAndRotation(0,-11.15f,-10.5f,.33f,0,0));
        root.addOrReplaceChild("rear",CubeListBuilder.create().texOffs(198,50).addBox(-8,-1,0,16,3,5),
                PartPose.offsetAndRotation(0,-11,10.5f,-.35f,0,0));
        root.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,70).addBox(-3,-2,-4,6,5,6)
                .texOffs(26,70).addBox(-3.5f,-3.5f,-9,7,6,7)
                .texOffs(56,70).addBox(-2.5f,-.7f,-10.5f,5,2,2),
                PartPose.offset(0,-5.65f,-13));
        root.addOrReplaceChild("tail",CubeListBuilder.create().texOffs(72,70).addBox(-1.5f,-1,0,3,2,5),
                PartPose.offset(0,-5,13.5f));
        for(int s:new int[]{-1,1}) {
            root.addOrReplaceChild("scute"+s,CubeListBuilder.create().texOffs(134,39).mirror(s<0).addBox(s<0?-8:0,-2,-11.5f,8,4,23),
                    PartPose.offsetAndRotation(s*5,-12.15f,0,0,0,s*.42f));
            for(int i=0;i<2;i++) {
                boolean front=i==0;
                var paddle=root.addOrReplaceChild((front?"fore":"hind")+s,CubeListBuilder.create()
                        .texOffs(90,70).mirror(s<0).addBox(s<0?-6:0,-1.7f,-2.5f,6,4,5),
                        PartPose.offset(s*9.1f,-4.2f,front?-10:10));
                var foot=CubeListBuilder.create().texOffs(114,70).mirror(s<0)
                        .addBox(s<0?-5:0,-1,-2.5f,5,2,5);
                for(int toe:new int[]{-1,1})
                    foot.texOffs(137,70).addBox(s<0?-5.75f:4.75f,-.6f,toe*1.4f-.5f,1,1,1);
                paddle.addOrReplaceChild("foot",foot,PartPose.offset(s*5.55f,.35f,0));
            }
        }
        return LayerDefinition.create(mesh,256,128).bakeRoot();
    }
}
