package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

final class FootmawDrakeParts {
    private final ModelPart root;
    private final ModelPart[] all=new ModelPart[FootmawDrakeGeometry.SECTIONS.size()];
    FootmawDrakeParts(){
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>();map.put("",mesh.getRoot());
        for(var s:FootmawDrakeGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(b.dx(),b.dy(),b.dz()));
            map.put(s.id(),map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.ZERO));
        }
        root=LayerDefinition.create(mesh,FootmawDrakeGeometry.ATLAS,FootmawDrakeGeometry.ATLAS).bakeRoot();
        root.xScale=root.yScale=root.zScale=FootmawDrakeGeometry.SCALE;
        var parts=new HashMap<String,ModelPart>();parts.put("",root);
        int i=0;
        for(var s:FootmawDrakeGeometry.SECTIONS){
            var part=parts.get(s.parent()).getChild(s.id());all[i++]=part;parts.put(s.id(),part);
        }
    }
    ModelPart pose(float age,float stride,float drink,float kick,float roll,float fear,float feed,float look){
        int i=0;
        for(var p:FootmawDrakeGeometry.frame(age,stride,drink,kick,roll,fear,feed,look)){
            var part=all[i++];
            part.setPos(p.x(),p.y(),p.z());
            part.xRot=p.pitch();part.yRot=p.yaw();part.zRot=p.roll();
            part.xScale=p.sx();part.yScale=p.sy();part.zScale=p.sz();
        }
        return root;
    }
}
