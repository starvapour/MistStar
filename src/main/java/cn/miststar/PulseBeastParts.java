package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

final class PulseBeastParts {
    private final ModelPart root;
    private final ModelPart[] segments=new ModelPart[PulseBeastGeometry.SECTIONS.size()];
    PulseBeastParts(){
        var mesh=new MeshDefinition();
        int index=0;
        for(var s:PulseBeastGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(b.dx(),b.dy(),b.dz()));
            var p=s.rest();
            mesh.getRoot().addOrReplaceChild("joint"+index++,cubes,PartPose.offsetAndRotation(p.x(),p.y(),p.z(),p.pitch(),p.yaw(),p.roll()));
        }
        root=LayerDefinition.create(mesh,PulseBeastGeometry.ATLAS,PulseBeastGeometry.ATLAS).bakeRoot();
        for(int i=0;i<segments.length;i++)segments[i]=root.getChild("joint"+i);
    }
    ModelPart pose(float age,float stride,float raise,float down){
        int index=0;
        for(var s:PulseBeastGeometry.SECTIONS){
            var part=segments[index++];
            var p=PulseBeastGeometry.pose(s,age,stride,raise,down);
            part.setPos(p.x(),p.y(),p.z());
            part.xRot=p.pitch();part.yRot=p.yaw();part.zRot=p.roll();
            part.yScale=p.ys();
        }
        return root;
    }
}
