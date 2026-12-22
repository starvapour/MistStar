package cn.miststar;

import java.util.ArrayList;
import java.util.List;

final class CliffBubbleGeometry {
    private CliffBubbleGeometry() {}

    static final float SCALE=16*.133f/14;
    private static final int[] X={-7,-6,-5,-4,-3,3,4,5,6,7},Y={-5,-4,-3,-2,-1,1,2,3,4,5};
    record Vertex(float x,float y,float z,float u,float v) {}
    record Quad(Vertex a,Vertex b,Vertex c,Vertex d) {}

    // 吸附面位于 z=0，阶梯形外缘承力，中央囊面可被压至唇缘以内
    private static int level(int i,int j) {
        if(i<0 || j<0 || i>=X.length-1 || j>=Y.length-1)return 0;
        int x=Math.max(-X[i],X[i+1]),y=Math.max(-Y[j],Y[j+1]);
        if(x+y>8)return 0;
        if(x<=4 && y<=3)return 3;
        if(x<=6 && y<=4 && x+y<=7)return 2;
        return 1;
    }

    private static Vertex point(int x,int y,float depth) {
        return new Vertex(x,y,-depth,(x+(depth==0?24:8))/32f,(y+6)/32f);
    }
    private static Vertex edge(int x,int y,int depth,boolean alongX) {
        return new Vertex(x,y,-depth,(alongX?x+8:y+24)/32f,(14+depth)/32f);
    }
    private static void wall(List<Quad> out,int x,int y,int xx,int yy,int top,int base) {
        if(base>=top)return;
        boolean alongX=x!=xx;
        out.add(new Quad(edge(x,y,base,alongX),edge(x,y,top,alongX),
                edge(xx,yy,top,alongX),edge(xx,yy,base,alongX)));
    }

    static List<Quad> mesh(float press) {
        var out=new ArrayList<Quad>();
        for(int i=0;i<X.length-1;i++)for(int j=0;j<Y.length-1;j++) {
            int h=level(i,j);
            if(h==0)continue;
            int l=X[i],r=X[i+1],t=Y[j],b=Y[j+1];
            out.add(new Quad(point(l,t,0),point(r,t,0),point(r,b,0),point(l,b,0)));
            if(h<3)out.add(new Quad(point(l,t,h),point(l,b,h),point(r,b,h),point(r,t,h)));
            wall(out,l,b,l,t,h,level(i-1,j));
            wall(out,r,t,r,b,h,level(i+1,j));
            wall(out,l,t,r,t,h,level(i,j-1));
            wall(out,r,b,l,b,h,level(i,j+1));
        }
        float p=Math.clamp(press,0f,1f);
        float depth=3.9f-2.8f*p*p*(3-2*p);
        var a=point(-4,-3,3);
        var b=point(-4,3,3);
        var c=point(4,3,3);
        var d=point(4,-3,3);
        var e=point(-2,-2,depth);
        var f=point(-2,1,depth);
        var g=point(3,1,depth);
        var h=point(3,-2,depth);
        out.add(new Quad(a,b,f,e));
        out.add(new Quad(b,c,g,f));
        out.add(new Quad(c,d,h,g));
        out.add(new Quad(d,a,e,h));
        out.add(new Quad(e,f,g,h));
        return List.copyOf(out);
    }
}
