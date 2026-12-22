package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import cn.miststar.BlueSpineDrakeLateShortspurGeometry.*;

/** Visual-only. Pass a centred client pose without any additional size transform. */
public final class BlueSpineDrakeLateShortspurDisplay {
    private BlueSpineDrakeLateShortspurDisplay(){}
    static final ResourceLocation TEX=ResourceLocation.fromNamespaceAndPath("miststar",
        "textures/entity/blue_spine_drake_late_shortspur.png");
    public static void draw(PoseStack ps, MultiBufferSource buffers, int sceneLight,float beat){
        var pose=ps.last();
        VertexConsumer b=buffers.getBuffer(RenderType.entitySolid(TEX));
        for(Face f:BlueSpineDrakeLateShortspurGeometry.FACES){
            float u=f.u(),v=f.v(),r=u+f.width(),s=v+f.height();
            put(pose,b,f.a(),f.normal(),beat,sceneLight,u,v);
            put(pose,b,f.b(),f.normal(),beat,sceneLight,r,v);
            put(pose,b,f.c(),f.normal(),beat,sceneLight,r,s);
            put(pose,b,f.d(),f.normal(),beat,sceneLight,u,s);
        }
    }
    private static void put(PoseStack.Pose pose,VertexConsumer b,V v,V n,float beat,int light,float u,float t){
        b.addVertex(pose.pose(),v.x()/32f,(v.y()+Math.max(0,Math.abs(v.x())-9)*beat)/32f,v.z()/32f)
          .setColor(0xffffffff).setUv(u/128f,t/128f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
          .setNormal(pose,n.x(),n.y(),n.z());
    }
}
