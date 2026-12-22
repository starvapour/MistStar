package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Chapter 58. Local +Y down and -Z forward, in half-pixel units. */
final class SluicefishGeometry {
    private SluicefishGeometry() {}
    static final int SWIM=0, WAIT=1, FILL=2, JET=3, CYCLE=24, ATLAS=64;
    static final float UNIT=1f/32;
    static final float MAX_PITCH=12;
    static float lip(int mode) { return mode==JET?13.35f:mode==FILL?11.25f:12.2f; }
    record V(float x,float y,float z) {
        V yaw(float joint,float a) {
            float s=(float)Math.sin(a),c=(float)Math.cos(a);
            return new V(x*c+(z-joint)*s,y,joint+(z-joint)*c-x*s);
        }
        V sub(V q) { return new V(x-q.x,y-q.y,z-q.z); }
        V cross(V q) { return new V(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x); }
        V unit() {
            float l=(float)Math.sqrt(x*x+y*y+z*z);
            return new V(x/l,y/l,z/l);
        }
    }
    record Face(V a,V b,V c,V d,int u,int v,int w,int h,V n) {}
    private static final int SHOULDER=0,HEAD=1,RUMP=2,SPINE=3,THROAT=4,VALVE=5,FIN=6,TAIL=7,
            SCALES=8,TRIM=9,INK=10,IRIS=11,GLINT=12,GILL=13,LIP=14,KEEL=15;
    private static final class Rig {
        final List<Face> faces=new ArrayList<>(300);
        final float spine,tail,fan;
        Rig(float tick,int mode) {
            double t=tick*Math.PI*2/CYCLE;
            float power=mode==SWIM?1:mode==JET?.48f:.17f;
            spine=(float)Math.sin(t)*.22f*power;
            tail=(float)Math.sin(t-.94)*.36f*power;
            fan=(mode==SWIM?.18f:mode==WAIT?.4f:.10f)+(float)Math.cos(t+.35)*.11f;
        }
        V p(int joint,float x,float y,float z) {
            if (joint==3) {
                float d=Math.max(0,Math.abs(x)-3);
                return new V(x,y+d*fan,z+d*.56f);
            }
            V v=new V(x,y,z);
            if (joint==2) v=v.yaw(7.5f,tail);
            return joint>0?v.yaw(3.3f,spine):v;
        }
        void face(V a,V b,V c,V d,int tile,boolean reverse) {
            int u=(tile%4)*16,v=(tile/4)*16;
            faces.add(new Face(a,b,c,d,reverse?u+16:u,v,reverse?-16:16,16,b.sub(a).cross(c.sub(a)).unit()));
        }
        void box(int joint,float x,float y,float z,float w,float h,float depth,int k) {
            box(joint,x,y,z,w,h,depth,k,k,k,k);
        }
        void box(int joint,float x,float y,float z,float w,float h,float depth,int side,int top,int bottom,int end) {
            V a=p(joint,x,y,z),b=p(joint,x+w,y,z),c=p(joint,x+w,y+h,z),d=p(joint,x,y+h,z);
            V e=p(joint,x,y,z+depth),f=p(joint,x+w,y,z+depth),g=p(joint,x+w,y+h,z+depth),i=p(joint,x,y+h,z+depth);
            face(a,e,i,d,side,false); face(f,b,c,g,side,true);
            face(a,b,f,e,top,false); face(i,g,c,d,bottom,false);
            face(b,a,d,c,end,false); face(e,f,g,i,end,false);
        }
    }
    static List<Face> sample(float tick,int mode) {
        Rig r=new Rig(tick,mode);
        boolean full=mode==FILL,jet=mode==JET;
        // Broad head, cheeks, thin nape shield and a compressible throat.
        r.box(0,-3,-3,-7.6f,6,5.8f,5.4f,HEAD,SPINE,THROAT,HEAD);
        r.box(0,-2.4f,-2.03f,-9.25f,4.8f,4.1f,2.1f,HEAD,KEEL,THROAT,VALVE);
        r.box(0,-2.36f,-3.41f,-6.82f,4.72f,.54f,4.17f,TRIM,SPINE,HEAD,TRIM);
        r.box(0,-3.12f,-3.15f,-2.85f,6.24f,5.93f,6.67f,SHOULDER,SPINE,THROAT,HEAD);
        r.box(0,-2.4f,-3.58f,-2.69f,4.8f,.63f,5.48f,SCALES,SPINE,HEAD,TRIM);
        float swell=full?1.24f:jet?-.31f:.26f;
        r.box(0,-2.42f-swell*.32f,1.57f,-6.12f,4.84f+swell*.64f,1.67f+swell,6.54f,THROAT);
        r.box(0,-1.73f,2.1f,-.31f,3.46f,.98f,3.64f,THROAT);
        r.box(1,-2.27f,-2.47f,2.86f,4.54f,4.75f,3.3f,RUMP,SPINE,THROAT,RUMP);
        r.box(1,-1.31f,-1.4f,5.69f,2.62f,2.71f,2.39f,RUMP,KEEL,THROAT,RUMP);
        // Stepped low sail and opposing short anal fin.
        r.box(0,-.37f,-4.4f,-1.33f,.74f,1.04f,4.51f,FIN);
        r.box(0,-.32f,-5.34f,-.56f,.64f,1.22f,2.07f,FIN);
        r.box(1,-.27f,-3.35f,3.47f,.54f,1.28f,2.32f,FIN);
        r.box(1,-.26f,2.01f,3.3f,.52f,1.12f,1.77f,FIN);
        // Upper and lower lobes differ in span and rake, never duplicate the front valve.
        r.box(2,-.58f,-1.97f,7.39f,1.16f,3.79f,2.31f,TAIL);
        r.box(2,-.52f,-3.04f,8.65f,1.04f,2.68f,2.48f,TAIL);
        r.box(2,-.41f,-4.06f,10.11f,.82f,1.94f,2.67f,FIN);
        r.box(2,-.5f,.47f,8.67f,1,2.25f,2.18f,TAIL);
        r.box(2,-.38f,1.82f,9.9f,.76f,1.71f,2.33f,FIN);
        // Lateral armoured gill flaps and independent pectoral blades.
        for (int s:new int[]{-1,1}) {
            float gap=full?.24f:0;
            r.box(0,s<0?-3.36f-gap:2.93f,-2.2f,-4.65f,.43f+gap,3.97f,2.61f,GILL,TRIM,THROAT,HEAD);
            r.box(0,s<0?-3.51f-gap:3.21f+gap,-1.96f,-3.03f,.3f,3.09f,1.28f,SCALES,TRIM,TRIM,GILL);
            r.box(0,s<0?-3.24f:2.84f,-2.13f,-7.41f,.4f,1.99f,2.08f,IRIS);
            r.box(0,s<0?-3.33f:3.21f,-1.94f,-7.15f,.12f,1.54f,1.14f,INK);
            r.box(0,s<0?-3.39f:3.3f,-1.86f,-7.06f,.09f,.57f,.47f,GLINT);
            r.box(0,s<0?-3.24f:2.94f,-2.61f,-7.51f,.3f,.61f,2.65f,TRIM);
            r.box(3,s<0?-5.74f:2.68f,1.09f,-1.77f,3.06f,.61f,3.19f,FIN,FIN,FIN,GILL);
            r.box(3,s<0?-6.62f:4.35f,1.16f,.99f,2.27f,.49f,1.69f,FIN,TAIL,TAIL,FIN);
        }
        // Four projecting lips surround a recessed dark aperture, spreading on intake.
        float tip=-lip(mode), span=full?1.24f:jet?.36f:.62f;
        float w=span+.64f, dep=-8.91f-tip;
        r.box(0,-1.84f,-1.63f,-10.13f,3.68f,3.26f,1.21f,VALVE,TRIM,THROAT,INK);
        r.box(0,-w,-span-.61f,tip,2*w,.61f,dep,VALVE,TRIM,INK,LIP);
        r.box(0,-w,span,tip+.07f,2*w,.61f,dep-.07f,VALVE,INK,THROAT,LIP);
        for(int s:new int[]{-1,1})
            r.box(0,s<0?-w:span,-span,tip+.09f,.64f,2*span,dep-.09f,VALVE,TRIM,INK,LIP);
        return List.copyOf(r.faces);
    }
}
