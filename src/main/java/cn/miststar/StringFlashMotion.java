package cn.miststar;

import static java.lang.Math.*;

/** Positions are in model pixels. The points represent unresolved light, not enlarged organisms. */
final class StringFlashMotion {
    interface Sink {void add(String name,double x,double y,double z,double scale);}
    static int window(int elapsed){return elapsed==0?0:elapsed<41?1:elapsed<161?2:3;}
    static void frame(int age, int elapsed,Sink sink) {
        int phase=window(elapsed);
        double squeeze=phase==1?1-(elapsed-1)/40.:phase==0?1:.045;
        double escape=phase==3?(elapsed-161)/40.:0;
        if(phase==2)sink.add("line",0,8,0,1);
        for(int k=0;k<48;k++) {
            double turn=k*2.39996;
            double size=.49+((k*7)%13)*.053;
            double radius=sqrt((k+.5)/48.)*2.73;
            double depth=sin(k*7.31)*2.38;
            double t=(k*19%48)/48.;
            double x=-4.46+depth,y=8+cos(turn)*radius,z=sin(turn)*radius;
            if(phase==1) {
                x=x*squeeze+(t-.5)*14.02*(1-squeeze);
                double curl=turn+PI*(1-squeeze);
                y=8+cos(curl)*radius*squeeze;
                z=sin(curl)*radius*squeeze;
            } else if (phase>=2) {
                // Quantized relocation with constant total light; do not flash the screen.
                int step=floorMod((age+k%4)/3*(1+k%2)+k*5,37);
                x=(step/36.-.5)*13.84;
                double arc=turn+age*.037;
                double spread=.16+radius*(.09+escape*.86);
                y=8+cos(arc)*spread;
                z=sin(arc)*spread;
                if(phase==3) {
                    double q=escape*1.22-(k%11)*.023;
                    x+=max(0,q)*5.2;
                    if(q>.85 || x>7.03)continue;
                }
            }
            String group=phase>=2 || phase==1 && k%48<elapsed?"white":k%6==1?"small":"dust";
            sink.add(group,x,y,z,size);
        }
        if(phase==1)sink.add("signal",-6.9+13.8*elapsed/41.,10.94,0,1);
    }
}
