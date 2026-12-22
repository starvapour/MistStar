package cn.miststar;

import java.util.List;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import static cn.miststar.PelagicBoxes.joint;

final class CascadeBarMouthGeometry {
    static final String TEXTURE="miststar:textures/entity/cascade_bar_mouth.png";
    static final int CYCLE=56;
    static final float SCALE=.5f;

    record State(List<PelagicBoxes.Face> faces,List<PelagicBoxes.Face> stars) {}

    static State sample(float tick,float opening,float dip,boolean lure) {
        float t=(float)(tick*Math.PI*2/CYCLE);
        float closed=1-opening;
        var parts=new Matrix4f[10];
        var body=new Matrix4f();
        parts[0]=body;
        parts[1]=joint(body,0,0,3,.12f*dip,.18f*(float)Math.sin(t),0);
        parts[2]=joint(parts[1],0,0,13,0,.31f*(float)Math.sin(t-1.1f),0);
        // The side plates seal the upright slit as both lips meet the crossbars
        parts[3]=new Matrix4f().scale(1,1-closed*4/9,1);
        float shut=4*closed+.24f*opening*(float)(1+Math.cos(t));
        parts[4]=new Matrix4f().translation(0,shut,0);
        parts[5]=new Matrix4f().translation(0,-shut,0);
        for (int i=0;i<2;i++) {
            int side=i*2-1;
            float flutter=(float)Math.sin(2*t+side*.3f);
            parts[6+i]=joint(body,side*11,3,-1,0,-side*(.32f+.21f*dip),side*(.21f*flutter+.14f));
            parts[8+i]=new Matrix4f().translate(side*12,0,0).scale(1+closed/3,1,1).translate(-side*12,0,0);
        }
        var skin=new PelagicBoxes(256);
        PelagicArt.maw(skin,parts);
        var lights=new PelagicBoxes(256);
        if (lure && opening>.5f) {
            for (int row=0;row<2;row++) {
                for (int i=0;i<5;i++) {
                    star(lights,4*(i-2),row==0?-6.75f:6.75f,t,5*row+i);
                }
                star(lights,row==0?-1:1,row==0?-2:2,t,10+row);
            }
        }
        return new State(skin.faces,lights.faces);
    }

    private static void star(PelagicBoxes lights,float x,float y,float t,int i) {
        float pulse=(float)Math.sin(3*t+i*2.3f);
        int color=pulse>.45f?0:pulse<-.45f?2:1;
        float z=-17.65f-i%3*.42f;
        float r=1.15f+.23f*pulse;
        lights.quad(new Vector3f(x+r,y-r,z),new Vector3f(x-r,y-r,z),
                new Vector3f(x-r,y+r,z),new Vector3f(x+r,y+r,z),3*color,0,3,3,1);
    }
}
