package cn.miststar;

import static java.lang.Math.*;

final class CloudShape {
    interface Part {
        void add(double x,double y,double z,double w,double h,double d,int tile,int alpha);
    }

    static void rainBody(double time,Part part) {
        // 云墙由亮顶、阴影底和不齐的侧缘围成，内部留出穿行空隙
        for (int i=-7;i<=7;i++) {
            double x=i*2.32, wave=sin(time*.032+i*.94), ridge=cos(i*1.6+time*.012);
            double depth=11-abs(i)*.95;
            double billow=(1+cos(i*1.41))*(1-abs(i)/9.)+sin(i*4.8)*.42;
            part.add(x+ridge,8+billow+wave*.6,ridge,3.4+billow,1.8+billow,3+billow,0,103);
            for (int j=0;j<3;j++) {
                double puff=sin(i*5.21+j*2.1+time*.023);
                part.add(x+1.4*puff,6.6+billow+j*.63+wave,depth*-.33+puff,2+j*.45,1.7+puff*.48,2.8,0,83);
            }
            part.add(x,6+wave*.51+billow*.5,ridge,4,2.8+ridge,depth,0,98);
            part.add(x+.6,7.4+wave*.68,ridge+.5,3.2,1.8+ridge*.7,depth*.64,0,81);
            part.add(x-.4,1.6+wave*.73+ridge*.55,ridge,4.3,2.1,depth+2,1,87);
            for (int side : new int[]{-1,1}) {
                part.add(x,4+ridge*.35,side*depth*.5,3.5,4.3+wave,2.7+ridge,1,60);
                part.add(x+.9,3+wave,side*(depth*.5+1),2.4,1.7,1.8,0,73);
            }
            part.add(x,4+wave,2*ridge,1.15,1.15,1.15,2,223);
            for (int j=0;j<4;j++) part.add(x+j*.23,4+wave+j*.31,2*ridge+.5,.18,.8,.18,2,159);
        }
    }

    static void rain(double time,double cycle,Part body,Part part) {
        rainBody(time,body);
        // 三股旋流向内收紧，排水期沿云底落下错开的雨线
        if (!SkyLife.raining(cycle)) {
            // 降低相邻帧的角位移，保留随云块移动的亮纹，避免错认成下一块
            for (int i=-1;i<=1;i++) for (int k=0;k<36;k++) {
                double f=(k/36.+1-cycle/88%1)%1;
                double angle=f*12.56+time*.102+i*2.3;
                double radius=.35+f*3.85;
                double crest=.5+.5*cos(k*2.39996);
                double size=(.38+f*.76)*(.86+crest*.31);
                double fade=min(1,min(f*10,(1-f)*12));
                part.add(i*10+cos(angle)*radius,4+sin(angle)*radius,-6-f*3,
                        size,size*.82,size,2,(int)((145+110*crest)*fade));
            }
        } else for (int i=0;i<136;i++) {
            double drop=(cycle*.37+i*1.715)%12;
            part.add(sin(i*3.71)*14,-drop,cos(i*2.1)*4,.045,.48+.47*abs(sin(i)),.045,3,147);
        }
    }

    static void lightningBody(double time,Part part) {
        for (int i=0;i<22;i++) {
            double a=i*2.4+time*.003,r=2.1+i*.32;
            part.add(cos(a)*r,14+sin(i*1.7),sin(a)*r,5,3.7+cos(a),5,0,135);
            part.add(cos(a)*r,12.4+sin(i*.9),sin(a)*r,3,2,3,1,118);
        }
        // 触肢从冠下逐节收尖，末端相位滞后并向外卷曲
        for (int i=0;i<9;i++) {
            double a=i*2.4+time*.005;
            for (int j=0;j<20;j++) {
                double f=j/20., p=time*.045+i-f*4, r=2+i*.5+f*(sin(p)*2+2);
                double x=cos(a)*r+f*sin(p*1.3),z=sin(a)*r+f*cos(p);
                double y=13-f*(12.8-2*cos(i))+f*f*1.6, s=1.82-1.42*f;
                part.add(x,y,z,s,1.02,s,1,98);
                if (sin(p+j*.36)>.06) part.add(x+s*.48,y,z,.17,.88,.19,2,184);
            }
        }
    }

    static void lightning(double time,double cycle,Part body,Part part) {
        lightningBody(time,body);
        if (cycle<43) for (int i=0;i<108;i++) {
            double a=i*PI/54, r=2+cycle*.39+sin(i*11)*.29;
            part.add(cos(a)*r,13+sin(i*19)*.23,sin(a)*r,.4+r*.043,.18,.4+r*.043,2,(int)(245-4*cycle));
        }
    }
}
