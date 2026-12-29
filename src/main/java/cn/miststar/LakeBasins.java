package cn.miststar;

// 输入为种子扭曲后的局部格距和连续低频噪声，东为正 X，南为正 Z
final class LakeBasins {
    private static final double WATER=63,DIAGONAL=Math.sqrt(.5);
    private static final Sample OUTSIDE=new Sample(WATER,0,8192,0);

    // 岸距为近岸有符号估计，负值在湖内，权重为零时沿用外部地形
    record Sample(double height,double weight,double shore,double ice) {
        double blend(double base) {
            return base+(height-base)*weight;
        }
    }

    // 缘梦河沿西南至东北穿过星华湖，西南接点为相对湖心(-288,288)
    static Sample star(double dx,double dz,double noise) {
        double u=(dx-dz)*DIAGONAL,v=(dx+dz)*DIAGONAL;
        if (u<=-528 || u>=1188 || Math.abs(v)>=400) return OUTSIDE;
        double bend=19*Math.sin(u/78)-9*Math.cos(u/41);
        double lake=radius(.56*u,v+bend)-152-8*noise-8*Math.cos(v/65)-6*Math.sin(u/53);
        double turn=smooth(-400,-275,u);
        double axis=turn*(15*Math.sin(u/93)+7*Math.sin(u/47)+2*noise);
        double width=16+turn*2*noise+54*smooth(655,1060,u);
        double river=Math.abs(v-axis)-width;
        double shore=minimum(lake,river,14);
        double weight=bank(shore)*smooth(-744*DIAGONAL,-576*DIAGONAL,u)*(1-smooth(946,1188,u));
        // 入峡后先撤岸再撤河床，避免在海面上留下两条平行堤坝
        weight*=1-smooth(658,920,u)*smooth(-14,8,shore);
        if (weight<=0) return OUTSIDE;
        double height=basin(shore,17+2*noise,noise);
        double channel=8*smooth(0,width,-shore)*smooth(-98,-8,lake);
        if (shore<0) height=Math.min(height,WATER-channel);
        return new Sample(height,weight,shore,0);
    }

    // 南元北岸林中浅湖有独立环岸，外侧才允许向原海岸和河道过渡
    static Sample coast(double dx,double dz,double noise) {
        if (Math.abs(dx)>=430 || Math.abs(dz)>=320) return OUTSIDE;
        double bend=10*Math.sin(dx/45)+4*Math.cos(dx/24);
        double shore=radius(.72*dx,dz+bend)-76-5*noise-6*Math.sin(dz/32)-3*Math.cos(dx/22);
        double weight=bank(shore);
        if (weight<=0) return OUTSIDE;
        return new Sample(basin(shore,7+noise,noise),weight,shore,0);
    }

    // 第307、308、530章的北侧断层，宽冰瀑由上游凹槽越过崖口落入湖中，东西两侧逐渐退为缓坡
    static Sample curtain(double dx,double dz,double noise) {
        double x=Math.abs(dx);
        if (x>=528 || Math.abs(dz)>=360) return OUTSIDE;
        double lake=radius(.68*dx,dz-6)-158-7*noise-5*Math.sin(dx/54);
        double north=-96+6*Math.sin(dx/41)+2*noise-dz;
        double shore=-minimum(-lake,-north,10);
        double weight=bank(shore);
        if (weight<=0) return OUTSIDE;
        double height=basin(shore,14+2*noise,noise);
        double channel=1-smooth(77,106,x);
        double cliff=smooth(0,9,north/Geography.SCALE)*(1-smooth(58,190,north))*(1-smooth(105,247,x));
        double top=103+2*noise+1.5*Math.sin(dx/76)+.018*north-4*channel;
        height+=(top-height)*cliff;
        // 岸距从崖脚向北递增，近岸九个实际方块是落差带，外侧接原图上的上游槽。
        double upper=north-9*Geography.SCALE;
        double ice=channel*smooth(-4,-1,north/Geography.SCALE)*(1-smooth(28,46,upper));
        return new Sample(height,weight,shore,ice);
    }

    private static double radius(double x,double z) {
        return Math.sqrt(x*x+z*z);
    }

    private static double minimum(double a,double b,double width) {
        double t=Math.max(0,width-Math.abs(a-b));
        return Math.min(a,b)-.25*t*t/width;
    }

    private static double smooth(double a,double b,double value) {
        double t=Math.max(0,Math.min(1,(value-a)/(b-a)));
        return t*t*(3-2*t);
    }

    private static double bank(double shore) {
        return 1-smooth(56,176,shore);
    }

    // 岸线两侧斜率同为每五格升降一格，湖心和环岸外侧过渡为平底与低丘
    private static double basin(double shore,double depth,double noise) {
        double scale=shore<0 ? -depth : 10+1.5*noise;
        double t=Math.min(1,shore/(5*scale));
        return WATER+scale*t*(1+t-t*t);
    }
}
