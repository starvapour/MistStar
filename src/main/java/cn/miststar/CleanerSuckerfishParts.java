package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

public final class CleanerSuckerfishParts {

    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:CleanerSuckerfishGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                float iy=CleanerSuckerfishGeometry.insetY(b.material()), ix=CleanerSuckerfishGeometry.insetX(b.material());
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(-ix,-iy,0));
            }
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,CleanerSuckerfishGeometry.ATLAS,CleanerSuckerfishGeometry.ATLAS);
    }
    final ModelPart root=createLayer().bakeRoot();
    private final ModelPart[] joints=new ModelPart[CleanerSuckerfishGeometry.SECTIONS.size()];

    CleanerSuckerfishParts() {
        root.xScale=root.yScale=root.zScale=CleanerSuckerfishGeometry.SCALE;
        var map=new HashMap<String,ModelPart>();
        map.put("",root);
        int i=0;
        for (var s:CleanerSuckerfishGeometry.SECTIONS) {
            var child=map.get(s.parent()).getChild(s.id());
            map.put(s.id(),child);
            joints[i++]=child;
        }
    }

    void animate(float age,float swim) {
        int i=0;
        for (var s:CleanerSuckerfishGeometry.SECTIONS) {
            var child=joints[i++];
            var p=CleanerSuckerfishGeometry.pose(s,age,swim);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();
            child.yRot=p.yaw();
            child.zRot=p.roll();
            child.visible=p.visible();
        }
    }
}
