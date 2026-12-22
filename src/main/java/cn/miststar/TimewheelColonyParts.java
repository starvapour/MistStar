package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import static cn.miststar.TimewheelColonyGeometry.*;

/** Optional client-only drawing helper. Bind two ordinary light/depth-tested render types; no clock or registration. */
public final class TimewheelColonyParts {
    private TimewheelColonyParts(){}
    public static void draw(PoseStack stack,MultiBufferSource buffers,ResourceLocation body,ResourceLocation mark,State sample,int l,int o){
        var p=stack.last();
        var base=buffers.getBuffer(RenderType.entityCutoutNoCull(body));
        for(var q:sample.body())patch(p,base,q,ATLAS,l,o);
        var ink=buffers.getBuffer(RenderType.entityCutoutNoCull(mark));
        for(var stripe:sample.stripes())for(var q:stripe.faces())patch(p,ink,q,DETAIL,l,o);
    }
    private static void patch(PoseStack.Pose p,VertexConsumer into,Quad f,float a,int l,int o){
        var n=f.normal();
        emit(p,into,f.a(),n,(f.u()+.5f)/a,(f.v()+.5f)/a,l,o);
        emit(p,into,f.b(),n,(f.u()+f.w()-.5f)/a,(f.v()+.5f)/a,l,o);
        emit(p,into,f.c(),n,(f.u()+f.w()-.5f)/a,(f.v()+f.h()-.5f)/a,l,o);
        if(f.c().equals(f.d()))emit(p,into,f.c(),n,(f.u()+f.w()-.5f)/a,(f.v()+f.h()-.5f)/a,l,o);
        else emit(p,into,f.d(),n,(f.u()+.5f)/a,(f.v()+f.h()-.5f)/a,l,o);
    }
    private static void emit(PoseStack.Pose p,VertexConsumer c,Vec v,Vec n,float u,float w,int l,int o){
        float k=SCALE/16;
        c.addVertex(p,v.x()*k,v.y()*k,v.z()*k).setColor(255,255,255,255).setUv(u,w)
         .setOverlay(o).setLight(l).setNormal(p,n.x(),n.y(),n.z());
    }
}
