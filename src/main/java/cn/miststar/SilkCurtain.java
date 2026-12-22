package cn.miststar;

import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;

final class SilkCurtain {
    private static final ResourceLocation PNG=ResourceLocation.parse("miststar:textures/entity/silkbind_white_silk_curtain.png");
    private SilkCurtain(){}
    private static void vertex(VertexConsumer v,PoseStack.Pose pose,int light,CurtainShape.P p,Vector3f n,float u,float w) {
        v.addVertex(pose,p.x(),p.y(),p.z()).setColor(255,255,255,255).setUv(u,w)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,n.x(),n.y(),n.z());
    }
    static void draw(PoseStack stack,MultiBufferSource source,int light,float age,float strain) {
        var pose=stack.last();
        var v=source.getBuffer(RenderType.entityTranslucent(PNG));
        CurtainShape.weave(age,strain,(a,b,c,d,tile)->{
            float u=(tile%2)*.5f+.001f,w=(tile/2)*.5f+.001f;
            var n=new Vector3f(b.x()-a.x(),b.y()-a.y(),b.z()-a.z())
                    .cross(d.x()-a.x(),d.y()-a.y(),d.z()-a.z()).normalize();
            vertex(v,pose,light,a,n,u,w+.498f);
            vertex(v,pose,light,b,n,u+.498f,w+.498f);
            vertex(v,pose,light,c,n,u+.498f,w);
            vertex(v,pose,light,d,n,u,w);
        });
    }
}
