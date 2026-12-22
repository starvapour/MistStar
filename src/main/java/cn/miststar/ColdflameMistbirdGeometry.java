package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Coordinates in model pixels, positive Y down and beak toward negative Z. */
public final class ColdflameMistbirdGeometry {
    private ColdflameMistbirdGeometry(){}
    public static final float SCALE=.53f;
    public static final String TEXTURE="miststar:textures/entity/coldflame_mistbird_cold.png";
    public static final String HAZE="miststar:textures/entity/coldflame_mistbird_vapor.png";
    public static final String LOCAL_GLOW="miststar:textures/entity/coldflame_mistbird_iris.png";
    public record Vec(float x,float y,float z) {}
    public record Quad(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h,int kind,Vec normal) {}
    public record State(List<Quad> skin,List<Quad> haze,List<Quad> glow) {}

    private static Vec rotate(float x,float y,float z,float pivotX,float pivotY,float cos,float sin) {
        return new Vec(pivotX+(x-pivotX)*cos-(y-pivotY)*sin,pivotY+(y-pivotY)*cos+(x-pivotX)*sin,z);
    }
    private static void box(List<Quad> out,int tile,float x,float y,float z,float w,float h,float depth) {
        box(out,tile,x,y,z,w,h,depth,0,0,0);
    }
    private static final int[][] FACES={{1,0,2,3,0,0,-1},{4,5,7,6,0,0,1},{0,4,6,2,-1,0,0},
            {5,1,3,7,1,0,0},{0,1,5,4,0,-1,0},{6,7,3,2,0,1,0}};
    private static void box(List<Quad> out,int tile,float x,float y,float z,float w,float h,float depth,
                            float px,float py,float angle) {
        float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
        Vec[] v=new Vec[8];
        for(int i=0;i<8;i++)v[i]=rotate(x+(i&1)*w,y+(i>>1&1)*h,z+(i>>2)*depth,px,py,c,s);
        for(int[] f:FACES) {
            var normal=rotate(f[4],f[5],f[6],0,0,c,s);
            out.add(new Quad(v[f[0]],v[f[1]],v[f[2]],v[f[3]],tile*16,0,16,16,tile,normal));
        }
    }

    public static State sample(int phase,float spread) {
        List<Quad> body=new ArrayList<>(),mist=new ArrayList<>(),glow=new ArrayList<>();
        float wave=phase*(float)(2*Math.PI/54);
        float nod=.32f*(float)Math.sin(wave);
        box(body,0,-3,-4,-3,6,6,8);
        box(body,1,-2.5f,-2,-4,5,4,3);
        box(body,2,-3,-6+nod,-8,6,5,5);
        box(body,4,-1.5f,-3.6f+nod,-10,3,1.8f,2);
        box(body,5,-1,-2+nod,-9.5f,2,1,1.5f);
        box(body,6,-1,-6.85f+nod,-5.6f,2,1,3);
        box(mist,0,-.75f,-7.6f+nod,-4.1f,1.5f,.8f,2.8f);
        box(body,1,-1,-2+nod,4,2,1,7);
        for (int side:new int[]{-1,1}) {
            float eye=side*3;
            box(body,3,eye-.13f,-4.7f+nod,-7.1f,.26f,1.7f,1.55f);
            box(glow,0,side*3.14f-.06f,-4.65f+nod,-7.02f,.12f,.55f,.5f);
            box(body,5,side*1.5f-.5f,1.8f,2,1,1,2);
            box(body,2,side*1.6f-1,-1.7f+nod,4,2,1,5.5f);
            box(mist,1,side*1.6f-1,-1.7f+nod,9.5f,2,1,2);
            // Three offset fans beat at different phases and share an embedded shoulder
            for(int i=0;i<3;i++) {
                float y=-3.3f+i*1.6f, z=-2.8f+i*1.9f;
                float beat=(float)Math.sin(wave-i*.63f);
                float angle=side*((i-1)*.205f-.13f-beat*.36f*spread);
                float length=4+spread*2.25f-i*.6f;
                float root=side*2.4f;
                box(body,i==0?6:i==1?2:0,side<0?root-length:root,y,z,length,1.1f,3.4f,root,y,angle);
                for(int j=0;j<3;j++) {
                    float tip=length+(2.85f-j*.86f)*spread;
                    float x=side<0?root-tip:root+length-.35f;
                    box(mist,i,x,y+.17f,z+j*1.16f,tip-length+.35f,.76f,1.13f,root,y,angle);
                }
            }
        }
        return new State(body,mist,glow);
    }
}
