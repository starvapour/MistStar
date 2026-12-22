package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

final class WheelfaceBeastParts {
    private final ModelPart root;
    private final ModelPart[] segments=new ModelPart[WheelfaceBeastGeometry.SECTIONS.size()];
    WheelfaceBeastParts(){
        var mesh=new MeshDefinition();
        int index=0;
        for(var s:WheelfaceBeastGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(b.dx(),b.dy(),b.dz()));
            var p=s.rest();
            mesh.getRoot().addOrReplaceChild("joint"+index++,cubes,PartPose.offsetAndRotation(p.x(),p.y(),p.z(),p.pitch(),p.yaw(),p.roll()));
        }
        root=LayerDefinition.create(mesh,WheelfaceBeastGeometry.ATLAS,WheelfaceBeastGeometry.ATLAS).bakeRoot();
        for(int i=0;i<segments.length;i++)segments[i]=root.getChild("joint"+i);
    }
    ModelPart pose(float age,float stride,float swipe,float recoil,boolean detail){
        int index=0;
        for(var s:WheelfaceBeastGeometry.SECTIONS){
            var part=segments[index++];
            if(s.kind()==WheelfaceBeastGeometry.BODY)continue;
            part.visible=!detail || s.kind()!=WheelfaceBeastGeometry.FAR;
            var p=WheelfaceBeastGeometry.pose(s,age,stride,swipe,recoil);
            part.setPos(p.x(),p.y(),p.z());
            part.xRot=p.pitch();part.yRot=p.yaw();part.zRot=p.roll();
            part.xScale=p.xs();part.yScale=p.ys();part.zScale=p.zs();
        }
        return root;
    }
}
