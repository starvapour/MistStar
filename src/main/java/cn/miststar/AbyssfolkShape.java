package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Anonymous common Tianyuan figure. +Y up, +Z forward. Model units = 1/16 block.
 * 原型出自 tianyuan_common_abyssfolk 0.1.0，步相、托持封膜和交接为 339–340 章改编。 */
final class AbyssfolkShape {
    private AbyssfolkShape() {}
    public record V(double x,double y,double z) {
        public V sub(V v){return new V(x-v.x,y-v.y,z-v.z);}
        public V cross(V v){return new V(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        public double dot(V v){return x*v.x+y*v.y+z*v.z;}
        public V unit(){double w=Math.sqrt(dot(this));return new V(x/w,y/w,z/w);}
    }
    public record Face(V a,V b,V c,V d,int argb,int span,int layer) {
        public V normal(){return b.sub(a).cross(d.sub(a)).unit();}
    }
    public record Frame(List<Face> solid) {}
    private static final double[][] RIM={{1,.46},{.47,1},{-.47,1},{-1,.46},{-1,-.46},{-.47,-1},{.47,-1},{1,-.46}};
    private static final int[] SHIFT={-4,0,4,6,5,0,-4,-6};
    private static int shade(int rgb,int n) {
        return 0xff000000|((rgb&0xffffff)+n*0x010101);
    }
    /** All rings normal to +Y or +Z, measured from the centre of the section. */
    private static void shape(List<Face> out,int id,boolean up,double[][] path,int... cols) {
        V[] last=null;
        for(int i=0;i<path.length;i++){
            double[] e=path[i]; V[] r=new V[8];
            V center=new V(e[0],e[1],e[2]);
            for(int j=0;j<8;j++) {
                double u=RIM[j][0]*e[3],v=RIM[j][1]*e[4];
                r[j]=up?new V(e[0]+u,e[1],e[2]-v):new V(e[0]+u,e[1]+v,e[2]);
            }
            if(i==0||i==path.length-1){
                for(int j=0;j<8;j+=2){
                    V a=r[j],b=r[j+1],c=r[(j+2)%8];
                    out.add(new Face(center,i==0?c:a,b,i==0?a:c,shade(cols[i==0?0:cols.length-1],0),1,id));
                }
            }
            if(last!=null) for(int j=0;j<8;j++){
                int k=(j+1)%8;
                out.add(new Face(last[j],last[k],r[k],r[j],
                    shade(cols[i-1],id>8?0:SHIFT[j]),id>8?1:5,id));
            }
            last=r;
        }
    }
    static Frame frame(double cycle,boolean walking,int mode){
        double t=2*Math.PI*(cycle-Math.floor(cycle)),lift=.32*Math.sin(t),reach=mode==0?.68*Math.cos(t):(mode==1?.26:1.25);
        if (mode>0) lift*=.5;
        double pass=mode==2?.79:0;
        List<Face> out=new ArrayList<>(640);
        // A single, softly tapering pear profile, not the specialised healer's dorsal hump.
        shape(out,0,true,new double[][]{
            {0,8.3+lift,-.38,2.45,2.22},{0,9.3+lift,-.49,3.72,3.38},
            {0,10.2+lift,-.46,4.06,3.72},{0,11.6+lift,-.37,4.25,3.89},
            {0,13.2+lift,-.19,4.06,3.65},{0,14.9+lift,.01,3.85,3.34},
            {0,15.92+lift,.06,3.51,3.02},{0,16.75+lift,.10,2.65,2.20},
            {0,17.13+lift,.13,1.55,1.38}},
            0x503744,0x75505a,0xa56a5c,0xc88466,0xdd9c70,0xeeb583,0xf6c990,0xf6d6a8);
        for(int s:new int[]{-1,1}){
            for(int row=-1;row<=1;row++){
                int id=1+row+1+(s==1?3:0);
                double a=(row==0?8.43:5.16)+(s*row*.4),z=row*6.22-.8+s*.38;
                double X=row==0?2.32:1.54,Z=row*1.83-.44;
                // 对侧前后与本侧中足为同一支撑组三点，抬足仅发生在摆动半周期。
                double step=walking?s*(row==0?-1:1):0;
                double swing=step*Math.sin(t),stride=step*Math.cos(t)*1.12;
                double high=.83*Math.max(0,swing);
                shape(out,id,true,new double[][]{
                    {s*(a+.31),high,z+row*.30+stride,.83,1.02},
                    {s*(a+.27),.44+high,z+row*.23+stride,.92,1.11},
                    {s*(a+.02),.93+high*.93,z+.10*row+stride*.91,.61,.78},
                    {s*(a-.28),2.21+.81*high,z-.25*row+.73*stride,.47,.54},
                    {s*(a-.47),4.35+lift*.20+.47*high,z-.49*row+.52*stride,.56,.61},
                    {s*(a-1.11),6.15+lift*.54+.14*high,z-.99*row+.27*stride,.63,.70},
                    {s*(.50*(a+X)),7.61+lift*.86,.53*(z+Z),.77,.85},
                    {s*X,9.88+lift,Z,.89,.93}},
                    0x483441,0x745060,0x925c5b,0xb67a6b,0xbd806d,0xa46761,0x865364);
            }
            // 托持时两侧同高，以手臂末端两段承托封膜。
            double o=mode==0?s*.18*Math.sin(t):0;
            shape(out,s<0?7:8,false,new double[][]{
                {s*2.38,11.90+lift,1.05,.89,.93},{s*3.68,11.2+lift,2.71,.86,.91},
                {s*4.04,10+lift,4.44,.70,.73},{s*3.76,9.63+lift+o,5.90+pass*.15,.61,.60},
                {s*3.07,9.82+lift+o+reach*.35,7.18+pass*.50,.77,.51},
                {s*2.36,10.21+lift+o+reach*.74,8.22+pass*.77,1.03,.48},
                {s*2.02,10.53+lift+o+reach,9.30+pass,.97,.45},
                {s*1.87,11.03+lift+o+reach,9.96+pass,.68,.38}},
                0x8f5050,0xaf6654,0xbf765e,0xcd896b,0xe6a37b,0xf8c58b,0xf7d69b);
            // Compact, ordinary inset-looking eyes, no ring of facets or luminous layers.
            double x=s*1.68,y=14.04+lift;
            shape(out,s<0?9:10,false,new double[][]{
                {x,y,2.12,1.06,1.22},{x,y,3.54,.98,1.02},{x,y,3.70,.81,.9},
                {x,y,3.79,.72,.81},{x,y,3.92,.57,.67},{x,y,4.02,.42,.54}},
                0xb56b51,0x72474b,0xf4ce96,0x664251,0x352b3b);
            shape(out,s<0?11:12,false,new double[][]{
                {x-.17,y+.23,3.86,.135,.16},{x-.17,y+.23,4.045,.135,.16}},0xfff0c5);
        }
        if(mode>0) {
            // 浅色封膜卷边，靠近观察时能看到斜折线和封条。无医疗效果。
            double y=10.83+lift+reach,z=8.63+pass;
            shape(out,13,true,new double[][]{
                {0,y,z,2.55,1.17},{0,y+.23,z,2.90,1.44},{0,y+.50,z,2.90,1.44},
                {0,y+.72,z,2.72,1.29}},0x41676b,0x71a49d,0xb1d4bd);
            lip(out,y+.67,z-.99,0,.12,2.4,0xf1ebc8);
            lip(out,y+.67,z+.84,0,.23,2.56,0x87c6bc);
            for(int j=0;j<4;j++) lip(out,y+.72,z-.69+j*.40,-1.75+j*.62,.14,.35,0xe3ead2);
            lip(out,y+.70,z+.11,.83,1.33,.28,0xa75938);
            lip(out,y+.85,z+.16,.83,.47,.48,0xefac62);
            lip(out,y+1.,z+.04,.72,.19,.22,0xffda88);
        }
        return new Frame(List.copyOf(out));
    }
    private static void lip(List<Face> out,double y,double z,double x,double depth,double width,int dye) {
        shape(out,14,true,new double[][]{{x,y,z,width,depth},{x,y+.15,z,width,depth}},dye);
    }
}
