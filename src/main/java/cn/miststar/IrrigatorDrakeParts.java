package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Client-only visual pieces; no spawn, registry, AI, effect or real environment changes. */
public final class IrrigatorDrakeParts {
    private IrrigatorDrakeParts() {}
    public static LayerDefinition createBodyLayer(){return make(false);}
    public static LayerDefinition createWingLayer(){return make(true);}
    private static LayerDefinition make(boolean wingPass){
        var mesh=new MeshDefinition();
        var nodes=new HashMap<String,PartDefinition>();nodes.put("",mesh.getRoot());
        for(var s:IrrigatorDrakeGeometry.SECTIONS){
            var builder=CubeListBuilder.create();
            for(var b:s.boxes())
                if(b.material().startsWith("membrane_")==wingPass)
                    builder.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=nodes.get(s.parent()).addOrReplaceChild(s.id(),builder,PartPose.offset(s.x(),s.y(),s.z()));
            nodes.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,IrrigatorDrakeGeometry.ATLAS,IrrigatorDrakeGeometry.ATLAS);
    }
    public static ModelPart bakeBody(){var r=createBodyLayer().bakeRoot();animate(r,0,0,0);return r;}
    public static ModelPart bakeWings(){var r=createWingLayer().bakeRoot();animate(r,0,0,0);return r;}
    /** Call independently on both roots after pose reset. Render body cutout (toe webs), membranes in a translucent pass. */
    public static void animate(ModelPart root,float age,float flight,float inflate){
        root.xScale=root.yScale=root.zScale=IrrigatorDrakeGeometry.SCALE;
        var nodes=new HashMap<String,ModelPart>();nodes.put("",root);
        for(var s:IrrigatorDrakeGeometry.SECTIONS){
            var child=nodes.get(s.parent()).getChild(s.id());
            var p=IrrigatorDrakeGeometry.pose(s,age,flight,inflate);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.xScale=p.sx();child.yScale=p.sy();child.zScale=p.sz();
            child.visible=p.visible();
            nodes.put(s.id(),child);
        }
    }
}
