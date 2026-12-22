package cn.miststar;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import java.util.HashMap;

/** Client only; a visual subtree, not a registration or AI. */
public final class ShatterboneSquidParts {
    private ShatterboneSquidParts() {}
    public static LayerDefinition createLayer() {
        var mesh=new MeshDefinition();
        var map=new HashMap<String,PartDefinition>(); map.put("",mesh.getRoot());
        for(var s:ShatterboneSquidGeometry.SECTIONS){
            var cubes=CubeListBuilder.create();
            for(var b:s.boxes())
                cubes.texOffs(b.u(),b.v()).addBox(b.x(),b.y(),b.z(),b.w(),b.h(),b.d());
            var part=map.get(s.parent()).addOrReplaceChild(s.id(),cubes,PartPose.offset(s.x(),s.y(),s.z()));
            map.put(s.id(),part);
        }
        return LayerDefinition.create(mesh,ShatterboneSquidGeometry.ATLAS,ShatterboneSquidGeometry.ATLAS);
    }
    public static ModelPart bake(){
        var root=createLayer().bakeRoot();
        animate(root,0,0,1,false);
        return root;
    }
    /** Place the body origin in open water; mantle leads toward -Z.
     * Apply after pose reset. Call once per frame. Jet/spread/bones are model-only controls, not fluid or behavior. */
    public static void animate(ModelPart root,float age,float jet,float spread,boolean bones) {
        root.xScale=root.yScale=root.zScale=ShatterboneSquidGeometry.SCALE;
        var map=new HashMap<String,ModelPart>(); map.put("",root);
        for(var s:ShatterboneSquidGeometry.SECTIONS){
            var child=map.get(s.parent()).getChild(s.id());
            var p=ShatterboneSquidGeometry.pose(s,age,jet,spread,bones);
            child.setPos(p.x(),p.y(),p.z());
            child.xRot=p.pitch();child.yRot=p.yaw();child.zRot=p.roll();
            child.visible=p.visible();
            map.put(s.id(),child);
        }
    }
}
