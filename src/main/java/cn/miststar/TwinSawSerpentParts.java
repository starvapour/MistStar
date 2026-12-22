package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Vector3f;
import java.util.HashMap;
import static cn.miststar.TwinSawSerpentGeometry.*;

 /** Client adapter for two independently visible opaque tube surfaces and their own eyes/dorsal details. */
public final class TwinSawSerpentParts {
    private TwinSawSerpentParts() {}
    public static LayerDefinition createLayer(){
        var mesh=new MeshDefinition();
        var parents=new HashMap<String,PartDefinition>();parents.put("",mesh.getRoot());
        for(var s:SECTIONS){
            var boxes=CubeListBuilder.create();
            for(var b:s.boxes())boxes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=parents.get(s.parent()).addOrReplaceChild(s.id(),boxes,PartPose.offset(s.x(),s.y(),s.z()));
            parents.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,ATLAS,ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();animate(root,0,0,true,true);return root;
    }
    public static void animate(ModelPart root,float age,float weave,boolean first,boolean second){
        root.xScale=root.yScale=root.zScale=SCALE;
        var parents=new HashMap<String,ModelPart>();parents.put("",root);
        for(var s:SECTIONS){
            var child=parents.get(s.parent()).getChild(s.id());
            if (!(s.side()<0?first:second)) { child.visible=false; continue; }
            var p=pose(s,age,weave);
            child.setPos(p.x(),p.y(),p.z());child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();child.visible=p.visible()&&(s.side()<0?first:second);
            parents.put(s.id(),child);
        }
    }
    public static RenderType tubeRenderType(ResourceLocation entityTexture){
        return RenderType.entityCutoutNoCull(entityTexture);
    }
    /** Same unscaled parent PoseStack, visibility flags and pose as the baked details.
     * Feed a consumer for tubeRenderType. These meshes are visual only and do not register entities. */
    public static void renderTubes(PoseStack stack,VertexConsumer out,int light,int overlay,float age,float weave,boolean first,boolean second){
        var ps=stack.last();
        if(first) tube(ps,out,-1,age,weave,light,overlay);
        if(second) tube(ps,out,1,age,weave,light,overlay);
    }
    private static void tube(PoseStack.Pose ps,VertexConsumer out,int side,float age,float weave,int light,int overlay){
        for(var q:TwinSawSerpentGeometry.tube(side,age,weave)){
            var a=q.a();var b=q.b();var c=q.c();var d=q.d();
            // Nonplanar spans use triangles submitted as degenerate quads on the standard entity RenderType.
            triangle(ps,out,a,b,c,light,overlay);triangle(ps,out,a,c,d,light,overlay);
        }
    }
    private static void triangle(PoseStack.Pose ps,VertexConsumer out,Vertex a,Vertex b,Vertex c,int light,int overlay){
        double ux=b.x()-a.x(),uy=b.y()-a.y(),uz=b.z()-a.z();
        double vx=c.x()-a.x(),vy=c.y()-a.y(),vz=c.z()-a.z();
        var n=new Vector3f((float)(uy*vz-uz*vy),(float)(uz*vx-ux*vz),(float)(ux*vy-uy*vx));
        if(n.lengthSquared()<1e-12f)return;
        n=ps.normal().transform(n).normalize();
        vertex(ps,out,a,n,light,overlay); vertex(ps,out,b,n,light,overlay);
        vertex(ps,out,c,n,light,overlay); vertex(ps,out,c,n,light,overlay);
    }
    private static void vertex(PoseStack.Pose ps,VertexConsumer out,Vertex v,Vector3f n,int light,int overlay){
        float k=SCALE/16;
        out.addVertex(ps.pose(),(float)v.x()*k,(float)v.y()*k,(float)v.z()*k)
           .setColor(255,255,255,255).setUv(v.u(),v.v()).setOverlay(overlay).setLight(light).setNormal(n.x(),n.y(),n.z());
    }
}
