package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;


/** A purely visual body and fully separable light-receiving tufts. No world interaction. */
public final class PrismcoatBeastParts {
    private PrismcoatBeastParts() {}

    public static LayerDefinition createLayer(){
        var b=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>();map.put("",b.getRoot());
        for(var s:PrismcoatBeastGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var box:s.boxes()){
                cubes.texOffs(box.u(),box.v()).addBox(box.x(),box.y(),box.z(),box.w(),box.h(),box.d());
            }
            map.put(s.id(),map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z())));
        }
        return LayerDefinition.create(b,256,256);
    }
    public static ModelPart bake(){
        var m=createLayer().bakeRoot();animate(m,0,0,0);return m;
    }
    /** The coat must receive ordinary light and use translucent sampling. */
    public static void animate(ModelPart root,float age,float walk,float aim){
        root.visible=true;
        root.xScale=root.yScale=root.zScale=PrismcoatBeastGeometry.SCALE;
        var map=new HashMap<String,ModelPart>();map.put("",root);
        for(var s:PrismcoatBeastGeometry.SECTIONS){
            var m=map.get(s.parent()).getChild(s.id());
            var p=PrismcoatBeastGeometry.pose(s,age,walk,aim);
            m.setPos(p.x(),p.y(),p.z());m.xRot=p.pitch();m.yRot=p.yaw();m.zRot=p.roll();
            map.put(s.id(),m);
        }
    }
}
