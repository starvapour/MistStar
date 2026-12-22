package cn.miststar;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Optional unregistered client-model bake/pose adapter. Call from a client-side cutout visual pass. */
public final class TripleTubeFishParts {
    private TripleTubeFishParts(){}
    public static LayerDefinition createLayer(){
        var mesh=new MeshDefinition();
        Map<String,PartDefinition> parts=new HashMap<>();
        parts.put("",mesh.getRoot());
        for (var section:TripleTubeFishGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for (var b:section.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            parts.put(section.id(),parts.get(section.parent()).addOrReplaceChild(
                section.id(),cubes,PartPose.offset(section.neutral().x(),section.neutral().y(),section.neutral().z())));
        }
        return LayerDefinition.create(mesh,TripleTubeFishGeometry.ATLAS,TripleTubeFishGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0f);
        return root;
    }
    public static void animate(ModelPart root,float phase){
        root.xScale=root.yScale=root.zScale=TripleTubeFishGeometry.SCALE;
        Map<String,ModelPart> parts=new HashMap<>();
        parts.put("",root);
        for(var section:TripleTubeFishGeometry.SECTIONS){
            var child=parts.get(section.parent()).getChild(section.id());
            var p=TripleTubeFishGeometry.pose(section,phase);
            child.setPos(p.x(),p.y(),p.z());child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            parts.put(section.id(),child);
        }
    }
}
