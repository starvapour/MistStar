package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class RingfishParts {
    private RingfishParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:RingfishGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,RingfishGeometry.ATLAS,RingfishGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0);
        return root;
    }
    /** The fish follows model coordinates +Y down, -Z forward; it has no collision or surface snap.
     * Apply after pose reset. Call once per frame. swim is a visual blend, not movement or audio. */
    public static void animate(ModelPart root,float age,float swim) {
        root.xScale=root.yScale=root.zScale=RingfishGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:RingfishGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=RingfishGeometry.pose(s,age,swim);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }

    /** Draw paired organs from the same visual root and in the same normal entity material as the cuboid fish.
     * The optional alpha overlay consumer reads GLOW_TEXTURE and receives only ring patch geometry. */
    public static void drawRings(PoseStack stack,VertexConsumer base,VertexConsumer glow,
                                 float age,float pulse,boolean showGlow,int packedLight,int overlay){
        if(base!=null) for(var q:RingfishGeometry.rings(age,pulse,false))quad(stack.last(),base,q,packedLight,overlay);
        if(showGlow && glow!=null)
            for(var q:RingfishGeometry.rings(age,pulse,true))quad(stack.last(),glow,q,LightTexture.FULL_BRIGHT,overlay);
    }
    private static void quad(PoseStack.Pose p,VertexConsumer buffer,RingfishGeometry.Quad q,int light,int blend) {
        var n=q.normal();
        emit(p,buffer,q.a(),n,q.u()+.5f,q.v()+.5f,light,blend);
        emit(p,buffer,q.b(),n,q.u()+3.5f,q.v()+.5f,light,blend);
        emit(p,buffer,q.c(),n,q.u()+3.5f,q.v()+3.5f,light,blend);
        emit(p,buffer,q.d(),n,q.u()+.5f,q.v()+3.5f,light,blend);
    }
    private static void emit(PoseStack.Pose ps,VertexConsumer into,RingfishGeometry.Vec v,RingfishGeometry.Vec n,float u,float w,int light,int overlay){
        float k=RingfishGeometry.SCALE/16;
        into.addVertex(ps,v.x()*k,v.y()*k,v.z()*k).setColor(255,255,255,255)
            .setUv(u/RingfishGeometry.ATLAS,w/RingfishGeometry.ATLAS)
            .setOverlay(overlay).setLight(light).setNormal(ps,n.x(),n.y(),n.z());
    }
}
