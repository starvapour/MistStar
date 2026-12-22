package cn.miststar;

import java.util.*;

/** MC cuboids, Y up and +Z forward. Five articulated digits around an open palm. */
final class HandInsectRig {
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
            int w=Math.clamp(Math.round(right.len()*78),1,15),h=Math.clamp(Math.round(up.len()*78),1,15);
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
    private void hand(int frame){
        boolean cling=frame>=8 && frame<16,shock=frame>=16;
        double phase=frame%8*Math.PI*.25;
        double lift=shock?.003*(1+Math.cos(phase*3)):.002*(1+Math.sin(phase));
        // 掌缘分别建模，让掌心从正反面都能透过
        double y=.021+lift;
        box(0,-.041,y,.009,.045,.032,.107);
        box(1,.038,y,.003,.049,.034,.117);
        box(1,-.004,y+.001,.042,.047,.029,.036);
        box(2,.001,y+.003,-.039,.051,.0286,.041);
        box(3,-.049,y+.004,.013,.035,.027,.039);
        box(4,.043,y+.004,.014,.023,.036,.067);
        box(5,-.026,y+.008,-.006,.014,.03,.048);
        box(5,.013,y+.009,.011,.011,.02,.029);
        box(6,.007,y+.007,-.026,.023,.025,.019);
        box(2,0,y+.004,-.065,.061,.027,.039);
        box(5,0,y+.006,-.082,.045,.021,.012);
        box(4,-.052,y+.012,.037,.015,.025,.052);
        for(int k=0;k<14;k++){
            int s=k%2==0?-1:1;
            double x=s*(.031+.007*(k%4)),z=-.047+k*.0073;
            V a=new V(x,y+.03,z);
            link(k%3==0?7:8,a,a.add(new V(.0015*s,.006+.002*(k%5),-.004)),.0045);
        }
        // 五指分为三节，外侧短指与其余四指分开收扣
        for(int j=0;j<5;j++){
            double x=new double[]{-.046,-.018,.009,.034,.055}[j];
            double z=new double[]{.051,.051,.047,.044,.015}[j];
            double tipX=new double[]{-.063,-.026,.009,.047,.091}[j];
            double tipZ=new double[]{.13,.16,.15,.126,.064}[j];
            double arc=Math.max(0,Math.sin(phase+j*2.18));
            double raise=shock?.012*arc:cling?.004*arc:.009*arc;
            double width=j==4?.023:j==3?.015:.018;
            V root=new V(x,y+.019,z);
            V middle=new V(x*.55+tipX*.45,.04+raise,z*.58+tipZ*.42);
            V joint=new V(x*.25+tipX*.75,.027+raise,z*.27+tipZ*.73);
            V tip=new V(tipX,.008+raise,tipZ+.004*Math.sin(phase+j));
            if(cling){
                middle=new V(middle.x,.033,middle.z);
                joint=new V(joint.x,.009+raise,joint.z);
                tip=new V(tip.x,-.024+raise,joint.z+.008);
            }
            link(j%2==0?2:1,root,middle,width);
            link(j%2==0?4:3,middle,joint,width*.82);
            link(j==1?4:0,joint,tip,width*.61);
            box(2,middle.x,middle.y-.008,middle.z,.017,.017,.018);
            box(4,joint.x,joint.y-.006,joint.z,.014,.014,.013);
            box(3,tip.x,tip.y-.008,tip.z,.011,.011,.012);
        }
        // 末端触丝分三层散开，向后拖行或向内缠绕
        for(int i=0;i<36;i++){
            int strand=i%12,layer=i/12;
            double wave=Math.sin(i*.9+phase*(shock?3:1));
            double x=(strand-5.5)*.0034;
            V root=new V(x,y+.01+.005*layer,-.082);
            V mid=new V(x*1.44+.003*wave,.017+.006*layer,-.111-.002*wave);
            V tip=new V(x*2.16+.005*wave,.008+.0055*layer+.003*wave,-.133-.005*(i%5)-.003*wave);
            if(cling){
                mid=new V(x*1.4,-.009+.005*layer,-.111-.002*wave);
                tip=new V(x*2.1+.004*wave,-.04-.006*(i%4),-.112+.006*layer+.005*wave);
            }
            link(layer==1?6:9,root,mid,.0034);
            link(i%4==0?10:11,mid,tip,.0026);
        }
    }
    static HandInsectRig sample(int frame){
        var model=new HandInsectRig();
        model.hand(frame);
        if(frame>=8 && frame<16)model.faces.replaceAll(f->new Face(up(f.a),up(f.b),up(f.c),up(f.d),
                new V(f.normal.x,f.normal.z,-f.normal.y),f.u,f.v,f.w,f.h));
        return model;
    }
    private static V up(V p){return new V(p.x,.162+p.z,-p.y);}
}
