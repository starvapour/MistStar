package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

final class PlanPreview {
    // 用包围盒体对角线固定取景，绕任意轴旋转均不改变每格的显示比例
    static void rotate(PoseStack pose,int x,int width,int height,int depth,float zoom,float pitch,float yaw) {
        float scale=(float)(112 * zoom / Math.hypot(Math.hypot(width,depth),height));
        pose.pushPose();
        pose.translate(x,115,180);
        pose.scale(scale,-scale,scale);
        pose.mulPose(Axis.XP.rotationDegrees(pitch));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
    }
}
