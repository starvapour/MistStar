package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import static cn.miststar.AuroraFishGeometry.*;

final class AuroraFishParts {
    private final ModelPart trunk,tail,left,right;
    private final ModelPart[] bands=new ModelPart[BANDS];

    AuroraFishParts() {
        var mesh=new MeshDefinition();
        var root=mesh.getRoot();
        // 方头和躯干共用整片玻璃外壳，避免半透明接缝
        var body=root.addOrReplaceChild("trunk",CubeListBuilder.create()
                .texOffs(0,0).addBox(-1.5f,-2,-7,3,4,11)
                .texOffs(0,16).addBox(-1,0,-8,2,1,1)
                .texOffs(8,16).addBox(0,-4,-1,0,2,5)
                .texOffs(19,16).addBox(0,2,0,0,1,4),PartPose.ZERO);
        body.addOrReplaceChild("tail",CubeListBuilder.create()
                .texOffs(0,20).addBox(-1,-1,0,2,2,2)
                .texOffs(10,22).addBox(0,-3,2,0,6,3),PartPose.offset(0,0,4));
        for (int side:new int[]{-1,1})
            body.addOrReplaceChild(side<0?"left":"right",CubeListBuilder.create()
                    .texOffs(0,25).addBox(side<0?-2:0,0,0,2,0,3),PartPose.offset(side*1.5f,1,-4));
        for (int i=0;i<BANDS;i++)
            root.addOrReplaceChild("glow"+i,CubeListBuilder.create().texOffs(i*4,0)
                    .addBox(-.5f,-1,i-4,1,2,1),PartPose.ZERO);
        var baked=LayerDefinition.create(mesh,32,32).bakeRoot();
        trunk=baked.getChild("trunk");
        tail=trunk.getChild("tail");
        left=trunk.getChild("left");
        right=trunk.getChild("right");
        for (int i=0;i<BANDS;i++) bands[i]=baked.getChild("glow"+i);
    }

    void animate(float age,float speed) {
        tail.yRot=tailAngle(age,speed);
        left.zRot=.28f*Mth.sin(age*.41f)-.17f;
        right.zRot=-left.zRot;
        left.yRot=.31f;
        right.yRot=-left.yRot;
    }

    void glass(PoseStack stack,VertexConsumer buffer,int light,int overlay) {
        trunk.render(stack,buffer,light,overlay);
    }

    void glow(PoseStack stack,VertexConsumer buffer,int overlay,float age) {
        for (int i=0;i<BANDS;i++) {
            int alpha=(int)(236*pulse(age,i));
            if (alpha==0) continue;
            bands[i].y=.56f*Mth.sin(i*1.07f-age*.19f);
            bands[i].render(stack,buffer,LightTexture.FULL_BRIGHT,overlay,alpha<<24|0xffffff);
        }
    }
}
