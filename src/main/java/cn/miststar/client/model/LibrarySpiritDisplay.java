package cn.miststar.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Geometry-only client pass. The caller supplies a Y-up, casing-centred transform. */
public final class LibrarySpiritDisplay {
    private LibrarySpiritDisplay(){}
    public static final String TEXTURE="miststar:textures/entity/library_spirit.png";

    private record Vertex(float x,float y,float z,float u,float v,float nx,float ny,float nz,boolean lamp){}
    private static final int CYCLE=24;
    private static final Vertex[][] FRAMES=new Vertex[CYCLE+1][];
    private static Vertex[] bake(LibrarySpiritGeometry.Pose state,double turns) {
        var boxes=LibrarySpiritGeometry.pose(state,turns);
        var result=new Vertex[boxes.size()*24];
        int index=0;
        for(var b:boxes) for(int f=0;f<6;f++) {
            var n=b.normal(f);
            for(int k=0;k<4;k++){
                var v=b.point(f,k).mul(1./LibrarySpiritGeometry.UNIT);
                result[index++]=new Vertex((float)v.x(),(float)v.y(),(float)v.z(),
                    LibrarySpiritGeometry.u(b.material(),f,k),LibrarySpiritGeometry.v(b.material(),f,k),
                    (float)n.x(),(float)n.y(),(float)n.z(),b.material()>=13);
            }
        }
        return result;
    }
    public static void draw(PoseStack.Pose transform,VertexConsumer buffer,int light,int overlay,
                            LibrarySpiritGeometry.Pose state,int tick,boolean low,boolean grounded){
        int index=state==LibrarySpiritGeometry.Pose.ON_CEILING?CYCLE:grounded?0:Math.floorMod(tick,CYCLE);
        if (FRAMES[index]==null) FRAMES[index]=bake(state,index/(double)CYCLE);
        int level=LibrarySpiritGeometry.gleam(low?LibrarySpiritGeometry.Pose.ON_CEILING:LibrarySpiritGeometry.Pose.WATER,tick/40.);
        int lit=(light&~0xf0)|Math.max(light&0xf0,level<<4);
        for(var v:FRAMES[index]) {
            buffer.addVertex(transform,v.x,v.y,v.z).setColor(v.lamp && low?0xff78aaa9:0xffffffff)
                .setUv(v.u,v.v).setOverlay(overlay).setLight(v.lamp?lit:light).setNormal(transform,v.nx,v.ny,v.nz);
        }
    }
}
