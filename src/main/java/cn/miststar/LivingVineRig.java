package cn.miststar;

import java.util.*;

/** MC cuboids, Y up and +Z forward. Six arms share a mantle. Two carry the body while hanging. */
final class LivingVineRig {
    record V(double x,double y,double z){
        V add(V q){return new V(x+q.x,y+q.y,z+q.z);}
        V sub(V q){return new V(x-q.x,y-q.y,z-q.z);}
        V mul(double k){return new V(x*k,y*k,z*k);}
        double dot(V q){return x*q.x+y*q.y+z*q.z;}
        V cross(V q){return new V(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
        double len(){return Math.sqrt(dot(this));}
        V unit(){return mul(1/Math.max(1e-8,len()));}
    }
    record Face(V a,V b,V c,V d,V normal,int u,int v,int w,int h){}
    private static final V X=new V(1,0,0),Y=new V(0,1,0),Z=new V(0,0,1);
    private static final int[][] SIDES={{0,2,3,1},{1,3,7,5},{5,7,6,4},{4,6,2,0},{4,0,1,5},{2,6,7,3}};
    final List<Face> faces=new ArrayList<>();
    private void solid(int tile,V a,V b,V c,V d) {
        V[] points={a,a.add(b),a.add(c),a.add(b).add(c),a.add(d),a.add(d).add(b),a.add(d).add(c),a.add(d).add(b).add(c)};
        for(int[] side:SIDES) {
            V p=points[side[0]],up=points[side[1]].sub(p),right=points[side[3]].sub(p);
            V n=up.cross(right).unit();
            if(n.dot(p.sub(a.add(b.add(c).add(d).mul(.5))))<0)n=n.mul(-1);
            int w=Math.clamp(Math.round(right.len()*36),1,15),h=Math.clamp(Math.round(up.len()*36),1,15);
            faces.add(new Face(p,points[side[1]],points[side[2]],points[side[3]],n,16*(tile%4),16*(tile/4),w,h));
        }
    }
    private void box(int m,double x,double y,double z,double w,double h,double d){
        solid(m,new V(x-w*.5,y,z-d*.5),X.mul(w),Y.mul(h),Z.mul(d));
    }
    private static double sin(double t){return Math.sin(Math.PI*t);}
    private static double cos(double t){return Math.cos(Math.PI*t);}
    private static V lerp(V a,V b,double t){return a.add(b.sub(a).mul(t));}
    private void link(int tile,V a,V b,double width){
        V along=b.sub(a).unit(),lateral=(Math.abs(along.y)>.8?Z:Y).cross(along).unit(),up=along.cross(lateral);
        double lap=width*.17;
        solid(tile,a.sub(lateral.add(up).mul(width*.5)).sub(along.mul(lap)),
                lateral.mul(width),up.mul(width),b.sub(a).add(along.mul(2*lap)));
    }
    private void tentacle(int id,V root,V arch,V crook,V tip,double width){
        V a=root;
        // 各节在同一条三次曲线上取端点，末端由接触面另行约束
        for(int j=1;j<=7;j++){
            double f=j/7.,r=1-f;
            V b=root.mul(r*r*r).add(arch.mul(3*r*r*f)).add(crook.mul(3*r*f*f)).add(tip.mul(f*f*f));
            link(j<4?6+id%2:j==7?8:9+id%2,a,b,width*(1-.086*j));
            a=b;
        }
    }
    private void mantle(double y,double z,double w,double h,double d){
        box(1,0,y+.031*h,z,.331*w,.146*h,.316*d);
        box(0,0,y+.088*h,z-.011*d,.411*w,.125*h,.293*d);
        box(2,0,y+.194*h,z-.027*d,.314*w,.064*h,.247*d);
        box(3,0,y+.251*h,z-.054*d,.202*w,.043*h,.155*d);
        box(4,0,y+.147*h,z-.165*d,.26*w,.08*h,.044*d);
        box(2,0,y+.074*h,z+.137*d,.192*w,.079*h,.086*d);
        box(5,0,y+.035*h,z+.145*d,.145*w,.047*h,.038*d);
        for(int side:new int[]{-1,1}){
            box(1,.148*side*w,y+.043*h,z-.043*d,.095*w,.092*h,.168*d);
            box(2,.2*side*w,y+.126*h,z-.034*d,.035*w,.054*h,.144*d);
            box(3,.158*side*w,y+.192*h,z+.008*d,.037*w,.038*h,.089*d);
            box(4,.121*side*w,y+.121*h,z+.112*d,.147*w,.112*h,.088*d);
            box(5,.132*side*w,y+.128*h,z+.151*d,.129*w,.122*h,.084*d);
            box(11,.135*side*w,y+.141*h,z+.175*d,.107*w,.097*h,.082*d);
            box(12,.134*side*w,y+.163*h,z+.211*d,.089*w,.056*h,.015*d);
            box(13,.137*side*w,y+.169*h,z+.22*d,.078*w,.029*h,.011*d);
            box(14,(.137*side-.022)*w,y+.193*h,z+.224*d,.024*w,.026*h,.009*d);
            box(3,.126*side*w,y+.234*h,z+.132*d,.114*w,.026*h,.062*d);
        }
    }
    private void clutch(int side,double y,double z,double t){
        // 两条承重腕在半程同时触枝，持枝期间扣点相对世界静止
        double f=side>0?t:1-t;
        double raise=f<=.5?0:sin((f-.5)*2);
        double end=side*(f<=.5?.165-f:-.335+.5*(.5-.5*cos((f-.5)*2)));
        double top=.90-.196*raise,edge=.221+.07*raise;
        var root=new V(.181*side,y+.142,z);
        var tip=new V(edge*side,top-.022,end);
        tentacle(side+1,root,new V(.358*side,y+.212,z+.55*end),
                new V(.335*side,top-.093,end-.032*side),tip,.065);
        box(9,edge*side,top-.039,end,.044,.039,.071);
        box(8,(edge-.032)*side,top-.021,end,.032,.021,.041);
    }
    private void swing(double t){
        double y=.326-.082*sin(t),z=.048*sin(2*t);
        mantle(y,z,1,1,1);
        for(int s:new int[]{1,-1}){
            clutch(s,y,z,t);
            for(int j:new int[]{-1,1}){
                double drag=.064*sin(t)+.028*sin(2*t+s*.25);
                double x=s*(j<0?.283:.126),h=.054+.039*(1+sin(t*2+s*.34+j*.18));
                var tip=new V(x+s*.034,h,j*.193-drag);
                tentacle(j+1,new V(.107*s,y+.08,z+j*.1),new V(.17*s,y-.04,j*.157-drag),
                        new V(x,y-.264,j*.346-drag),tip,.061);
            }
        }
    }
    private void creep(double phase,boolean flat){
        double k=flat?.686:1,h=flat?.64:1;
        mantle(.017*h,0,flat?.87:1,h,flat?1.03:1);
        for(int s:new int[]{-1,1})for(int j=-1;j<=1;j++){
            double f=phase+j*.66+s*.5;
            double rock=sin(f),forward=cos(f);
            V root=new V((j==0?.171:.111)*s*k,.097*h,.121*j*k);
            V a=new V((j==0?.251:.173)*s*k,(.043+.017*rock)*h,.224*j*k);
            V b,tip;
            if(j==0){
                b=new V((.39+.025*forward)*s*k,.031,.122*s*k);
                tip=new V((.404+.018*rock)*s*k,.019,-(.117+.019*forward)*s*k);
            }else{
                b=new V((.347+.027*rock)*s*k,.03,(.275+.026*forward)*j*k);
                tip=new V((.157+.023*forward)*s*k,.019,(.356+.021*rock)*j*k);
            }
            if(flat){
                b=new V(b.x,.031,b.z);
                tip=lerp(tip,new V(root.x,.019,root.z),.185);
            }
            tentacle(j+1+(s+1)*2,root,a,b,tip,flat?.044:.055);
            box(8,tip.x,0,tip.z,.027,.031,.038);
        }
    }
    // 0–7 贴地，8–15 穿隙，16–23 攀岩，24–36 换枝
    static LivingVineRig sample(int frame){
        var model=new LivingVineRig();
        if(frame>=24)model.swing((frame-24)/12.);
        else {
            model.creep(frame%8*.25,frame>=8 && frame<16);
            if(frame>=16)model.faces.replaceAll(f->new Face(wall(f.a),wall(f.b),wall(f.c),wall(f.d),
                    new V(f.normal.x,f.normal.z,-f.normal.y),f.u,f.v,f.w,f.h));
        }
        return model;
    }
    private static V wall(V p){return new V(p.x,.45+p.z,.46-p.y);}
}
