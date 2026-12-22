package cn.miststar;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import org.joml.Vector3f;
import static cn.miststar.FishingBeastGeometry.*;

/** Optional client-only adapter, deliberately no entity, item, AI, or event registration. */
public final class FishingBeastParts {
    private FishingBeastParts(){}
    public static LayerDefinition createLayer(){
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(var s:SECTIONS){
            var items=CubeListBuilder.create();
            for(var b:s.boxes()){
                items.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            }
            defs.put(s.id(),defs.get(s.parent()).addOrReplaceChild(s.id(),items,PartPose.offset(s.x(),s.y(),s.z())));
        }
        return LayerDefinition.create(mesh,ATLAS,ATLAS);
    }
    public static ModelPart bake(){
        var r=createLayer().bakeRoot();
        animate(r,0,0);
        return r;
    }
    public static void animate(ModelPart root,float age,float inverted){
        root.xScale=root.yScale=root.zScale=SCALE;
        var children=new HashMap<String,ModelPart>();children.put("",root);
        for(var s:SECTIONS){
            var m=children.get(s.parent()).getChild(s.id());
            var q=pose(s,age,inverted);
            m.setPos(q.x(),q.y(),q.z());m.xRot=q.pitch();m.yRot=q.yaw();m.zRot=q.roll();
            children.put(s.id(),m);
        }
    }
    /** Draw in the same unscaled parent PoseStack as the opaque body. Use its CUTOUT/opaque pass,
        before traversing the ModelPart transform. Mesh and body share the entity atlas and provided packed light.
        All pose controls are visual only; the distal tail feature has no action. */
    public static void renderTail(PoseStack stack,VertexConsumer out,int light,int overlay,float age,float inverted,float sway,float cast,float snap){
        var p=stack.last();
        for(var q:tail(age,inverted,sway,cast,snap)) write(p,out,q,light,overlay);
    }
    private static void write(PoseStack.Pose s,VertexConsumer out,Quad q,int light,int overlay){
        var cross=q.b().p().minus(q.a().p()).cross(q.c().p().minus(q.a().p()));
        if(cross.mag()<1e-8)return;
        var n=s.normal().transform(new Vector3f((float)cross.x(),(float)cross.y(),(float)cross.z())).normalize();
        put(s,out,q.a(),n,light,overlay);put(s,out,q.b(),n,light,overlay);put(s,out,q.c(),n,light,overlay);put(s,out,q.d(),n,light,overlay);
    }
    private static void put(PoseStack.Pose s,VertexConsumer out,Point p,Vector3f n,int light,int overlay){
        float k=SCALE/16f;
        out.addVertex(s.pose(),(float)p.p().x()*k,(float)p.p().y()*k,(float)p.p().z()*k)
           .setColor(255,255,255,255).setUv(p.u(),p.v()).setOverlay(overlay).setLight(light).setNormal(n.x(),n.y(),n.z());
    }
}
