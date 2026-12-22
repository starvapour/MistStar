package cn.miststar;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import static cn.miststar.LuminousThreadwormGeometry.*;

/** Optional client drawing only, no entity/light registration or environmental interaction. */
public final class LuminousThreadwormParts {
    private LuminousThreadwormParts(){}
    public static List<Face> pose(float age,float flex){return mesh(age,flex);}
    public static void renderBody(PoseStack stack,VertexConsumer out,int packedSceneLight,int overlay,List<Face> samePose){
        for(var f:samePose)draw(stack.last(),out,f,null,packedSceneLight,overlay);
    }
    /** Requires the worm-local mask texture; the caller supplies a restrained overlay light, not world illumination.
        Do not use a glow halo or replace the primary material with fullbrightness. */
    public static void renderFaintSurface(PoseStack stack,VertexConsumer out,int modestOverlayLight,int overlay,List<Face> samePose,boolean enabled,float amount){
        var c=faint(enabled,amount);
        if(c.alpha()==0)return;
        for(var f:samePose)draw(stack.last(),out,f,c,modestOverlayLight,overlay);
    }
    private static void draw(PoseStack.Pose s,VertexConsumer out,Face f,Light c,int light,int overlay){
        var v=f.b().p().minus(f.a().p()).cross(f.c().p().minus(f.a().p()));
        if(v.len()<1e-8)return;
        var n=v.unit();var nr=s.normal().transform(new Vector3f((float)n.x(),(float)n.y(),(float)n.z())).normalize();
        var t=c==null?new Vec(0,0,0):n.mul(.008);
        push(s,out,f.a(),c,nr,t,light,overlay);push(s,out,f.b(),c,nr,t,light,overlay);
        push(s,out,f.c(),c,nr,t,light,overlay);push(s,out,f.d(),c,nr,t,light,overlay);
    }
    private static void push(PoseStack.Pose s,VertexConsumer out,Point p,Light c,Vector3f n,Vec t,int light,int overlay){
        float l=SCALE/16;var q=p.p().plus(t);
        out.addVertex(s.pose(),(float)q.x()*l,(float)q.y()*l,(float)q.z()*l)
          .setColor(c==null?255:c.red(),c==null?255:c.green(),c==null?255:c.blue(),c==null?255:c.alpha())
          .setUv(p.u(),p.v()).setOverlay(overlay).setLight(light).setNormal(n.x(),n.y(),n.z());
    }
}
