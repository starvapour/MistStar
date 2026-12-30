package cn.miststar;

import java.util.Arrays;
import org.joml.Matrix4fc;

// 脚点相对坐标。每个部位只保存中心和三个带半长的单位轴，射线在各自局部空间裁剪
final class BodyBoxes {
    private static final int STEP=15;
    private float[] data=new float[STEP*32];
    private int used;

    void clear() { used=0; }

    private void center(double x,double y,double z) {
        if (used+STEP>data.length) data=Arrays.copyOf(data,data.length*2);
        data[used++]=(float)x;
        data[used++]=(float)y;
        data[used++]=(float)z;
    }

    private void axis(double x,double y,double z,double half) {
        double len=Math.sqrt(x*x+y*y+z*z);
        double s=len==0?0:1/len;
        data[used++]=(float)(x*s);
        data[used++]=(float)(y*s);
        data[used++]=(float)(z*s);
        data[used++]=(float)(len*Math.abs(half));
    }

    void box(double x,double y,double z,double X,double Y,double Z) {
        center((x+X)*.5,(y+Y)*.5,(z+Z)*.5);
        axis(1,0,0,(X-x)*.5);
        axis(0,1,0,(Y-y)*.5);
        axis(0,0,1,(Z-z)*.5);
    }

    void box(Matrix4fc p,double x,double y,double z,double X,double Y,double Z) {
        double a=(X+x)*.5,b=(Y+y)*.5,c=(Z+z)*.5;
        center(p.m00()*a+p.m10()*b+p.m20()*c+p.m30(),
                p.m01()*a+p.m11()*b+p.m21()*c+p.m31(),
                p.m02()*a+p.m12()*b+p.m22()*c+p.m32());
        axis(p.m00(),p.m01(),p.m02(),(X-x)*.5);
        axis(p.m10(),p.m11(),p.m12(),(Y-y)*.5);
        axis(p.m20(),p.m21(),p.m22(),(Z-z)*.5);
    }

    void span(double x,double y,double z,double X,double Y,double Z,double halfWidth,double halfHeight) {
        double a=X-x,b=Y-y,c=Z-z;
        double flat=a*a+c*c;
        if (flat==0 && b==0) return;
        center((x+X)*.5,(y+Y)*.5,(z+Z)*.5);
        if (flat==0) {
            axis(1,0,0,halfWidth);
            axis(0,0,1,halfHeight);
        } else {
            double length=Math.sqrt(flat);
            axis(c/length,0,-a/length,halfWidth);
            double k=length*Math.sqrt(flat+b*b);
            axis(-a*b/k,flat/k,-c*b/k,halfHeight);
        }
        axis(a,b,c,.5);
    }

    double clip(double x,double y,double z,double dx,double dy,double dz,double padding) {
        double best=Double.POSITIVE_INFINITY;
        part: for (int i=0;i<used;i+=STEP) {
            double ox=x-data[i],oy=y-data[i+1],oz=z-data[i+2];
            double near=0,far=Math.min(1,best);
            for (int j=i+3;j<i+STEP;j+=4) {
                double a=data[j],b=data[j+1],c=data[j+2],r=data[j+3]+padding;
                double start=ox*a+oy*b+oz*c,delta=dx*a+dy*b+dz*c;
                if (Math.abs(delta)<1.e-10) {
                    if (Math.abs(start)>r) continue part;
                } else {
                    double first=((delta>0?-r:r)-start)/delta;
                    double last=((delta>0?r:-r)-start)/delta;
                    near=Math.max(near,first);
                    far=Math.min(far,last);
                    if (near>far) continue part;
                }
            }
            if (near==0) return 0;
            best=near;
        }
        return best;
    }

    boolean inReach(double x,double y,double z,double range) {
        double limit=range*range;
        part: for (int i=0;i<used;i+=STEP) {
            double ox=x-data[i],oy=y-data[i+1],oz=z-data[i+2],sq=0;
            for (int j=i+3;j<i+STEP;j+=4) {
                double gap=Math.abs(ox*data[j]+oy*data[j+1]+oz*data[j+2])-data[j+3];
                if (gap>0 && (sq+=gap*gap)>=limit) continue part;
            }
            return true;
        }
        return false;
    }
}
