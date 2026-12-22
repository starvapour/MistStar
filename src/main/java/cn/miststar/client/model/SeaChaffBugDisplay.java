package cn.miststar.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Atlas-backed six-legged chaff bug. Coordinates are in model pixels. */
public final class SeaChaffBugDisplay {
    private SeaChaffBugDisplay() {}
    public static final String TEXTURE="miststar:textures/entity/sea_chaff_bug.png";
    private static final int[] X={0,1,1,0}, Y={0,0,1,1};
    /** Bind TEXTURE to the caller's entityCutout consumer. All three poses share UV indices. */
    public static void render(PoseStack matrices, VertexConsumer out, float frame, int state, int light, int overlay) {
        PoseStack.Pose mat=matrices.last();
        var boxes=SeaChaffBugGeometry.pose((int)Math.floor(frame),state);
        for(int i=0;i<boxes.size();i++){
            var b=boxes.get(i);
            for(int face=0;face<6;face++){
                int axis=face/2, sign=(face&1)*2-1;
                int u=(axis+1)%3, v=(axis+2)%3;
                for(int j=0;j<4;j++){
                    int k=sign>0?j:(4-j)%4;
                    int bits=(sign>0?1<<axis:0)|(X[k]<<u)|(Y[k]<<v);
                    out.addVertex(mat,b.edge(0,(bits&1)!=0)/16f,b.edge(1,(bits&2)!=0)/16f,b.edge(2,(bits&4)!=0)/16f)
                       .setColor(255,255,255,255)
                       .setUv((SeaChaffBugGeometry.uvX(i,face)+8*X[k])/256f,(SeaChaffBugGeometry.uvY(i,face)+8*Y[k])/256f)
                       .setOverlay(overlay).setLight(light).setNormal(mat,axis==0?sign:0,axis==1?sign:0,axis==2?sign:0);
                }
            }
        }
    }
}
