package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import static cn.miststar.AirSacJellyfishGeometry.*;

/** Prepared translucent artwork only, with no emission. Caller chooses the conventional or spectral albedo. */
public final class AirSacJellyfishParts {
    private AirSacJellyfishParts(){}
    public static RenderType tissueType(ResourceLocation ordinaryTexture,ResourceLocation spectralTexture,boolean showSpectrum){
        return RenderType.entityTranslucent(showSpectrum?spectralTexture:ordinaryTexture);
    }
    /** Supply a consumer from tissueType, not both variants together. Uses the same scene light on either.
     * Shrink and breeze are bounded pose parameters; they do not inspect weather, generate motion or apply damage. */
    public static void renderTissue(PoseStack stack,VertexConsumer out,int sceneLight,int overlay,float age,float shrink,float breeze){
        var ps=stack.last();
        for(var q:mesh(age,shrink,breeze)){
            triangle(ps,out,q.a(),q.b(),q.c(),sceneLight,overlay);
            triangle(ps,out,q.a(),q.c(),q.d(),sceneLight,overlay);
        }
    }
    private static void triangle(PoseStack.Pose ps,VertexConsumer out,Vertex a,Vertex b,Vertex c,int light,int overlay){
        double x=b.x()-a.x(),y=b.y()-a.y(),z=b.z()-a.z(),u=c.x()-a.x(),v=c.y()-a.y(),w=c.z()-a.z();
        var n=new Vector3f((float)(y*w-z*v),(float)(z*u-x*w),(float)(x*v-y*u));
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
