package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Client visual layer only. No entity registration, gameplay or gameplay effects. */
public final class PolarGullParts {

    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var parts=new HashMap<String,PartDefinition>();
        parts.put("",mesh.getRoot());
        for (var s:PolarGullGeometry.SECTIONS) {
            var cubes=CubeListBuilder.create();
            for (var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=parts.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            parts.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,PolarGullGeometry.ATLAS,PolarGullGeometry.ATLAS);
    }
    final ModelPart root=createLayer().bakeRoot();
    private final ModelPart[] joints=new ModelPart[PolarGullGeometry.SECTIONS.size()];

    PolarGullParts() {
        var parts=new HashMap<String,ModelPart>();
        parts.put("",root);
        int i=0;
        for (var s:PolarGullGeometry.SECTIONS) {
            var part=parts.get(s.parent()).getChild(s.id());
            parts.put(s.id(),part);
            joints[i++]=part;
        }
    }

    void animate(float age,float flight,float bank) {
        int i=0;
        for (var s:PolarGullGeometry.SECTIONS) {
            var part=joints[i++];
            var p=PolarGullGeometry.pose(s,age,flight,bank);
            part.setPos(p.x(),p.y(),p.z());
            part.xRot=p.pitch();
            part.yRot=p.yaw();
            part.zRot=p.roll();
            part.visible=p.visible();
        }
    }
}
