package cn.miststar;

import cn.miststar.DarkeyeVaultRunnerGeometry.*;

final class DarkeyePose {
    private DarkeyePose(){}
    static final int FRAMES=52,REST=0,RUN=6,AWAKE=18,ROLL=21,RAISE=33,FIRE=41,LOWER=44;
    static final double UNIT=.02135;
    record Pose(V[] points,V[] normals,V outlet) {}
    private static V turn(V p,double x,double y,double z,double angle){
        double c=Math.cos(angle),s=Math.sin(angle);
        return new V(x+(p.x()-x)*c-(p.y()-y)*s,y+(p.x()-x)*s+(p.y()-y)*c,p.z());
    }
    private static V raise(V p,double y,double z,double amount){
        double c=Math.cos(amount),s=Math.sin(amount);
        return new V(p.x(),y+(p.y()-y)*c+(p.z()-z)*s,z-(p.y()-y)*s+(p.z()-z)*c);
    }
    static double tailAngle(int frame){
        if(frame<RAISE)return 0;
        return 1.33*(frame>=LOWER?(FRAMES-frame-1)/8.0:frame<FIRE?(frame-RAISE+1)/8.0:1);
    }
    static Pose build(int frame){
        boolean nap=frame<RUN,run=frame>=RUN && frame<AWAKE,flip=frame>=ROLL && frame<RAISE;
        double phase=flip?(frame-ROLL+1)/12.0:0;
        var base=DarkeyeVaultRunnerGeometry.frame((float)phase);
        int count=base.positions().size();
        var points=new V[count];
        var normals=new V[count];
        double lift=tailAngle(frame);
        double rotation=2*Math.PI*(phase-Math.sin(2*Math.PI*phase)/(2*Math.PI));
        double breath=nap?.13*Math.cos(frame*Math.PI/3):0;
        boolean blink=nap || frame>=ROLL && frame<LOWER;
        double floor=Double.POSITIVE_INFINITY;
        V outlet=null;
        for(var face:base.quads())for(int k=0;k<4;k++){
            int i=face.vertex(k);
            if(points[i]!=null)continue;
            var p=base.positions().get(i);
            var n=base.normals().get(i);
            var surface=face.surface();
            boolean foot=surface==Surface.SOLE,leg=surface==Surface.LEG;
            // 伏卧时腹部沉到折叠的四肢上，两侧脚掌前后摊开
            if(nap){
                double bend=foot?0:leg?Math.clamp((p.y()-.55)/6.4,0,1):1;
                double fold=foot?1:leg?1-bend:0;
                p=p.add(new V(Math.signum(p.x())*.67*fold,(-4.28+breath)*bend,Math.signum(p.z())*1.82*fold));
            }else if(run){
                double wave=(frame-RUN)*Math.PI/6+(p.x()*p.z()<0?Math.PI:0);
                double move=foot?1:leg?Math.clamp((6.96-p.y())/5.95,0,1):0;
                double up=Math.max(0,Math.sin(wave));
                double bob=.20*Math.sin(wave)*Math.sin(wave);
                p=p.add(new V(0,1.22*up*move+bob*(1-move),1.88*Math.cos(wave)*move));
            }
            if(surface==Surface.EYE && blink){
                double center=10.09+(nap?-4.28+breath:0);
                if(flip)center+=base.lift()+15.5*Math.sin(.123*Math.cos(Math.PI*phase)*Math.pow(Math.sin(Math.PI*phase),2));
                p=new V(p.x(),center+(p.y()-center)*.14,p.z());
            }
            // 跃起时整身翻转，落地之后才举起尾囊
            if(flip){
                p=turn(p,0,7.25+base.lift(),0,rotation);
                n=turn(n,0,0,0,rotation);
            }
            if(surface==Surface.TAIL || surface==Surface.TAIL_SAC){
                p=raise(p,7.61,9.16,lift);
                n=raise(n,0,0,lift);
                if(surface==Surface.TAIL_SAC && base.positions().get(i).z()>24.88 && !flip)outlet=p;
            }
            points[i]=p;
            normals[i]=n;
            floor=Math.min(floor,p.y());
        }
        // 以总长中点对正实体，跃起时掌面离地量与弧线同步
        double offset=(flip?base.lift():0)-floor;
        V delta=new V(0,offset,-3.8);
        for(int i=0;i<count;i++)points[i]=points[i].add(delta).mul(UNIT);
        return new Pose(points,normals,outlet==null?null:outlet.add(delta).mul(UNIT));
    }
}
