package cn.miststar;

import cn.miststar.client.model.npc.NpcMotion;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

final class HengguangHair {
    private static final float[] DEGREES = {4, 7, 10, 13, 16, 12, 18};
    // 两节细丝从第一节分叉，按实际距离取波的延迟
    private static final float[] DELAY = {0, 1, 2, 3, 4, 1.5F, 3.5F};
    private final ModelPart[][] strands = new ModelPart[8][7];

    HengguangHair(NpcMotion motion) {
        for (int i = 0; i < strands.length; i++) {
            for (int j = 0; j < 5; j++) strands[i][j] = motion.bone("live_" + i + "_" + (j + 1));
            for (int j = 0; j < 2; j++) strands[i][5 + j] = motion.bone("filament_" + i + "_" + j);
        }
    }

    void animate(float time, float walk, float speed, float recoil, float swing, boolean physician) {
        // 用累计步程加速行波，启停时保持相位连续
        float wave = time * (Mth.PI / 40F) + walk * .16F;
        float lift = Mth.clamp(speed, 0, 1) * .16F;
        float hit = Mth.sin(recoil * Mth.PI);
        for (int i = 0; i < strands.length; i++) {
            ModelPart root = strands[i][0];
            root.xRot += lift + hit * .12F * Mth.sin(time * 1.1F + i);
            root.zRot += hit * .08F * Mth.cos(time * 1.1F + i);
            root.xRot -= swing * (physician ? .18F + .03F * i : .22F);
            for (int j = 0; j < strands[i].length; j++) {
                ModelPart part = strands[i][j];
                float phase = wave + i * .79F - DELAY[j] * .95F;
                float amplitude = DEGREES[j] * Mth.DEG_TO_RAD;
                part.xRot += amplitude * Mth.sin(phase);
                part.yRot += amplitude * .42F * Mth.cos(phase);
                part.yRot += (hit + swing) * amplitude * .75F * Mth.sin(i * .79F - DELAY[j] * .5F);
            }
        }
    }
}
