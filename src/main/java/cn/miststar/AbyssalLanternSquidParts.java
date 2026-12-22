package cn.miststar;
import java.util.List;
import org.joml.Vector3f;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import static cn.miststar.AbyssalLanternSquidGeometry.*;

/** Optional client component. No entity, item, collision, status, AI, or visual-effect registration. */
public final class AbyssalLanternSquidParts {
    private AbyssalLanternSquidParts(){}
    public static List<Face> pose(float age,float glassPose){return mesh(age,glassPose);}
    /** Supply ordinary packed scene light. Use the same unscaled parent frame for both passes.
        The spot atlas is strictly cutout and uses a tiny depth offset; no world illumination or fullbright. */
    public static void renderBase(PoseStack stack,VertexConsumer out,int light,int overlay,List<Face> parts){
        var p=stack.last();
        for(var q:parts)write(p,out,q,light,overlay,null);
    }
    public static void renderSpots(PoseStack stack,VertexConsumer out,int light,int overlay,List<Face> parts,float morph){
        var p=stack.last();var tint=spotsColor(morph);
        var c=new Color(tint.red()+44,tint.green()+72,tint.blue()+87);
        for(var q:parts)if(spotted(q))write(p,out,q,light,overlay,c);
    }
    private static void write(PoseStack.Pose s,VertexConsumer out,Face q,int light,int overlay,Color c){
        var a=q.a().p();var v=q.b().p().minus(a).cross(q.c().p().minus(a));
        if(v.mag()<1e-8)return;
        var n=v.unit();
        var normal=s.normal().transform(new Vector3f((float)n.x(),(float)n.y(),(float)n.z())).normalize();
        var t=c==null?new Vec(0,0,0):n.mul(.05);
        put(s,out,q.a(),normal,t,light,overlay,c);put(s,out,q.b(),normal,t,light,overlay,c);
        put(s,out,q.c(),normal,t,light,overlay,c);put(s,out,q.d(),normal,t,light,overlay,c);
    }
    private static void put(PoseStack.Pose s,VertexConsumer out,Point p,Vector3f n,Vec t,int light,int overlay,Color c){
        var v=p.p().plus(t);float k=SCALE/16f;
        out.addVertex(s.pose(),(float)v.x()*k,(float)v.y()*k,(float)v.z()*k)
          .setColor(c==null?255:c.red(),c==null?255:c.green(),c==null?255:c.blue(),255)
          .setUv(p.u(),p.v()).setOverlay(overlay).setLight(light).setNormal(n.x(),n.y(),n.z());
    }
}
