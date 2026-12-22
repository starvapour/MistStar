package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Client visual layer only. No entity registration, gameplay or gameplay effects. */
public final class RiffleGrapplerParts {
    private RiffleGrapplerParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var parts=new HashMap<String,PartDefinition>();
        parts.put("",mesh.getRoot());
        for (var s:RiffleGrapplerGeometry.SECTIONS) {
            var cubes=CubeListBuilder.create();
            for (var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=parts.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            parts.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,RiffleGrapplerGeometry.ATLAS,RiffleGrapplerGeometry.ATLAS);
    }
    public static ModelPart bake() {
        var root=createLayer().bakeRoot();
        animate(root,0f,0f,0f,false);
        return root;
    }
    /** Map local -Y up. Invoke after resetPose from the caller's visual render pass. */
    public static void animate(ModelPart root,float age,float step,float reel,boolean tether) {
        animate(root,age,step,reel,tether,RiffleGrapplerGeometry.WALK);
    }
    /** Optional studio postures only; an integrating renderer still owns all state. */
    public static void animate(ModelPart root,float age,float step,float reel,boolean tether,int stance) {
        root.xScale=root.yScale=root.zScale=RiffleGrapplerGeometry.SCALE;
        var parts=new HashMap<String,ModelPart>();
        parts.put("",root);
        for (var s:RiffleGrapplerGeometry.SECTIONS) {
            var part=parts.get(s.parent()).getChild(s.id());
            var p=RiffleGrapplerGeometry.pose(s,age,step,reel,tether,stance);
            part.setPos(p.x(),p.y(),p.z());
            part.xRot=p.pitch(); part.yRot=p.yaw(); part.zRot=p.roll();
            part.xScale=p.sx(); part.yScale=p.sy(); part.zScale=p.sz(); part.visible=p.visible();
            parts.put(s.id(),part);
        }
    }
}
