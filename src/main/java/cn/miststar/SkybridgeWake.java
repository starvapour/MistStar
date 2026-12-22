package cn.miststar;

import static java.lang.Math.*;
import cn.miststar.SkybridgeShape.V;

final class SkybridgeWake {
    interface Path { V at(int ago); }
    interface Faces {
        void face(boolean comb,V a,V b,V c,V d,float u,float v,float U,float endV,int argb);
    }
    private static V add(V a,double x,double y,double z) { return new V(a.x()+x,a.y()+y,a.z()+z); }
    // Six traces share real world positions. The review fixture feeds the same mesh a sample path.
    static void draw(Path path,double age,boolean spiral,boolean slowed,Faces out) {
        if (!slowed) for(int k=0;k<6;k++) {
            V l=null,r=null;
            float u=(1+10*k)/64f;
            for (int t=0;t<=10;t++) {
                V center=path.at(t*2),ahead=path.at(t==0?2:t*2-1);
                if (center==null || ahead==null) break;
                double x=center.z()-ahead.z(),z=ahead.x()-center.x();
                if (t==0){x=-x;z=-z;}
                double distance=hypot(x,z);
                if (distance<.004 || distance>1.2) break;
                x/=distance;z/=distance;
                double width=(k-2.5)*.384;
                V a=add(center,(width-.088)*x,.34+.04*sin(age*.09+k+t*.62),(width-.088)*z);
                V b=add(center,(width+.088)*x,.34+.04*sin(age*.09+k+t*.62),(width+.088)*z);
                if (r!=null) out.face(true,l,r,b,a,u,(t-1)*.1f,u+.125f,t*.1f,0xffffffff);
                l=a;r=b;
            }
        }
        int rings=slowed?1:2;
        for(int k=0;k<rings;k++) {
            double f=(age/96.+.5*k)%1, radius=slowed?1.42:.37+f*5.63;
            int color=((int)(slowed?108:110*sin(f*PI))<<24)|0x94d8e6;
            V l=null,r=null;
            for(int j=0;j<=40;j++){
                double a=j*.05*PI, x=cos(a),z=sin(a);
                double y=.33+.082*sin(4*a-age*.055);
                V p=new V(x*radius,y,z*radius),q=new V(x*(radius+.049),y+.034,z*(radius+.049));
                if(l!=null)out.face(false,l,r,q,p,0,0,1,1,color);
                l=p;r=q;
            }
        }
        if (!spiral) return;
        // 1109 章的旋转雨丝只在双体盘升姿态中示意，没有天气或落雷事件。
        for(int i=0;i<23;i++) {
            double angle=i*2.4+age*.057, x=cos(angle),z=sin(angle);
            double radius=.64+(i%7)*.22,y=.6-((age*.042+i*.63)%1)*1.2;
            V a=new V(x*radius,y,z*radius);
            V b=add(a,-.134*z,-.28,.134*x);
            out.face(false,a,add(a,x*.019,0,z*.019),add(b,x*.019,0,z*.019),b,0,0,1,1,0x92b1c8e7);
        }
    }
}
