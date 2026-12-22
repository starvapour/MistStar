package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual layer only; no registration or tick handler. */
public final class FruitMimicBugParts {

    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:FruitMimicBugGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                float inset=FruitMimicBugGeometry.inset(b.material());
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(-inset,0,-inset));
            }
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,FruitMimicBugGeometry.ATLAS,FruitMimicBugGeometry.ATLAS);
    }
    final ModelPart root=createLayer().bakeRoot();
    private final ModelPart[] joints=new ModelPart[FruitMimicBugGeometry.SECTIONS.size()];

    FruitMimicBugParts() {
        root.xScale=root.yScale=root.zScale=FruitMimicBugGeometry.SCALE;
        var map=new HashMap<String,ModelPart>();
        map.put("",root);
        int index=0;
        for (var s:FruitMimicBugGeometry.SECTIONS) {
            var child=map.get(s.parent()).getChild(s.id());
            map.put(s.id(),child);
            joints[index++]=child;
        }
    }

    void animate(float age,float opening) {
        int index=0;
        for (var s:FruitMimicBugGeometry.SECTIONS) {
            var child=joints[index++];
            var p=FruitMimicBugGeometry.pose(s,age,opening);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();
            child.yRot=p.yaw();
            child.zRot=p.roll();
            child.visible=p.visible();
        }
    }
}
