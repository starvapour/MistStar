package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

final class GeothermalDrakeGeometry {
    static final float VISUAL_SCALE=1.04f;
    static final float FLOOR=11;
    static final int FOLDS=6;

    private GeothermalDrakeGeometry() {}

    // 各块展开图与纹理一一对应
    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var body=root.addOrReplaceChild("body",CubeListBuilder.create()
                .texOffs(0,0).addBox(-7,-7,-14,14,11,13)
                .texOffs(56,0).addBox(-6,-5,-2,12,10,11)
                .texOffs(104,0).addBox(-6.5f,-5.5f,7,13,10,10)
                .texOffs(152,0).addBox(-4,-6,-21,8,8,8)
                .texOffs(186,0).addBox(-3,-8,-13,6,2,9)
                .texOffs(218,0).addBox(-2,-6,-4,4,2,13),PartPose.ZERO);
        var head=body.addOrReplaceChild("head",CubeListBuilder.create()
                .texOffs(0,26).addBox(-5.5f,-5,-7,11,8,9)
                .texOffs(42,26).addBox(-4.5f,-3,-12,9,4,6)
                .texOffs(74,26).addBox(-3.5f,1,-7.25f,7,2,1),PartPose.offset(0,-4,-20));
        head.addOrReplaceChild("jaw",CubeListBuilder.create()
                .texOffs(100,26).addBox(-4,0,-6,8,2,6),PartPose.offset(0,1.25f,-5.5f));
        for (int side : new int[]{-1,1}) {
            head.addOrReplaceChild("brow"+side,CubeListBuilder.create().mirror(side<0)
                    .texOffs(130,26).addBox(side<0?-6:3,-5.5f,-8,3,2,6)
                    .texOffs(150,26).addBox(side<0?-6:4,-2,-5,2,4,7)
                    .texOffs(170,26).addBox(side<0?-4:2,-3.5f,-11.5f,2,1,2),PartPose.ZERO);
            wing(body,side);
            for (int back=0;back<2;back++) {
                int z=back==1?10:-9;
                body.addOrReplaceChild("haunch"+side+"_"+back,CubeListBuilder.create().mirror(side<0)
                        .texOffs(0,46).addBox(-2.5f,-3,-3,5,9,6),
                        PartPose.offset(side*6.5f,0,z));
                var foot=CubeListBuilder.create().mirror(side<0)
                        .texOffs(24,46).addBox(-1.5f,4,-1.5f,3,6,3)
                        .texOffs(38,46).addBox(-2.5f,8.75f,-3,5,2,5);
                for (int toe=-1;toe<=1;toe++)
                    foot.texOffs(60,46).addBox(toe*2-.5f,9,toe==0?-5:-4.5f,1,2,3);
                root.addOrReplaceChild("foot"+side+"_"+back,foot,PartPose.offset(side*7,0,z));
            }
        }

        var tail=body.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(0,64).addBox(-3,-3,0,6,6,10)
                .texOffs(34,64).addBox(-2,-1.5f,9,5,5,9)
                .texOffs(64,64).addBox(0,0,17,4,4,8),PartPose.offset(0,0,16));
        tail.addOrReplaceChild("tip",CubeListBuilder.create()
                .texOffs(90,64).addBox(-1.5f,-1.5f,0,3,3,7)
                .texOffs(112,64).addBox(-1,0,6,2,2,7)
                .texOffs(132,64).addBox(-.5f,.5f,12,1,1,9),PartPose.offset(2,2,24));
        return LayerDefinition.create(mesh,256,128).bakeRoot();
    }

    // 每节翼膜有独立的折轴和前缘翼骨，收拢时保持膜面原有尺寸
    private static void wing(PartDefinition parent,int side) {
        int[] leading={-8,-10,-12,-13,-10,-6};
        for (int i=0;i<FOLDS;i++) {
            var panel=CubeListBuilder.create().mirror(side<0)
                    .texOffs(12*i,84).addBox(side<0?-6:0,0,-13,6,0,40)
                    .texOffs(72,46).addBox(side<0?-6:0,-1,leading[i],6,2,3);
            if (i==3) panel.texOffs(92,46).addBox(side<0?-3:0,-2,-14,3,4,4);
            parent=parent.addOrReplaceChild("fold"+side+"_"+i,panel,
                    i==0?PartPose.offset(side*4,-6,-1):PartPose.offset(side*6,0,0));
        }
    }
}
