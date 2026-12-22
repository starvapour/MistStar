package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class GlowEyeVultureParts {
    private GlowEyeVultureParts() {}
    public static LayerDefinition createLayer(){return layer(false);}
    public static LayerDefinition createGlowLayer(){return layer(true);}
    private static LayerDefinition layer(boolean emissive) {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:GlowEyeVultureGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())if(b.material().equals("glow")==emissive)
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,GlowEyeVultureGeometry.ATLAS,GlowEyeVultureGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0,1);
        return root;
    }
    /** Ground plane is y=0 in model space. Map -Y to world up before rendering.
     * Apply after pose reset. Call once per frame. spread and cover are visual inputs, not behavior or audio. */
    public static void animate(ModelPart root,float age,float spread,float cover) {
        root.xScale=root.yScale=root.zScale=GlowEyeVultureGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:GlowEyeVultureGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=GlowEyeVultureGeometry.pose(s,age,spread,cover);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }
    /** Model shares pivots and UVs with the base. Pose it identically and render with
     * textures/entity/glow_eye_vulture_emissive.png and full-bright packed light.
     * No external lighting, registration or runtime invocation is included. */
    public static ModelPart bakeGlow(){
        var root=createGlowLayer().bakeRoot();
        animate(root,0,0,1);
        return root;
    }
}
