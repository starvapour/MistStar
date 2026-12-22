package cn.miststar;

import static java.lang.Math.*;

/** Display mesh, +Y up, face toward -Z. Local coordinates in model pixels. */
public final class StellarAuroraDrifterGeometry {
    private StellarAuroraDrifterGeometry(){}
    public static final String TEXTURE="miststar:textures/entity/stellar_aurora_drifter.png";
    public static final int ATLAS=256;
    public record V(double x,double y,double z) {
        V add(V b){return new V(x+b.x,y+b.y,z+b.z);}
        V mul(double m){return new V(x*m,y*m,z*m);}
    }
    public record P(V loc,double u,double v){}
    public interface Surface {
        /** 0 = hull, 1..5 = eyes, 6 = outer veil, 7..12 = sails. */
        void face(int part,P a,P b,P c,P d);
    }
    private static P point(V v,double u,double w){return new P(v,u/ATLAS,w/ATLAS);}
    private static final double TAU=2*PI;
    // 躯壳由八边环面构成
    private static final double[][] CORE={
        {-16,3.1,2.9},{-14.4,4.4,3.8},{-10,4.4,3.8},{-7.6,3.5,2.7},
        {-5.7,3.5,2.6},{-.5,3.5,2.6},{2.0,3.5,2.6},{7.8,3.5,2.6},
        {10,3,2.05},{14.5,3,2.05},{18,2,1.4},{21,1,.9},{23,.42,.38}};
    private static final double[][] SHEATH={
        {-7.3,3.42,2.58},{-4,4.12,3.45},{3,4.38,3.53},{8,4,3.21},
        {13.5,3.76,2.71},{18,2.4,1.82},{21.2,1.17,1.02},{22.7,.46,.43}};
    private static V ring(double[] q,int i){
        double a=(i%8-.5)*TAU/8;
        return new V(q[1]*cos(a)/cos(PI/8),q[2]*sin(a)/cos(PI/8),q[0]);
    }
    private static void skin(Surface mesh,int id,double[][] rows,int v){
        for(int j=0;j<rows.length-1;j++)for(int i=0;i<8;i++){
            double x=1.02+8*i,y=v+.02+6*j;
            mesh.face(id,point(ring(rows[j],i),x,y),point(ring(rows[j],i+1),x+7.96,y),
                point(ring(rows[j+1],i+1),x+7.96,y+5.96),point(ring(rows[j+1],i),x,y+5.96));
        }
        if(id==0) for(int end=0;end<2;end++){
            var q=rows[end*(rows.length-1)];
            for(int i=0;i<4;i++){
                int dir=end==0?-1:1;
                mesh.face(0,point(new V(0,0,q[0]),86,85),point(ring(q,2*i*dir),86,80),
                  point(ring(q,(2*i+1)*dir),89,80),point(ring(q,(2*i+2)*dir),90,85));
            }
        }
    }
    // 凹眼由外缘向中央逐圈内收
    private static final double[] R={.98,.99,.9,.78,.59,.4,.23,.09};
    private static final double[] Z={-.35,.43,.61,.59,.415,.29,.217,.186};
    private static P rim(V base,V out,V a,V b,double radius,int i,int j){
        double th=TAU*((i%12)-.5)/12;
        V d=a.mul(cos(th)).add(b.mul(sin(th)));
        return point(base.add(d.mul(radius*R[j])).add(out.mul(radius*Z[j])),80.03+4*i,3.03+4*j);
    }
    private static void eye(Surface m,int id,V p,V n,V a,V b,double r){
        for(int i=0;i<12;i++){
            for(int j=0;j<R.length-1;j++)m.face(id,rim(p,n,a,b,r,i,j),rim(p,n,a,b,r,i+1,j),
                rim(p,n,a,b,r,i+1,j+1),rim(p,n,a,b,r,i,j+1));
            if(i%2==0)m.face(id,rim(p,n,a,b,r,i,7),rim(p,n,a,b,r,i+1,7),rim(p,n,a,b,r,i+2,7),
                point(p.add(n.mul(.18*r)),84.1+4*i,34.8));
        }
    }
    private static final double[] SPAN={22,29,20};
    private static final double[] ORIGIN={-5.6,2.15,10.2};
    private static final double[] ROOT_WIDTH={4.95,5.25,4.05};
    /** u from shoulder to outer edge; v from front to back. */
    private static P wing(int s,int k,double u,double v,double t){
        double length=SPAN[k], c=2*v-1;
        double mass=sin(PI*u);
        double a=t-3*u-1.15*k;
        double width=ROOT_WIDTH[k]*(1-.8*pow(u,5))+mass*(5.7-1.2*k);
        double leading=-6.6+k*6.0;
        double z=ORIGIN[k]+(4+3*k)*u*u+leading*u+width*v
            +mass*(.76*k-.95)+.34*u*sin(a+.8*c);
        // 翼弦在根部和边缘形成相反倾角
        double y=(1-k)*u*8.15 + (1.94-.18*k)*sin(TAU*u/2)*sin(a+.35)
            +3.18*u*c + .56*u*sin(2*PI*v+a) + u*2.4*sin(a+.73);
        double x=(k==2?2.96:3.46)+length*u + u*(v-.5)*1.1;
        return point(new V(s*x,y,z),130.04+95.92*u,2.04+36*k+31.92*v);
    }
    public static void emit(double cycle,Surface m){
        if(!Double.isFinite(cycle))throw new IllegalArgumentException("phase");
        double t=TAU*(cycle-floor(cycle));
        skin(m,0,CORE,1);
        V x=new V(1,0,0), y=new V(0,1,0), z=new V(0,0,1);
        eye(m,1,new V(0,0,-16),z.mul(-1),x,y.mul(-1),2.73);
        for(int s=0;s<2;s++){
            int sign=s*2-1;
            eye(m,2+s,new V(sign*4.4,0,-12.24),x.mul(sign),y,z.mul(sign),2.12);
            eye(m,4+s,new V(0,sign*3.8,-12.2),y.mul(sign),z,x.mul(sign),1.67);
        }
        skin(m,6,SHEATH,80);
        membranes(t,m);
    }

    static V edge(int part,int chord,double t) {
        return wing(part<10?-1:1,(part-7)%3,1,chord/6.,t).loc();
    }

    static void membranes(double t,Surface m) {
        for(int l=0;l<2;l++)for(int k=0;k<3;k++){
            int s=l*2-1;
            P[] prior=new P[7];
            for(int i=0;i<=14;i++){
                var row=new P[7];
                for(int j=0;j<=6;j++)row[j]=wing(s,k,i/14.,j/6.,t);
                if(i>0)for(int j=0;j<6;j++){
                    int id=7+3*l+k;
                    if(s>0)m.face(id,prior[j],prior[j+1],row[j+1],row[j]);
                    else m.face(id,prior[j],row[j],row[j+1],prior[j+1]);
                }
                prior=row;
            }
        }
    }

    // 幼体保留宽额与眼窝并收短尾段和三对侧膜
    static P juvenile(int part,P point) {
        V p=point.loc();
        double x=p.x(),y=p.y(),z=p.z();
        double head=clamp((-z-6)/4,0,1);
        z=.47*z+.18*min(z+9,0)-.12*max(z-9,0);
        if (part<7) {
            x*=.60+.16*head;
            y*=.66+.15*head;
        } else {
            int k=(part-7)%3;
            double s=clamp((abs(x)-(k==2?2.96:3.46))/SPAN[k],0,1);
            x*=.60-(k==0?.16:k==1?.115:.19)*s;
            y=.54*y+(1-k)*1.14*sin(s*PI)+.83*s*s;
            z+=s*(k==0?.47:k==1?.16:-1.1)+1.56*s*s*(.33+k*.22);
        }
        return new P(new V(x,y,z),point.u(),point.v());
    }
}
