package cn.miststar;

import net.minecraft.world.phys.Vec3;

final class DarkeyePose {
    private DarkeyePose(){}
    static final int FRAMES=52,REST=0,RUN=6,AWAKE=18,ROLL=21,RAISE=33,FIRE=41,LOWER=44;
    static final double UNIT=.02135;
    static final float HEIGHT=7.3f;
    static double tailAngle(int frame){
        if(frame<RAISE)return 0;
        return 1.33*(frame>=LOWER?(FRAMES-frame-1)/8.0:frame<FIRE?(frame-RAISE+1)/8.0:1);
    }
    // 喷口中心在尾根后 15.55、下方 1.4 像素，服务端独立换算
    static Vec3 outlet(){
        double angle=tailAngle(FIRE),c=Math.cos(angle),s=Math.sin(angle);
        return new Vec3(0,HEIGHT+15.55*s-1.4*c,5.35+15.55*c+1.4*s).scale(UNIT);
    }
}
