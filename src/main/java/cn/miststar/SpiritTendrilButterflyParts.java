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
public final class SpiritTendrilButterflyParts {
    private SpiritTendrilButterflyParts() {}
    public enum Flash { OFF, ON }
    public static LayerDefinition createLayer(){return create(false);}
    public static LayerDefinition createGlowLayer(){return create(true);}
    private static LayerDefinition create(boolean glowOnly){
        var mesh=new MeshDefinition();
        var parents=new HashMap<String,PartDefinition>();parents.put("",mesh.getRoot());
        for(var s:SpiritTendrilButterflyGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                if(glowOnly && !SpiritTendrilButterflyGeometry.isGlow(b))continue;
                float f=glowOnly?SpiritTendrilButterflyGeometry.OVERLAY_INFLATE:0;
                float inset=SpiritTendrilButterflyGeometry.insetY(b.material());
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(f,f-inset,f));
            }
            parents.put(s.id(),parents.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z())));
        }
        return LayerDefinition.create(mesh,SpiritTendrilButterflyGeometry.ATLAS,SpiritTendrilButterflyGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();animate(root,0,0,0,0);return root;
    }
    public static ModelPart bakeGlow(){
        var root=createGlowLayer().bakeRoot();animateGlow(root,0,0,0,0,Flash.OFF);return root;
    }
    /** Draw the base using appropriate translucent wing sampling. */
    public static void animate(ModelPart root,float age,float opening,float flight,float settle){ apply(root,age,opening,flight,settle,true); }
    /** Overlay mesh matching the base pose. Call at the same parameters. OFF is invisible. */
    public static void animateGlow(ModelPart root,float age,float opening,float flight,float settle,Flash flash){
        apply(root,age,opening,flight,settle,flash==Flash.ON);
    }
    private static void apply(ModelPart root,float age,float opening,float flight,float settle,boolean visible){
        root.visible=visible;root.xScale=root.yScale=root.zScale=SpiritTendrilButterflyGeometry.SCALE;
        var parents=new HashMap<String,ModelPart>();parents.put("",root);
        for(var s:SpiritTendrilButterflyGeometry.SECTIONS){
            var child=parents.get(s.parent()).getChild(s.id());
            var p=SpiritTendrilButterflyGeometry.pose(s,age,opening,flight,settle);
            child.setPos(p.x(),p.y(),p.z());child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            parents.put(s.id(),child);
        }
    }
}
