package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

final class FlutebeakCraneParts {
    private final ModelPart root;
    private final ModelPart[] segments=new ModelPart[FlutebeakCraneGeometry.SECTIONS.size()];
    FlutebeakCraneParts(){
        var mesh=new MeshDefinition();
        int index=0;
        for(var s:FlutebeakCraneGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(b.dx(),b.dy(),b.dz()));
            var p=s.rest();
            mesh.getRoot().addOrReplaceChild("joint"+index++,cubes,PartPose.offsetAndRotation(p.x(),p.y(),p.z(),p.pitch(),p.yaw(),p.roll()));
        }
        root=LayerDefinition.create(mesh,FlutebeakCraneGeometry.ATLAS,FlutebeakCraneGeometry.ATLAS).bakeRoot();
        root.xScale=root.yScale=root.zScale=FlutebeakCraneGeometry.SCALE;
        for(int i=0;i<segments.length;i++)segments[i]=root.getChild("joint"+i);
    }
    ModelPart pose(float age,float flight,float song){
        int index=0;
        for(var s:FlutebeakCraneGeometry.SECTIONS){
            var part=segments[index++];
            var p=FlutebeakCraneGeometry.pose(s,age,flight,song);
            part.setPos(p.x(),p.y(),p.z());
            part.xRot=p.pitch();part.yRot=p.yaw();part.zRot=p.roll();
            part.yScale=p.ys();
        }
        return root;
    }
}
