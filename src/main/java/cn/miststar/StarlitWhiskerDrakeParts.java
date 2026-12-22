package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client visual adapter only. Not registered, and uses ordinary base lighting plus an optional isolated point texture; no world light. */
public final class StarlitWhiskerDrakeParts {
    private StarlitWhiskerDrakeParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:StarlitWhiskerDrakeGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                     new CubeDeformation(-b.ix(),-b.iy(),-b.iz()));
            }
            var p=StarlitWhiskerDrakeGeometry.pose(s,0f);
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,
                      PartPose.offsetAndRotation(p.x(),p.y(),p.z(),p.pitch(),p.yaw(),p.roll()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,StarlitWhiskerDrakeGeometry.ATLAS,StarlitWhiskerDrakeGeometry.ATLAS);
    }
    private final ModelPart[] bones=new ModelPart[StarlitWhiskerDrakeGeometry.SECTIONS.size()];
    final ModelPart root=createLayer().bakeRoot();
    public static StarlitWhiskerDrakeParts bake(){
        var rig=new StarlitWhiskerDrakeParts();
        var map=new HashMap<String,ModelPart>();map.put("",rig.root);
        int i=0;
        for(var s:StarlitWhiskerDrakeGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            rig.bones[i++]=child;
            map.put(s.id(),child);
        }
        return rig;
    }
    void apply(float age,float gait,float stride,float rest,float strain) {
        root.xScale=root.yScale=root.zScale=StarlitWhiskerDrakeGeometry.SCALE;
        int i=0;
        for(var s:StarlitWhiskerDrakeGeometry.SECTIONS){
            var child=bones[i++];
            var p=StarlitWhiskerDrakeGeometry.pose(s,s.kind()>=3 && s.kind()<=5?gait:age,stride,rest,strain);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();child.visible=p.visible();
        }
    }
}
