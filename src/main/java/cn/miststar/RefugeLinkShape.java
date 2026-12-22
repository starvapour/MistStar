package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** The far side of a short-lived rift. Only the opening occupies this world. +Z toward viewer, 16 units per block. */
final class RefugeLinkShape {
    public record V(double x,double y,double z) {
        V sub(V v){return new V(x-v.x,y-v.y,z-v.z);}
        V cross(V v){return new V(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        V unit(){double d=Math.sqrt(x*x+y*y+z*z); return new V(x/d,y/d,z/d);}
    }
    public record Face(V a,V b,V c,V d,int argb,int span) {
        public V normal(){return b.sub(a).cross(d.sub(a)).unit();}
    }
    private final int mode,frame;
    private final double t,wave,q;
    private int group;
    private RefugeLinkShape(int frame,int mode,int weight){
        this.mode=mode;
        this.frame=frame;
        t=(frame+.5)/40;
        wave=Math.sin(2*Math.PI*t);
        q=weight/8.;
    }
    static List<Face> pose(int frame,int mode,int weight){
        var shape=new RefugeLinkShape(frame,mode,weight);
        shape.body();
        if (mode>=0) shape.sky();
        return shape.parts;
    }
    // The crown folds follow the skull. Arms move independently of both the sky and foreground cut.
    private V joint(V v) {
        double x=v.x,y=v.y,z=v.z,side=Math.signum(group);
        if (group==8) return v;
        double look=mode==1?q:0,charm=mode==2?q:0,cold=mode==3?q:0,bye=mode==4?q:0;
        if(Math.abs(group)==1) {
            double spread=side*(look*(side>0?2.17:.10)+charm*.09+cold*.04+bye*(side<0?1.98+wave*.24:.1));
            double bend=charm*1.36+cold*.41+look*.17+bye*.18;
            double dy=y-11.55,dx=x-side*3.05;
            x=side*3.05+Math.cos(spread)*dx-Math.sin(spread)*dy;
            dy=Math.sin(spread)*dx+Math.cos(spread)*dy;
            y=11.55+Math.cos(bend)*dy+Math.sin(bend)*z;
            z=-Math.sin(bend)*dy+Math.cos(bend)*z;
            if(charm>0) x-=side*Math.max(0,z-.5)*charm*.43;
        }
        if(group>=2) {
            if(group==3) {
                double h=Math.clamp((y-17.9)/6.5,0,1);
                double fold=h*(cold*.30+.016*wave-charm*.045);
                x*=1-fold*.88;
                z*=1-fold*.80;
                y-=fold*3.9;
            }
            double tilt=look*.265-charm*.14-cold*.15+bye*.045+wave*.018;
            double dy=y-15.1;
            y=15.1+Math.cos(tilt)*dy+Math.sin(tilt)*z;
            z=-Math.sin(tilt)*dy+Math.cos(tilt)*z;
        }
        return new V(x,y+.62,z);
    }
    private final List<Face> parts=new ArrayList<>();
    private void box(double x,double y,double z,double w,double h,double l,int color) {
        V[] p=new V[8];
        for(int i=0;i<8;i++) p[i]=joint(new V(x+((i&1)==1?w:-w)/2,y+((i&2)==2?h:0),z+((i&4)==4?l:-l)/2));
        int span=w+h+l>7.9 && color!=0x8fc5bd ? 5:1;
        for(int[] f:new int[][]{{4,5,7,6},{1,0,2,3},{5,1,3,7},{0,4,6,2},{6,7,3,2},{0,1,5,4}})
            parts.add(new Face(p[f[0]],p[f[1]],p[f[2]],p[f[3]],0xff000000|color,span));
    }
    private void body() {
        // Soft, lozenge-patterned day clothes. No carapace, helmet, shoe pads or devices.
        int blue=0x436689, deep=0x283d60, mid=0x557c99, hem=0xe9af6d, sand=0xf1d79a;
        int skin=0x8fc5bd, shade=0x60979c, light=0xbfe2cc, dark=0x345468;
        int ink=0x20233b, lower=0x417881;
        for(int s:new int[]{-1,1}){
            double f=s*1.30,k=s*.43;
            box(f,0,k+.38,2.08,1.15,3.36,lower);
            box(f,.28,k+.43,2.17,.75,3.42,skin);
            box(f,1.01,k,1.60,2.15,2.06,shade);
            box(f,1.78,k,1.91,.28,2.44,deep);
            box(f,2.01,k,1.97,.29,2.49,mid);
            box(f,2.22,k,2.20,2.83,2.58,deep);
            box(f,4.16,k*.65,2.37,2.59,2.97,blue);
            box(f,4.74,k*.8+1.41,1.23,.22,.27,mid);
        }
        box(0,5.95,0,5.57,2.43,4.03,deep);
        box(0,6.00,0,5.76,.31,4.16,hem);
        box(0,6.23,0,5.63,1.33,4.12,blue);
        box(0,7.45,0,5.12,3.16,3.93,blue);
        box(0,10.43,.02,5.64,2.02,4.29,mid);
        box(0,12.09,0,4.06,1.30,3.49,shade);
        // Small broken chevrons, the cut of a woven collar, rather than neck jewelry.
        for(int s:new int[]{-1,1}){
            box(s*1.63,11.86,2.105,1.48,.63,.28,deep);
            box(s*.98,11.46,2.17,1.10,.55,.23,sand);
            box(s*.52,11.06,2.185,.80,.54,.27,hem);
            box(s*2.03,7.50,1.89,.35,2.94,.29,mid);
            box(s*2.58,6.51,1.94,.21,.64,.37,hem);
            group=s;
            box(s*3.04,10.30,.05,1.82,1.94,3.24,mid);
            box(s*3.40,9.04,0,1.62,1.70,2.72,blue);
            box(s*3.57,8.50,.12,1.74,.76,2.52,deep);
            box(s*3.60,8.54,.11,1.83,.29,2.58,hem);
            box(s*3.67,6.94,.45,1.20,1.63,1.83,shade);
            box(s*3.57,6.11,1.16,1.33,1.71,1.67,skin);
            box(s*3.04,6.57,1.72,.60,.79,1.13,light);
            for(int j=0;j<3;j++)box(s*(3.14+.44*j),5.68+.13*Math.abs(j-1),1.24,.39,.65,1.38-.10*j,skin);
            group=0;
            box(s*1.35,8.27,-1.97,.53,.35,.19,mid);
            box(s*.69,8.59,-1.93,.85,.32,.35,mid);
        }
        box(0,10.74,2.14,.57,.42,.41,sand);
        box(0,8.89,-2,.59,.37,.31,hem);
        group=2;
        // Broad cheeks and a scooped jaw leave most of the visible facial plane to the eyes.
        box(0,12.68,.50,4.39,1.83,4.75,skin);
        box(0,13.43,.30,6.28,2.79,5.64,skin);
        box(0,14.15,-.10,7.13,3.32,5.80,skin);
        box(0,15.49,-.30,7.61,2.50,5.27,shade);
        box(0,16.62,-.14,7.04,2.25,5.52,skin);
        box(0,16.72,-.36,6.21,1.58,5.75,lower);
        box(0,13.39,2.82,2.74,.43,.34,light);
        box(0,13.89,3.08,1.09,.14,.22,dark);
        for(int s:new int[]{-1,1}){
            double ex=1.88*s, iris=1.75*s;
            box(3.27*s,14.21,1.63,.96,1.56,2.03,shade);
            box(3.08*s,14.27,2.62,.82,.59,.59,light);
            box(2.42*s,13.99,3.068,.81,.20,.23,0xe3ba8a);
            // Stepped eye apertures. Catchlights are scene-lit pigment only.
            box(ex,14.65,2.48,3.42,3.00,1.42,dark);
            box(ex,14.32,2.63,2.76,3.64,1.13,dark);
            box(ex,14.78,2.68,3.23,2.73,1.28,0xd9ecd7);
            box(ex,14.53,2.69,2.41,3.21,1.32,light);
            box(iris,14.67,3.24,2.14,2.95,.44,ink);
            box(iris,15.07,3.31,2.63,2.24,.41,ink);
            box(iris,14.97,3.46,1.91,2.31,.29,0xbc754a);
            box(iris,15.37,3.47,2.25,1.58,.32,0xe5a750);
            box(iris,14.99,3.56,1.27,.43,.31,0xffd879);
            box(iris,15.53,3.65,1.06,1.74,.33,ink);
            box(iris-.36,16.65,3.796,.56,.56,.22,0xfbfcdf);
            box(iris+.67,15.50,3.701,.23,.25,.37,0xf9d78e);
            box(ex,17.75,2.40,2.82,.48,.92,shade);
            box(ex,17.98,2.34,2.33,.30,.84,light);
            box(s*3.37,16.56,-1.39,.88,.34,1.35,skin);
            box(s*3.29,16.03,-1.24,.88,.26,1.04,light);
        }
        group=3;
        // A single continuous oblong crown, rising from the cranium.
        // Its folds waver over the central groove. No exposed internal detail.
        int recess=0x537c86, ridge=0x8fc7ba, rim=0xb3dfc9;
        box(0,17.92,-.33,6.45,2.38,4.99,recess);
        box(0,19.82,-.65,6.22,2.79,4.84,recess);
        box(0,22.19,-.80,5.36,1.70,4.03,recess);
        box(0,23.40,-.95,3.95,.83,3.23,recess);
        double[] span={3.66,3.96,3.88,3.56,3.02,2.26};
        double[] depth={5.21,5.59,5.40,5.04,4.40,3.44};
        double[] valley={.20,-.39,.28,-.17,.36,-.24};
        for(int i=0;i<6;i++){
            double h=18.41+i*.99, back=-.35-i*.13;
            for(int s:new int[]{-1,1}){
                double w=span[i]-s*valley[i], x=valley[i]+s*w*.5;
                double y=h+.105*s*(i%2==0?1:-1),dep=depth[i]+.13*s;
                box(x,y,back,w-.072,.83,dep,ridge);
                box(x-.31*s,y+.19,back+.06,w-.46,.84,dep+.04,ridge);
                box(x+.64*s,y-.15,back-.21,w-.71,.67,dep-.34,skin);
                // Side fold undulates at different depths, picked up on the rear.
                box(s*(span[i]-.19),y+.33,back+.04,.67,.51,dep-.98,light);
                box(x-.12*s,y+.46,back+dep*.48,w-.53,.36,.50,rim);
                box(x+.08*s,y-.14,back+dep*.46,w-.62,.42,.61,shade);
                box(x+.04*s,y+.28,back-dep*.46,w-.19,.43,.72,skin);
                box(x+.46*s,y+.41,back-dep*.52,.70,.33,.47,rim);
            }
        }
        box(-.17,23.89,-.96,3.54,.59,2.34,skin);
        box(-.29,24.20,-.96,2.93,.45,1.65,light);
    }

    // A slice through the far city, shown at dusk. The sky and stone are confined to the opening.
    private void sky() {
        group=8;
        int rim=0xb4e9ec,ink=0x28314e,peach=0xffbb75;
        int[] colors={0x784354,0xcc6454,0xe58355,0xf69e60,0xf6bb7e,0xdb947b,0xc37f88,
                0x9e708d,0x885e91,0x674d85,0x493b75,0x3e3467,0x30295c,0x2d2a52,0x232149};
        for(int i=0;i<15;i++){
            double offset=i==14?.7:i%4==1?.32:0;
            double half=i==0?7:i==1?9:i==14?7.6:i==13?9.45:i==12?10.6:11.35;
            box(offset,i*2+.40,-5.45-i*.002,half*2,2.07,.54,colors[i]);
            for(int s:new int[]{-1,1}){
                double x=offset+s*(half+.06*Math.cos(i*.8+t*6.28));
                box(x,i*2+.35,-5.07,.41,2.12,.59,ink);
                box(x-s*.14,i*2+.40,-4.70,.34,2.03,.28,(i+s)%3==0?peach:rim);
                if((i+3*s)%4==0) box(x+s*.58,i*2+.8,-5.08,.23,1.41,.26,0x839dcd);
            }
        }
        // A narrow glimpse of the street recedes behind the resident's feet.
        box(0,.20,-3.31,11.1,.42,4.12,0x92646c);
        box(0,.18,-.52,7.32,.44,1.58,0xbb8579);
        box(0,.23,1.23,5.23,.39,2.23,0xd59479);
        box(-.37,.16,2.36,3.51,.43,.37,0x6999aa);
        box(-.65,0,2.61,1.66,.29,.22,rim);
        // Slant the stepped towers into the light. The two sides do not share a skyline.
        for(int s:new int[]{-1,1}) {
            int count=s==1?8:10;
            for(int j=0;j<count;j++) {
                double x=s*(9.53-j*.25);
                box(x,2.36+j*1.52,-4.27,3.05,1.55,.92,0xb5a0a4);
                box(x-s*.54,2.46+j*1.52,-3.83,1.89,1.62,.42,0xf3d6b2);
                box(x+s*.26,2.77+j*1.52,-3.53,.38,.85,.24,j%3==0?0xffaa55:ink);
            }
            double x=s*(9.53-count*.25),y=2.35+count*1.52;
            box(x,y,-4.21,3.55,.59,1.18,0xffe0b5);
            box(x-.33*s,y+.53,-4.04,1.56,.91,.89,0xd58267);
            box(x-.46*s,y+1.27,-4.04,.55,1.67,.55,peach);
            box(8.03*s,2.43,-2.83,3.91,3.5,.95,0x9c737d);
            box(8.03*s,5.85,-2.86,4.11,.55,1.15,0xe6b984);
        }
        // Narrow ribbons break up the dusk bands. They move independently of the moon.
        int[] veil={0xcca3c6,0xe592a0,0x79b1b2,0x9f87c5};
        for(int i=0;i<18;i++) {
            double x=i*1.14-9.8;
            double y=21.46+Math.sin(x*.29+t*6.28)*1.16;
            box(x,y,-4.94,1.2,.75,.18,veil[(i/5)%4]);
            box(x,y+.65,-4.82,1.2,.24,.12,0xe7c7cd);
            if(i%4==0)box(x-.41,y+2.1,-4.94,.26,.31,.14,rim);
        }
        // The broken moon crosses the high stone marker once per observation cycle.
        double x=-7.4+14.8*t,y=26.91+.58*Math.sin(Math.PI*t);
        box(x+.46,y-1.55,-4.59,1.65,3.08,.52,0xf8deba);
        box(x+.16,y-.99,-4.34,2.90,2.12,.37,0xd09180);
        box(x+.49,y-.93,-4.09,1.46,2.33,.27,0xffe8bb);
        box(x+1.3,y-.55,-4.06,.52,1.21,.26,peach);
        box(x-.59,y+.34,-4.09,.38,1.03,.25,0xffc68f);
        for(int i=0;i<9;i++) {
            double dx=-1.55-i*.68;
            if (x+dx < -8.95) break;
            double a=.24+.28*Math.sin(i*2.23);
            box(x+dx,y+.46*Math.sin(i*1.8)-.12*i,-4.12,a+.25,a+.15,.33,i%2==1?peach:0xc99197);
        }
        box(0,29.43,-4.03,.64,1.19,.83,mode==1?0xffe7a9:rim);
        box(0,30.24,-5.36,12.91,.36,.58,ink);
    }
}
