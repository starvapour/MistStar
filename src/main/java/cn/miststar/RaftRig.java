package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Quarter-grid geometry from the lashed raft, with a raised sail and two sweeps. +Z is forward. */
final class RaftRig {
    record P(float x,float y,float z) {
        P minus(P b) {return new P(x-b.x,y-b.y,z-b.z);}
        P normal(P b) {
            float X=y*b.z-z*b.y,Y=z*b.x-x*b.z,Z=x*b.y-y*b.x;
            float len=(float)Math.sqrt(X*X+Y*Y+Z*Z);
            return new P(X/len,Y/len,Z/len);
        }
    }
    record Face(P a,P b,P c,P d,P n,float u,float v,float U,float V) {}
    interface Sink {void accept(Face f);}
    private final List<Face> hull=new ArrayList<>(), furled=new ArrayList<>(),
            loose=new ArrayList<>(), full=new ArrayList<>(), sweep=new ArrayList<>();
    RaftRig(int[][] data,int step) {
        for (int[] q:data) if(q[0]==step) {
            switch(q[1]) {
                case 0,3 -> hull.add(face(q,0));
                case 1 -> {
                    furled.add(face(q,-1));
                    loose.add(face(q,0));
                    full.add(face(q,1));
                }
                case 2 -> sweep.add(face(q,0));
            }
        }
    }
    private static P point(int[] q,int state,int i,int j) {
        int axis=q[2],d=q[4],u=q[5]+i*q[7],v=q[6]+j*q[8];
        float unit=q[0]*.25f;
        float x=(axis==0?d:axis==1?v:u)*unit;
        float y=(axis==0?u:axis==1?d:v)*unit;
        float z=(axis==0?v:axis==1?u:d)*unit;
        return place(q[1],x,y,z,state);
    }
    static P place(int part,float x,float y,float z,int state) {
        if(part==0||part==3)return new P((x-8)*1.25f/13,y*.125f,(z-8.375f)*1.75f/21.25f);
        if(part==2)return new P((x-11.5f)*.073f,(y-3.25f)*.073f,(z-4.1f)*.069f);
        // The foot stays lashed to the forward starboard rail, clear of both seats.
        float rise=Math.max(0,y-4),leaf=Math.min(1,rise/4.5f);
        float base=.435f+(x-8.125f)*.091f;
        float ahead=.605f+(9-z)*.041f;
        float height=Math.min(y,4)*.125f;
        if(state<0)return new P(base+(8.125f-x)*.072f*leaf,
                height+.035f*leaf+(9-z)*.039f*leaf,.605f+(9-z)*.041f*(1-leaf)-rise*.110f);
        float shift=state*leaf;
        return new P(base-leaf*.35f+(x-8.125f)*.035f*leaf,
                height+Math.min(rise,4.5f)*.324f+Math.max(0,rise-4.5f)*.120f,
                ahead+shift*(.019f+.036f*(9-z)));
    }
    private static Face face(int[] q,int state) {
        P a=point(q,state,0,0),b=point(q,state,1,0),c=point(q,state,1,1),d=point(q,state,0,1);
        // Negative faces use reversed winding and mirrored texture coordinates.
        boolean flip=(q[3]<0)^(q[1]==1);
        if(flip){P tmp=a;a=b;b=tmp;tmp=d;d=c;c=tmp;}
        float u=q[9]+.015f,U=q[9]+q[7]-.015f;
        return new Face(a,b,c,d,b.minus(a).normal(d.minus(a)),
                (flip?U:u)/256,(q[10]+.015f)/256,(flip?u:U)/256,(q[10]+q[8]-.015f)/256);
    }
    private static P oar(P a,int side,float phase) {
        // One thin bamboo shaft per paddle channel, driven by vanilla rowing time.
        float sin=(float)Math.sin(phase),cos=(float)Math.cos(phase);
        float pitch=.48f+.26f*sin,swing=.31f+.58f*cos;
        float cp=(float)Math.cos(pitch),sp=(float)Math.sin(pitch);
        float cs=(float)Math.cos(swing),ss=(float)Math.sin(swing);
        float length=a.z*cp+a.y*sp;
        return new P(side*(.667f+length*cs-a.x*ss),.432f+a.y*cp-a.z*sp,
                .144f-length*ss-a.x*cs);
    }
    private void paddle(Sink sink,int side,float t) {
        for(Face f:sweep) {
            P a=oar(f.a,side,t),b=oar(f.b,side,t),c=oar(f.c,side,t),d=oar(f.d,side,t);
            if(side<0){P tmp=a;a=b;b=tmp;tmp=d;d=c;c=tmp;}
            sink.accept(new Face(a,b,c,d,b.minus(a).normal(d.minus(a)),
                    side<0?f.U:f.u,f.v,side<0?f.u:f.U,f.V));
        }
    }
    void draw(int state,float left,float right,Sink sink) {
        for(Face f:hull)sink.accept(f);
        for(Face f:state<0?furled:state>0?full:loose)sink.accept(f);
        paddle(sink,-1,left);
        paddle(sink,1,right);
    }
}
