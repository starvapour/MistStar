package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;

final class DuskBarkFireflyParts {
    private static final ModelPart ROOT=DuskBarkFireflyGeometry.bake();
    private static final ModelPart BODY=ROOT.getChild("body");
    private static final ModelPart LEGS=ROOT.getChild("legs");
    private static final ModelPart FEELER=ROOT.getChild("feeler");
    private static final ModelPart GLOW=ROOT.getChild("glow");

    static void draw(PoseStack pose,VertexConsumer out,int light,int overlay,boolean far,float feeler,float glow) {
        float k=DuskBarkFireflyGeometry.SCALE*.5f;
        pose.pushPose();
        pose.scale(k,k,k);
        if (glow>0) {
            GLOW.render(pose,out,light,overlay,(Math.round(255*glow)<<24)|0xfff6e6);
        } else {
            BODY.render(pose,out,light,overlay);
            if (!far) {
                LEGS.render(pose,out,light,overlay);
                for (int s=-1;s<=1;s+=2) {
                    pose.pushPose();
                    pose.translate(s*1.95f/16,-4.92f/16,-7.54f/16);
                    pose.mulPose(Axis.YP.rotation(-s*(1.23f+.24f*feeler)));
                    pose.mulPose(Axis.XP.rotation(-.16f-.24f*feeler));
                    FEELER.render(pose,out,light,overlay);
                    pose.popPose();
                }
            }
        }
        pose.popPose();
    }
}
