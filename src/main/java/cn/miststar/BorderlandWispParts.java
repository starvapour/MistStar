package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.BorderlandWispGeometry.*;

/** Unregistered local draw helper. Two translucent buffers; omit local for a non-emissive preview. */
public final class BorderlandWispParts {
    private BorderlandWispParts() {}
    public static void draw(PoseStack stack,VertexConsumer into,Pose frame,boolean luminous,int packedLight,int overlay){
        var p=stack.last();
        for(var m:frame.motes()){
            int alpha=luminous?m.local():m.ordinary();
            for(var f:m.shell()){
                var n=f.normal();
                emit(p,into,f.a(),n,.50f,.03f,packedLight,overlay,alpha);
                emit(p,into,f.b(),n,.04f,.96f,packedLight,overlay,alpha);
                emit(p,into,f.c(),n,.96f,.96f,packedLight,overlay,alpha);
                emit(p,into,f.c(),n,.96f,.96f,packedLight,overlay,alpha);
            }
        }
    }
    private static void emit(PoseStack.Pose p,VertexConsumer mesh,V v,V n,float u,float t,int light,int overlay,int alpha){
        mesh.addVertex(p,v.x()*PREVIEW_UNIT,v.y()*PREVIEW_UNIT,v.z()*PREVIEW_UNIT)
            .setColor(255,255,255,alpha).setUv(u,t).setOverlay(overlay).setLight(light).setNormal(p,n.x(),n.y(),n.z());
    }
}
