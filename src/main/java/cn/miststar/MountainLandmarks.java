package cn.miststar;

// X 向东，Z 向南，调用方已按世界种子扭曲坐标，两个噪声的波长约为 200 和 50 格
final class MountainLandmarks {
    record Sample(double weight,double height,double temperature,double humidity,double ridges) {}
    private static final Sample NONE=new Sample(0,63,0,0,0);

    private MountainLandmarks() {}

    static Sample at(double x,double z,double noise,double detail) {
        if (x>3700 && x<5500 && z>-1160 && z<260) return birds(x-4600,z+450,noise,detail);
        if (x<-5050 || x>-2350 || z<-5350 || z>-2720) return NONE;
        if (z<-4530) return snow(x,z,noise,detail);
        return mountains(x,z,noise,detail);
    }

    private static double square(double x) { return x*x; }

    private static double ease(double lo,double hi,double value) {
        if (value<=lo) return 0;
        if (value>=hi) return 1;
        double t=(value-lo)/(hi-lo);
        return t*t*(3-2*t);
    }

    private static double north(double x,double z) {
        double edge=square((x+3600)/3200)+square((z+2900)/2600);
        double coast=1-ease(.88*.88,.93*.93,edge);
        // 留出瀑帘湖的完整计算窗口与退坡余量
        double clear=Math.max(ease(528,624,Math.abs(x+3020)),ease(360,456,Math.abs(z+4810)));
        return coast*clear;
    }

    // 第661、669、671章，百鸟山以一座缓峰为中心，低洼林沼与古龙渊相接
    private static Sample birds(double x,double z,double n,double d) {
        double r=square((x+33*n)/780)+square((z+41*n)/610);
        double weight=1-ease(.34,1,r);
        if (weight<=0) return NONE;
        double crests=.32*Math.sin((x+.57*z+40*n)/77)+.24*Math.cos((z-.41*x)/91)
                +.15*Math.sin((z+.22*x-16*d)/43)+.17*n+.11*d;
        double dry=ease(-.48,.44,crests);
        double hill=1-ease(0,1,Math.sqrt(square(x/203)+square((z-.22*x)/147)));
        double h=60.35+8.9*dry+5.6*ease(.09,.66,crests)+hill*(22+3*n);
        return new Sample(weight,h,.46+.07*n+.02*d,.71-.09*dry+.042*d,.27+.055*n+.04*d);
    }

    // 第530、533章，湖西北的雪原仅在北缘骤然升为冰雪天嶂，齿印留在山脊而非平原中心
    private static Sample snow(double x,double z,double n,double d) {
        double u=x+4180,v=z+4940;
        double r=square((u+26*n)/760)+square((v+16*n)/350);
        double weight=(1-ease(.39,1,r))*north(x,z);
        if (weight<=0) return NONE;
        double lip=-125+17*Math.sin(u/89)+8*n+3*d-v;
        double wall=ease(0,25,lip)*(1-.23*ease(56,128,lip));
        double gap=1-ease(15,65,Math.abs(u+126+10*n));
        double plain=76+2.6*n+.83*d+1.35*Math.sin((v+.27*u)/119);
        double teeth=65+11*Math.sin(u/42)+10*n+4*d;
        return new Sample(weight,plain+teeth*wall*(1-.88*gap),-.54-.039*wall+.016*n,
                .21+.13*n+.046*d,.28+.045*d+.14*wall);
    }

    // 第540章，魂啸山在北元内陆，越过两道支脊和主脊可抵达雪原南缘
    private static double across(double u,double v,double n) {
        return v+29*Math.sin(u/151)+20*n;
    }

    private static double extent(double u,double v) {
        return 1-ease(.32,1,square(u/825)+square(v/455));
    }

    private static Sample mountains(double x,double z,double n,double d) {
        double dx=x+3380,dz=z+3730;
        double u=.8*dx+.6*dz,v=across(u,-.6*dx+.8*dz,n);
        double weight=extent(u,v)*north(x,z);
        if (weight<=0) return NONE;
        double main=1-ease(0,146,Math.abs(v+35*Math.sin(u/66)+13*d));
        double spurs=1-ease(0,117,Math.abs(Math.abs(v+16*d)-176-28*Math.cos(u/109)));
        double peak=.5+.5*Math.cos((u+.47*v+21*n)/47);
        double h=97+9*n+5*d+(49+22*peak)*main+(23+16*peak)*spurs;
        return new Sample(weight,h,-.158-.076*main+.041*n,.205+.08*d+.071*n,.35+.21*main+.074*d);
    }

    // 同一列只计算一次洞轴和天坑，逐 Y 以 min(原密度, limit(y)) 合并，正值为岩体
    record Karst(double roof,double center,double branch,double longDistance,double crossDistance,double shaft,double room) {
        double limit(double y) {
            if (this==SOLID || y<=68 || y>roof+18) return Double.POSITIVE_INFINITY;
            double along=longDistance+square((y-center)/(5.4+room*2.7));
            double across=crossDistance+square((y-branch)/(4.8+room*1.7));
            double cave=Math.max(Math.min(along,across),(y-roof)*.125);
            return Math.max((71-y)*.125,Math.min(cave,shaft));
        }
    }
    private static final Karst SOLID=new Karst(0,0,0,0,0,0,0);

    static Karst karst(double x,double z,double noise,double detail,double surface) {
        if (surface<=93 || x<-4300 || x>-2460 || z<-4530 || z>-2920) return SOLID;
        double dx=x+3380,dz=z+3730;
        double u=.8*dx+.6*dz,v=across(u,-.6*dx+.8*dz,noise);
        double strength=extent(u,v)*north(x,z);
        if (strength<=.46) return SOLID;
        double interior=ease(.46,.85,strength)*ease(93,108,surface);
        // 山脊定位使用原图，洞道与天坑在山内按实际格距展开。
        u/=Geography.SCALE;
        v/=Geography.SCALE;
        // 两组裂隙分别受主脊走向和局部节理牵引，宽处成厅，窄处或错层处保留岩柱
        double a=(v+47*Math.sin(u/61-v/109)+17*Math.sin(u/32+v/53)+26*noise+17*detail)/39;
        double b=(u+56*Math.cos(v/68+u/107)+14*Math.sin(v/27-u/49)-36*noise+19*detail)/59;
        double room=ease(.08,.88,.52*Math.sin(u/37+v/61)+.44*detail+.38*noise);
        double longDistance=square(39*Math.sin(a)/(10.5+2*detail+10*room));
        double crossDistance=square(59*Math.sin(b)/(7.8-1.9*noise+6*room));
        double cut=1.5*interior-.5;
        if (longDistance>=cut && crossDistance>=cut) return SOLID;
        // 仅部分交会点向上贯通，其余洞道保留至少九格岩顶
        double shaft=square(78*Math.sin(.5*a)/9)+square(118*Math.sin(.5*b)/8)+1.2-2.2*interior;
        return new Karst(surface-9,80+3.2*Math.sin(u/91-v/63)+1.7*noise,83+3.5*Math.sin(v/77)+1.8*detail,
                longDistance-cut,crossDistance-cut,shaft,room);
    }
}
