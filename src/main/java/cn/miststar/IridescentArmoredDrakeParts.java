package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class IridescentArmoredDrakeParts {
    // Level ankles keep the support pair at the rest height for the entire walk cycle.
    private static final float FLOOR=IridescentArmoredDrakeGeometry.groundOffset(0,0);
    private IridescentArmoredDrakeParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:IridescentArmoredDrakeGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(2*b.u(),2*b.v()).addBox(2*b.x(),2*b.y(),2*b.z(),2*b.w(),2*b.h(),2*b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(2*s.x(),2*s.y(),2*s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,512,512);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0,0);
        return root;
    }
    /** Same render type and scene light for both albedos. Choose one; never full-bright or a duplicate overlay. */
    public static RenderType armorType(ResourceLocation neutralAtlas,ResourceLocation reflectiveAtlas,boolean showReflective){
        return RenderType.entityCutoutNoCull(showReflective?reflectiveAtlas:neutralAtlas);
    }
    /** Pure four-foot visual motion; no terrain or entity behavior. */
    public static void animate(ModelPart root,float age,float stride,float graze) {
        root.xScale=root.yScale=root.zScale=IridescentArmoredDrakeGeometry.SCALE*.5f;
        float ground=FLOOR;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:IridescentArmoredDrakeGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=IridescentArmoredDrakeGeometry.pose(s,age,stride,graze);
            child.setPos(p.x()*2,2*(p.y()+(s.parent().isEmpty()?ground:0)),p.z()*2);
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }
}
