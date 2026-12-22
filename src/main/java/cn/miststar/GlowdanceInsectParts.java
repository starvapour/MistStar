package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client-side optional draw layers only. No renderer registration, flash timer, lighting or interactions. */
public final class GlowdanceInsectParts {
    private GlowdanceInsectParts() {}
    public enum Flash { OFF, ON }
    public static LayerDefinition createLayer(){return create(false);}
    public static LayerDefinition createGlowLayer(){return create(true);}
    private static LayerDefinition create(boolean glowOnly){
        var mesh=new MeshDefinition();
        var parents=new HashMap<String,PartDefinition>();parents.put("",mesh.getRoot());
        for(var s:GlowdanceInsectGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                if(glowOnly && !GlowdanceInsectGeometry.isGlow(b))continue;
                float f=glowOnly?GlowdanceInsectGeometry.OVERLAY_INFLATE:0;
                float inset=GlowdanceInsectGeometry.insetY(b.material());
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(f,f-inset,f));
            }
            parents.put(s.id(),parents.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z())));
        }
        return LayerDefinition.create(mesh,GlowdanceInsectGeometry.ATLAS,GlowdanceInsectGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();animate(root,0,0);return root;
    }
    public static ModelPart bakeGlow(){
        var root=createGlowLayer().bakeRoot();animateGlow(root,0,0,Flash.OFF);return root;
    }
    /** Draw the base using appropriate translucent wing sampling. */
    public static void animate(ModelPart root,float age,float flight){ apply(root,age,flight,true); }
    /** Overlay mesh matching the base pose. Call at the same age/flight. OFF is invisible. */
    public static void animateGlow(ModelPart root,float age,float flight,Flash flash){
        apply(root,age,flight,flash==Flash.ON);
    }
    private static void apply(ModelPart root,float age,float flight,boolean visible){
        root.visible=visible;root.xScale=root.yScale=root.zScale=GlowdanceInsectGeometry.SCALE;
        var parents=new HashMap<String,ModelPart>();parents.put("",root);
        for(var s:GlowdanceInsectGeometry.SECTIONS){
            var child=parents.get(s.parent()).getChild(s.id());
            var p=GlowdanceInsectGeometry.pose(s,age,flight);
            child.setPos(p.x(),p.y(),p.z());child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            parents.put(s.id(),child);
        }
    }
}
