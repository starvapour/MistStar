package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Adapted from the anonymous 0.1.0 Yixing humanoid. The hood, sealed suit and greeting tile are additions. +Z toward viewer, 16 units per block. */
final class YixingShape {
    public record V(double x,double y,double z) {
        V sub(V v){return new V(x-v.x,y-v.y,z-v.z);}
        V cross(V v){return new V(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        V unit(){double d=Math.sqrt(x*x+y*y+z*z); return new V(x/d,y/d,z/d);}
    }
    public record Face(V a,V b,V c,V d,int argb,int span) {
        public V normal(){return b.sub(a).cross(d.sub(a)).unit();}
    }
    private final int mode;
    private final double wave,step,q;
    private int group;
    private YixingShape(int frame,int mode,int weight){
        this.mode=mode;
        double a=Math.PI*frame/16;
        wave=Math.sin(a);
        step=Math.cos(a);
        q=weight/8.;
    }
    static List<Face> pose(int frame,int mode,int weight){
        var shape=new YixingShape(frame,mode,weight);
        shape.body();
        return shape.parts;
    }
    // Rest the feet on the same plane as the source. Refit the shins and thighs to allow a sealed hood.
    private V joint(V v,boolean forearm) {
        double x=v.x,y=v.y,z=v.z,side=Math.signum(group);
        double walk=mode==4?q*1.15:mode==3?q:0;
        if (Math.abs(group)==1 && walk>0) {
            double gain=Math.clamp((13.2-y)/10,0,1);
            z+=side*step*walk*gain*2.15;
            y+=Math.max(0,wave*side)*walk*gain*1.18;
        }
        if (Math.abs(group)==2) {
            double offer=mode==2?q:0;
            double greet=mode==1?q:0;
            double curl=mode==4?q:0;
            if(forearm){
                double bend=offer*1.48+curl*.8+greet*.24;
                double dy=y-16.22,dz=z-.20;
                y=16.22+Math.cos(bend)*dy+Math.sin(bend)*dz;
                z=.20-Math.sin(bend)*dy+Math.cos(bend)*dz;
                double sweep=offer*.68*side;
                double dx=x-5.12*side;
                dz=z-.20;
                x=5.12*side+Math.cos(sweep)*dx-Math.sin(sweep)*dz;
                z=.20+Math.sin(sweep)*dx+Math.cos(sweep)*dz;
            }
            double roll=side*((.68+.04*wave)*greet+.07*walk);
            double pitch=.32*greet+.23*offer-.23*side*step*walk+.19*curl;
            double dx=x-side*4.88,dy=y-21;
            x=4.88*side+Math.cos(roll)*dx-Math.sin(roll)*dy;
            dy=Math.sin(roll)*dx+Math.cos(roll)*dy;
            y=21+Math.cos(pitch)*dy+Math.sin(pitch)*z;
            z=-Math.sin(pitch)*dy+Math.cos(pitch)*z;
        }
        if (group==3) {
            double tilt=mode==2?-.088*q:mode==1?.044*wave*q:mode==4?-.065*q:.016*wave;
            double dy=y-27;
            y=27+Math.cos(tilt)*dy+Math.sin(tilt)*z;
            z=-Math.sin(tilt)*dy+Math.cos(tilt)*z;
        }
        return new V(x,y-2.32*Math.clamp((y-3.1)/8.5,0,1),z);
    }
    private final List<Face> parts=new ArrayList<>();
    private void box(double x,double y,double z,double w,double h,double l,int color) {
        V[] p=new V[8];
        for(int i=0;i<8;i++) p[i]=joint(new V(x+((i&1)==1?w:-w)/2,y+((i&2)==2?h:0),z+((i&4)==4?l:-l)/2),y<16.1);
        int span=w+h+l>7.9 && color!=0xf1bb91 ? 5:1;
        for(int[] f:new int[][]{{4,5,7,6},{1,0,2,3},{5,1,3,7},{0,4,6,2},{6,7,3,2},{0,1,5,4}})
            parts.add(new Face(p[f[0]],p[f[1]],p[f[2]],p[f[3]],color==0x318dd5dc?color:0xff000000|color,span));
    }
    private void body() {
        int skin=0xf1bb91, shade=0xd99873, cloth=0x468581, light=0x69b2a3, deep=0x26515b;
        int hem=0xf7d895, flame=0xc36147, dark=0x2e3241, ink=0x24202c;
        int hair=0x4d4657, lock=0x63576c, glint=0x847389;
        for (int s:new int[]{-1,1}){
            // Two flat soles without pad ornaments. Stagger the stance, not the limb lengths.
            group=s;
            double x=s*1.80, z=s*.56;
            box(x,0,z+.65,2.63,1.27,4.49,dark);
            box(x,1.00,z,2.23,2.20,2.65,cloth);
            box(x,.85,z+.65,2.72,.34,4.57,hem);
            box(x,2.20,z,2.83,1.10,3.02,deep);
            box(x,2.74,z,2.94,.28,3.14,light);
            box(x,3.23,z,3.10,4.39,3.53,dark);
            box(x,7.52,z*.62,3.34,4.84,3.85,0x444554);
            box(x+s*1.60,7.87,z*.62,.22,2.63,.54,0x635c69);
            box(x,10.7,z*.42,3.44,3.48,3.87,dark);
        }
        group=0;
        // Open-sided short woven tabard, cloth piping and stepped shoulder pleat.
        box(0,11.61,.04,7.64,3.66,5.38,cloth);
        box(0,11.73,.04,7.76,.45,5.49,deep);
        box(0,12.23,.04,7.68,.20,5.42,light);
        box(0,15.21,0,6.93,4.52,4.88,cloth);
        box(0,19.62,0,7.52,2.52,4.96,light);
        box(0,14.41,0,7.83,1.13,5.63,deep);
        box(0,14.57,.01,7.88,.48,5.7,flame);
        box(0,21.85,0,4.71,1.02,4.16,deep);
        box(0,22.48,.02,4.79,.32,4.26,hem);
        box(0,22.72,0,3.15,1.65,3.13,shade);
        for(int k=0;k<8;k++) {
            double x=-2.75+k*.63,y=21.58-k*.74;
            box(x,y,2.47,1.04,.79,.22+.01*k,deep);
            box(x+.27,y+.065,2.59,.36,.66,.19,hem);
        }
        for(int k=0;k<4;k++)box(2.86-.58*k,21.53-.73*k,2.45,1.04,.78,.16,cloth);
        for(int i=-2;i<=2;i++){
            double y=17.74-.60*Math.abs(i);
            box(i*.62,y,-2.45,.63,.63,.17,light);
            box(i*.62,y-.83,-2.45,.48,.49,.16,hem);
        }
        for (int s:new int[]{-1,1}){
            group=2*s;
            double x=4.88*s;
            box(x,18.68,0,2.75,3.21,3.53,cloth);
            box(4.63*s,21.48,0,2.36,.94,3.22,light);
            box(x+.20*s,16.14,.1,2.58,2.67,3.12,deep);
            box(x+.3*s,14.49,.28,2.75,1.76,3.30,cloth);
            box(x+.3*s,14.69,.28,2.83,.23,3.38,hem);
            box(x+.3*s,15.06,.28,2.8,.77,3.37,flame);
            box(x+.27*s,13.20,.56,1.82,1.43,1.91,deep);
            // Retain the smooth palm and unpadded fingers under flexible gloves.
            box(x+.27*s,11.09,.85,1.94,2.25,1.73,light);
            box(x-.55*s,11.94,1.59,.73,1.08,.87,cloth);
            for(int i=0;i<3;i++)box(x+s*(.57-i*.57),10.4+(i==1?0:.21),.92,.51,.99,1.24,cloth);
        }
        group=0;
        // Collar seal and forward badge with the three lobes of the projected glyph.
        box(0,22.32,0,6.15,1.15,5.86,deep);
        box(0,23.20,0,7.54,.60,6.77,light);
        box(0,23.69,0,8.44,.48,7.80,deep);
        double offer=mode==2?q:0;
        double tx=1.84*(1-offer),ty=18.44-2.5*offer,tz=2.85+3.69*offer;
        box(tx,ty,tz,2.44,2.36,.36,flame);
        box(tx,ty+.29,tz+.1,2.97,1.79,.32,hem);
        box(tx,ty+.17,tz+.29,2.16,2.03,.19,0x1a424e);
        box(tx,ty+1.34,tz+.41,.42,.69,.17,0xbcffe0);
        box(tx,ty+.40,tz+.41,.45,.56,.17,hem);
        for(int s:new int[]{-1,1}) {
            box(tx+s*.67,ty+1.00,tz+.41,.53,.41,.17,light);
            box(tx+s*.39,ty+.76,tz+.405,.46,.32,.17,0xbcffe0);
        }
        group=3;
        // A neutral face. Round pixel pupils: clipped corners, umber irises, no crescent.
        box(0,23.71,.06,6.15,2.22,5.46,skin);
        box(0,25.82,0,7.03,4.86,5.88,skin);
        box(0,24.66,2.81,1.05,.17,.16,0xa65d49);
        box(0,25.27,2.86,.62,.70,.47,0xe7a27c);
        for(int s:new int[]{-1,1}){
            double x=s*1.62;
            box(3.57*s,25.52,-.18,.94,1.85,1.34,shade);
            box(3.83*s,26.12,.15,.55,.88,.96,skin);
            box(x,26.08,2.93,2.04,1.30,.14,0xffefd2);
            box(x,27.27,2.98,2.27,.24,.21,ink);
            box(x+.16*s,27.84,2.96,1.92,.27,.18,hair);
            box(x+.39*s,25.88,2.95,1.39,.16,.14,shade);
            box(x,26.06,3.04,1.22,1.28,.16,0x955337);
            box(x,26.45,3.12,1.02,.46,.12,ink);
            box(x,26.29,3.13,.83,.78,.15,ink);
            box(x,26.17,3.14,.48,1.01,.17,ink);
            box(x-.20,26.81,3.235,.26,.22,.13,0xfff7da);
        }
        // Short ash-plum crop, offset hand-stepped locks, no named individual's hair.
        box(0,29.31,-.06,7.51,2.40,6.46,hair);
        box(0,26.15,-2.98,7.18,3.63,1.13,dark);
        box(0,24.65,-2.74,5.91,1.64,1.11,dark);
        box(-.26,31.57,-.30,6.30,.72,5.19,lock);
        for(int s:new int[]{-1,1}){
            box(s*3.51,27.19,-.28,1.01,3.46,5.64,hair);
            box(s*3.32,26.70,2.13,.8,2.73,1.17,dark);
            box(s*3.64,28.19,.42,.97,1.29,2.55,lock);
            for(int i=0;i<3;i++)
                box(s*(.58+i*1.12),24.22+i*.62,-3.12,1.03,3.11,.72-.07*i,i==0?hair:lock);
        }
        for(int i=-3;i<=3;i++){
            double x=i*.97, y=25.20+.26*Math.abs(i)+.23*(i%2);
            box(x,y,-3.40,1.00,30.1-y,.55-.03*Math.abs(i),i%2==0?hair:lock);
            box(x,29.40+.13*i,-3.68,.81,.34,.15,glint);
        }
        double[] h={28.22,28.68,29.23,29.1,28.77,28.32,28.12};
        for(int i=0;i<7;i++){
            double x=-3.12+i*1.04;
            box(x,h[i],2.97,1.05,31.12-h[i],.81+.04*i,i%3==1?hair:lock);
            if(i<5)box(x+.02,30.49+.13*i,3.36+.02*i,.88,.29,.16,glint);
        }
        // Visor rim, ear seals, clear outer shell. Glass comes last for the translucent pass.
        for(int s:new int[]{-1,1}) {
            box(s*4.17,24.32,0,.35,6.63,1.01,deep);
            box(s*4.36,25.69,0,.49,2.26,2.49,light);
            box(s*4.61,25.96,0,.25,1.71,1.90,deep);
            box(s*4.75,26.23,0,.20,1.12,1.08,hem);
            box(s*4.11,30.94,0,.59,1.09,2.44,light);
            box(s*4.12,23.91,0,.46,.73,4.97,deep);
            box(s*3.71,29.76,4.01,.34,1.60,.18,light);
            box(s*3.38,31.06,4.03,.55,.33,.19,0xa2dfd7);
        }
        box(0,32.20,0,8.53,.35,2.86,deep);
        box(0,32.47,0,6.94,.22,1.24,hem);
        box(0,23.73,0,8.63,8.80,8.03,0x318dd5dc);
    }
}
