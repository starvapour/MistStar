package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual layer only; no registration or tick handler. */
public final class SighWhaleParts {
    private SighWhaleParts() {}
    public static LayerDefinition createLayer() {
        return createLayer(false);
    }
    static LayerDefinition createLayer(boolean calf) {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:SighWhaleGeometry.SECTIONS){
            if (calf && !(s.id().equals("body") || s.id().equals("peduncle") || s.id().equals("tail") || s.id().startsWith("fin"))) continue;
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                float inset=SighWhaleGeometry.insetXZ(b.material());
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(-inset,0,-inset));
            }
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,SighWhaleGeometry.ATLAS,SighWhaleGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0);
        return root;
    }
    /** Origin at the adult torso; -Y is up.
     * Apply after pose reset. No breathing, sampling or entity motion. */
    public static void animate(ModelPart root,float age,float sway) {
        animate(root,age,sway,false);
    }
    static void animate(ModelPart root,float age,float sway,boolean calf) {
        root.xScale=root.yScale=root.zScale=SighWhaleGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:SighWhaleGeometry.SECTIONS){
            if (calf && (!map.containsKey(s.parent()) || !map.get(s.parent()).hasChild(s.id()))) continue;
            var child=map.get(s.parent()).getChild(s.id());
            var p=SighWhaleGeometry.pose(s,age,sway);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }
}
