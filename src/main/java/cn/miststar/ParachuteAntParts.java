package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Comparator;
import static cn.miststar.ParachuteAntGeometry.*;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class ParachuteAntParts {
    private ParachuteAntParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:ParachuteAntGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,ParachuteAntGeometry.ATLAS,ParachuteAntGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0,0);
        return root;
    }
    /** Ground plane is y=0 in model space. Map -Y to world up before rendering.
     * Apply after pose reset. Call once per frame. crawl and canopy are visual values, not motion or wind sampling. */
    public static void animate(ModelPart root,float age,float crawl,float canopy) {
        root.xScale=root.yScale=root.zScale=ParachuteAntGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:ParachuteAntGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=ParachuteAntGeometry.pose(s,age,crawl,canopy);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }

    /** Optional render adapter. The client supplies a local camera direction and a translucent QUADS
     * consumer bound to SILK_TEXTURE. Body can be drawn first with the ordinary packed scene light. */
    public static void drawSilk(PoseStack stack, VertexConsumer through,Vec view,
                                 float age,float unfold,float breeze,int light,int overlay){
        Vec unit=view.unit();
        var sorted=silk(age,unfold,breeze).stream()
            .sorted(Comparator.comparingDouble(f->unit.dot(f.a().plus(f.b()).plus(f.c()).plus(f.d()).mul(.25f))))
            .toList();
        for(var f:sorted){
            var n=f.normal();
            boolean front=n.dot(unit)>=0;
            if(!front&&f.material()!=0)continue;
            if(!front)n=n.mul(-1);
            var points=new Vec[]{f.a(),f.b(),f.c(),f.d()};
            float[] us={f.u()+.5f,f.u()+f.w()-.5f,f.u()+f.w()-.5f,f.u()+.5f};
            float[] vs={f.v()+.5f,f.v()+.5f,f.v()+f.h()-.5f,f.v()+f.h()-.5f};
            int[] order=front?new int[]{0,1,2,3}:new int[]{0,3,2,1};
            if(f.c().equals(f.d())){
                order=front?new int[]{0,1,2,2}:new int[]{0,2,1,1};
            }
            for(int j:order)put(stack.last(),through,points[j],n,us[j],vs[j],light,overlay);
        }
    }
    private static void put(PoseStack.Pose p,VertexConsumer consumer,Vec v,Vec n,float u,float w,int light,int overlay){
        float k=SCALE/16;
        consumer.addVertex(p,v.x()*k,v.y()*k,v.z()*k)
            .setColor(255,255,255,255).setUv(u/SILK_ATLAS,w/SILK_ATLAS)
            .setOverlay(overlay).setLight(light).setNormal(p,n.x(),n.y(),n.z());
    }
}
