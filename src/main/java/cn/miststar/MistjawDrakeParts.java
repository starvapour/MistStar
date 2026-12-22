package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;
import cn.miststar.MistjawDrakeGeometry.Pass;

/** A purely visual body and fully separable light-receiving glass whiskers. No world interaction. */
public final class MistjawDrakeParts {
    private MistjawDrakeParts() {}

    public static LayerDefinition createLayer(Pass pass){
        var b=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>();map.put("",b.getRoot());
        for(var s:MistjawDrakeGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var box:s.boxes()){
                if(!MistjawDrakeGeometry.inPass(box,pass)) continue;
                float thin=MistjawDrakeGeometry.insetY(box.material());
                cubes.texOffs(box.u(),box.v()).addBox(box.x(),box.y(),box.z(),box.w(),box.h(),box.d(),new CubeDeformation(0,-thin,0));
            }
            map.put(s.id(),map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z())));
        }
        return LayerDefinition.create(b,MistjawDrakeGeometry.ATLAS,MistjawDrakeGeometry.ATLAS);
    }
    public static ModelPart bake(Pass pass){
        var m=createLayer(pass).bakeRoot();animate(m,pass,0,0,0);return m;
    }
    /** The glass layer must receive ordinary light and use translucent sampling. */
    public static void animate(ModelPart root,Pass pass,float age,float walk,float aim){
        root.visible=true;
        root.xScale=root.yScale=root.zScale=MistjawDrakeGeometry.SCALE;
        var map=new HashMap<String,ModelPart>();map.put("",root);
        for(var s:MistjawDrakeGeometry.SECTIONS){
            var m=map.get(s.parent()).getChild(s.id());
            var p=MistjawDrakeGeometry.pose(s,age,walk,aim);
            m.setPos(p.x(),p.y(),p.z());m.xRot=p.pitch();m.yRot=p.yaw();m.zRot=p.roll();
            map.put(s.id(),m);
        }
    }
}
