package cn.miststar;

// 世界种子只通过外部连续噪声进入，气候和高程使用相同的弯曲平面
final class Geography {
    // 地标、海陆轮廓和气候分带使用原图坐标。每个世界方块对应三格原图，Y 始终是实际高度。
    static final int SCALE=3;
    private static final int MAP_PERIOD=24576;
    static final int PERIOD=MAP_PERIOD/SCALE;
    private static final double SEA=63, DIAGONAL=Math.sqrt(.5);
    record Sample(double x,double z,double temperature,double humidity,double continentalness,
                  double erosion,double ridges,double weight,double height,double ice,boolean crater) {}

    private Geography() {}

    private static double clip(double x) { return Math.clamp(x,-1,1); }
    private static double mix(double a,double b,double w) { return a+(b-a)*w; }
    // 第四路是地表短波细节，亦用作城市和短谷的局部随机源，保留其真实波长。
    static double fieldPosition(int field,int block) { return field==3?block:(double)block*SCALE; }
    private static double fold(double v) { return v-MAP_PERIOD*Math.floor(v/MAP_PERIOD+.5); }
    static double mapX(double worldX,double warp) { return fold(worldX*SCALE-3800+630*clip(warp)); }
    static double mapZ(double worldZ,double warp) { return fold(worldZ*SCALE+2300+590*clip(warp)); }
    private static double sq(double x) { return x*x; }
    private static double distance(double x,double z) { return Math.sqrt(x*x+z*z); }
    private static double ease(double a,double b,double v) {
        double t=Math.clamp((v-a)/(b-a),0,1);
        return t*t*(3-2*t);
    }

    private static double continent(double x,double z,double rx,double rz) {
        return Math.min(rx,rz)*(1-distance(x/rx,z/rz));
    }

    // 多处地标交会时先合并两层权重，再将归一化高度交给主地形
    private static final class Column {
        double t,h,c,e,r,w,y=SEA,ice;
        boolean crater;
        void shape(double weight,double height) {
            if (weight<=0) return;
            w=w+(1-w)*weight;
            y=mix(y,height,weight/w);
        }
        void lake(LakeBasins.Sample a,boolean cold) {
            double k=a.weight();
            if (k<=0) return;
            shape(k,a.height());
            c=mix(c,.28,k);
            t=mix(t,cold?-.53:.11,k);
            h=mix(h,.24,k);
            r=mix(r,cold?.26:.012+.22*ease(-3,22,a.shore()),k);
            ice=Math.max(ice,a.ice()*k);
        }
        void sea(SeaLandmarks.Sample a,double x,double z,double noise) {
            double k=a.weight();
            if (k<=0) return;
            // 限制海湾对已存在的宏大陆内侧的侵入，极地凹口按圆弧收束
            if (z<-7400) {
                double r=distance((x+2920+58*noise)/1630,(z+8840)/1260);
                k*=1-ease(.72,1,r);
            } else if (z<-1400) {
                double wet=1-ease(-.26,-.074,a.continentalness());
                k*=1-wet*ease(-.19,-.055,c);
            }
            shape(k,a.height());
            c=mix(c,a.continentalness(),k);
            e=mix(e,a.erosion(),k);
            t=mix(t,a.temperature(),k);
            r=mix(r,Math.max(.19,r),k);
        }
        void mountain(MountainLandmarks.Sample a) {
            double k=a.weight()*ease(-.105,.12,c);
            if (k<=0) return;
            shape(k,a.height());
            t=mix(t,a.temperature(),k);
            h=mix(h,a.humidity(),k);
            r=mix(r,a.ridges(),k);
        }

        // 中心盆底为缓弧，口沿外退到灰坡和低岸，最外围与原海床或北元林地渐变
        void volcano(double x,double z,double radius,double n,double f,boolean island) {
            double d=distance(x,z);
            if (d>=radius+155) return;
            double outer=radius+ease(46,140,d)*(20*n+9*f+13*Math.sin((x+z*.43)/49));
            double edge=d-outer;
            double k=1-ease(8,108,edge);
            if (k<=0) return;
            // 山体随海陆版图缩放，中央小池、熔岩湖和口沿保留原来的实际格数。
            double local=d/SCALE,top;
            if (local<=36) top=122+1.6*sq(Math.min(local,20)/20)+19.4*ease(20,36,local);
            else {
                double rim=36*SCALE;
                double fade=ease(rim,outer,d);
                double slope=1-Math.clamp((d-rim)/(outer-rim),0,1);
                double ash=(4*n+1.6*f)*ease(rim,rim+69,d);
                top=143-(island?80:64)*(1-.57*slope*slope-.43*slope)+ash*(island?1-fade:1);
                if (island && edge>0) top=63-28*edge/(72+edge);
            }
            shape(k,top);
            if (island) c=mix(c,-.147-.42*ease(1,116,edge),k);
            else c=mix(c,.34,k);
            double flank=1-ease(outer-19,outer+4,d);
            t=mix(t,island?.185:-.155,k);
            h=mix(h,.14,k);
            r=mix(r,.28,k);
            e=mix(e,.04,k);
            e=mix(e,.987,flank);
            crater=local<=20;
        }

        // 天坑底部略高于水面，外圈先形成起伏沙台再过渡到自然荒漠
        void sink(double x,double z,double radius,double n,double f) {
            if (Math.abs(x)>radius*2.1 || Math.abs(z)>radius*2.1) return;
            double d=distance(x+.18*z,z*.91)*(1+.12*n+.058*f)/radius;
            double k=1-ease(1.07,1.49,d);
            if (k<=0) return;
            double bank=89+6*n+2*f;
            double floor=67+1.2*f+.6*n;
            double ramp=ease(.08,.67,(x-.16*z)/radius)*.22;
            shape(k,mix(floor,bank,ease(.59-ramp,.99,d)));
            t=mix(t,.475,k);
            h=mix(h,-.68,k);
            r=mix(r,.37,k);
        }
    }

    static Sample sample(double worldX,double worldZ,double warpX,double warpZ,double noise,double detail,
                         double climate,double wet,double ridge,double erosion) {
        double x=mapX(worldX,warpX),z=mapZ(worldZ,warpZ);
        double n=clip(noise),f=clip(detail),a=clip(climate),m=clip(wet),b=clip(erosion);
        double dx=x+3600,az=Math.abs(z);
        double coast=127*n+34*f+(124*a-77*m)*ease(600,1750,az);
        double yuan=continent(dx+.1*(az-2900),az-2900,3200,2600)+coast;
        double hong=continent(x-4100+.19*z,z,3300,4100)+coast;
        double nuclear=1500-distance(x-8100+.28*(z-5700),z-5700)+coast;
        double polar=continent(x+740,z+10390,10240,1630)+.57*coast;
        // 第249章，生死峡两端渐宽，中段保持南北两岸分离
        double channel=31*Math.sin(dx/539)+8*n;
        double across=Math.abs(z-channel);
        double edge=across-79-12*n-5*f-.00052*sq(Math.max(0,Math.abs(dx)-835));
        yuan=Math.max(yuan,Math.min(edge,1360-across));
        double land=Math.max(Math.max(yuan,hong),Math.max(nuclear,polar));
        Column out=new Column();
        out.c=land>0?-.11+1.15*land/(land+1050):-.11+.86*land/(760-land);
        // 宽约百格的沿岸带要有足够连续的低侵蚀段，留给陷空山与瀑布。
        double shore=ease(-.29,-.19,out.c)*(1-ease(-.11,-.025,out.c));
        out.e=mix(.71*b+.11*n,Math.clamp(1.12*b+.12*n-.16,-.94,.87),shore);
        out.r=Math.abs(clip(ridge));
        out.t=.49-.36*ease(0,4800,az)-.87*ease(4800,9130,az)+.064*a;
        out.h=.075+.56*m+.095*n;
        double north=1-ease(-380,380,z);
        double tYuan=mix(.087+.13*a+.04*n,-.214+.093*a+.027*n-.31*ease(3210,4550,az),north);
        double yuanBand=ease(-720,-114,yuan);
        out.t=mix(out.t,tYuan,yuanBand);
        out.h-=.146*yuanBand*(1-ease(380,1390,Math.abs(az-2190)));

        // 宏大陆西部荒漠、中南部古地及裂谷与东部热湿林形成连续梯度
        double south=ease(-800,1120,z);
        double forest=ease(2970,4780,x);
        double desert=1-ease(520,1540,distance(x-2600,z-600));
        double macro=ease(-680,-115,hong);
        double humidity=mix(.095-.29*south,.52,forest)+.295*m+.092*n;
        out.t=mix(out.t,.474+.102*a+.05*n,macro);
        out.h=mix(out.h,mix(humidity,-.686+.153*m+.039*f,desert),macro);
        double radiation=ease(-255,-25,nuclear);
        out.t=mix(out.t,.797+.082*a+.048*n,radiation);
        out.h=mix(out.h,-.182+.216*m+.074*n,radiation);
        out.t=mix(out.t,-.772+.074*a+.055*n,ease(-620,-118,polar));
        // 折回线两侧退入同一段深海，避免跨周期切出直岸
        double seam=ease(12060,12288,Math.max(Math.abs(x),az));
        out.c=mix(out.c,-.835+.061*n,seam);
        out.t=mix(out.t,.49-.36*ease(0,4800,az)-.87*ease(4800,9130,az)+.064*a,seam);

        double strait=(1-ease(1260,2170,Math.abs(dx)))*(1-ease(145,322,across));
        if (strait>0) {
            double d=Math.min(edge,yuan);
            double y=SEA+(d<0?36+5*n:17+4*n+1.5*f)*d/(79+Math.abs(d));
            out.shape(strait,y);
            double c=d<0?-.11-.56*ease(0,78,-d):-.11+.37*d/(205+d);
            out.c=mix(out.c,c,strait);
            out.r=mix(out.r,.26,strait);
            out.e=mix(out.e,.14+.18*b,strait);
        }
        out.sea(SeaLandmarks.at(x,z,n,f),x,z,n);
        out.mountain(MountainLandmarks.at(x,z,n,f));
        AbyssRelief.Sample abyss=AbyssRelief.at(x,z,n,f);
        out.shape(abyss.weight()*ease(-.49,-.62,out.c),abyss.height());

        if (x<0) {
            if (z>0) {
                double u=(x+2800-z+1080)*DIAGONAL,v=(x+2800+z-1080)*DIAGONAL;
                // 缘梦河西南入口，同轴接入星华湖的上游
                if (u<0 && u>-2100 && Math.abs(v)<228) {
                    double axis=(1-ease(-810,-512,u))*(46*Math.sin(u/124)+11*n);
                    double bank=Math.abs(v-axis)-16;
                    double k=ease(-2100,-1750,u)*(1-ease(61,151,bank))*(1-ease(-405,-305,u));
                    out.r=mix(out.r,.01+.215*ease(-4,31,bank),k);
                    out.c=mix(out.c,.36,k);
                    out.shape(k,SEA+10*Math.tanh(bank/33));
                }
                out.lake(LakeBasins.star(x+2800,z-1080,n),false);
                // 先把东北出口接入生死峡的水面，再向两侧退出，避免混合高度把窄口重新封住
                if (u>844 && u<1440 && Math.abs(v)<148) {
                    double axis=15*Math.sin(u/93)+7*Math.sin(u/47)+2*n;
                    double k=ease(844,984,u)*(1-ease(1240,1440,u))*(1-ease(31,96,Math.abs(v-axis)))*ease(0,36,z);
                    double offshore=ease(916,1280,u);
                    out.shape(k,50+1.5*f-11*offshore);
                    out.c=mix(out.c,-.245-.28*offshore,k);
                    out.e=mix(out.e,.08,k);
                }
                out.lake(LakeBasins.coast(x+4830,z-935,n),false);
                out.volcano(x+1600,z-5330,264,n,f,true);
            } else {
                out.lake(LakeBasins.curtain(x+3020,z+4810,n),true);
                out.volcano(x+5350,z+3560,217,n,f,false);
                out.volcano(x+2600,z+6640,222,n,f,true);
            }
        } else if (x>1800 && x<3450 && z>40 && z<1280) {
            out.sink(x-2600,z-600,108,n,f);
            out.sink(x-2260,z-827,73,n,f);
            out.sink(x-2860,z-338,62,n,f);
            out.sink(x-3025,z-836,89,n,f);
        }
        return new Sample(x,z,out.t,out.h,out.c,out.e,Math.copySign(out.r,ridge),out.w,out.y,out.ice,out.crater);
    }
}
