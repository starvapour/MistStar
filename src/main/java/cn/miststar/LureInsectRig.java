package cn.miststar;

import java.util.*;

/** MC cuboids, Y up and +Z forward. Seven overlapping plates above the abdomen. */
final class LureInsectRig {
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
            int w=Math.clamp(Math.round(right.len()*17),1,15),h=Math.clamp(Math.round(up.len()*17),1,15);
            faces.add(new Face(p,points[side[1]],points[side[2]],points[side[3]],n,16*(tile%4),16*(tile/4),w,h));
        }
    }
    private void box(int m,double x,double y,double z,double w,double h,double d){
        solid(m,new V(x-w*.5,y,z-d*.5),X.mul(w),Y.mul(h),Z.mul(d));
    }
    private void link(int tile,V a,V b,double width){
        V along=b.sub(a).unit(),lateral=(Math.abs(along.y)>.8?Z:Y).cross(along).unit(),up=along.cross(lateral);
        double lap=width*.17;
        solid(tile,a.sub(lateral.add(up).mul(width*.5)).sub(along.mul(lap)),
                lateral.mul(width),up.mul(width),b.sub(a).add(along.mul(2*lap)));
    }
    private void leg(int s,int j,double gait){
        double cycle=gait*Math.PI*2+(s>0?Math.PI:0)+(j==0?Math.PI:0);
        double lift=Math.max(0,Math.sin(cycle))*.086;
        double stride=.077*Math.cos(cycle);
        double z=j*.43;
        V hip=new V(.40*s,.53,z*.83);
        V knee=new V((j==0?.69:.595)*s,.334+lift*.46,z+stride*.24);
        V heel=new V((j==0?.815:.644)*s,.093+lift,z+stride);
        link(7,hip,knee,.108);
        link(8,knee,heel,.077);
        box(6,knee.x,knee.y-.056,knee.z,.116,.117,.111);
        box(9,heel.x,lift,heel.z+.015,.097,.1,.115);
        box(10,heel.x,lift+.006,heel.z+.083,.084,.049,.045);
    }
    private void shell(int j,double t,double bob){
        // 甲片沿纵向依次松开，内层延伸进相邻甲片下方
        int i=j+3;
        double z=j*(.186+.022*t),f=Math.abs(j);
        double outer=new double[]{.476,.622,.731,.779,.75,.645,.481}[i];
        double y=new double[]{1.239,1.404,1.529,1.576,1.519,1.365,1.213}[i]+bob;
        double d=.179+.007*t,w=outer*2;
        int tint=j==0?0:j%2==0?1:2;
        box(5,0,.711+.016*f+bob,z,w-.138,y-1.092-bob,d+.042);
        box(tint,0,y-.171,z,w*.54,.171,d);
        box(3,0,y-.006,z-.011,w*.42,.012,.119);
        box(2,0,y-.282,z,w*.762,.17,d-.007);
        box(1,0,y-.405,z,w*.889,.167,d-.013);
        box(2,0,y-.538,z,w*.972,.17,d-.024);
        for(int s:new int[]{-1,1}){
            box(tint,(outer-.063)*s,.744+.011*f+bob,z,.125,y-1.111-.011*f-bob,d-.031);
            box(4,(outer-.042)*s,.687+.015*f+bob,z,.12,.087,d+.004);
            box(6,(outer-.051)*s,.64+.015*f+bob,z,.079,.052,d-.03);
            if(Math.abs(j)==2 || j==0){
                double px=(outer*.744)*s;
                box(11,px,y-.303,z-.013,.113,.092,.109);
                box(4,(outer*.797)*s,y-.329,z+.021,.081,.072,.084);
            }
            box(3,(outer*.534)*s,y-.173,z+.014,.041,.116,.096);
        }
    }
    private void head(double y,double t){
        box(7,0,y+.567,.574,.639,.404,.301);
        box(8,0,y+.657,.725,.511,.296,.158);
        box(6,0,y+.544,.727,.356,.142,.142);
        box(10,0,y+.598,.804,.235,.055,.028);
        box(9,0,y+.561,.811,.19,.043,.034);
        box(2,0,y+.906,.676,.547,.107,.186);
        box(1,0,y+.996,.672,.443,.052,.155);
        for(int s:new int[]{-1,1}){
            box(7,.242*s,y+.679,.739,.156,.197,.123);
            box(11,.227*s,y+.702,.795,.132,.164,.076);
            box(12,.222*s,y+.715,.826,.103,.14,.039);
            box(13,.222*s-.022,y+.796,.847,.046,.043,.022);
            box(14,.222*s+.024,y+.737,.845,.027,.028,.017);
            V a=new V(.111*s,y+.889,.776),b=new V(.124*s,y+.982,.825),c=new V(.207*s,y+1.025+.027*t,.861);
            link(9,a,b,.034);link(10,b,c,.031);
            box(15,c.x,c.y-.028,c.z,.059,.059,.052);
        }
    }
    // 每帧采样一组交替支足，背甲的伸缩不改变碰撞外沿
    static LureInsectRig sample(int frame){
        var model=new LureInsectRig();
        double t=frame/8/6.,g=(frame%8)/8.;
        double y=.013*Math.cos(g*Math.PI*4)+.009*t;
        model.box(7,0,.349+y,0,1.068,.511,.976);
        model.box(6,0,.442+y,0,1.278,.462,.787);
        model.box(8,0,.295+y,0,.851,.149,.827);
        model.box(7,0,.513+y,-.561,.741,.475,.258);
        for(int j=-3;j<=3;j++)model.shell(j,t,y);
        model.head(y,t);
        for(int s:new int[]{-1,1})for(int j=-1;j<=1;j++)model.leg(s,j,g);
        return model;
    }
}
