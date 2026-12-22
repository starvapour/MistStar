package cn.miststar;

import java.util.ArrayList;
import java.util.List;

// 负 Z 朝前，正 Y 朝下，吻端至叉尾共二十四个模型单位
public final class CannonLobeFishGeometry {
    private CannonLobeFishGeometry() {}
    public static final int ATLAS_W=64, ATLAS_H=32, CYCLE=40;
    public static final float BLOCK_PER_UNIT=1f/48;
    public static final String TEXTURE="miststar:textures/entity/cannon_lobe_fish.png";

    public record V(float x,float y,float z) {
        V minus(V p) { return new V(x-p.x,y-p.y,z-p.z); }
        V cross(V p) { return new V(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x); }
        V unit() {
            float n=(float)Math.sqrt(x*x+y*y+z*z);
            return new V(x/n,y/n,z/n);
        }
        V yaw(float pivot,float angle) {
            float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
            return new V(x*c+(z-pivot)*s,y,pivot+(z-pivot)*c-x*s);
        }
    }
    public record Patch(int u,int v,int w,int h) {}
    public record Face(V a,V b,V c,V d,V normal,Patch uv,boolean flip,int lobe) {}
    public record Pose(List<Face> faces) {}

    private static final Patch FLANK=new Patch(0,0,12,6), BACK=new Patch(0,7,12,4), BELLY=new Patch(0,12,12,3);
    private static final Patch CHEEK=new Patch(13,0,6,5), SNOUT=new Patch(20,0,4,3), LIP=new Patch(25,0,3,3);
    private static final Patch GILL=new Patch(29,0,4,5), RUMP=new Patch(34,0,6,5), STEM=new Patch(41,0,5,3);
    private static final Patch RIDGE=new Patch(47,0,6,4), CHIN=new Patch(54,0,4,4), EDGE=new Patch(59,0,4,4);
    private static final Patch ROOT=new Patch(13,7,6,6), BULGE=new Patch(20,7,6,6), TIP=new Patch(27,7,4,4);
    private static final Patch EYE=new Patch(32,7,5,5), SOCKET=new Patch(38,7,4,4);
    private static final Patch FORK=new Patch(0,16,6,6), DORSAL=new Patch(7,16,7,3);
    private static final Patch ANAL=new Patch(16,16,5,3), PECTORAL=new Patch(22,16,6,4);

    private static final float[] ROW={-4.14f,-.92f,2.11f};
    private static final float[] DEPTH={1.80f,1.97f,1.62f};
    private static final float[] LEVEL={.06f,-.21f,-.08f};
    private static final float SKIN=2.8f;

    // 发射点和最外一层表皮共用锚点，左右各三枚
    public static V nozzle(float age,int index) {
        int i=Math.abs(index)-1;
        float rise=DEPTH[i]+.065f*(float)Math.sin(age*Math.TAU/CYCLE+i*.72);
        return new V(Math.copySign(SKIN+rise,index),LEVEL[i],ROW[i]);
    }

    private static final class Rig {
        final List<Face> faces=new ArrayList<>(256);
        final float beat,base,tail;
        int joint,lobe;
        Rig(float age) {
            beat=(float)(age*Math.TAU/CYCLE);
            base=.205f*(float)Math.sin(beat-.68f);
            tail=.345f*(float)Math.sin(beat-1.44f);
        }
        V point(float x,float y,float z) {
            V p=new V(x,y,z);
            if (joint==2) p=p.yaw(8.40f,tail);
            return joint==0?p:p.yaw(5.18f,base);
        }
        void face(V a,V b,V c,V d,Patch tile,boolean flip) {
            faces.add(new Face(a,b,c,d,b.minus(a).cross(c.minus(a)).unit(),tile,flip,lobe));
        }
        void box(float w,float y,float z,float h,float d,Patch side,Patch rim) {
            box(-w/2,y,z,w,h,d,side,rim);
        }
        void box(float x,float y,float z,float w,float h,float d,Patch side,Patch rim) {
            var p=new V[8];
            for (int i=0;i<8;i++) p[i]=point(x+(i&1)*w,y+((i>>1)&1)*h,z+((i>>2)&1)*d);
            face(p[0],p[4],p[6],p[2],side,false);
            face(p[5],p[1],p[3],p[7],side,true);
            face(p[0],p[1],p[5],p[4],rim,false);
            face(p[6],p[7],p[3],p[2],rim,false);
            face(p[1],p[0],p[2],p[3],rim,false);
            face(p[4],p[5],p[7],p[6],rim,false);
        }
        void side(int sign,float inner,float outer,float y,float z,float h,float d,Patch tile,Patch rim) {
            box(sign<0?-outer:inner,y,z,outer-inner,h,d,tile,rim);
        }
        void fin(float y,float z,float h,float d,Patch tile) {
            face(point(0,y,z),point(0,y,z+d),point(0,y+h,z+d),point(0,y+h,z),tile,false);
        }
        void breast(int sign) {
            float swing=(float)Math.sin(beat*2+sign*.35);
            float x=sign*(4.27f+.36f*swing),y=3.65f-.32f*swing;
            face(point(sign*2.41f,1.49f,-6.19f),point(sign*2.41f,1.49f,-3.41f),
                    point(x,y,-2.04f),point(x,y,-4.82f),PECTORAL,false);
        }
        void swell(float age,int index) {
            lobe=index;
            var p=nozzle(age,index);
            int sign=Integer.signum(index);
            float x=Math.abs(p.x),y=p.y,z=p.z;
            float r=switch(Math.abs(index)) { case 1->1.42f; case 2->1.54f; default->1.30f; };
            // 十字交错的皮褶逐阶收口，外层随同一肉瘤独立压回
            side(sign,2.68f,x-.77f,y-r,z-r*.72f,r*2,r*1.44f,ROOT,ROOT);
            side(sign,2.69f,x-.81f,y-r*.70f,z-r,r*1.40f,r*2,ROOT,ROOT);
            side(sign,x-.92f,x-.28f,y-r*.78f,z-r*.79f,r*1.56f,r*1.58f,BULGE,ROOT);
            side(sign,x-.37f,x,y-r*.47f,z-r*.48f,r*.94f,r*.96f,TIP,BULGE);
            lobe=0;
        }
    }

    public static Pose sample(float age) {
        var r=new Rig(age);
        // 背脊叠接宽腹，收窄的鳃盖和下颌在正面保留暗色口缝
        r.box(5.6f,-2.43f,-6.36f,4.96f,10.31f,FLANK,EDGE);
        r.box(4.60f,-3.18f,-5.41f,.94f,8.60f,BACK,RIDGE);
        r.box(3.08f,-3.59f,-4.02f,.62f,6.14f,RIDGE,RIDGE);
        r.box(4.48f,2.29f,-5.78f,.98f,8.20f,BELLY,CHIN);
        r.box(3.36f,3.04f,-4.65f,.59f,5.69f,BELLY,CHIN);
        r.box(4.51f,-2.02f,-9.71f,4.07f,3.68f,CHEEK,EDGE);
        r.box(3.44f,-2.65f,-8.27f,.83f,3.11f,BACK,RIDGE);
        r.box(3.64f,-1.31f,-11.04f,2.28f,1.55f,SNOUT,CHEEK);
        r.box(2.98f,-.51f,-11.80f,.84f,.96f,SNOUT,SNOUT);
        r.box(3.07f,.61f,-11.58f,.73f,1.02f,LIP,LIP);
        r.box(3.68f,1.14f,-10.36f,1.07f,4.70f,CHIN,CHIN);
        r.box(3.42f,2.10f,-8.57f,.63f,3.18f,BELLY,CHIN);
        for (int s:new int[]{-1,1}) {
            r.side(s,2.11f,2.47f,-1.97f,-8.93f,2.26f,2.17f,SOCKET,EDGE);
            r.side(s,2.39f,2.63f,-1.76f,-8.75f,1.72f,1.71f,EYE,SOCKET);
            r.side(s,2.16f,2.88f,-1.89f,-6.91f,3.92f,1.11f,GILL,EDGE);
            for (int i=1;i<=3;i++) r.swell(age,s*i);
            r.breast(s);
        }
        r.fin(-4.69f,-2.81f,1.87f,5.91f,DORSAL);
        r.fin(1.79f,2.07f,2.20f,3.64f,ANAL);
        r.box(4.40f,-2.02f,3.67f,4.11f,2.15f,RUMP,EDGE);
        r.box(3.45f,-2.57f,3.06f,.82f,1.84f,RIDGE,RIDGE);
        r.joint=1;
        r.box(2.89f,-1.53f,5.38f,3.05f,1.86f,RUMP,EDGE);
        r.box(1.73f,-1.03f,6.90f,2.04f,1.97f,STEM,EDGE);
        r.joint=2;
        r.box(1.08f,-.73f,8.39f,1.47f,1.09f,STEM,EDGE);
        r.fin(-2.61f,8.93f,5.11f,3.27f,FORK);
        return new Pose(List.copyOf(r.faces));
    }

    static float recoil(float x,int index) {
        float anchor=Math.copySign(SKIN,index);
        return anchor+(x-anchor)*.38f;
    }
}
