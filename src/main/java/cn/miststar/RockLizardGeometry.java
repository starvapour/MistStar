package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Small cliff lizard art rig; no entity registration, AI, climbing or combat. */
public final class RockLizardGeometry {
    private RockLizardGeometry() {}
    public static final String ID="rock_lizard";
    public static final int ATLAS=128;
    public static final float SCALE=.17f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,int side,int leg,String link,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    public record V(double x,double y,double z){
        V plus(V b){return new V(x+b.x,y+b.y,z+b.z);}
        V minus(V b){return new V(x-b.x,y-b.y,z-b.z);}
        V scale(double a){return new V(x*a,y*a,z*a);}
        double dot(V b){return x*b.x+y*b.y+z*b.z;}
        double len(){return Math.sqrt(dot(this));}
    }
    public static final double UPPER=2.44, LOWER=2.04;
    private static final class Atlas {
        final int[] horizon=new int[ATLAS];
        final List<Box> staging=new ArrayList<>();
        final List<Section> result=new ArrayList<>();
        void b(String m,float x,float y,float z,int w,int h,int d){
            int width=2*(w+d),height=h+d,u=-1,v=ATLAS;
            for(int t=1;t+width<ATLAS;t++){
                int p=1;for(int j=t;j<=t+width;j++)p=Math.max(p,horizon[j]);
                if(p<v){u=t;v=p;}
            }
            if(u<0||v+height>=ATLAS)throw new IllegalStateException("atlas capacity");
            for(int j=u;j<=u+width;j++)horizon[j]=v+height+1;
            staging.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void end(String n,String pa,int side,int leg,String link){
            result.add(new Section(n,pa,side,leg,link,List.copyOf(staging)));staging.clear();
        }
    }
    private static List<Section> create(){
        var a=new Atlas();
        a.b("back",-2.62f,-4.60f,-3.8f,5,2,8);
        a.b("back",-2.0f,-5.03f,-3.05f,4,1,7);
        a.b("belly",-2.99f,-3.87f,-3.30f,6,2,7);
        a.b("belly",-2.2f,-3.32f,-2.72f,4,2,6);
        a.b("back",-2.20f,-4.35f,3.45f,4,2,2);
        a.b("back",-1.52f,-4.23f,-5.08f,3,2,2);
        a.b("head",-2.37f,-4.48f,-7.49f,5,2,4);
        a.b("head",-1.78f,-4.77f,-8.01f,4,2,3);
        a.b("head",-1.80f,-4.14f,-9.14f,4,1,2);
        a.b("jaw",-1.67f,-3.59f,-8.86f,3,1,3);
        a.b("cheek",-2.04f,-3.86f,-7.36f,4,2,3);
        a.end("trunk","",0,-1,"trunk");
        a.b("tail",-1.37f,-1.13f,-.50f,3,2,3);a.b("tail",-1.08f,-.91f,1.85f,2,2,3);
        a.end("tail_root","trunk",0,-1,"tail");
        a.b("tail",-.96f,-.68f,-.36f,2,1,3);a.b("tail",-.54f,-.57f,2.39f,1,1,4);
        a.end("tail_point","tail_root",0,-1,"tail");
        final String[] names={"left_front","right_front","left_rear","right_rear"};
        for(int i=0;i<4;i++){
            int s=(i%2==0?-1:1);
            a.b("leg",-.79f,-.35f,-.72f,2,3,2);
            a.end(names[i]+"_upper","trunk",s,i,"upper");
            a.b("leg",-.49f,-.24f,-.51f,1,2,1);
            a.end(names[i]+"_lower","trunk",s,i,"lower");
            // Three spreading, individually contoured toes and hooked-tip grips.
            a.b("palm",-.64f,-.49f,-.68f,2,1,2);
            a.b("toe",-1.47f,-.49f,-1.80f,1,1,2);
            a.b("toe",-.18f,-.49f,-2.47f,1,1,2);
            a.b("toe",1.10f,-.49f,-1.81f,1,1,2);
            a.b("claw",-1.48f,-.49f,-2.43f,1,1,1);
            a.b("claw",-.17f,-.49f,-3.09f,1,1,1);
            a.b("claw",1.16f,-.49f,-2.39f,1,1,1);
            a.end(names[i]+"_paw","trunk",s,i,"paw");
        }
        return List.copyOf(a.result);
    }
    public static final List<Section> SECTIONS=create();
    public record Leg(V hip,V knee,V ankle,V paw,float yaw,double lift){}
    /** Independently sampled pose coordinates. The support plane is local y=0. */
    public static Leg leg(int i,float step){
        int side=(i%2==0?-1:1);boolean fore=i<2;
        V hip=new V(side*2.26,-3.18,fore?-2.80:2.86);
        boolean first=i==0||i==3;
        double phase=first?step*2:(step-.5)*2;
        double lift=phase>0&&phase<1?.72*Math.sin(Math.PI*phase):0;
        double swing=phase>0&&phase<1?-.52*Math.sin(Math.TAU*phase)*Math.sin(Math.PI*phase):0;
        V paw=new V(side*(fore?4.67:4.61),-.51-lift,(fore?-3.48:4.12)+swing);
        V ankle=paw.plus(new V(0,-.25,.20));
        V delta=ankle.minus(hip),u=delta.scale(1/delta.len());
        double q=(UPPER*UPPER-LOWER*LOWER+delta.dot(delta))/(2*delta.len());
        double h=Math.sqrt(UPPER*UPPER-q*q);
        V s=new V(side*.63,-.12,fore?.82:-.87);
        V n=s.minus(u.scale(s.dot(u)));n=n.scale(1/n.len());
        V knee=hip.plus(u.scale(q)).plus(n.scale(h));
        return new Leg(hip,knee,ankle,paw,(float)(side*(fore?.22:.30)),lift);
    }
    private static Pose span(V a,V b){
        V d=b.minus(a);
        return new Pose((float)a.x,(float)a.y,(float)a.z,(float)Math.asin(d.z/d.len()),0,(float)Math.atan2(-d.x,d.y));
    }
    public static Pose pose(Section s,float stage){
        if(s.link.equals("trunk"))return new Pose(0,0,0,0,0,0);
        if(s.id.equals("tail_root"))return new Pose(.19f,-3.08f,4.58f,-.03f,(float)(.19+.049*Math.sin(Math.TAU*stage)),.01f);
        if(s.id.equals("tail_point"))return new Pose(.06f,-.13f,3.66f,-.051f,(float)(.23+.036*Math.sin(Math.TAU*stage-.8)),0);
        var k=leg(s.leg,stage);
        if(s.link.equals("upper"))return span(k.hip,k.knee);
        if(s.link.equals("lower"))return span(k.knee,k.ankle);
        return new Pose((float)k.paw.x,(float)k.paw.y,(float)k.paw.z,0,k.yaw,0);
    }
}
