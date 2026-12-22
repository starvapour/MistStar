package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class CanopyFishParts {
    private CanopyFishParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:CanopyFishGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,CanopyFishGeometry.ATLAS,CanopyFishGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0,false);
        return root;
    }
    /** Ground plane is y=0 in model space. Map -Y to world up before rendering.
     * Apply after pose reset. Call once per frame. Set cling only for a surface-aligned visual pose. */
    public static void animate(ModelPart root,float age,float swim,boolean cling) {
        root.xScale=root.yScale=root.zScale=CanopyFishGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:CanopyFishGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=CanopyFishGeometry.pose(s,age,swim,cling);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }
}
