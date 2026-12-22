package cn.miststar;

import static java.lang.Math.*;

/** Runtime shell in model pixels. Vertices shared by touching faces always receive the same transform. */
final class EraserMotion {
    static final int CYCLE=48;
    static final double[] ARM={28,65,123,205,248,306};
    private static double smooth(double d,double a,double b) {
        double q=max(0,min(1,(d-a)/(b-a)));
        return q*q*(3-2*q);
    }
    static int limb(double x,double z) {
        double angle=toDegrees(atan2(x,z));
        int best=0;
        for(int j=1;j<6;j++)
            if(abs(IEEEremainder(angle-ARM[j],360))<abs(IEEEremainder(angle-ARM[best],360)))best=j;
        return best;
    }
    static float[][] pose(float[][] vertices,int phase,int state) {
        float[][] result=new float[vertices.length][3];
        double beat=2*PI*phase/CYCLE;
        for(int i=0;i<vertices.length;i++) {
            var v=vertices[i];
            double x=v[0],y=v[1]-1.25,z=v[2];
            if(v[3]!=0) {
                // An inset bridge closes the thin gap. The signal is steady even at closest approach.
                if(state==2) x+=v[3]*(.52+.07*sin(3*beat));
            } else if(y<11.25 && x*x+z*z>10.24) {
                double r=hypot(x,z);
                int index=limb(x,z);
                double phaseShift=beat+index*PI/3;
                double root=smooth(r,3.2,5.8),elbow=smooth(r,5.8,8.9),wrist=smooth(r,8.9,12.4);
                double a=sin(phaseShift),b=sin(phaseShift-1.04),c=sin(phaseShift-2.09);
                double effort=state==0?1:state==2?.19:.37;
                double turn=effort*(.039*a*root+.039*b*elbow+.043*c*wrist);
                double pull=1-effort*(.012*(1+a)*root+.015*(1+b)*elbow+.019*(1+c)*wrist);
                double X=pull*(x*cos(turn)+z*sin(turn));
                z=pull*(z*cos(turn)-x*sin(turn));
                x=X;
                y+=effort*(.36*(1+a)*root+.52*(1+b)*elbow+.63*(1+c)*wrist);
            }
            result[i][0]=(float)(x/16);
            result[i][1]=(float)(y/16);
            result[i][2]=(float)(z/16);
        }
        return result;
    }
}
