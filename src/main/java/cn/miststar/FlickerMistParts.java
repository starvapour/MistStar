package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import static cn.miststar.FlickerMistGeometry.*;

// 基础层提交完毕后再获取发光层缓冲
public final class FlickerMistParts {
    private FlickerMistParts() {}
    private static final int[] FRONT={0,1,2,3},BACK={3,2,1,0};
    private static final int[] U={0,1,1,0}, V={0,0,1,1};
    /** eye is camera position in model pixels (+Y down), relative to the origin and in the same basis. */
    public static void draw(PoseStack pose,VertexConsumer mist,java.util.function.Supplier<VertexConsumer> arcs,Vec eye,
                            float age,float trail,float emissiveWeight,int light,int overlay){
        var cards=frame(age,trail,arcs==null?0:emissiveWeight);
        for(var card:backToFront(cards,false,eye))emit(pose.last(),mist,card,eye,light,overlay);
        if (arcs!=null) {
            var glow=arcs.get();
            for(var card:backToFront(cards,true,eye)) emit(pose.last(),glow,card,eye,LightTexture.FULL_BRIGHT,overlay);
        }
    }
    private static void emit(PoseStack.Pose pose,VertexConsumer into,Card card,Vec eye,int light,int overlay){
        card=orient(card,eye);
        Vec normal=card.normal();
        boolean facing=eye.minus(card.center()).dot(normal)>=0;
        if(!facing)normal=normal.scale(-1);
        Vec[] vertices={card.a(),card.b(),card.c(),card.d()};
        int alpha=Math.round(viewerAlpha(card,eye)*255);
        var tile=card.kind().tile;
        for(int i:facing?FRONT:BACK){
            var vertex=vertices[i];
            into.addVertex(pose,vertex.x()/16,vertex.y()/16,vertex.z()/16)
                .setColor(255,255,255,alpha)
                .setUv(tile.u(U[i]),tile.v(V[i]))
                .setOverlay(overlay).setLight(light)
                .setNormal(pose,normal.x(),normal.y(),normal.z());
        }
    }
}
