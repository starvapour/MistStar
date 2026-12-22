package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual layer only; no registration or tick handler. */
public final class RuststoneCreatureParts {
    private RuststoneCreatureParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:RuststoneCreatureGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,RuststoneCreatureGeometry.ATLAS,RuststoneCreatureGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0);
        return root;
    }
    /** Ground plane is y=0 in model space. For block rendering map -Y to world up.
     * Apply after pose reset. Rigid shell offsets only; no impact or locomotion mechanics. */
    public static void animate(ModelPart root,float age,float amount) {
        root.xScale=root.yScale=root.zScale=RuststoneCreatureGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:RuststoneCreatureGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=RuststoneCreatureGeometry.pose(s,age,amount);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=true;
            map.put(s.id(),child);
        }
    }
}
