package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import static cn.miststar.GreyRingCraneGeometry.*;

/** Client-only adult rig. */
public final class GreyRingCraneParts {
    private GreyRingCraneParts(){}
    public static LayerDefinition createLayer(){
        var mesh=new MeshDefinition();
        var defs=new HashMap<String,PartDefinition>();
        defs.put("",mesh.getRoot());
        for(var s:SECTIONS){
            var items=CubeListBuilder.create();
            for(var b:s.boxes()){
                items.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            }
            defs.put(s.id(),defs.get(s.parent()).addOrReplaceChild(s.id(),items,PartPose.offset(s.x(),s.y(),s.z())));
        }
        return LayerDefinition.create(mesh,ATLAS,ATLAS);
    }
    public static ModelPart bake(){
        var r=createLayer().bakeRoot();
        animate(r,0,0,0);
        return r;
    }
    public static void animate(ModelPart root,float age,float practice,float hop){
        root.xScale=root.yScale=root.zScale=SCALE;
        var children=new HashMap<String,ModelPart>();children.put("",root);
        for(var s:SECTIONS){
            var m=children.get(s.parent()).getChild(s.id());
            var q=pose(s,age,practice,hop);
            m.setPos(q.x(),q.y(),q.z());m.xRot=q.pitch();m.yRot=q.yaw();m.zRot=q.roll();
            children.put(s.id(),m);
        }
    }
}
