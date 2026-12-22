package cn.miststar;

import static java.lang.Math.*;

final class StasisDecomposerShape {
    private static final double LINK=.34;
    private record Leg(double cz,double ankle,double back,double knee,double bend) {}
    private final Leg left,right;
    private final double hip,breathe;
    private Leg leg(double side,double phase,double stride,double fold) {
        double cz=side*.052;
        double ankle=.115+max(0,sin(phase))*.085*stride;
        double back=cz+.118*cos(phase)*stride+.065*fold;
        // Analytic two-link knee, keeping the supporting boot level
        double y=hip-ankle,z=cz-back;
        double d=hypot(y,z);
        double arc=sqrt(max(0,LINK*LINK-.25*d*d))/d;
        return new Leg(cz,ankle,back,(ankle+hip)*.5+z*arc,(back+cz)*.5-y*arc);
    }
    StasisDecomposerShape(double phase,double stride,double fold,double ticks) {
        stride*=1-fold;
        hip=.770-.390*fold-(.018+.012*cos(phase)*cos(phase))*stride;
        breathe=sin(.11*ticks)*.002;
        left=leg(1,phase,stride,fold);
        right=leg(-1,phase+PI,stride,fold);
    }
    void vertex(int group,float x,float y,float z,float[] target,int index) {
        double X,Y,Z;
        if (group==0) {
            X=(x-5.5)*(.4/11);
            Z=(z-5)*.04;
            Y=hip+.068+y*(.033+breathe);
        } else {
            X=(x-9.25)*.031;
            Z=(z-8.5)*.022;
            if (group==1) Y=hip+(y-12)*.026;
            else {
                var l=group<5?left:right;
                int seg=(group-2)%3;
                double offset=(Z-l.cz)*.80;
                if (seg==0) {
                    Y=l.ankle+(y-3)*(.115/3);
                    Z=l.back+offset;
                } else {
                    double oy=seg==1?l.ankle:l.knee,oz=seg==1?l.back:l.bend;
                    double dy=(seg==1?l.knee:hip)-oy,dz=(seg==1?l.bend:l.cz)-oz;
                    double u=seg==1?(y-3)*.25:(y-7)*.2;
                    Y=oy+dy*u-dz*offset/LINK;
                    Z=oz+dz*u+dy*offset/LINK;
                }
            }
        }
        target[index]=(float)X;
        target[index+1]=(float)Y;
        target[index+2]=(float)Z;
    }
}
