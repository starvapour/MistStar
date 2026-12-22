package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import static cn.miststar.CliffBubbleGeometry.*;

/** Client-only translucent shell. This class does not register an entity, item, normal, or contact rule. */
public final class CliffBubbleParts {
    private CliffBubbleParts(){}
    private static final java.util.List<java.util.List<Quad>> FRAMES=java.util.stream.IntStream.rangeClosed(0,10)
            .mapToObj(i->mesh(i*.1f)).toList();
    public static RenderType shellRenderType(ResourceLocation entityTexture){
        return RenderType.entityTranslucent(entityTexture);
    }
    /** Render only the anatomical surface. Transform the reference contact plane externally; never applies wall physics.
     * The press parameter is a normalized visual shape blend, not a force, trigger, event or water system. */
    public static void renderShell(PoseStack stack,VertexConsumer out,int light,int overlay,float press){
        var ps=stack.last();
        for(var q:FRAMES.get(Math.round(press*10))){
            // Degenerate fourth vertex submits a triangle through the QUADS entity render type.
            triangle(ps,out,q.a(),q.b(),q.c(),light,overlay);
            triangle(ps,out,q.a(),q.c(),q.d(),light,overlay);
        }
    }
    private static void triangle(PoseStack.Pose ps,VertexConsumer out,Vertex a,Vertex b,Vertex c,int light,int overlay){
        double ax=b.x()-a.x(),ay=b.y()-a.y(),az=b.z()-a.z(),bx=c.x()-a.x(),by=c.y()-a.y(),bz=c.z()-a.z();
        var n=new Vector3f((float)(ay*bz-az*by),(float)(az*bx-ax*bz),(float)(ax*by-ay*bx));
        if(n.lengthSquared()<1e-12f)return;
        n=ps.normal().transform(n).normalize();
        vertex(ps,out,a,n,light,overlay);vertex(ps,out,b,n,light,overlay);
        vertex(ps,out,c,n,light,overlay);vertex(ps,out,c,n,light,overlay);
    }
    private static void vertex(PoseStack.Pose ps,VertexConsumer out,Vertex v,Vector3f n,int light,int overlay){
        float k=SCALE/16;
        out.addVertex(ps.pose(),(float)v.x()*k,(float)v.y()*k,(float)v.z()*k)
           .setColor(255,255,255,255).setUv(v.u(),v.v()).setOverlay(overlay).setLight(light).setNormal(n.x(),n.y(),n.z());
    }
}
