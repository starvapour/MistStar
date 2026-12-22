package cn.miststar;

import java.util.ArrayList;
import java.util.List;

public final class PrismaticReefSharkGeometry {
    private PrismaticReefSharkGeometry() {}
    public static final int ATLAS=128,CYCLE=56;
    public static final float SCALE=1;
    public static final String TEXTURE="miststar:textures/entity/prismatic_reef_shark.png";
    public record Vec(float x,float y,float z) {
        Vec sub(Vec p) { return new Vec(x-p.x,y-p.y,z-p.z); }
        Vec cross(Vec p) { return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x); }
        Vec unit() {
            float n=(float)Math.sqrt(x*x+y*y+z*z);
            return new Vec(x/n,y/n,z/n);
        }
        Vec yaw(float hinge,float angle) {
            float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
            return new Vec(c*x+s*(z-hinge),y,hinge+c*(z-hinge)-s*x);
        }
    }
    public record Quad(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h) {
        public Vec normal() { return b.sub(a).cross(c.sub(a)).unit(); }
    }
    public record State(List<Quad> faces) {}
    public record Tint(float red,float green,float blue) {}
    private static final Tint WHITE=new Tint(1,1,1);
    static Tint skinTint(Quad f,Vec light,Vec view,float share,float phase) {
        if (f.v()!=0 || f.u()>35) return WHITE;
        float t=share*(.5f+.5f*(float)Math.sin(phase*5+view.x*2+f.u*.17));
        return new Tint(1-.17f*t,1-.08f*(share-t),1-.15f*(share-t));
    }

    private static final class Rig {
        final List<Quad> faces=new ArrayList<>(156);
        final float shoulder,base,tail,tip,bank;
        Rig(float age,float power) {
            double a=age*Math.PI*2/CYCLE;
            shoulder=(float)Math.sin(a)*power*.055f;
            base=(float)Math.sin(a-.75)*power*.16f;
            tail=(float)Math.sin(a-1.38)*power*.24f;
            tip=(float)Math.sin(a-2.1)*power*.32f;
            bank=.29f+.085f*(float)Math.sin(a+.25)*power;
        }
        Vec point(float x,float y,float z,int part) {
            if (part==4) {
                float d=Math.abs(x)-4;
                z+=d*.55f;
                y+=d*bank;
            }
            Vec p=new Vec(x,y,z);
            if (part==3) p=p.yaw(14,tip);
            if (part==3 || part==2) p=p.yaw(10,tail);
            if (part>=1 && part<=3) p=p.yaw(3,base);
            return p.yaw(0,shoulder);
        }
        // 两侧共享同一段头尾坐标，顶面、腹面与断面另占色块
        void box(int part,float x,float y,float z,int w,int h,int l,int u,int v,int top,int bottom,int front) {
            Vec a=point(x,y,z,part),b=point(x+w,y,z,part),c=point(x+w,y+h,z,part),d=point(x,y+h,z,part);
            Vec e=point(x,y,z+l,part),f=point(x+w,y,z+l,part),g=point(x+w,y+h,z+l,part),i=point(x,y+h,z+l,part);
            faces.add(new Quad(a,e,i,d,u,v,l,h));
            faces.add(new Quad(f,b,c,g,u+l,v,-l,h));
            faces.add(new Quad(a,b,f,e,top,64,w,l));
            faces.add(new Quad(i,g,c,d,bottom,64,w,l));
            faces.add(new Quad(b,a,d,c,front,84,w,h));
            faces.add(new Quad(e,f,g,i,top,84,w,h));
        }
    }
    public static State sample(float age,float power) {
        Rig r=new Rig(age,power);
        // 吻、头和下颌
        r.box(0,-3.5f,-1,-21,7,3,3,0,0,0,24,36);
        r.box(0,-4,-3,-18,8,7,9,5,0,0,24,48);
        r.box(0,-3,2,-20,6,2,2,14,0,24,24,24);
        // 肩部与相互咬合的尾柄
        r.box(0,-4.5f,-4,-9,9,9,13,18,0,0,24,60);
        r.box(1,-3.5f,-3,3,7,7,8,32,0,0,24,12);
        r.box(2,-2,-1.5f,10,4,4,5,41,0,12,24,12);
        // 背鳍前缘三阶，后侧短鳍
        r.box(0,-.5f,-6,-5,1,2,7,0,12,12,12,12);
        r.box(0,-.5f,-8,-3,1,2,5,8,12,12,12,12);
        r.box(0,-.5f,-9,-1,1,1,3,14,12,12,12,12);
        r.box(2,-.5f,-3,11,1,2,3,18,12,12,12,12);
        // 上长下短的叉尾
        r.box(3,-1,-3,14,2,6,4,0,19,12,12,12);
        r.box(3,-.5f,-5,15,1,2,5,4,19,12,12,12);
        r.box(3,-.5f,-7,17,1,2,4,9,19,12,12,12);
        r.box(3,-.5f,-8,19,1,1,2,13,19,12,12,12);
        r.box(3,-.5f,3,15,1,2,5,16,19,12,12,12);
        r.box(3,-.5f,5,17,1,2,4,21,19,12,12,12);
        for (int side:new int[]{-1,1}) {
            r.box(4,side<0?-8:4,1,-6,4,1,6,0,28,72,84,12);
            r.box(4,side<0?-12:8,1,-4,4,1,4,7,28,76,88,12);
            r.box(1,side<0?-6:3,2,6,3,1,3,12,28,72,84,12);
        }
        return new State(List.copyOf(r.faces));
    }
}
