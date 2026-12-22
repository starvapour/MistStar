package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual layer only; no registration or tick handler. */
public final class GreenVineSnakeParts {
    private GreenVineSnakeParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:GreenVineSnakeGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,GreenVineSnakeGeometry.ATLAS,GreenVineSnakeGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0);
        return root;
    }
    /** Tail anchor is at the top of the model, +Y downward and wall behind +Z.
     * Apply after pose reset. No wall, capture or behavior logic. */
    public static void animate(ModelPart root,float age,float sway) {
        root.xScale=root.yScale=root.zScale=GreenVineSnakeGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:GreenVineSnakeGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=GreenVineSnakeGeometry.pose(s,age,sway);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=true;
            map.put(s.id(),child);
        }
    }
}
