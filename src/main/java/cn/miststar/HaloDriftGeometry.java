package cn.miststar;

import java.util.List;

final class HaloDriftGeometry {
    static final int COUNT=60;
    record Box(int u,int v,int x,int y,int z,int w,int h,int d){}
    // 每个发光体由亮核与上下薄片组成，近景可分辨，远处只保留亮核。
    static final List<Box> BOXES=List.of(
        new Box(0,0,-2,-2,-2,4,4,4),
        new Box(16,0,-1,-3,-1,2,1,2),
        new Box(16,4,-1,2,-1,2,1,2));
    static final class Dot {
        float x,y,z,yaw,pitch,scale;
        int hue,light;
    }
    static void sample(Dot p,int i,float age,float burst,float ring){
        double phi=2.3999632297*i,t=age*.037,u=(i+.5)*2/COUNT-1,f=Math.sqrt(1-u*u);
        double seed=phi+.68*Math.sin(3.7*phi),tidal=.5+.5*Math.sin(t*2.6+seed);
        double shell=.57+.43*((i*29)%17)/16;
        double angle=phi+t+.13*Math.sin(t*1.7+seed);
        double radius=(.133+.024*tidal)*shell;
        double x=f*radius*Math.cos(angle),z=f*radius*Math.sin(angle),y=radius*u+.011*Math.cos(seed+t*2);
        double direction=phi+t*.35+.4*Math.sin(i*3.7+t);
        double loose=(.238+.143*((i*7)%19)/18)*(.96+.04*tidal);
        x+=burst*(loose*f*Math.cos(direction)-x);
        z+=burst*(loose*f*Math.sin(direction)-z);
        y+=burst*((.257+.062*tidal)*u+.019*Math.sin(seed+t)-y);
        // 主环、紧挨其外的伴线与几颗沿弧线落下的光粒。
        double a=phi+age*(i%4==0?.076:.094)+.064*Math.sin(phi+t*2.1);
        double fall=i>=54?(age*.033+i*.373)%1:0;
        double r=(i%4==0?.148:.12)+.008*Math.sin(seed+t*1.4)+.034*fall;
        double h=r*Math.sin(a),wave=.008*Math.cos(3*a+t);
        p.x=(float)(x+ring*(r*Math.cos(a)-x));
        p.y=(float)(y+ring*(.49*h+wave-.248*fall*fall-y));
        p.z=(float)(z+ring*(.872*h-wave-z));
        p.yaw=(float)(seed+t);
        p.pitch=(float)(.44*Math.cos(seed+age*.14));
        p.scale=(float)((.0052+.0037*((i*17)%11)/10)*(.91+.09*tidal)*(1-ring*.65*fall));
        p.hue=i%9<2?2:i%3==0?1:0;
        p.light=(int)(10+Math.round(5*tidal));
    }
}
