package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.ColdflameMistbirdGeometry.*;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Draw each depth-tested layer before requesting the next transient buffer. */
public final class ColdflameMistbirdParts {
    private ColdflameMistbirdParts(){}
    public static void draw(PoseStack stack,MultiBufferSource buffers,State s,int light,int overlay,
                            ResourceLocation body,ResourceLocation veil,ResourceLocation glow){
        var p=stack.last();
        int blue=(light&~240)|Math.max(light&240,11<<4);
        int soft=(light&~240)|Math.max(light&240,9<<4);
        var ordinary=buffers.getBuffer(RenderType.entityCutoutNoCull(body));
        for(var q:s.skin())emitQuad(p,ordinary,q,128f,255,q.kind()==3?light:soft,overlay);
        var translucent=buffers.getBuffer(RenderType.entityTranslucent(veil));
        for(var q:s.haze())emitQuad(p,translucent,q,128f,255,blue,overlay);
        var localGlow=buffers.getBuffer(RenderType.entityTranslucent(glow));
        for(var q:s.glow())emitQuad(p,localGlow,q,16f,214,0x00F000F0,overlay);
    }
    private static void emitQuad(PoseStack.Pose p,VertexConsumer mesh,Quad f,float atlas,int alpha,int l,int o){
        var n=f.normal();
        emit(p,mesh,f.a(),n,(f.u()+.5f)/atlas,(f.v()+.5f)/atlas,l,o,alpha);
        emit(p,mesh,f.b(),n,(f.u()+f.w()-.5f)/atlas,(f.v()+.5f)/atlas,l,o,alpha);
        emit(p,mesh,f.c(),n,(f.u()+f.w()-.5f)/atlas,(f.v()+f.h()-.5f)/atlas,l,o,alpha);
        emit(p,mesh,f.d(),n,(f.u()+.5f)/atlas,(f.v()+f.h()-.5f)/atlas,l,o,alpha);
    }
    private static void emit(PoseStack.Pose p,VertexConsumer mesh,Vec v,Vec n,float u,float t,int light,int overlay,int a){
        float k=SCALE/16;
        mesh.addVertex(p,v.x()*k,v.y()*k,v.z()*k).setColor(255,255,255,a).setUv(u,t)
            .setOverlay(overlay).setLight(light).setNormal(p,n.x(),n.y(),n.z());
    }
}
