package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;
import cn.miststar.MistwingLuanGeometry.Pass;

/** A purely visual body and fully separable light-receiving wing veil. No world interaction. */
public final class MistwingLuanParts {
    private MistwingLuanParts() {}
    public enum Veil { OFF, ON }
    public static LayerDefinition createLayer(Pass pass){
        var b=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>();map.put("",b.getRoot());
        for(var s:MistwingLuanGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var box:s.boxes()){
                if(!MistwingLuanGeometry.inPass(box,pass)) continue;
                float thin=MistwingLuanGeometry.insetY(box.material());
                cubes.texOffs(box.u(),box.v()).addBox(box.x(),box.y(),box.z(),box.w(),box.h(),box.d(),new CubeDeformation(0,-thin,0));
            }
            map.put(s.id(),map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z())));
        }
        return LayerDefinition.create(b,MistwingLuanGeometry.ATLAS,MistwingLuanGeometry.ATLAS);
    }
    public static ModelPart bake(Pass pass){
        var m=createLayer(pass).bakeRoot();animate(m,pass,0,0,Veil.OFF);return m;
    }
    /** The optional veil must receive ordinary light and use translucent sampling. */
    public static void animate(ModelPart root,Pass pass,float age,float glide,Veil veil){
        root.visible=pass==Pass.BODY||veil==Veil.ON;
        root.xScale=root.yScale=root.zScale=MistwingLuanGeometry.SCALE;
        var map=new HashMap<String,ModelPart>();map.put("",root);
        for(var s:MistwingLuanGeometry.SECTIONS){
            var m=map.get(s.parent()).getChild(s.id());
            var p=MistwingLuanGeometry.pose(s,age,glide);
            m.setPos(p.x(),p.y(),p.z());m.xRot=p.pitch();m.yRot=p.yaw();m.zRot=p.roll();
            map.put(s.id(),m);
        }
    }
}
