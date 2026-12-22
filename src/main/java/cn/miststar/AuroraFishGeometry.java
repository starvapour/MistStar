package cn.miststar;

import net.minecraft.util.Mth;

final class AuroraFishGeometry {
    static final float SCALE=.86f;
    static final int CYCLE=72;
    static final int BANDS=8;
    private AuroraFishGeometry() {}

    // 亮带从鳃后依次向尾柄闪过，中间留出透明静息期
    static float pulse(float age,int segment) {
        float t=(age-segment*1.35f+CYCLE)%CYCLE;
        return Mth.clamp(Math.min((t-14)/5,(31-t)/8),0,1);
    }

    static float tailAngle(float age,float speed) {
        return (.24f+.38f*speed)*Mth.sin(age*.54f-.8f);
    }
}
