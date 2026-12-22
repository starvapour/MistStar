package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import java.util.HashMap;

/** Client only; a visual layer only; no registration or tick handler. */
public final class LivingFlyingDiscParts {
    private LivingFlyingDiscParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:LivingFlyingDiscGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),new CubeDeformation(-b.inset()));
            var p=LivingFlyingDiscGeometry.pose(s,0);
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offsetAndRotation(s.x(),s.y(),s.z(),p.pitch(),p.yaw(),p.roll()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,LivingFlyingDiscGeometry.ATLAS,LivingFlyingDiscGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        root.xScale=root.yScale=root.zScale=LivingFlyingDiscGeometry.SCALE;
        return root;
    }
    public static void animate(ModelPart root,float age,float pitch){
        root.xRot=pitch;
        root.getChild("disc").yRot=LivingFlyingDiscGeometry.pose(LivingFlyingDiscGeometry.SECTIONS.getFirst(),age).yaw();
    }
}
