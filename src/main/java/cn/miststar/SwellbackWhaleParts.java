package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import static cn.miststar.SwellbackWhaleGeometry.*;

final class SwellbackWhaleParts {
    final ModelPart root;
    private final ModelPart[] parts=new ModelPart[SECTIONS.size()];
    SwellbackWhaleParts(){
        var mesh=new MeshDefinition();
        var nodes=new HashMap<String,PartDefinition>();nodes.put("",mesh.getRoot());
        for(var s:SECTIONS){
            var builder=CubeListBuilder.create();
            for(var b:s.boxes())builder.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            nodes.put(s.id(),nodes.get(s.parent()).addOrReplaceChild(s.id(),builder,PartPose.offset(s.x(),s.y(),s.z())));
        }
        root=LayerDefinition.create(mesh,ATLAS,ATLAS).bakeRoot();
        var baked=new HashMap<String,ModelPart>();baked.put("",root);int i=0;
        for(var s:SECTIONS){
            var b=baked.get(s.parent()).getChild(s.id());parts[i++]=b;baked.put(s.id(),b);
        }
    }
    void apply(float t,float slap,float weak){
        int i=0;
        for(var s:SECTIONS){
            var p=pose(s,t,slap,weak);var part=parts[i++];
            part.xRot=p.pitch();part.yRot=p.yaw();part.zRot=p.roll();
        }
    }
}
