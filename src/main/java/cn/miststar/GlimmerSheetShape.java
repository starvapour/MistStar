package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

final class GlimmerSheetShape {
    record V(double x,double y,double z) {
        V add(V p) { return new V(x+p.x,y+p.y,z+p.z); }
        V sub(V p) { return new V(x-p.x,y-p.y,z-p.z); }
        V mul(double k) { return new V(k*x,k*y,k*z); }
        V lerp(V to,double t) { return add(to.sub(this).mul(t)); }
    }
    record Quad(V a,V b,V c,V d,float u,float v,float endU,float endV,int band,int weight) {}
    private final List<Quad> faces=new ArrayList<>();
    private final V[] shell=new V[650];
    private static final double HALF=.84375;
    private final double curl,phase;
    private GlimmerSheetShape(int fold,int frame) {
        curl=fold/10.;
        phase=frame*PI/4;
    }
    static List<Quad> pose(int fold,int frame) {
        var mesh=new GlimmerSheetShape(fold,frame);
        mesh.make();
        return List.copyOf(mesh.faces);
    }
    private void face(V a,V b,V c,V d,double u,double v,double U,double end,int band,int weight) {
        faces.add(new Quad(a,b,c,d,(float)u/256,(float)v/256,(float)U/256,(float)end/256,band,weight));
    }
    private static int i(int x,int y,int side) { return x+y*25+325*side; }
    private V flat(double u,double v,int side) {
        return new V(1.44*(u-.5),HALF+1.44*(.5-v),side==0?-.02:.02);
    }
    private static V arc(double u,double v,int side,double t) {
        double angle=4.24*t*(u-.5),r=1.44/(4.24*t),b=r+(side==0?.02:-.02);
        return new V(b*sin(angle),HALF+1.44*(.5-v),r*(1+cos(2.12*t))/2-b*cos(angle));
    }
    private V point(int x,int y,int side) {
        var u=x/24.;var v=y/12.;
        if (curl==0) return flat(u,v,side);
        // 先沿等长弧卷入，再逐渐还原补件的扭转与不等高边缘
        var q=GlimmerSheetMesh.POINTS[i(x,y,side)];
        var end=new V((q[0]-.5)*1.55,HALF+(.5-q[2])*1.78,(q[1]-.35)*1.55);
        return arc(u,v,side,curl).add(end.sub(arc(u,v,side,1)).mul(curl*curl));
    }
    private void pane(int x,int y,int dx,int dy,int side,int band,int weight) {
        double u=x/32.,v=y/32.,U=(x+dx)/32.,V=(y+dy)/32.;
        if (side==1) { double j=u;u=U;U=j; }
        face(flat(u,v,side),flat(U,v,side),flat(U,V,side),flat(u,V,side),32*u,32*v,32*U,32*V,band,weight);
    }
    private void open(int side) {
        // 只拆开含有晶粒的纹素行，正反面共用相同物理点
        int top=0;
        for (int y=0;y<32;y++) {
            int left=0;
            for (var dot:GlimmerSheetMesh.DOTS) if (dot[1]==y) {
                if (y>top) pane(0,top,32,y-top,side,0,0);
                if (dot[0]>left) pane(left,y,dot[0]-left,1,side,0,0);
                pane(dot[0],y,1,1,side,dot[2],dot[3]);
                left=dot[0]+1;
                top=y+1;
            }
            if (left!=0 && left<32) pane(left,y,32-left,1,side,0,0);
        }
        if (top<32) pane(0,top,32,32-top,side,0,0);
    }
    private void rolled(int side) {
        int k=(int)round(curl*10),u=k%4*64,v=k/4*64;
        for (int y=0;y<12;y++) for (int x=0;x<24;x++) {
            int lo=x+side,hi=x+1-side;
            face(shell[i(lo,y,side)],shell[i(hi,y,side)],shell[i(hi,y+1,side)],shell[i(lo,y+1,side)],
                    u+lo*64./24,v+y*64./12,u+hi*64./24,v+(y+1)*64./12,0,0);
        }
    }
    private void edge(int j,int k) {
        face(shell[j],shell[j+325],shell[k+325],shell[k],0,0,2,1,0,0);
    }
    private void terminal(double[] nerve,int index) {
        double u=nerve[0]*24,v=nerve[1]*12;
        int x=(int)u,y=(int)v,side=(int)nerve[2];
        V p=shell[i(x,y,side)].lerp(shell[i(x+1,y,side)],u-x)
                .lerp(shell[i(x,y+1,side)].lerp(shell[i(x+1,y+1,side)],u-x),v-y);
        double angle=(u/24-.5)*4.24*curl;
        var across=new V(cos(angle),0,sin(angle));
        var vertical=new V(0,1,0);
        var normal=new V(sin(angle),0,-cos(angle)).mul(side==0?1:-1);
        var sway=across.mul(.025*sin(phase+index*1.47)).add(vertical.mul(.018*cos(phase+index*2.66)));
        var tip=p.add(normal.mul(.069+.012*(index%4)-.014*curl)).add(sway);
        // 两个方形截面的根与末端共同随各自的膜面运动
        var f=across.mul(.009);
        var g=vertical.mul(.009*(side==0?1:-1));
        V[] offsets={f.add(g),g.sub(f),f.add(g).mul(-1),f.sub(g)};
        for(int j=0;j<4;j++) {
            var a=offsets[j];var b=offsets[(j+1)%4];
            face(p.add(b),p.add(a),tip.add(a.mul(.72)),tip.add(b.mul(.72)),33,2+index%7,37,9+index%7,0,0);
        }
        face(tip.add(offsets[3]),tip.add(offsets[2]),tip.add(offsets[1]),tip.add(offsets[0]),49,3,55,9,0,0);
    }
    private void make() {
        for(int side=0;side<2;side++) {
            for(int y=0;y<=12;y++) for(int x=0;x<=24;x++) shell[i(x,y,side)]=point(x,y,side);
            if (curl==0) open(side);
            else rolled(side);
        }
        for(int x=0;x<24;x++) {
            edge(i(x,0,0),i(x+1,0,0));
            edge(i(x+1,12,0),i(x,12,0));
        }
        for(int y=0;y<12;y++) {
            edge(i(0,y+1,0),i(0,y,0));
            edge(i(24,y,0),i(24,y+1,0));
        }
        for(int j=0;j<GlimmerSheetMesh.NERVES.length;j++) terminal(GlimmerSheetMesh.NERVES[j],j);
    }
}
