package cn.miststar;

import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.EchoBasinWhaleGeometry.*;

final class EchoBasinWhaleParts {
    static List<PelagicBoxes.Face> visual(double frame,double amount) {
        return mesh(pose(frame,amount));
    }

    static void draw(PoseStack stack,VertexConsumer out,List<PelagicBoxes.Face> mesh,int light,int overlay) {
        PelagicDraw.faces(stack.last(),out,mesh,VISUAL_SCALE/16,light,overlay,false);
    }
}
