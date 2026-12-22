package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

final class AstralEyestalkParts {
    private final ModelPart root;
    private final ModelPart[] all=new ModelPart[AstralEyestalkGeometry.SECTIONS.size()];
    AstralEyestalkParts(){
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>();map.put("",mesh.getRoot());
        for(var s:AstralEyestalkGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(b.dx(),b.dy(),b.dz()));
            map.put(s.id(),map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.ZERO));
        }
        root=LayerDefinition.create(mesh,AstralEyestalkGeometry.ATLAS,AstralEyestalkGeometry.ATLAS).bakeRoot();
        root.xScale=root.yScale=root.zScale=AstralEyestalkGeometry.SCALE;
        var parts=new HashMap<String,ModelPart>();parts.put("",root);
        int i=0;
        for(var s:AstralEyestalkGeometry.SECTIONS){
            var part=parts.get(s.parent()).getChild(s.id());all[i++]=part;parts.put(s.id(),part);
        }
    }
    void pose(float age,float crawl,float open,float aim){
        int i=0;
        for(var s:AstralEyestalkGeometry.SECTIONS){
            var part=all[i++];
            var p=AstralEyestalkGeometry.pose(s,age,crawl,open,aim);
            part.setPos(p.x(),p.y(),p.z());
            part.xRot=p.pitch();part.yRot=p.yaw();part.zRot=p.roll();
            part.xScale=p.sx();part.yScale=p.sy();part.zScale=p.sz();
        }
    }
    ModelPart layer(boolean glass){
        int i=0;
        for(var s:AstralEyestalkGeometry.SECTIONS){
            var part=all[i++];
            part.skipDraw=(s.kind()==AstralEyestalkGeometry.SHELL)!=glass;
            part.visible=!part.skipDraw || s.kind()==AstralEyestalkGeometry.HUB;
        }
        return root;
    }
}
