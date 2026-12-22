package cn.miststar;

import java.util.HashMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Client visual layer only. No entity registration, gameplay or gameplay effects. */
public final class WavebladeParts {
    private WavebladeParts() {}
    public static LayerDefinition createLayer(boolean blades) {
        var mesh=new MeshDefinition();
        var parts=new HashMap<String,PartDefinition>();
        parts.put("",mesh.getRoot());
        for (var s:WavebladeGeometry.SECTIONS) {
            if((s.kind()==12)!=blades) continue;
            var cubes=CubeListBuilder.create();
            for (var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=parts.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            parts.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,blades?32:256,blades?32:256);
    }
    public static ModelPart bake(boolean blades) {
        var root=createLayer(blades).bakeRoot();
        return root;
    }
    /** Map local -Y up. Invoke after resetPose from the caller's visual render pass. */
    public static void animate(ModelPart root,float phase,float gait,float cross,float slash,boolean blades) {
        root.xScale=root.yScale=root.zScale=WavebladeGeometry.SCALE;
        var parts=new HashMap<String,ModelPart>();
        parts.put("",root);
        for (var s:WavebladeGeometry.SECTIONS) {
            if((s.kind()==12)!=blades) continue;
            var part=parts.get(s.parent()).getChild(s.id());
            var p=WavebladeGeometry.pose(s,phase,gait,cross,slash);
            part.setPos(p.x(),p.y(),p.z());
            part.xRot=p.pitch(); part.yRot=p.yaw(); part.zRot=p.roll();
            part.xScale=p.sx(); part.yScale=p.sy(); part.zScale=p.sz(); part.visible=p.visible();
            parts.put(s.id(),part);
        }
    }
}
