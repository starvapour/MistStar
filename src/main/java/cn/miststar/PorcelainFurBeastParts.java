package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client visual adapter only. Not registered, and uses ordinary lighting; no registration or behavior. */
public final class PorcelainFurBeastParts {
    private PorcelainFurBeastParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:PorcelainFurBeastGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                     new CubeDeformation(-b.ix(),-b.iy(),-b.iz()));
            }
            var p=PorcelainFurBeastGeometry.pose(s,0,0,0,0,0);
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,
                      PartPose.offsetAndRotation(p.x(),p.y(),p.z(),p.pitch(),p.yaw(),p.roll()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,PorcelainFurBeastGeometry.ATLAS,PorcelainFurBeastGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();applyVisualPose(root,0,0,0,0,0);return root;
    }
    public static void applyVisualPose(ModelPart root,float age,float stride,float sun,float calm,float caution){
        root.xScale=root.yScale=root.zScale=PorcelainFurBeastGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:PorcelainFurBeastGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=PorcelainFurBeastGeometry.pose(s,age,stride,sun,calm,caution);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();child.visible=p.visible();
            map.put(s.id(),child);
        }
    }
}
