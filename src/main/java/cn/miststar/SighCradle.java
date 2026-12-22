package cn.miststar;

/** 第 44 章的轻护。使用母体像素坐标，Y 向上，与 113-1 的五条曲线同标尺。 */
final class SighCradle {
    static final double HEIGHT=10.02, Z=-3.35;
    static final int LENGTH=120;
    private static final int[][] SIDES={{0,2,3,1},{1,3,7,5},{5,7,6,4},{4,6,2,0},{4,0,1,5},{2,6,7,3}};
    record P(double x,double y,double z) {
        P add(P p) { return new P(x+p.x,y+p.y,z+p.z); }
        P times(double k) { return new P(k*x,k*y,k*z); }
        P mix(P p,double k) { return times(1-k).add(p.times(k)); }
        P cross(P q) { return new P(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x); }
        P unit() { return times(1./Math.sqrt(x*x+y*y+z*z)); }
        P rotate(SighWhaleGeometry.Pose r) {
            double u=Math.cos(r.pitch()),v=Math.sin(r.pitch());
            double a=Math.cos(r.roll()),b=Math.sin(r.roll());
            double h=y*u-z*v;
            return new P(x*a-h*b,x*b+h*a,z*u+y*v);
        }
    }
    interface Surface { void face(int strand,P a,P b,P c,P d); }
    static double tension(double ticks) {
        double k=Math.clamp(Math.min(ticks,LENGTH-ticks)/16.,0.,1.);
        return k*k*(3.-2.*k);
    }
    private static final SighWhaleGeometry.Section[][] FIBRES=new SighWhaleGeometry.Section[5][3];
    static {
        for (var s:SighWhaleGeometry.SECTIONS) {
            if (s.id().startsWith("whisker")) FIBRES[s.index()][0]=s;
            if (s.id().startsWith("bend")) FIBRES[s.index()][1]=s;
            if (s.id().startsWith("tip")) FIBRES[s.index()][2]=s;
        }
    }
    private static P[] free(int i,float age) {
        var joints=FIBRES[i];
        var points=new P[4];
        points[0]=new P(joints[0].x(),-joints[0].y(),joints[0].z());
        for (int j=0;j<3;j++) {
            P bone=new P(0,j==2?joints[j].boxes().getFirst().y():joints[j+1].y(),0);
            for (int v=j;v>=0;v--) bone=bone.rotate(SighWhaleGeometry.pose(joints[v],age,1));
            points[j+1]=points[j].add(new P(bone.x,-bone.y,bone.z));
        }
        return points;
    }
    private static void segment(int i,P start,P end,double radius,Surface out) {
        var gap=end.add(start.times(-1));
        var axis=gap.unit();
        var u=axis.cross(new P(0,0,1)).unit();
        var v=axis.cross(u);
        var a=start.add(gap.times(-.065));
        var b=end.add(gap.times(.065));
        var p=new P[8];
        for(int k=0;k<8;k++) {
            p[k]=(k<4?a:b).add(u.times((k%2==0?-1:1)*radius)).add(v.times(((k&2)==0?-1:1)*radius*.82));
        }
        for(var f:SIDES) out.face(i,p[f[0]],p[f[1]],p[f[2]],p[f[3]]);
    }
    static void draw(float age,double tension,Surface out) {
        for (int j=0;j<5;j++) {
            var idle=free(j,age);
            var root=idle[0];
            double side=root.x<0?-1:1;
            var b=new P(side*(3.09+.21*j),11.07,root.z-.5);
            var c=new P(side*(2.08+.08*j),12.98,root.z*.47-1.43);
            var tip=new P(side*(.34+.11*j),11.65+.23*Math.sin(j),root.z*.52-2.57);
            P last=root;
            for(int i=1;i<=12;i++) {
                double t=i/12.,a=1-t;
                var held=root.times(a*a*a).add(b.times(3*a*a*t)).add(c.times(3*a*t*t)).add(tip.times(t*t*t));
                int part=(i-1)/4;
                var loose=idle[part].mix(idle[part+1],(i-4*part)/4.);
                // 左前须的根部先向外分载。直接在整条自由须和抱合弧之间插值会扫过幼鲸肩背。
                double grip=tension;
                if (j==1 && i<10) {
                    double f=Math.clamp((i-4)/6.,0.,1.);
                    grip=1-(1-tension)*f*f*(3-2*f);
                }
                var point=loose.mix(held,grip);
                segment(j,last,point,.49-.030*(i-1),out);
                last=point;
            }
        }
    }
}
