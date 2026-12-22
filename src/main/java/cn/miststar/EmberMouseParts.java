package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class EmberMouseParts {
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:EmberMouseGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,EmberMouseGeometry.ATLAS,EmberMouseGeometry.ATLAS);
    }
    final ModelPart root=createLayer().bakeRoot();
    private final ModelPart[] joints=new ModelPart[EmberMouseGeometry.SECTIONS.size()];
    EmberMouseParts() {
        var map=new HashMap<String,ModelPart>();
        map.put("",root);
        int index=0;
        for (var section:EmberMouseGeometry.SECTIONS) {
            var part=map.get(section.parent()).getChild(section.id());
            joints[index++]=part;
            map.put(section.id(),part);
        }
    }
    /** Ground plane is y=0 in model space. Map -Y to world up before rendering.
     * Apply after pose reset. Call once per frame. crouch and sprint are visual controls, not movement or simulated habitat. */
    void animate(float age,float crouch,float sprint) {
        root.xScale=root.yScale=root.zScale=EmberMouseGeometry.SCALE;
        int index=0;
        for(var s:EmberMouseGeometry.SECTIONS){
            var child=joints[index++];
            var p=EmberMouseGeometry.pose(s,age,crouch,sprint);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=true;
        }
    }
}
