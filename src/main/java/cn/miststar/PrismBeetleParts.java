package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class PrismBeetleParts {
    private PrismBeetleParts() {}
    public static LayerDefinition createLayer() {
        return createLayer(false);
    }
    private static LayerDefinition createLayer(boolean field) {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:field?PrismBeetleGeometry.FIELD_SECTIONS:PrismBeetleGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,PrismBeetleGeometry.ATLAS,PrismBeetleGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0);
        return root;
    }
    public static ModelPart bakeField(){
        var root=createLayer(true).bakeRoot();
        animate(root,0,0);
        return root;
    }
    /** Ground plane is y=0 in model space. Map -Y to world up before rendering.
     * Apply after pose reset. Call once per frame. crawl is a visual blend; caller orients Y=0 onto the bark. */
    public static void animate(ModelPart root,float age,float crawl) {
        root.xScale=root.yScale=root.zScale=PrismBeetleGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:PrismBeetleGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=PrismBeetleGeometry.pose(s,age,crawl);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }

    /** Draw alongside the body, before any position stack change. Use the same entity texture and packed game light.
     * Supply a QUADS entity consumer. The last triangle vertex is repeated to keep the QUADS index valid.
     * View is a local direction from the model to the camera. The optional tint attenuates color only. */
    public static void drawCrystal(PoseStack stack, VertexConsumer into,PrismBeetleGeometry.Vec view,float spectrum,int light,int overlay) {
        drawCrystal(stack,into,view,spectrum,light,overlay,false);
    }
    static void drawCrystal(PoseStack stack, VertexConsumer into,PrismBeetleGeometry.Vec view,float spectrum,int light,int overlay,boolean flash) {
        var p=stack.last();
        for(var t:PrismBeetleGeometry.CRYSTAL){
            var n=t.normal();
            int rgb=flash?(t.crown()?0xb0ffdc:0x59ff9c):PrismBeetleGeometry.color(t,view,spectrum);
            emit(p,into,t.a(),n,t.u()+.5f,t.v()+.5f,rgb,light,overlay);
            emit(p,into,t.b(),n,t.u()+11.5f,t.v()+.5f,rgb,light,overlay);
            emit(p,into,t.c(),n,t.u()+.5f,t.v()+9.5f,rgb,light,overlay);
            emit(p,into,t.c(),n,t.u()+.5f,t.v()+9.5f,rgb,light,overlay);
        }
    }
    private static void emit(PoseStack.Pose p,VertexConsumer into,PrismBeetleGeometry.Vec v,PrismBeetleGeometry.Vec n,float u,float t,int rgb,int light,int overlay){
        float s=PrismBeetleGeometry.SCALE/16;
        into.addVertex(p,v.x()*s,v.y()*s,v.z()*s)
            .setColor((rgb>>>16)&255,(rgb>>>8)&255,rgb&255,255)
            .setUv(u/PrismBeetleGeometry.ATLAS,t/PrismBeetleGeometry.ATLAS)
            .setOverlay(overlay).setLight(light)
            .setNormal(p,n.x(),n.y(),n.z());
    }
}
