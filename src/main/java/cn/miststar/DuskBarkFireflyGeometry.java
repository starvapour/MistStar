package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;

// 虫身以树皮为支撑面，头朝 -Z，六足的末端均落在 Y=0
final class DuskBarkFireflyGeometry {
    static final float SCALE=.19f;
    static final float STEP=8.7f;
    static final int CYCLE=48;

    static ModelPart bake() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        var body=CubeListBuilder.create()
                .texOffs(0,0).addBox(-3,-5.62f,-8.35f,6,4,4)
                .texOffs(22,0).addBox(-3.5f,-6.66f,-4.7f,7,5,8)
                .texOffs(0,15).addBox(-4,-7.42f,2.45f,8,6,7);
        root.addOrReplaceChild("body",body,PartPose.ZERO);
        root.addOrReplaceChild("glow",CubeListBuilder.create()
                .texOffs(0,15).addBox(-4,-7.42f,2.45f,8,6,7,new CubeDeformation(.05f)),PartPose.ZERO);
        var legs=root.addOrReplaceChild("legs",CubeListBuilder.create(),PartPose.ZERO);
        for (int s:new int[]{-1,1}) {
            for (int j=-1;j<=1;j++) {
                var knee=legs.addOrReplaceChild("leg_"+s+"_"+j,CubeListBuilder.create()
                                .texOffs(32,15).addBox(s<0?-4:0,-.45f,-.5f,4,1,1),
                        PartPose.offsetAndRotation(s*2.5f,-3.1425f,j*4.1f,0,-s*j*.4f,0));
                knee.addOrReplaceChild("foot",CubeListBuilder.create()
                                .texOffs(44,15).addBox(-.5f,0,-.5f,1,3,1),
                        PartPose.offsetAndRotation(s*3.25f,.27f,0,0,0,-s*.5f));
            }
        }
        root.addOrReplaceChild("feeler",CubeListBuilder.create()
                .texOffs(50,15).addBox(-.5f,-.5f,-3,1,1,3),PartPose.ZERO);
        return LayerDefinition.create(mesh,64,32).bakeRoot();
    }
}
