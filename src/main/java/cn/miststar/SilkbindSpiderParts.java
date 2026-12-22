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
public final class SilkbindSpiderParts {
    private SilkbindSpiderParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:SilkbindSpiderGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                var mapped=cubes.texOffs(b.u(),b.v());
                if(b.material().equals("silk")) mapped.addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(-SilkbindSpiderGeometry.SILK_INSET,0,-SilkbindSpiderGeometry.SILK_INSET));
                else mapped.addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            }
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,SilkbindSpiderGeometry.ATLAS,SilkbindSpiderGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0,0,0,false);
        return root;
    }
    /** Ground plane is y=0 in model space. Map -Y to world up before rendering.
     * Apply after pose reset. Call once per frame. Walk/low/grip and strand are visual controls only. */
    public static void animate(ModelPart root,float age,float walk,float low,float grip,boolean strand) {
        root.xScale=root.yScale=root.zScale=SilkbindSpiderGeometry.SCALE;
        float ground=SilkbindSpiderGeometry.groundOffset(age,walk,low,grip);
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:SilkbindSpiderGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=SilkbindSpiderGeometry.pose(s,age,walk,low,grip,strand);
            child.setPos(p.x(),p.y()+(s.parent().isEmpty()?ground:0),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }
}
