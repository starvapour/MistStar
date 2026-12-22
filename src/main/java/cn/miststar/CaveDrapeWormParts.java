package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

final class CaveDrapeWormParts {
    private CaveDrapeWormParts() {}
    private static final ModelPart ROOT=CaveDrapeWormGeometry.bake();
    private static final ModelPart[] STRIP=new ModelPart[8];
    static {
        for(int i=0;i<STRIP.length;i++) STRIP[i]=(i==0?ROOT:STRIP[i-1]).getChild("seg"+i);
    }

    static void render(PoseStack stack,VertexConsumer out,int light,int overlay,float age,float sway) {
        // 贴壁端不动，先由短节引出壁面，再让水流沿滤带传到游离端
        float phase=(age%104)*Mth.TWO_PI/104;
        for(int i=1;i<STRIP.length;i++) {
            ModelPart part=STRIP[i];
            float wave=phase-.61f*i;
            float flex=i==1?0:sway*(.55f+.07f*i);
            part.xRot=(i==1?-.18f:i==2?.14f:0)+.033f*flex*Mth.cos(wave);
            part.zRot=(i==1?.004f:0)+.133f*flex*Mth.sin(wave);
            part.yRot=.021f+.129f*flex*Mth.sin(wave+1.23f);
        }
        stack.pushPose();
        stack.scale(.42f,.42f,.42f);
        ROOT.render(stack,out,light,overlay);
        stack.popPose();
    }
}
