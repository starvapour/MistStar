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
public final class MirrorSnakeParts {

    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:MirrorSnakeGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                float inset=MirrorSnakeGeometry.insetY(b.material());
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(0,-inset,0));
            }
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,MirrorSnakeGeometry.ATLAS,MirrorSnakeGeometry.ATLAS);
    }
    final ModelPart root=createLayer().bakeRoot();
    private final ModelPart[] parts=new ModelPart[MirrorSnakeGeometry.SECTIONS.size()];
    MirrorSnakeParts() {
        root.xScale=root.yScale=root.zScale=MirrorSnakeGeometry.SCALE;
        var map=new HashMap<String,ModelPart>();
        map.put("",root);
        int i=0;
        for (var s:MirrorSnakeGeometry.SECTIONS) {
            var child=map.get(s.parent()).getChild(s.id());
            map.put(s.id(),child);
            parts[i++]=child;
        }
    }
    void animate(float age,float sway,float spread,float rise) {
        int i=0;
        for (var s:MirrorSnakeGeometry.SECTIONS) {
            var child=parts[i++];
            var p=MirrorSnakeGeometry.pose(s,age,sway,spread);
            float lift=s.id().startsWith("ring")?Math.max(0,6-s.index())*rise:0;
            child.setPos(p.x(),p.y()-lift*2.2f,p.z()+lift*.85f);
            child.xRot=p.pitch()+Math.min(1,lift)*.66f;
            child.yRot=p.yaw();
            child.zRot=p.roll();
            child.visible=p.visible();
        }
    }
}
