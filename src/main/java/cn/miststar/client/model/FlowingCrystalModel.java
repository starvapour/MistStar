package cn.miststar.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import cn.miststar.client.model.FlowingCrystalGeometry.*;

/** A render helper, not a registered entity. Caller supplies a centred, Y-up PoseStack. */
public final class FlowingCrystalModel {
    private FlowingCrystalModel(){}
    private static final ResourceLocation[] TEXTURES = java.util.Arrays.stream(Layer.values()).map(l ->
        ResourceLocation.fromNamespaceAndPath("miststar","textures/entity/flowing_crystal/"+l.name().toLowerCase(java.util.Locale.ROOT)+".png"))
        .toArray(ResourceLocation[]::new);
    public static void draw(PoseStack stack,MultiBufferSource buffers,int sceneLight,Shape shape,double ageInTicks,double span,boolean luminous,boolean project){
        Layer last=null;
        VertexConsumer buf=null;
        for(Tri f:FlowingCrystalGeometry.sample(shape,ageInTicks/20.0,span,luminous,project)){
            if(last!=f.layer()){
                last=f.layer();
                ResourceLocation texture=TEXTURES[last.ordinal()];
                buf=buffers.getBuffer(last==Layer.HEART?RenderType.entitySolid(texture):RenderType.entityTranslucentCull(texture));
            }
            // Duplicate the last vertex for QUADS; outside faces only. No light injected into the world.
            var pose=stack.last();
            int light=f.glow()?0xf000f0:sceneLight;
            vertex(buf,pose,f.a(),f.normal(),f.argb(),light);
            vertex(buf,pose,f.b(),f.normal(),f.argb(),light);
            vertex(buf,pose,f.c(),f.normal(),f.argb(),light);
            vertex(buf,pose,f.c(),f.normal(),f.argb(),light);
        }
    }
    private static void vertex(VertexConsumer buf,PoseStack.Pose pose,Vertex v,V n,int c,int light){
        V p=v.point();
        buf.addVertex(pose.pose(),(float)p.x(),(float)p.y(),(float)p.z()).setColor(c)
           .setUv((float)v.u(),(float)v.v()).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
           .setNormal(pose,(float)n.x(),(float)n.y(),(float)n.z());
    }
}
