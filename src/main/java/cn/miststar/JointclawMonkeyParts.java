package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Client visual layer only. No entity registration, gameplay or gameplay effects. */
public final class JointclawMonkeyParts {
    private JointclawMonkeyParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var parts=new HashMap<String,PartDefinition>();
        parts.put("",mesh.getRoot());
        for (var s:JointclawMonkeyGeometry.SECTIONS) {
            var cubes=CubeListBuilder.create();
            for (var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=parts.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            parts.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,JointclawMonkeyGeometry.ATLAS,JointclawMonkeyGeometry.ATLAS);
    }
    public static ModelPart bake() {
        var root=createLayer().bakeRoot();
        animate(root,0f,0f);
        return root;
    }
    /** Map local -Y up. Invoke after resetPose from the caller's visual render pass. */
    public static void animate(ModelPart root,float climb,float grip) {
        animate(root,climb,grip,0,0,2);
    }
    public static void animate(ModelPart root,float climb,float grip,float step,float strike,int claws) {
        root.xScale=root.yScale=root.zScale=JointclawMonkeyGeometry.SCALE;
        var parts=new HashMap<String,ModelPart>();
        parts.put("",root);
        for (var s:JointclawMonkeyGeometry.SECTIONS) {
            var part=parts.get(s.parent()).getChild(s.id());
            var p=JointclawMonkeyGeometry.pose(s,climb,grip,step,strike);
            part.setPos(p.x(),p.y(),p.z());
            part.xRot=p.pitch(); part.yRot=p.yaw(); part.zRot=p.roll();
            part.xScale=p.sx(); part.yScale=p.sy(); part.zScale=p.sz(); part.visible=p.visible();
            if (s.kind().equals("digit")) {
                if (claws==0) {
                    part.yScale*=.32f;
                    part.xRot+=1.12f;
                } else if (s.index()!=0) part.yScale*=.84f;
            }
            if (s.kind().equals("claw")) part.visible=claws>=2;
            parts.put(s.id(),part);
        }
    }
}
