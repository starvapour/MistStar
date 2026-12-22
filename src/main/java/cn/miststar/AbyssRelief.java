package cn.miststar;

// 只返回目标首水高度与混合权重，由主地形限制在极深海外海
final class AbyssRelief {
    record Sample(double weight,double height) {}
    private static final Sample NONE=new Sample(0,29);

    private AbyssRelief() {}

    static Sample at(double x,double z,double noise,double detail) {
        double u=x+9100,v=z-1800;
        if (Math.abs(u)<1024 && Math.abs(v)<512) {
            // 第92章，弯折的深槽夹在两道陡岸之间，坡脚向底部收窄
            double distance=Math.abs(v-.17*u-64*Math.sin(u/177)-31*noise-6*detail);
            double bank=distance/(1+.15*noise+.05*detail);
            double weight=(1-ease(620,1024,Math.abs(u)))*(1-ease(150,212,bank));
            if (weight>0) {
                double floor=9.8+noise+.55*detail;
                double ledge=ease(21,76,bank)*12+ease(85,153,bank)*6;
                return new Sample(weight,floor+ledge);
            }
        }
        u=x-3400;
        v=z-6800;
        if (Math.abs(u)>=85 || Math.abs(v)>=72) return NONE;
        // 第207章，缓起伏原面，南缘在热泉候选带之前收口
        double radius=Math.hypot(u*.86,v)+3*noise+1.5*detail;
        double weight=1-ease(53,64,radius);
        return weight>0?new Sample(weight,36+.85*noise+.4*detail):NONE;
    }

    private static double ease(double a,double b,double x) {
        if (x<=a) return 0;
        if (x>=b) return 1;
        double t=(x-a)/(b-a);
        return t*t*(3-2*t);
    }
}
