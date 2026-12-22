package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import static cn.miststar.NightglowGeometry.*;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class NightglowParts {
    private NightglowParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:NightglowGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.boss()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,NightglowGeometry.BODY_ATLAS,NightglowGeometry.BODY_ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0);
        return root;
    }
    /** Ground plane is y=0 in model space. Map -Y to world up before rendering.
     * Apply after pose reset. Call once per frame. flight is a visual blend input, not movement or audio. */
    public static void animate(ModelPart root,float age,float flight) {
        root.xScale=root.yScale=root.zScale=NightglowGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:NightglowGeometry.SECTIONS){
            var child=map.get(s.boss()).getChild(s.id());
            var p=NightglowGeometry.pose(s,age,flight);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=true;
            map.put(s.id(),child);
        }
    }

    /** Draw wings with the same root transform and light as the body. Overlay is optional, alpha-capable,
     * and uses only the wing-dot mask. Neither flight input nor glow strength changes anything in world. */
    public static void drawWings(PoseStack stack,VertexConsumer membrane,VertexConsumer dots,
                                 float age,float flight,float glow,int light,int overlay) {
        for(int i=0;i<WINGS.size();i++){
            var p=wingPose(i,age,flight);float scale=SCALE/16;
            stack.pushPose();stack.translate(p.x()*scale,p.y()*scale,p.z()*scale);
            stack.mulPose(Axis.ZP.rotation(p.roll()));
            stack.mulPose(Axis.YP.rotation(p.yaw()));
            stack.mulPose(Axis.XP.rotation(p.pitch()));
            var mat=stack.last();int a=glowAlpha(i,age,glow);
            for(var q:WING_MESH)if(q.wingIndex()==i){
                if(membrane!=null) quad(mat,membrane,q,0,255,light,overlay);
                if(q.panel()&&dots!=null&&a>0)
                    quad(mat,dots,q,q.upper()?-.026f:.026f,a,LightTexture.FULL_BRIGHT,overlay);
            }
            stack.popPose();
        }
    }
    private static void quad(PoseStack.Pose p,VertexConsumer into,Face q,float yLift,int a,int light,int overlay){
        put(p,into,q.a(),q.n(),yLift,a,light,overlay);
        put(p,into,q.b(),q.n(),yLift,a,light,overlay);
        put(p,into,q.c(),q.n(),yLift,a,light,overlay);
        put(p,into,q.d(),q.n(),yLift,a,light,overlay);
    }
    private static void put(PoseStack.Pose p,VertexConsumer into,Vertex q,Vec n,float yLift,int a,int light,int overlay){
        float k=SCALE/16;var v=q.p();
        into.addVertex(p,v.x()*k,(v.y()+yLift)*k,v.z()*k).setColor(255,255,255,a)
          .setUv(q.u(),q.v()).setOverlay(overlay).setLight(light).setNormal(p,n.x(),n.y(),n.z());
    }
}
