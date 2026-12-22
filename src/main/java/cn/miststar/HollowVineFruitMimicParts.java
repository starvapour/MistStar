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
public final class HollowVineFruitMimicParts {
    private HollowVineFruitMimicParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:HollowVineFruitMimicGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes()){
                float inset=HollowVineFruitMimicGeometry.inset(b.material());
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d(),
                    new CubeDeformation(-inset,0,-inset));
            }
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,HollowVineFruitMimicGeometry.ATLAS,HollowVineFruitMimicGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        show(root,HollowVineFruitMimicGeometry.View.CLOSED);
        return root;
    }
    /** Ground plane is y=0 in model space. Map -Y to world up.
     * Apply after pose reset. Static display only; no picking or ecology logic. */
    public static void show(ModelPart root,HollowVineFruitMimicGeometry.View view) {
        root.xScale=root.yScale=root.zScale=HollowVineFruitMimicGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:HollowVineFruitMimicGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=HollowVineFruitMimicGeometry.pose(s,view);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }
}
