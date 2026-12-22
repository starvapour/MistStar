package cn.miststar;

import java.util.*;

// Metres, positive Y up, north-facing. One rigid module per three metres.
final class CanopyFanbackGiantMesh {
    static final int COUNT=104;
    static final int HIDE=0,SHOULDER=1,RIDGE=2,BELLY=3,LEG=4,CLAW=5,RIB=6,WEB=7,
            MANE=8,NOSE=9,CHEEK=10,EAR=11,IRIS=12,PUPIL=13,GLINT=14,MOUTH=15;
    record Box(int tile,float x,float y,float z,float w,float h,float d) {}
    record Group(int kind,int side,float px,float py,float pz,List<Box> blocks) {}
    record Segment(float z,List<Group> full,List<Group> far) {}
    static final List<Segment> SEGMENTS=build();
    private static final class Plan {
        final List<Box> blocks=new ArrayList<>();
        final List<Group> groups=new ArrayList<>();
        void b(int t,float x,float y,float z,float w,float h,float d){
            blocks.add(new Box(t,x,y,z,w,h,d));
        }
        void s(int side,int t,float x,float y,float z,float w,float h,float d){
            b(t,side>0?x:-x-w,y,z,w,h,d);
        }
        void done(int kind,int side,float x,float y,float z){
            groups.add(new Group(kind,side,x,y,z,List.copyOf(blocks)));
            blocks.clear();
        }
    }
    private static List<Segment> build(){
        var all=new ArrayList<Segment>();
        all.add(new Segment(-154,head(),head()));
        for(int i=0;i<COUNT;i++)all.add(new Segment(-152.5f+3*i,body(i,false),body(i,true)));
        var tail=new Plan();
        tail.b(HIDE,-.91f,3.16f,-.73f,1.82f,1.6f,1.83f);
        tail.b(SHOULDER,-.52f,3.59f,.96f,1.04f,.86f,.86f);
        tail.done(0,0,0,0,0);
        all.add(new Segment(158,tail.groups,tail.groups));
        return List.copyOf(all);
    }
    static List<Group> head(){
        var a=new Plan();
        a.b(HIDE,-2.14f,2.53f,-2.38f,4.28f,3.99f,3.45f);
        a.b(MANE,-2.78f,3.08f,-4.49f,5.56f,4.04f,4.13f);
        a.b(SHOULDER,-2.20f,6.68f,-4.16f,4.4f,.84f,3.48f);
        a.b(CHEEK,-1.83f,3.51f,-5.57f,3.66f,1.64f,2.14f);
        a.b(MANE,-1.07f,4.94f,-5.11f,2.14f,1.13f,1.3f);
        a.b(NOSE,-.92f,4.53f,-5.88f,1.84f,.72f,.88f);
        a.b(NOSE,-.30f,4.19f,-5.73f,.6f,.54f,.61f);
        for(int s:new int[]{-1,1}){
            a.s(s,EAR,1.37f,6.44f,-1.64f,1.55f,1.92f,1.24f);
            a.s(s,MANE,1.66f,8.13f,-1.46f,1.08f,.52f,1f);
            a.s(s,CHEEK,1.58f,6.84f,-1.72f,1.08f,1.12f,.33f);
            a.s(s,EAR,1.16f,4.71f,-4.70f,1.61f,1.96f,1.57f);
            a.s(s,IRIS,1.31f,4.98f,-4.81f,1.5f,1.375f,1.49f);
            a.s(s,PUPIL,2.18f,5.03f,-4.875f,.69f,1.11f,.63f);
            a.s(s,GLINT,2.08f,5.79f,-4.94f,.40f,.39f,.18f);
            a.s(s,SHOULDER,1.08f,6.28f,-4.93f,1.71f,.45f,1.54f);
            a.s(s,EAR,1.48f,4.28f,-4.91f,.35f,.80f,.88f);
            a.s(s,CHEEK,1.72f,3.33f,-4.63f,1.17f,1.25f,2.49f);
            a.s(s,EAR,1.76f,3.87f,-4.82f,.49f,.81f,.79f);
            a.s(s,MANE,2.20f,2.89f,-2.98f,.74f,1.52f,1.54f);
        }
        a.done(3,0,0,4.15f,0);
        a.b(MOUTH,-1.71f,3.25f,-5.53f,3.42f,.34f,3f);
        a.b(BELLY,-1.78f,2.53f,-5.28f,3.56f,.81f,3.22f);
        a.b(CHEEK,-1.41f,2.78f,-5.49f,2.82f,.49f,.48f);
        a.done(4,0,0,3.45f,-2.08f);
        return a.groups;
    }
    private static List<Group> body(int i,boolean far){
        var a=new Plan();
        float taper=Math.min(1,(COUNT-i+8)/21f);
        float w=(1.89f+.085f*(float)Math.sin(i*.47)+.21f*Math.max(0,1-i/6f))*taper;
        float top=4.61f+1.33f*taper+.11f*(float)Math.sin(i*.29);
        a.b(HIDE,-w,2.38f,-1.536f,w*2,top-2.38f,3.073f);
        a.b(SHOULDER,-w*.86f,top-.64f,-1.47f,1.72f*w,1.03f,2.70f);
        if(!far){
            a.b(BELLY,-w*.76f,1.90f,-1.46f,w*1.52f,.79f,2.86f);
            a.b(RIDGE,-w*.42f,top+.25f,-1.21f,.84f*w,.39f,1.93f);
        }
        for(int s:new int[]{-1,1}) if(!far){
            a.s(s,SHOULDER,w-.18f,3.08f,-1.32f,.36f,1.95f,1.74f);
            a.s(s,BELLY,w-.08f,2.64f,.09f,.21f,.55f,1.13f);
        }
        a.done(0,0,0,0,0);
        for(int s:new int[]{-1,1}){
            float h=w*.74f;
            a.s(s,LEG,h,1.54f,-.83f,1.05f,1.64f,1.35f);
            a.s(s,LEG,h+.66f,far?0:.28f,-.37f,.73f,far?2.13f:1.85f,.94f);
            if(!far){
                a.s(s,SHOULDER,h+.56f,1.45f,-.55f,.98f,.82f,1.27f);
                a.s(s,CLAW,h+.58f,0,-.83f,.94f,.46f,1.56f);
                a.s(s,BELLY,h+.72f,.05f,-1.1f,.58f,.24f,.48f);
            }
            a.done(2,s,s*h,2.52f,0);
            float root=w*.80f,dy=top-.65f,max=5.34f-.14f*(i%4==0?1:0);
            a.s(s,RIB,root-.13f,dy-.20f,-1.22f,max-root+.13f,.42f,.42f);
            a.s(s,WEB,root+.02f,dy-.09f,-.89f,max-root-.46f,.18f,1.93f);
            if(!far){
                a.s(s,WEB,max-.52f,dy-.085f,-.84f,.48f,.17f,1.18f);
                a.s(s,RIB,root-.18f,dy-.22f,-1.21f,.89f,.51f,2.32f);
                a.s(s,RIB,root+.55f,dy-.135f,.05f,max-root-.89f,.27f,.17f);
                a.s(s,RIB,root+.61f,dy-.12f,.92f,max-root-1.34f,.24f,.2f);
                a.s(s,WEB,root+.53f,dy-.08f,1f,max-root-1.88f,.16f,.4f);
            }
            a.done(1,s,s*root,dy,0);
        }
        return List.copyOf(a.groups);
    }
    static float angle(int i,Group g,float age,float flying,float feed,float walking){
        return switch(g.kind){
            case 1 -> g.side*(.29f+(.27f+.44f*flying)*(float)Math.sin(age*(Math.PI/18)-i*.39));
            case 2 -> -.21f*walking*(float)Math.sin(age*.29-i*.73+g.side*1.57);
            case 3 -> -.075f*feed;
            case 4 -> -.31f*feed;
            default -> 0;
        };
    }
}
