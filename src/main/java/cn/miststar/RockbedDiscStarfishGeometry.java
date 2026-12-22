package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** True closed disk with low surface warts. Visual sampling only; +Y down, local bed y=0. */
public final class RockbedDiscStarfishGeometry {
    private RockbedDiscStarfishGeometry(){}
    public static final int ATLAS=256,CYCLE=84,RINGS=22,SECTORS=16,WARTS=67;
    public static final float BLOCK_PER_UNIT=.00785f;
    public static final String TEXTURE="miststar:textures/entity/rockbed_disc_starfish.png";
    public record V(float x,float y,float z) {
        public V add(V u){return p(x+u.x,y+u.y,z+u.z);}
        public V sub(V u){return p(x-u.x,y-u.y,z-u.z);}
        public V mul(float k){return p(k*x,k*y,k*z);}
        public float dot(V v){return x*v.x+y*v.y+z*v.z;}
        public V cross(V u){return p(y*u.z-z*u.y,z*u.x-x*u.z,x*u.y-y*u.x);}
        public float len(){return (float)Math.sqrt(dot(this));}
        public V unit(){return mul(1/Math.max(1e-9f,len()));}
    }
    public record Face(V a,V b,V c,V d,int u,int v,int w,int h,int group) {
        public boolean tri(){return c.equals(d);}
        public V normal(){return b.sub(a).cross(c.sub(a)).unit();}
    }
    public record Part(int id,V root,List<Face> faces){}
    public record Pose(List<Part> parts,V dorsalCenter,V ventralCenter,float curl){}
    private record Motion(float t,float curl){}
    private static V p(float x,float y,float z){return new V(x,y,z);}
    private static float sin(double k){return (float)Math.sin(k);}
    private static float cos(double k){return (float)Math.cos(k);}
    private static float cl(float k){return Math.max(0,Math.min(1,k));}
    private static float eased(float k){k=cl(k);return k*k*(3-2*k);}
    private static float magpow(float v,float pow){return Math.copySign((float)Math.pow(Math.abs(v),pow),v);}
    private static float polarOutline(double a){
        return 1+.033f*sin(3*a+.47)+.039f*cos(7*a-.24)+.021f*sin(10*a+.95);
    }
    private static V plane(float radial,double angle,float rawY){
        float r=radial*polarOutline(angle);
        return p(10.96f*r*magpow(sin(angle),.94f),rawY,10.19f*r*magpow(cos(angle),.94f));
    }
    private static float dorsum(float r,double a){
        return -4.58f+.57f*r*r+1.03f*(float)Math.pow(r,6)+.106f*r*sin(a*5+r*15)+.087f*r*cos(a*8-r*13);
    }
    private static V raw(int r,int j){
        if(r==0)return p(0,-4.58f,0);
        if(r==RINGS)return p(0,0,0);
        double a=2*Math.PI*(j%SECTORS)/SECTORS;
        if(r<=10){
            float t=r/10f;
            return plane(t,a,dorsum(t,a));
        }
        if(r==11)return plane(1.036f,a,-2.02f+.12f*sin(a*4));
        if(r==12)return plane(.996f,a,-.91f+.104f*cos(a*5));
        float t=(RINGS-r)*.095f;
        return plane(t,a,-.035f*t-.57f*t*t*t*t+.034f*t*cos(a*4));
    }
    private static V bend(V q,Motion m){
        float x=q.x,z=q.z, y=q.y;
        float c=m.curl;
        float a=.117f*z*c;
        float lat=.029f*x*c;
        float sine=sin(a),cs=cos(a);
        float zb=c<.00001f?z: sine/(.117f*c);
        float yfold=c<.00001f?0:(1-cs)/(.117f*c);
        float rho=Math.min(1.2f,(float)Math.sqrt(x*x+z*z)/10.8f);
        float f=.15f*(y<-.70f ? 1 : .25f)*rho;
        float sweep=.39f*cl((rho-.23f)/.77f)*(1+.80f*sin(m.t+z*.42f))* (1-.60f*c);
        float py=y*cs-yfold+.02f*x*sin(lat)-sweep+f*cos(m.t+x*.49f-z*.15f);
        if(y>=-.05f)py=Math.min(0,py);
        float rotZ=zb+y*sine;
        float rotX=x*(1-.11f*c)+.11f*rho*rho*sin(m.t+z*.23f);
        return p(rotX,py,rotZ);
    }
    private static Face q(V a,V b,V c,V d,int u,int v,int w,int h,int g){
        return new Face(a,b,c,d,u,v,w,h,g);
    }
    private static Part body(Motion m){
        List<Face> a=new ArrayList<>();
        for(int i=0;i<RINGS;i++)for(int j=0;j<SECTORS;j++){
            V x=bend(raw(i,j),m),b=bend(raw(i,j+1),m),c=bend(raw(i+1,j+1),m),d=bend(raw(i+1,j),m);
            int u=2+j*12,v=2+i*7;
            if(i==0)a.add(q(x,c,d,d,u,v,12,7,0));
            else if(i==RINGS-1)a.add(q(x,b,c,c,u,v,12,7,0));
            else a.add(q(x,b,c,d,u,v,12,7,0));
        }
        return new Part(0,bend(p(0,-2,0),m),List.copyOf(a));
    }
    private static Part wart(int id,Motion m){
        double phi=id*2.399963229728653+.09*sin(id*3.72f);
        float r=.917f*(float)Math.sqrt((id+.45)/WARTS);
        var center=plane(r,phi,dorsum(r,phi)+.39f);
        // Fewer tiny highlights on the small disc. Taper the outer tier so the rim stays continuous.
        float grain=.5f+.5f*sin(id*1.763f+.29f);
        float rad=(.41f+.22f*grain)*(1-.19f*r*r);
        float lift=(.36f+.34f*(.5f+.5f*cos(id*1.293f+.17f)))*(1-.23f*r*r);
        var fs=new ArrayList<Face>(5);
        int shade=grain>.76f?4:grain<.25f?0:1+id%3;
        var top=new V[4];var base=new V[4];
        for(int k=0;k<4;k++){
            float x=k==0||k==3?-rad:rad,z=k<2?-rad:rad;
            top[k]=bend(center.add(p(x,-lift-.32f,z)),m);
            base[k]=bend(center.add(p(x*1.09f,.29f,z*1.09f)),m);
        }
        int u=5+shade*33;
        fs.add(q(top[0],top[1],top[2],top[3],u,179,7,9,shade+1));
        for(int k=0;k<4;k++){
            int n=(k+1)%4;
            fs.add(q(top[k],base[k],base[n],top[n],u+7,189,7,9,shade+1));
        }
        return new Part(id+1,bend(center,m),List.copyOf(fs));
    }
    public static Pose sample(float age,float tuck){
        var p=Float.isFinite(age)?age/(double)CYCLE:0;
        var m=new Motion((float)(2*Math.PI*(p-Math.floor(p))),eased(Float.isFinite(tuck)?tuck:0));
        var out=new ArrayList<Part>();
        out.add(body(m));for(int i=0;i<WARTS;i++)out.add(wart(i,m));
        return new Pose(List.copyOf(out),bend(raw(0,0),m),bend(raw(RINGS,0),m),m.curl);
    }
}
