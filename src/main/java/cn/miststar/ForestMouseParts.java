package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class ForestMouseParts {
    private ForestMouseParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:ForestMouseGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,ForestMouseGeometry.ATLAS,ForestMouseGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0,0,false);
        return root;
    }
    /** Local +Y down. Optional harmless mouth prop: no pickup, burrow, family behavior or registered fruit. */
    public static void animate(ModelPart root,float age,float walk,float sprint,boolean carry) {
        root.xScale=root.yScale=root.zScale=ForestMouseGeometry.SCALE;
        float ground=ForestMouseGeometry.groundOffset(age,walk,sprint);
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:ForestMouseGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=ForestMouseGeometry.pose(s,age,walk,sprint,carry);
            child.setPos(p.x(),p.y()+(s.parent().isEmpty()?ground:0),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }
}
