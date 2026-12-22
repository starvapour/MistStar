package cn.miststar;

public final class RuststoneColossusGeometry {
    private RuststoneColossusGeometry(){}
    public record V(double x,double y,double z){}
    public record P(V loc,double u,double v){}
    @FunctionalInterface public interface Surface { void quad(int id,P a,P b,P c,P d); }
    // 岩块中心横坐标、底高、纵坐标、宽、高、长
    private static final int[][] BODY={
        {0,0,-34,27,18,22},{-17,0,-31,14,15,17},{17,0,-29,16,22,21},
        {-23,0,-14,19,20,24},{-6,0,-11,23,24,26},{10,0,-14,15,15,22},{23,0,-9,16,16,24},
        {-21,0,5,22,17,18},{0,0,8,27,19,24},{19,0,9,22,27,21},
        {-18,0,23,17,26,23},{-4,0,26,19,15,21},{11,0,25,19,20,20},{24,0,25,12,12,13},
        {2,0,36,22,13,17},{-13,0,36,16,17,12},
        {-5,13,-30,27,18,21},{-20,12,-23,14,14,16},{17,17,-26,21,18,24},
        {-22,16,-8,18,25,18},{-4,18,-12,25,19,26},{12,12,-7,20,28,23},{24,13,-9,13,13,17},
        {-11,14,6,25,28,20},{6,14,9,20,20,24},{21,20,6,18,15,19},
        {-20,21,19,18,15,24},{-2,12,23,25,21,24},{12,15,23,18,24,16},{-7,12,35,19,12,17},
        {-12,26,-22,21,20,22},{5,25,-24,25,17,20},{18,30,-14,17,14,16},
        {-17,34,-5,23,19,20},{-1,29,-6,21,32,24},{14,30,2,21,19,24},
        {-19,29,13,17,17,19},{-4,28,13,20,23,25},{12,30,20,17,16,22},
        {-7,27,27,17,13,14},
        {-6,39,-19,23,14,20},{7,40,-13,23,23,19},{-14,48,-3,22,16,19},
        {14,43,8,19,13,22},{-5,42,10,28,29,22},{-13,38,20,20,14,15},
        {-3,54,-8,22,21,25},{11,52,-4,16,16,23},{-12,59,7,20,21,22},{4,61,12,17,10,18},
        {-4,69,0,22,17,21},{9,63,2,13,14,16},{-11,74,-5,12,14,13}
    };
    private static final int[][] CAPS={{0,1,2,7},{7,2,3,6},{6,3,4,5}};
    private static P at(V v,int tile,double u,double t){
        return new P(v,((tile%16)*16+.45+15.1*u)/256,((tile/16)*16+.45+15.1*t)/256);
    }
    private static P cap(V v,int tile,double x,double z,double w,double l){
        return at(v,tile,.5+(v.x-x)/w,.5+(v.z-z)/l);
    }
    static V offset(int part,double cycle) {
        int[] r=BODY[part];
        double phase=cycle*Math.PI*2+r[2]*.079+r[0]*.044+r[1]*.029;
        return new V(.36*Math.cos(phase),r[1]==0?0:.32*Math.sin(phase+.2),(.98-.005*r[1])*Math.sin(phase));
    }

    static void emit(Surface sink) {
        for(int i=0;i<BODY.length;i++){
            int[] r=BODY[i];
            double x=r[0],y=r[1],z=r[2],w=r[3],h=r[4],l=r[5];
            double a=.30+.037*(i%3),b=.29+.035*((i+1)%4);
            double[] ox={-a,b,.5,.5,a,-b,-.5,-.5},oz={-.5,-.5,-a,b,.5,.5,a,-b};
            V[][] ring=new V[4][8];
            for(int j=0;j<4;j++){
                double s=(j==0||j==3)?.77:1;
                double yp=switch(j){case 0->0;case 1->.13;case 2->.84;default->1;};
                for(int k=0;k<8;k++)ring[j][k]=new V(x+w*s*ox[k],y+yp*h,z+l*s*oz[k]);
            }
            int base=(i*29+i/3*7)%64;
            for(int j=0;j<3;j++)for(int k=0;k<8;k++){
                int m=(k+1)%8, tile=(i==0&&k==0&&j==1)?255:((base/8)*8+(base+k)%8+64*j);
                sink.quad(i,at(ring[j][k],tile,0,1),at(ring[j+1][k],tile,0,0),
                    at(ring[j+1][m],tile,1,0),at(ring[j][m],tile,1,1));
            }
            for(int j=0;j<4;j+=3)for(int[] c:CAPS){
                int tile=base+(j==0?0:128);
                int s=j==0?1:3;
                V[] v=ring[j];
                sink.quad(i,cap(v[c[0]],tile,x,z,w,l),cap(v[c[s]],tile,x,z,w,l),
                  cap(v[c[2]],tile,x,z,w,l),cap(v[c[4-s]],tile,x,z,w,l));
            }
        }
    }
}
