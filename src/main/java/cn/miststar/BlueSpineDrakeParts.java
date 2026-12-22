package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class BlueSpineDrakeParts {
    private BlueSpineDrakeParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:BlueSpineDrakeGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                var mapped=cubes.texOffs(b.u(),b.v());
                if(b.material().startsWith("membrane_")) mapped.addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(0,-BlueSpineDrakeGeometry.MEMBRANE_INSET,0));
                else mapped.addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            }
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,BlueSpineDrakeGeometry.ATLAS,BlueSpineDrakeGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0,0,0,0);
        return root;
    }
    /** Ground plane is y=0 in model space. Map -Y to world up before rendering.
     * Apply after pose reset. Call once per frame. Flight/beat/dive/erected are visual blends only. Use an entity cutout-no-cull layer for the alpha silhouette of the unlit membrane. */
    public static void animate(ModelPart root,float age,float flight,float beat,float dive,float erected) {
        root.xScale=root.yScale=root.zScale=BlueSpineDrakeGeometry.SCALE;
        float ground=BlueSpineDrakeGeometry.groundOffset(age,flight,beat,dive,erected);
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:BlueSpineDrakeGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=BlueSpineDrakeGeometry.pose(s,age,flight,beat,dive,erected);
            child.setPos(p.x(),p.y()+(s.parent().isEmpty()?ground:0),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            child.zScale=s.id().endsWith("_canvas")?BlueSpineDrakeGeometry.membraneTension(flight):1;
            map.put(s.id(),child);
        }
    }
}
