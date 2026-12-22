package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.FourarmCurrentSpinnerGeometry.*;

final class FourarmCurrentSpinnerParts {
    void draw(PoseStack stack,VertexConsumer out,int light,int overlay,float fill) {
        PelagicDraw.faces(stack.last(),out,ARMS,SCALE,light,overlay,false);
        stack.pushPose();
        stack.scale(1,sacScale(fill),1);
        PelagicDraw.faces(stack.last(),out,SAC,SCALE,light,overlay,false);
        stack.popPose();
    }
}
