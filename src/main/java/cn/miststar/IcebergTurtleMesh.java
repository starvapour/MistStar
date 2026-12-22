package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

final class IcebergTurtleMesh {
    static final String TEXTURE="miststar:textures/entity/iceberg_turtle.png";
    private final ModelPart body=IcebergTurtleGeometry.bake();

    void render(PoseStack pose,VertexConsumer out,int light,int overlay,float age,float paddle) {
        float phase=age*Mth.TWO_PI/32;
        var head=body.getChild("head");
        head.xRot=.035f+.08f*paddle*Mth.sin(phase+.4f);
        head.yRot=.135f*paddle*Mth.sin(phase);
        body.getChild("tail").yRot=.19f*paddle*Mth.sin(phase+.55f);
        // 前后桨依次推水，腕节滞后于肩部，离水时脚掌落平
        for(int side=-1;side<=1;side+=2) {
            for(int i=0;i<2;i++) {
                boolean fore=i==0;
                var limb=body.getChild((fore?"fore":"hind")+side);
                float a=phase+i*.96f;
                limb.y=-4.12f-paddle*.78f;
                limb.yRot=side*((fore?.34f:-.52f)+paddle*side*Mth.sin(a)*(fore?.48f:.24f));
                limb.zRot=side*(.30f+paddle*(side*.18f*Mth.cos(a)-.21f));
                var foot=limb.getChild("foot");
                foot.zRot=side*(-.30f+paddle*(.34f+side*.16f*Mth.cos(a-.75f)));
                foot.yRot=side*(fore?-.3f:-.21f)+paddle*.19f*Mth.sin(a-.9f);
            }
        }
        body.render(pose,out,light,overlay);
    }
}
