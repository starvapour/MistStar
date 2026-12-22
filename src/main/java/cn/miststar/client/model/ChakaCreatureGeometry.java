package cn.miststar.client.model;

import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;

/** Chaka • ground display. Model units are 1/64 block; +Y up, -Z forward. */
public final class ChakaCreatureGeometry {
    public static final int ATLAS=256;
    public static final float MODEL_SCALE=.25f;
    public record Box(String id,String motif,int u,int v,int w,int h,int d,
                      double x,double y,double z,double pitch,double yaw,double roll,float span,boolean visible) {
        public Box(String id,String motif,int u,int v,int w,int h,int d,
                   double x,double y,double z,double pitch,double yaw,double roll) {
            this(id,motif,u,v,w,h,d,x,y,z,pitch,yaw,roll,1,true);
        }
    }
    private int u,v,row;
    private final List<Box> all = new ArrayList<>();
    private void add(String id,String motif,int w,int h,int d,double x,double y,double z,
                     double pitch,double yaw,double roll) {
        int span=2*(w+d);
        if(u+span>ATLAS){u=0;v+=row;row=0;}
        if(v+h+d>ATLAS)throw new IllegalStateException("UV "+id);
        all.add(new Box(id,motif,u,v,w,h,d,x,y,z,pitch,yaw,roll));
        row=max(row,d+h);u+=span;
    }
    private void cube(String id,String motif,int w,int h,int d,double x,double y,double z){
        add(id,motif,w,h,d,x,y,z,0,0,0);
    }
    // A blade pivots about its buried heel using Rz(roll) Ry(yaw) Rx(pitch)
    private void blade(String id,String motif,int w,int h,int d,double x,double y,double z,
                       double pitch,double yaw,double roll,double bury){
        double t=h*.5-bury;
        add(id,motif,w,h,d,x+t*(cos(roll)*sin(yaw)*sin(pitch)-sin(roll)*cos(pitch)),
            y+t*(sin(roll)*sin(yaw)*sin(pitch)+cos(roll)*cos(pitch)),
            z+t*cos(yaw)*sin(pitch),pitch,yaw,roll);
    }
    /** phase in radians; listen, bloom and cooling each in [0,1]. All feet stay planted. */
    public static List<Box> pose(double phase,double listen,double bloom,double cooling){
        return pose(phase,listen,bloom,cooling,2,0);
    }
    public static List<Box> pose(double phase,double listen,double bloom,double cooling,int count,double glide){
        ChakaCreatureGeometry g=new ChakaCreatureGeometry();
        g.make(phase,clamp(listen,0,1),clamp(bloom,0,1),clamp(cooling,0,1));
        g.joints(phase,count,clamp(cooling,0,1));
        g.spread(.32*sin(phase),clamp(glide,0,1));
        return List.copyOf(g.all);
    }
    // Keep all baked UV slots stable across both counts and through the fold
    private void joints(double phase,int count,double hot) {
        double y=20+.32*sin(phase);
        for(int i=0;i<3;i++){
            int h=i==1?9:7;
            double z=-3.7+4.45*i,p=.59-.47*hot+.025*sin(phase+i);
            for(int j=0;j<4;j++){
                double along=1.9+j*(h-3.55)/(count-1);
                int w=j==3?3:4;
                all.add(new Box("joint"+i+"_"+j,"bone",j==3?16:0,144,w,1,3,
                        0,y+along*cos(p),z+along*sin(p),p,0,0,1,j<count));
            }
        }
    }
    // Rotate each complete limb about its shoulder or hip and stretch the web between the two
    private void spread(double b,double glide) {
        for(int s:new int[]{-1,1}){
            String side=s<0?"l_":"r_";
            double roll=s*1.40*glide,anchor=14.45+b;
            for(int i=0;i<all.size();i++){
                var q=all.get(i);
                if(!q.id.startsWith(side)) continue;
                if(q.id.endsWith("_fold")){
                    if(glide>.12) all.set(i,new Box(q.id,q.motif,q.u,q.v,q.w,q.h,q.d,q.x,q.y,q.z,q.pitch,q.yaw,q.roll,1,false));
                    continue;
                }
                int limb=q.id.startsWith(side+"fore_")?-1:q.id.startsWith(side+"hind_")?1:0;
                if(limb==0 || glide==0) continue;
                double x=q.x-s*6,y=q.y-anchor,dx=x*cos(roll)-y*sin(roll);
                double yaw=-s*limb*.29*glide;
                double pivot=limb<0?-8:7.3,dz=q.z-pivot;
                all.set(i,new Box(q.id,q.motif,q.u,q.v,q.w,q.h,q.d,s*6+dx*cos(yaw)+dz*sin(yaw),
                        anchor+x*sin(roll)+y*cos(roll)+4*glide*(1-glide),pivot+dz*cos(yaw)-dx*sin(yaw),
                        q.pitch,yaw,q.roll+roll,1,true));
            }
            double angle=roll-s*PI*.5;
            float scale=(float)(.21+.79*glide);
            double offset=0;
            int u=0;
            // The membrane bows up under load while its leading and trailing edges meet the limbs
            for(int j=0;j<5;j++){
                int w=j<2?4:5-j;
                int d=switch(j){case 0->16;case 1->18;case 2->20;case 3->19;default->16;};
                double extent=(offset+w*.5)*scale;
                double a=1.18*glide*sin(PI*offset/14),c=1.18*glide*sin(PI*(offset+w)/14);
                double bow=(a+c)*.5;
                float width=(float)(hypot(w*scale,c-a)/w);
                all.add(new Box(side+"web"+j,"membrane",u,160,w,1,d,
                        s*(5.85+extent*cos(angle))-bow*sin(angle),anchor+s*extent*sin(angle)+bow*cos(angle),
                        -.4,0,0,angle+s*atan2(c-a,w*scale),width,glide>.12));
                offset+=w;
                u+=2*(w+d);
            }
        }
    }
    private void make(double t,double alert,double bloom,double hot) {
        double b=.32*sin(t),n=b+.55*alert+.25*sin(t+.7);
        cube("mantle","coat",15,14,22,0,14+b,0);
        cube("belly","cream",12,6,18,0,9.7+b,-.5);
        cube("bib","cream",13,11,11,0,13.1+b,-8);
        cube("neck","coat",14,12,9,0,16+b,-8.2);
        cube("head","face",16,14,13,0,19+n,-14);
        cube("muzzle","cream",9,6,6,0,16+n,-20);
        cube("nose","nose",4,2,2,0,17.5+n,-22.6);
        for(int s:new int[]{-1,1}){
            String k=s<0?"l_":"r_";
            cube(k+"cheek","cheek",5,5,8,s*6.2,15+n,-16.4);
            cube(k+"orb","eye",5,6,5,s*5.55,20+n,-19.0);
            add(k+"brow","aqua",5,2,3,s*5.6,23.5+n,-19,.08,0,.14*s);
            double e=.18+.04*sin(t*3+s)-.08*alert;
            double tilt=.22+.12*sin(t*2+s)-.1*alert;
            double x=s*4.8,y=25+n,z=-12;
            blade(k+"pinna","plume",3,19,3,x,y,z,tilt,0,-s*e,1);
            blade(k+"sun","sun",2,17,2,x+s*.65,y,z-.9,tilt-.11,0,-s*(e+.13+alert*.19),1);
            blade(k+"teal","aqua",3,16,2,x+s*.4,y,z-1.1,tilt-.05,0,-s*(e-.08-alert*.055),1);
            blade(k+"rose","rose",3,14,2,x+s*1.0,y,z+.65,tilt+.1,0,-s*(e+.26+alert*.25),1);
            blade(k+"quill","quill",2,12,2,x-s*.7,y,z+1,tilt+.18,0,-s*(e-.11),1);
            blade(k+"fold","fold",2,6,14,s*6.75,15.3+b,0,0,0,-s*(2.65-.08*sin(t)),.65);
            for(int a:new int[]{-1,1}){
                String j=k+(a<0?"fore_":"hind_");
                double l=a<0?-8:7.3,px=s*6;
                cube(j+"thigh","leg",a<0?5:7,a<0?10:12,a<0?6:8,px,10.8+b,l);
                cube(j+"ankle","aqua",4,7,4,px,5.6,l-.35);
                cube(j+"paw","cream",5,3,7,px,1.5,l-.25);
                for(int i=0;i<2;i++){
                    add(j+"scale"+i,"scale",2,5,2,s*(a<0?8.4:9.35),10+b,l-1+i*2.3,.1+.06*sin(t*2+i),0,-s*.13);
                    cube(j+"toe"+i,"toe",2,2,3,px-1.16+i*2.32,1,l-5.25);
                }
            }
        }
        for(int i=0;i<3;i++){
            double z=-3.7+4.45*i,y=20+b,p=.59-.47*hot+.025*sin(t+i);
            int h=i==1?9:7;
            blade("fin"+i,"fin",i==1?9:7,h,2,0,y,z,p,0,0,1);
            blade("crest"+i,"tip",3,3,2,0,y+(h-1.55)*cos(p),z+(h-1.55)*sin(p),p,0,0,.4);
        }
        add("stem","coat",5,16,5,0,16+b,15.90,1.05,0,0);
        cube("calyx","aqua",6,5,6,0,19+b,22.7);
        double sweep=.3*sin(t),y=20+b;
        for(int i=0;i<6;i++){
            double a=PI*i/3+sweep;
            blade("petal"+i,i%2==0?"petal":"rose",4,11,2,
                2.25*sin(a),y,22.7+2.25*cos(a),-.065+1.055*bloom,a,0,1);
        }
        for(int i=0;i<3;i++){
            double a=2*PI*i/3+sweep;
            blade("pollen"+i,"orange",1,13-i,1,.81*sin(a),y-4+4.25*bloom,
                22.7+.78*cos(a),.17*bloom,a+PI*.58,0,1);
        }
    }
}
