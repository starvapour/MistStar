package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import static cn.miststar.PrismDancerGeometry.*;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class PrismDancerParts {
    private PrismDancerParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:PrismDancerGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,PrismDancerGeometry.ATLAS,PrismDancerGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0);
        return root;
    }
    /** Ground plane is y=0 in model space. Map -Y to world up before rendering.
     * Apply after pose reset. Call once per frame. turn is a visual blend input, not movement or audio. */
    public static void animate(ModelPart root,float age,float turn) {
        root.xScale=root.yScale=root.zScale=PrismDancerGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:PrismDancerGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=PrismDancerGeometry.pose(s,age,turn);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=true;
            map.put(s.id(),child);
        }
    }

    private record Placed(Face face,Vec a,Vec b,Vec c,Vec d,Vec n) {
        float depth(Vec view){return a.plus(b).plus(c).plus(d).mul(.25f).dot(view);}
    }
    /** Alpha-capable QUADS, ordinary scene light. View is a local direction toward the eye.
     * The optional hue modulation is not a screen, lighting or refraction shader. */
    public static void drawOptics(PoseStack stack,VertexConsumer into,Vec view,
                                  float age,float turn,float rainbow,boolean trail,int light,int overlay) {
        List<Placed> all=new ArrayList<>();
        Vec eye=view.unit();
        for(var f:WING_MESH){
            var p=wingPose(f.unit(),age,turn);
            var n=transform(f.normal(),p,true);
            if(n.dot(eye)<=0)continue;
            all.add(new Placed(f,transform(f.a().p(),p,false),transform(f.b().p(),p,false),
                transform(f.c().p(),p,false),transform(f.d().p(),p,false),n));
        }
        if(trail)for(var f:grainMesh(age,turn)){
            if(f.normal().dot(eye)<=0)continue;
            all.add(new Placed(f,f.a().p(),f.b().p(),f.c().p(),f.d().p(),f.normal()));
        }
        all.sort(Comparator.comparingDouble(q->q.depth(eye)));
        var mat=stack.last();
        for(var x:all){
            var f=x.face();int c=color(f,eye,rainbow);
            put(mat,into,f.a(),x.a(),x.n(),c,light,overlay);
            put(mat,into,f.b(),x.b(),x.n(),c,light,overlay);
            put(mat,into,f.c(),x.c(),x.n(),c,light,overlay);
            put(mat,into,f.d(),x.d(),x.n(),c,light,overlay);
        }
    }
    private static void put(PoseStack.Pose ps,VertexConsumer out,Vertex uv,Vec v,Vec n,int rgb,int light,int overlay){
        float s=SCALE/16;
        out.addVertex(ps,v.x()*s,v.y()*s,v.z()*s)
            .setColor((rgb>>>16)&255,(rgb>>>8)&255,rgb&255,255)
            .setUv(uv.u(),uv.v()).setOverlay(overlay).setLight(light).setNormal(ps,n.x(),n.y(),n.z());
    }
}
